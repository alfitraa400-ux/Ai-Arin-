package com.example.server

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.example.live.ArinLiveConnector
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinClientServerTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var repository: ArinRepository
    private lateinit var scope: CoroutineScope
    private lateinit var userId: String

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArinDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val workspace = ArinWorkspaceManager(context)
        val security = SecurityEngine(context)
        val otakStore = OtakArinFileStore(context)
        repository = ArinRepository(db.arinDao(), otakStore, workspace, security)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        userId = repository.createAccount("Server Owner", "").userId
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun `server exposes emotion, tts, tiktok disconnect, and serverServices metadata`() = runBlocking {
        var activeEmotion = ArinExpression.SENANG
        var lastSpoken = ""
        val connector = ArinLiveConnector(scope) {}
        val aiEngine = MciArinEngine(object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Halo!",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.INTERNET_BRAIN
            )
        })
        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            serverStateProvider = { HttpServerState(isRunning = true, port = 8080) },
            onDataMutated = {},
            liveConnector = connector,
            currentExpressionProvider = { activeEmotion },
            onEmotionChanged = { activeEmotion = it },
            onSpeakTtsRequested = { text, _ -> lastSpoken = text }
        )

        // GET /status includes all 5 Server AI Arin services
        val statusRes = router.route(ArinHttpRequest("GET", "/status", emptyMap(), emptyMap(), "", "127.0.0.1"))
        assertEquals(200, statusRes.statusCode)
        val services = JSONObject(statusRes.body).getJSONObject("serverServices")
        assertTrue(services.getBoolean("otakAi"))
        assertTrue(services.getBoolean("memori"))
        assertTrue(services.getBoolean("ttsSuara"))
        assertEquals("Senang", services.getString("emosi"))

        // POST /emotion & GET /emotion
        val postEmotion = router.route(
            ArinHttpRequest("POST", "/emotion", emptyMap(), emptyMap(), """{"expression":"SAYANG"}""", "127.0.0.1")
        )
        assertEquals(200, postEmotion.statusCode)
        assertEquals(ArinExpression.SAYANG, activeEmotion)
        val getEmotion = router.route(ArinHttpRequest("GET", "/emotion", emptyMap(), emptyMap(), "", "127.0.0.1"))
        assertEquals("SAYANG", JSONObject(getEmotion.body).getString("expression"))

        // POST /tts triggers server-side voice
        val ttsRes = router.route(
            ArinHttpRequest("POST", "/tts", emptyMap(), emptyMap(), """{"text":"Tes suara server!","expression":"KAGUM"}""", "127.0.0.1")
        )
        assertEquals(200, ttsRes.statusCode)
        assertEquals("Tes suara server!", lastSpoken)
        assertEquals(ArinExpression.KAGUM, activeEmotion)

        // POST /live/disconnect succeeds
        val disconnectRes = router.route(
            ArinHttpRequest("POST", "/live/disconnect", emptyMap(), emptyMap(), "", "127.0.0.1")
        )
        assertEquals(200, disconnectRes.statusCode)
        connector.release()
    }

    @Test
    fun `client config store persists remote mode URL token and lightweight avatar toggle`() {
        val store = ArinClientConfigStore(context)
        val custom = ArinClientConfig(
            isRemoteMode = true,
            remoteServerUrl = "http://192.168.1.99:8080/",
            remoteApiToken = "arin_secret_123",
            lightweightAvatar = true
        )
        store.save(custom)
        val loaded = store.load()
        assertTrue(loaded.isRemoteMode)
        assertEquals("http://192.168.1.99:8080", loaded.normalizedUrl)
        assertEquals("arin_secret_123", loaded.remoteApiToken)
        assertTrue(loaded.lightweightAvatar)

        store.save(loaded.copy(isRemoteMode = false, lightweightAvatar = false))
        val reset = store.load()
        assertFalse(reset.isRemoteMode)
        assertFalse(reset.lightweightAvatar)

        assertEquals("https://arin-ai.com", ArinClientConfig(remoteServerUrl = "arin-ai.com/").normalizedUrl)
        assertEquals("https://arin-ai.com", ArinClientConfig(remoteServerUrl = ArinClientConfig.CUSTOM_DOMAIN_URL).normalizedUrl)
        assertEquals("http://127.0.0.1:8080", ArinClientConfig(remoteServerUrl = "127.0.0.1:8080").normalizedUrl)
    }
}
