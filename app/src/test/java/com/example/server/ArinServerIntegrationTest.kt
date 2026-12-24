package com.example.server

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.data.ai.ArinAiRequest
import com.example.data.ai.ArinAiResponse
import com.example.data.ai.BrainRouteSource
import com.example.data.ai.MciArinEngine
import com.example.data.ai.OnlineAiGateway
import com.example.data.local.ArinDatabase
import com.example.data.local.ArinRepository
import com.example.data.local.OtakArinFileStore
import com.example.model.ArinExpression
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinServerIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var workspace: ArinWorkspaceManager
    private lateinit var repository: ArinRepository
    private lateinit var serverScope: CoroutineScope
    private lateinit var httpServer: ArinLocalHttpServer
    private lateinit var userId: String
    private var port: Int = 0

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArinDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        workspace = ArinWorkspaceManager(context)
        val otakStore = OtakArinFileStore(context)
        val security = SecurityEngine(context)
        repository = ArinRepository(db.arinDao(), otakStore, workspace, security)

        val account = repository.createAccount("Arin Server Admin", "")
        userId = account.userId

        val fakeGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Balasan uji dari gateway lokal untuk: ${request.userMessage}",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.AI_ONLINE
            )
        }
        val aiEngine = MciArinEngine(fakeGateway)

        serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            serverStateProvider = { httpServer.state.value },
            onDataMutated = {}
        )
        httpServer = ArinLocalHttpServer(
            scope = serverScope,
            onRequest = router::route
        )
        port = findFreePort()
    }

    @After
    fun tearDown() {
        httpServer.stop()
        serverScope.cancel()
        db.close()
    }

    @Test
    fun `app name matches Arin Server`() {
        assertEquals("Arin Server", context.getString(R.string.app_name))
    }

    @Test
    fun `all core REST endpoints work over real TCP loopback`() = runBlocking {
        startAndAwait(port = port, apiToken = "")

        // GET /health
        val (healthCode, healthBody) = httpCall("GET", "/health")
        assertEquals(200, healthCode)
        val healthJson = JSONObject(healthBody)
        assertTrue(healthJson.getBoolean("ok"))
        assertEquals("online", healthJson.getString("database"))
        assertEquals(9, healthJson.getInt("serverFolders"))
        assertTrue(healthJson.getInt("modulesLoaded") >= 165)

        // GET /status
        val (statusCode, statusBody) = httpCall("GET", "/status")
        assertEquals(200, statusCode)
        val statusJson = JSONObject(statusBody)
        assertTrue(statusJson.getBoolean("running"))
        assertEquals("100 GB", statusJson.getJSONObject("storage").getString("quotaLabel"))
        assertTrue(statusJson.getJSONArray("endpoints").length() >= 10)

        // GET /folders
        val (foldersCode, foldersBody) = httpCall("GET", "/folders")
        assertEquals(200, foldersCode)
        val foldersJson = JSONObject(foldersBody)
        assertEquals(9, foldersJson.getJSONArray("arinServer").length())
        assertEquals(11, foldersJson.getJSONArray("arinMemory").length())
        assertEquals(20, foldersJson.getJSONArray("arinAi").length())

        // POST /memories validation error (missing content)
        val (badMemCode, _) = httpCall("POST", "/memories", """{"category":"Catatan"}""")
        assertEquals(400, badMemCode)

        // POST /memories + GET /memories persistence
        val (postMemCode, _) = httpCall(
            "POST",
            "/memories",
            """{"category":"Proyek","content":"Server Arin lulus uji HTTP","priority":5}"""
        )
        assertEquals(201, postMemCode)
        val (getMemCode, getMemBody) = httpCall("GET", "/memories?limit=20")
        assertEquals(200, getMemCode)
        assertTrue(getMemBody.contains("Server Arin lulus uji HTTP"))

        // POST /knowledge + GET /knowledge
        val (postKnowCode, _) = httpCall(
            "POST",
            "/knowledge",
            """{"domain":"Teknologi","title":"Uji API","content":"Endpoint /knowledge berjalan normal."}"""
        )
        assertEquals(201, postKnowCode)
        val (getKnowCode, getKnowBody) = httpCall("GET", "/knowledge")
        assertEquals(200, getKnowCode)
        assertTrue(getKnowBody.contains("Uji API"))

        // GET /modules & POST /modules/toggle
        val (modCode, modBody) = httpCall("GET", "/modules")
        assertEquals(200, modCode)
        val modulesArr = JSONObject(modBody).getJSONArray("modules")
        val firstId = modulesArr.getJSONObject(0).getInt("moduleId")
        val initialEnabled = modulesArr.getJSONObject(0).getBoolean("enabled")
        val (toggleCode, toggleBody) = httpCall(
            "POST",
            "/modules/toggle",
            """{"moduleId":$firstId,"enabled":${!initialEnabled}}"""
        )
        assertEquals(200, toggleCode)
        assertEquals(!initialEnabled, JSONObject(toggleBody).getBoolean("enabled"))

        // GET /config & GET /logs
        val (cfgCode, cfgBody) = httpCall("GET", "/config")
        assertEquals(200, cfgCode)
        assertTrue(JSONObject(cfgBody).getBoolean("ok"))

        val (logsCode, logsBody) = httpCall("GET", "/logs?limit=10")
        assertEquals(200, logsCode)
        assertTrue(JSONObject(logsBody).getBoolean("ok"))

        // POST /backup creates real encrypted backup file in BackupServer
        val (bakCode, bakBody) = httpCall("POST", "/backup", "{}")
        assertEquals(201, bakCode)
        val bakFileName = JSONObject(bakBody).getString("fileName")
        val backupServerFile = File(workspace.arinServerRoot, "BackupServer/$bakFileName")
        assertTrue("Expected backup file in BackupServer", backupServerFile.exists() && backupServerFile.length() > 0)

        // POST /chat runs MCI end-to-end
        val (chatCode, chatBody) = httpCall("POST", "/chat", """{"message":"Halo Arin"}""")
        assertEquals(200, chatCode)
        val chatJson = JSONObject(chatBody)
        assertTrue(chatJson.getBoolean("ok"))
        assertTrue(chatJson.getString("reply").isNotBlank())

        // 404 unknown route
        val (notFoundCode, _) = httpCall("GET", "/tidak-ada")
        assertEquals(404, notFoundCode)

        // Verify loopback helper and request log tracking
        val loopbackRes = httpServer.performLoopbackTest("GET", "/health")
        assertTrue(loopbackRes.isSuccess)
        assertEquals(200, loopbackRes.getOrThrow().first)
        assertTrue(httpServer.state.value.requestCount >= 14L)
        assertTrue(httpServer.state.value.recentRequests.isNotEmpty())
    }

    @Test
    fun `api token authentication blocks unauthorized requests and allows valid Bearer or X-API-Key`() = runBlocking {
        val secret = "arin_secret_test_99"
        repository.saveConfigJson(
            "SERVER",
            JSONObject()
                .put("serverName", "Arin Server Hub")
                .put("httpPort", port)
                .put("apiToken", secret)
                .toString(2)
        )
        startAndAwait(port = port, apiToken = secret)

        // Public /health stays open without token
        val (healthCode, _) = httpCall("GET", "/health")
        assertEquals(200, healthCode)

        // Protected /status without token -> 401
        val (noAuthCode, _) = httpCall("GET", "/status")
        assertEquals(401, noAuthCode)

        // Wrong token -> 401
        val (wrongAuthCode, _) = httpCall(
            "GET",
            "/status",
            headers = mapOf("Authorization" to "Bearer wrong_token")
        )
        assertEquals(401, wrongAuthCode)

        // Valid Bearer token -> 200
        val (bearerCode, bearerBody) = httpCall(
            "GET",
            "/status",
            headers = mapOf("Authorization" to "Bearer $secret")
        )
        assertEquals(200, bearerCode)
        assertTrue(JSONObject(bearerBody).getBoolean("authRequired"))

        // Valid X-API-Key header -> 200
        val (apiKeyCode, _) = httpCall(
            "GET",
            "/status",
            headers = mapOf("X-API-Key" to secret)
        )
        assertEquals(200, apiKeyCode)

        // /config masks apiToken
        val (cfgCode, cfgBody) = httpCall(
            "GET",
            "/config",
            headers = mapOf("Authorization" to "Bearer $secret")
        )
        assertEquals(200, cfgCode)
        assertFalse(cfgBody.contains(secret))
        assertTrue(cfgBody.contains("***HIDDEN***"))
    }

    private fun startAndAwait(port: Int, apiToken: String) {
        httpServer.start(port = port, apiToken = apiToken, autoStart = true, allowLan = false)
        val deadline = System.currentTimeMillis() + 5000L
        while (!httpServer.state.value.isRunning && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
        }
        assertTrue("Server failed to start: ${httpServer.state.value.lastError}", httpServer.state.value.isRunning)
    }

    private fun httpCall(
        method: String,
        path: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val conn = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4000
            readTimeout = 8000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write((body ?: "{}").toByteArray(StandardCharsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to text
    }

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }
}
