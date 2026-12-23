package dev.quickbar.search

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.BufferedReader
import java.math.BigInteger
import java.net.URL
import java.security.KeyFactory
import java.security.KeyStore
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

// Access only on the serialized ChatGPT worker. One atomic encrypted record per installation.
internal class ChatApi(context: Context) {
    private val prefs = context.getSharedPreferences("chat", Context.MODE_PRIVATE)
    private val alias = "QuickBar.ChatGPT.v1"
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }
    private val data = prefs.getString("accounts",null)?.let {
        val encrypted = decode(it)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,encrypted.copyOfRange(0,12)))
        JSONObject(String(cipher.doFinal(encrypted,12,encrypted.size-12),Charsets.UTF_8))
    } ?: JSONObject().put("accounts",JSONObject()).put("host","urn:uuid:" + UUID.randomUUID())
    val accounts = data.getJSONObject("accounts")
    val active get() = data.optString("active","")
    private fun save() {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        check(cipher.iv.size == 12)
        val encrypted = cipher.iv + cipher.doFinal(data.toString().toByteArray())
        check(prefs.edit().putString("accounts",encode(encrypted)).commit())
    }

    private class Failure(val status: Int) : Exception()
    private fun <T> request(url: String, body: String? = null, bearer: String? = null,
                            read: (BufferedReader)->T): T {
        val conn = URL(url).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 10000
            conn.readTimeout = 45000
            if (bearer != null) conn.setRequestProperty("Authorization","Bearer $bearer")
            if (body != null) {
                conn.doOutput = true
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type",if (bearer == null) "application/x-www-form-urlencoded" else "application/json")
                val bytes = body.toByteArray()
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            if (status == 429) throw ChatError("ChatGPT limit reached. Check usage in ChatGPT.")
            if (status !in 200..299) throw Failure(status)
            return conn.inputStream.bufferedReader().use(read)
        } finally { conn.disconnect() }
    }

    private fun json(url: String, body: String? = null, token: String? = null) =
        request(url,body,token) { JSONObject(it.readText()) }

    private fun verify(jwt: String, id: String, nonce: String): JSONObject {
        val parts = jwt.split('.')
        require(parts.size == 3)
        fun part(i: Int) = JSONObject(String(decode(parts[i]),Charsets.UTF_8))
        val header = part(0)
        require(header.getString("alg") == "RS256" && !header.has("crit"))
        val keys = json("$ISSUER/.well-known/jwks.json").getJSONArray("keys")
        val jwk = (0 until keys.length()).map { keys.getJSONObject(it) }.single {
            it.getString("kid") == header.getString("kid") && it.getString("kty") == "RSA" &&
                it.optString("use","sig") == "sig" && it.optString("alg","RS256") == "RS256"
        }
        fun integer(name: String) = BigInteger(1,decode(jwk.getString(name)))
        val pub = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(integer("n"),integer("e")))
        Signature.getInstance("SHA256withRSA").run {
            initVerify(pub)
            update(jwt.substringBeforeLast('.').toByteArray())
            require(verify(decode(parts[2])))
        }
        return part(1).apply {
            val now = System.currentTimeMillis()/1000
            require(getString("iss") == ISSUER && getLong("exp") > now && optLong("nbf",0) <= now)
            val audiences = optJSONArray("aud")
            require(if (audiences == null) getString("aud") == id
                else audiences.length() == 1 && audiences.getString(0) == id)
            require(optString("azp",id) == id && getString("nonce") == nonce && getString("sub").isNotBlank())
        }
    }

    fun login(client: String?): ChatLogin {
        save()
        return ChatLogin(client,data.getString("host"))
    }

    private fun tokens(body: String): JSONObject {
        val result = try { json("$ISSUER/api/accounts/oauth/token",body) }
        catch (e: Failure) {
            if (e.status in 400..403) throw ChatError("Authorization expired or denied. Sign in again.")
            throw e
        }
        require(result.getString("token_type").equals("Bearer",true) && result.getString("access_token").isNotBlank())
        val ttl = result.getLong("expires_in")
        require(ttl > 0)
        return result.put("expires",System.currentTimeMillis()/1000 + ttl)
    }

    fun connect(login: ChatLogin, grant: ChatLogin.Grant) {
        val id = grant.client
        val token = tokens(form("grant_type" to "authorization_code","client_id" to id,
            "code" to grant.code,"code_verifier" to login.verifier,"redirect_uri" to login.redirect,"resource" to RESOURCE))
        val claims = verify(token.getString("id_token"),id,login.nonce)
        val subject = claims.getString("sub")
        val old = accounts.optJSONObject(id)
        require(old == null || old.getString("sub") == subject)
        val record = JSONObject().put("sub",subject).put("label",claims.optString("email","ChatGPT"))
            .put("tokens",token)
        accounts.put(id,record)
        data.put("active",id)
        save()
        checkPermission(token)
    }

    private fun checkPermission(token: JSONObject) {
        if (DIRECT !in token.optString("scope","").split(' '))
            throw ChatError("Signed in without plan access. Authorize plan usage in ChatGPT before asking.")
    }

    fun signOut(id: String): String {
        val account = accounts.getJSONObject(id)
        val refresh = account.optJSONObject("tokens")?.optString("refresh_token","").orEmpty()
        account.remove("tokens")
        if (active == id) data.remove("active")
        save()
        val revoked = refresh.isNotBlank() && runCatching {
            request("$ISSUER/api/accounts/oauth/revoke",form("token" to refresh,
                "token_type_hint" to "refresh_token","client_id" to id)) { true }
        }.getOrDefault(false)
        return if (revoked) "Signed out." else "Signed out locally. Confirm disconnection in ChatGPT settings."
    }

    private fun access(id: String): String {
        val record = accounts.optJSONObject(id)
        val token = record?.optJSONObject("tokens") ?: throw ChatError("Sign in under ⋯ → ChatGPT.")
        checkPermission(token)
        if (token.getLong("expires") > System.currentTimeMillis()/1000 + 60) return token.getString("access_token")
        val refresh = token.optString("refresh_token","")
        if (refresh.isEmpty()) throw ChatError("Sign in again under ⋯ → ChatGPT.")
        val renewed = tokens(form("grant_type" to "refresh_token","client_id" to id,
            "refresh_token" to refresh,"resource" to RESOURCE))
        for (field in listOf("refresh_token","scope","id_token")) {
            if (!renewed.has(field)) renewed.put(field,token.opt(field))
        }
        record.put("tokens",renewed)
        save()
        checkPermission(renewed)
        return renewed.getString("access_token")
    }

    fun ask(prompt: String): String {
        val bearer = access(active)
        try {
            val list = json("$RESOURCE/models",token=bearer).getJSONArray("models")
            val model = (0 until list.length()).asSequence().map { list.getJSONObject(it) }
                .firstOrNull { it.optString("visibility") == "list" }?.getString("slug")
                ?: throw ChatError("No eligible models available.")
            val body = JSONObject().put("model",model).put("store",false).put("stream",true)
                .put("input",org.json.JSONArray().put(JSONObject().put("role","user").put("content",prompt)))
            return request("$RESOURCE/responses",body.toString(),bearer) { reader ->
                val answer = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: throw ChatError("Incomplete response.")
                    if (!line.startsWith("data:")) continue
                    val event = JSONObject(line.removePrefix("data:").trim())
                    when (event.optString("type")) {
                        "response.output_text.delta","response.refusal.delta" -> answer.append(event.getString("delta"))
                        "response.completed" -> break
                        "response.failed","response.incomplete","error" -> throw ChatError("ChatGPT could not complete this request.")
                    }
                    if (answer.length > 100000) throw ChatError("Answer too long.")
                }
                answer.toString().ifBlank { throw ChatError("No text returned.") }
            }
        } catch (e: Failure) {
            if (e.status == 401 || e.status == 403) throw ChatError("Access denied. Check plan permissions or sign in again.")
            throw e
        }
    }
}
