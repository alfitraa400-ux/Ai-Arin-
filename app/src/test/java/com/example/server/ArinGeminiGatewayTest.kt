package com.example.server

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.data.ai.ArinAiRequest
import com.example.data.ai.ArinAiResponse
import com.example.data.ai.BrainRouteSource
import com.example.data.ai.GeminiApiOnlineGateway
import com.example.data.ai.MciArinEngine
import com.example.data.ai.OnlineAiGateway
import com.example.data.ai.TimeCalendarBrain
import com.example.data.local.ArinDatabase
import com.example.data.local.ArinRepository
import com.example.data.local.OtakArinFileStore
import com.example.model.ArinExpression
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinGeminiGatewayTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var repository: ArinRepository
    private lateinit var userId: String

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArinDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ArinRepository(
            db.arinDao(),
            OtakArinFileStore(context),
            ArinWorkspaceManager(context),
            SecurityEngine(context)
        )
        userId = repository.createAccount("Gemini Tester", "").userId
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `resolveApiKey rejects blanks placeholders and trims valid keys`() {
        assertNull(GeminiApiOnlineGateway.resolveApiKey(""))
        assertNull(GeminiApiOnlineGateway.resolveApiKey("   "))
        assertNull(GeminiApiOnlineGateway.resolveApiKey("MY_GEMINI_API_KEY"))
        assertNull(GeminiApiOnlineGateway.resolveApiKey("MY_GEMINI_API_KEY_DEFAULT_VALUE"))
        assertNull(GeminiApiOnlineGateway.resolveApiKey("null"))
        assertNull(GeminiApiOnlineGateway.resolveApiKey("NULL"))
        assertEquals("AIzaTestKey123", GeminiApiOnlineGateway.resolveApiKey("  AIzaTestKey123  "))
    }

    @Test
    fun `redactKey and extractApiErrorMessage parse errors without leaking key`() {
        val fakeKey = "AIzaSecretSampleKey999"
        val jsonError = """{"error":{"code":400,"message":"API key invalid: $fakeKey"}}"""
        val extracted = GeminiApiOnlineGateway.extractApiErrorMessage(jsonError, 400)
        val safe = GeminiApiOnlineGateway.redactKey(extracted, fakeKey)

        assertTrue(safe.contains("API key invalid"))
        assertFalse(safe.contains(fakeKey))
        assertTrue(safe.contains("***REDACTED***"))
        assertEquals("HTTP 502", GeminiApiOnlineGateway.extractApiErrorMessage("", 502))
        assertEquals("bad gateway", GeminiApiOnlineGateway.extractApiErrorMessage("  bad gateway  ", 502))
    }

    @Test
    fun `buildGeminiPayload syncs all 15 emotions into responseSchema enum`() = runBlocking {
        val settings = repository.getSettingsSnapshot(userId)
        val gateway = GeminiApiOnlineGateway()
        val payload = gateway.buildGeminiPayload(
            request = ArinAiRequest(
                userId = userId,
                userMessage = "Ceritakan sesuatu yang seru dong!",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            ),
            callName = "Tester",
            useGoogleSearch = false,
            customModulesPrompt = ""
        )

        val enumArray = payload
            .getJSONObject("generationConfig")
            .getJSONObject("responseSchema")
            .getJSONObject("properties")
            .getJSONObject("expression")
            .getJSONArray("enum")

        val schemaExpressions = (0 until enumArray.length()).map { enumArray.getString(it) }.toSet()
        val expectedExpressions = ArinExpression.entries.map { it.name }.toSet()
        assertEquals(15, schemaExpressions.size)
        assertEquals(expectedExpressions, schemaExpressions)

        val primaryPayload = gateway.preparePayloadForModel(payload, GeminiApiOnlineGateway.PRIMARY_GEMINI_MODEL)
        assertEquals(
            "LOW",
            primaryPayload.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel")
        )
        val fallbackPayload = gateway.preparePayloadForModel(primaryPayload, GeminiApiOnlineGateway.FALLBACK_GEMINI_MODEL)
        assertFalse(fallbackPayload.getJSONObject("generationConfig").has("thinkingConfig"))
    }

    @Test
    fun `status exposes gemini metadata and api chat propagates upstream errors`() = runBlocking {
        val failingGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Koneksi Gemini AI gagal (HTTP 401): API key not valid",
                expression = ArinExpression.SEDIH,
                isPlaceholderResponse = true,
                routeSource = BrainRouteSource.AI_ONLINE,
                httpStatusCode = 401,
                errorMessage = "API key not valid"
            )
        }
        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = MciArinEngine(failingGateway),
            activeUserIdProvider = { userId },
            serverStateProvider = { HttpServerState(isRunning = true, port = 8080) },
            onDataMutated = {}
        )

        // GET /status reports key presence boolean and model without exposing key value
        val statusRes = router.route(ArinHttpRequest("GET", "/status", emptyMap(), emptyMap(), "", "127.0.0.1"))
        assertEquals(200, statusRes.statusCode)
        val services = JSONObject(statusRes.body).getJSONObject("serverServices")
        assertTrue(services.has("geminiKeyDetected"))
        assertEquals(GeminiApiOnlineGateway.PRIMARY_GEMINI_MODEL, services.getString("geminiModel"))
        assertFalse(statusRes.body.contains("AIza"))

        // POST /api/chat alias forwards Gemini errors with HTTP status and message
        val chatRes = router.route(
            ArinHttpRequest(
                method = "POST",
                path = "/api/chat",
                queryParams = emptyMap(),
                headers = emptyMap(),
                body = """{"message":"jelaskan sejarah komputasi kuantum modern secara lengkap"}""",
                clientIp = "127.0.0.1"
            )
        )
        assertEquals(401, chatRes.statusCode)
        val chatJson = JSONObject(chatRes.body)
        assertFalse(chatJson.getBoolean("ok"))
        assertEquals(401, chatJson.getInt("statusCode"))
        assertEquals("API key not valid", chatJson.getString("error"))
        assertTrue(ArinHttpRouter.SUPPORTED_ENDPOINT_PATHS.contains("POST /api/chat"))
    }
}
