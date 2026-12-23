package dev.quickbar.search

import org.junit.Assert.*
import org.junit.Test
import java.net.URL
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class ChatLoginTest {
    @Test fun registration() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        ChatLogin(null,"host").use { login ->
            val url = login.authorize()
            assertTrue(url.startsWith("https://auth.openai.com/api/accounts/authorize?"))
            assertTrue(url.contains("client_id=dynamic_agent_client"))
            assertTrue(url.contains("agent_name_hint=QuickBar"))
            assertTrue(url.contains("code_challenge=" + challenge(login.verifier)))
            assertFalse(url.contains(login.verifier))
            val target = "/auth/callback?state=" + login.state
            assertThrows(IllegalArgumentException::class.java) { login.parse("$target&code=abc") }
            assertThrows(ChatError::class.java) { login.parse("$target&error=access_denied") }
            for (invalid in listOf("$target&state=bad", "$target&%73tate=bad", "/other?state="+login.state,
                "/auth/callback?state=bad", "$target&client_id=bad")) {
                assertThrows(IllegalArgumentException::class.java) { login.parse("$invalid&code=abc&client_id=issued") }
            }
        }
    }

    @Test fun returningAccount() {
        ChatLogin("existing","host").use { login ->
            assertFalse(login.authorize().contains("agent_name_hint"))
            val path = "/auth/callback?state=" + login.state + "&code=xyz"
            assertEquals("existing",login.parse(path).client)
            assertThrows(IllegalArgumentException::class.java) { login.parse("$path&client_id=new") }
        }
    }

    @Test fun browserCallback() {
        ChatLogin(null,"host").use { login ->
            val task = FutureTask { login.await() }
            Thread(task).start()
            val url = login.redirect + "?client_id=issued&code=a%2Bb&state=" + login.state
            val connection = URL(url).openConnection(java.net.Proxy.NO_PROXY)
            connection.readTimeout = 3000
            val body = connection.getInputStream().bufferedReader().use { it.readText() }
            assertFalse(body.contains(login.state))
            assertEquals(ChatLogin.Grant("issued","a+b"),task.get(3,TimeUnit.SECONDS))
        }
    }
}
