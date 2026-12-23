package dev.quickbar.search

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import java.util.concurrent.Executors

internal class ChatUi(private val host: SearchActivity) {
    companion object {
        private val worker = Executors.newSingleThreadExecutor()
    }
    @Volatile private var closed = false
    @Volatile private var pending: ChatLogin? = null
    private var busy = false
    private var progress: AlertDialog? = null

    private fun message(text: String, answer: Boolean = false) {
        val dialog = AlertDialog.Builder(host).setTitle("ChatGPT").setMessage(text)
            .setPositiveButton(android.R.string.ok,null)
        if (answer) dialog.setNeutralButton(android.R.string.copy) { _,_ ->
            host.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("ChatGPT",text))
        }
        dialog.show()
    }

    private fun runTask(label: String, work: (ChatApi) -> (() -> Unit)) {
        if (busy || closed) return
        busy = true
        progress = AlertDialog.Builder(host).setMessage(label).setCancelable(false).show()
        worker.execute {
            val done = try { work(ChatApi(host.applicationContext)) }
            catch (e: Exception) {
                val reason = (e as? ChatError)?.reason ?: "ChatGPT unavailable. Check your connection and try again."
                val fallback: () -> Unit = { message(reason) }
                fallback
            }
            host.runOnUiThread {
                busy = false
                if (!closed && !host.isFinishing) {
                    progress?.dismiss()
                    progress = null
                    done()
                }
            }
        }
    }

    fun settings() = runTask("ChatGPT") { api ->
        val items = api.accounts.keys().asSequence().map { id ->
            val entry = api.accounts.getJSONObject(id)
            val status = when {
                api.active == id -> "Active"
                entry.has("tokens") -> "Connected"
                else -> "Signed out"
            }
            Triple(id,entry.getString("label")+" · "+id.takeLast(6)+" · "+status,entry.has("tokens"))
        }.toList()
        val show: () -> Unit = {
            if (items.isEmpty()) consent(null)
            else AlertDialog.Builder(host).setTitle("ChatGPT")
                .setItems((items.map { it.second } + "Add account").toTypedArray()) { _,i ->
                    if (i == items.size) consent(null)
                    else {
                        val (id,name,connected) = items[i]
                        val menu = AlertDialog.Builder(host).setTitle(name)
                            .setPositiveButton("Continue with ChatGPT") { _,_ -> consent(id) }
                            .setNegativeButton(android.R.string.cancel,null)
                        if (connected) menu.setNeutralButton("Sign out") { _,_ ->
                            runTask("Signing out…") signOut@{ session ->
                                val result = session.signOut(id)
                                return@signOut fun() { message(result) }
                            }
                        }
                        menu.show()
                    }
                }.setNegativeButton(android.R.string.cancel,null).show()
        }
        show
    }

    private fun consent(id: String?) {
        AlertDialog.Builder(host).setTitle("ChatGPT")
            .setMessage("Sign in through your browser and review plan access. Submitted ai prompts go to OpenAI and count toward your allowance. Check credit permissions in ChatGPT. Return to QuickBar after signing in.")
            .setPositiveButton("Continue with ChatGPT") { _,_ -> signIn(id) }
            .setNegativeButton(android.R.string.cancel,null).show()
    }

    private fun signIn(id: String?) = runTask("Starting sign-in…") { api ->
        api.login(id).use { login ->
            pending = login
            try {
                if (closed) throw ChatError("Sign-in canceled.")
                host.runOnUiThread {
                    if (closed || host.isFinishing) login.close()
                    else {
                        progress?.dismiss()
                        progress = AlertDialog.Builder(host).setMessage("Waiting for ChatGPT…")
                            .setCancelable(false).setNegativeButton(android.R.string.cancel) { _,_ -> login.close() }.show()
                        try { host.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(login.authorize()))) }
                        catch (_: RuntimeException) { login.close() }
                    }
                }
                val grant = try { login.await() } catch (_: java.net.SocketException) {
                    throw ChatError("Sign-in canceled or browser unavailable.")
                }
                login.close()
                pending = null
                host.runOnUiThread {
                    if (!closed) {
                        progress?.dismiss()
                        progress = AlertDialog.Builder(host).setMessage("Verifying account…").setCancelable(false).show()
                    }
                }
                api.connect(login,grant)
            } finally { pending = null }
        }
        return@runTask fun() { message("Connected. Type ai followed by a question and tap Send to ChatGPT.") }
    }

    fun submit(prompt: String) = runTask("Asking ChatGPT…") { api ->
        val answer = api.ask(prompt)
        return@runTask fun() { message(answer,true) }
    }

    fun close() {
        closed = true
        pending?.close()
        progress?.dismiss()
    }
}
