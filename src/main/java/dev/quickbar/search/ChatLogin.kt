package dev.quickbar.search

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

internal const val ISSUER = "https://auth.openai.com"
internal const val RESOURCE = "https://api.openai.com/v1"
internal const val DIRECT = "chatgpt.tokens.use.direct"
internal const val DYNAMIC = "dynamic_agent_client"
internal class ChatError(val reason: String) : Exception()

internal fun form(vararg fields: Pair<String,String>) = fields.joinToString("&") {
    URLEncoder.encode(it.first,"UTF-8") + "=" + URLEncoder.encode(it.second,"UTF-8")
}

internal fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
internal fun decode(value: String): ByteArray = Base64.getUrlDecoder().decode(value)
internal fun challenge(verifier: String) = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

internal class ChatLogin(private val client: String?, private val host: String) : AutoCloseable {
    private val random = SecureRandom()
    private fun fresh() = encode(ByteArray(32).also { random.nextBytes(it) })
    val state = fresh()
    val nonce = fresh()
    val verifier = fresh()
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    val redirect = "http://127.0.0.1:" + server.localPort + "/auth/callback"

    fun authorize(): String {
        val fields = mutableListOf(
            "client_id" to (client ?: DYNAMIC), "ext_agent_host_id" to host,
            "response_type" to "code", "redirect_uri" to redirect,
            "scope" to "openid profile email offline_access resource.invoke $DIRECT",
            "resource" to RESOURCE, "nonce" to nonce, "state" to state,
            "code_challenge_method" to "S256", "code_challenge" to challenge(verifier)
        )
        if (client == null) fields.add("agent_name_hint" to "QuickBar")
        return "$ISSUER/api/accounts/authorize?" + form(*fields.toTypedArray())
    }

    data class Grant(val client: String, val code: String)
    fun parse(target: String): Grant {
        val uri = URI(target)
        require(!uri.isAbsolute && uri.rawAuthority == null && uri.rawPath == "/auth/callback" && uri.rawFragment == null)
        val params = mutableMapOf<String,String>()
        for (part in requireNotNull(uri.rawQuery).split('&')) {
            val key = URLDecoder.decode(part.substringBefore('='),"UTF-8")
            require(params.put(key, URLDecoder.decode(part.substringAfter('=',""),"UTF-8")) == null)
        }
        require(params["state"] == state)
        if ("error" in params) throw ChatError("ChatGPT authorization declined or unavailable.")
        val id = requireNotNull(params["client_id"] ?: client)
        require(id != DYNAMIC && id.matches(Regex("[a-zA-Z0-9_-]{1,256}")) && (client == null || client == id))
        return Grant(id, requireNotNull(params["code"]).also { require(it.isNotBlank()) })
    }

    fun await(): Grant {
        val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10)
        while (true) {
            val left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (left <= 0) throw ChatError("Sign-in expired. Try again.")
            server.soTimeout = left.toInt()
            val socket = try { server.accept() } catch (_: SocketTimeoutException) { continue }
            socket.use {
                val result = runCatching {
                    it.soTimeout = 2500
                    val input = it.getInputStream().buffered()
                    fun line(): String {
                        val s = StringBuilder()
                        while (s.length < 16384 && System.nanoTime() < deadline) {
                            val c = input.read()
                            if (c == 10) return s.toString().removeSuffix("\r")
                            require(c >= 0)
                            s.append(c.toChar())
                        }
                        error("Bad header")
                    }
                    val request = line().split(" ")
                    require(request.size == 3 && request.first() == "GET")
                    var validHost = false
                    var headers = 0
                    while (true) {
                        val header = line()
                        if (header.isEmpty()) break
                        require(++headers <= 100)
                        if (header.substringBefore(':').equals("Host",true)) {
                            require(!validHost && header.substringAfter(':').trim() == "127.0.0.1:" + server.localPort)
                            validHost = true
                        }
                    }
                    require(validHost)
                    parse(request[1])
                }
                val accepted = result.isSuccess || result.exceptionOrNull() is ChatError
                val status = if (accepted) "200 OK" else "400 Bad Request"
                val body = if (accepted) "Return to QuickBar to check sign-in." else "Invalid callback."
                runCatching {
                    it.getOutputStream().write(("HTTP/1.1 $status\r\nContent-Type: text/plain\r\n" +
                        "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n$body").toByteArray())
                }
                if (accepted) return result.getOrThrow()
            }
        }
    }
    override fun close() = server.close()
}
