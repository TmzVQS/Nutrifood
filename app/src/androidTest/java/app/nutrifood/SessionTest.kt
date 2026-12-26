package app.nutrifood

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.net.Community
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Session du compte, contre un petit faux serveur lancé par le test. À compiler avec
 * -PnutrifoodSupabaseUrl=http://127.0.0.1:55399 -PnutrifoodSupabaseKey=essai (sinon le test est sauté).
 */
@RunWith(AndroidJUnit4::class)
class SessionTest {
    /** Réglages à part : ceux de l'appli ne sont pas touchés. */
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("essai-$name", mode)
    }
    private val prefs get() = context.getSharedPreferences("community", Context.MODE_PRIVATE)
    private val calls = CopyOnWriteArrayList<String>()
    @Volatile private var refresh = 200
    private lateinit var server: ServerSocket

    @Before fun start() {
        assumeTrue(BuildConfig.SUPABASE_URL == "http://127.0.0.1:55399")
        prefs.edit().clear().commit()
        server = ServerSocket(55399, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching { server.accept() }.getOrNull()?.let { s -> thread(isDaemon = true) { runCatching { answer(s) } } }
        }
    }

    @After fun stop() { if (::server.isInitialized) server.close(); prefs.edit().clear().commit() }

    private fun answer(s: java.net.Socket) = s.use {
        val input = s.getInputStream().bufferedReader()
        val first = input.readLine() ?: return@use
        var length = 0; var auth = ""
        while (true) {
            val h = input.readLine() ?: break
            if (h.isEmpty()) break
            if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toInt()
            if (h.startsWith("authorization:", true)) auth = h.substringAfter(':').trim()
        }
        repeat(length) { input.read() }
        val path = first.split(' ')[1]
        calls += "$path $auth"
        val session = """{"access_token":"neuf","refresh_token":"r2","expires_in":3600,"user":{"id":"moi","email":"moi@gmail.com"}}"""
        val (code, body) = when {
            "grant_type=refresh_token" in path -> { Thread.sleep(100); refresh to (if (refresh == 200) session else """{"msg":"refus"}""") }
            "grant_type=password" in path -> 200 to session
            "my_profile" in path -> 200 to """[{"pseudo":"moi","role":"user","terms_version":1}]"""
            else -> 200 to "[]"
        }
        s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray()); flush() }
    }

    private fun old(expires: Long) = prefs.edit().putString("uid", "moi").putString("access", "ancien").putString("refresh", "r1").putLong("expires", expires).commit()

    @Test fun tokensAreSealedAndSurviveRestart() = runBlocking {
        Community(context).signIn("moi@gmail.com", "x")
        assertFalse("jeton en clair", prefs.all.values.any { it == "neuf" || it == "r2" })
        Community(context).myConnections()   // appli relancée : jeton relu depuis le coffre
        assertTrue(calls.single { "login_events" in it }.endsWith("Bearer neuf"))
    }

    @Test fun oldSessionIsKeptThenSealed() = runBlocking {
        old(Long.MAX_VALUE / 2)
        Community(context).myConnections()
        assertTrue(calls.single().endsWith("Bearer ancien"))
        assertNull(prefs.getString("access", null)); assertNull(prefs.getString("refresh", null))
    }

    @Test fun oneRefreshAtATime() = runBlocking {
        old(0)
        val c = Community(context)
        (1..4).map { async { c.myConnections() } }.awaitAll()
        assertEquals(1, calls.count { "refresh_token" in it })
    }

    @Test fun onlyARealRefusalSignsOut() = runBlocking {
        old(0); refresh = 503
        val c = Community(context)
        assertTrue(runCatching { c.myConnections() }.isFailure); assertNotNull("serveur en panne", c.account)
        refresh = 400
        assertTrue(runCatching { c.myConnections() }.isFailure); assertNull("session révoquée", c.account)
    }

    @Test fun logoutClosesTheSessionOnTheServer() = runBlocking {
        old(Long.MAX_VALUE / 2)
        val c = Community(context)
        c.logout()
        assertTrue(calls.any { "logout?scope=local" in it && it.endsWith("Bearer ancien") }); assertNull(c.account)
    }
}
