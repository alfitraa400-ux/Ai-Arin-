package com.example.server

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.data.ai.ArinAiRequest
import com.example.data.ai.ArinAiResponse
import com.example.data.ai.ArinInternetEngine
import com.example.data.ai.BrainRouteSource
import com.example.data.ai.InternetSearchResult
import com.example.data.ai.InternetSourceItem
import com.example.data.ai.MciArinEngine
import com.example.data.ai.NetworkConnectivityStatus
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinInternetEngineTest {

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
        userId = repository.createAccount("Internet Tester", "").userId
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `url safety blocks local private hosts and extracts clean html summary`() {
        assertTrue(ArinInternetEngine.isSafePublicHttpUrl("https://id.wikipedia.org/wiki/Indonesia"))
        assertTrue(ArinInternetEngine.isSafePublicHttpUrl("http://example.com/info"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("http://localhost:8080/status"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("http://127.0.0.1/admin"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("http://192.168.1.10/"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("http://10.0.0.1/secret"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("http://172.16.0.5/"))
        assertFalse(ArinInternetEngine.isSafePublicHttpUrl("file:///etc/passwd"))

        assertEquals(
            "https://id.wikipedia.org/wiki/Android",
            ArinInternetEngine.extractFirstUrl("Coba baca https://id.wikipedia.org/wiki/Android.")
        )
        assertEquals("cuaca bandung", ArinInternetEngine.stripSearchPrefix("Cari di internet: cuaca bandung"))
        assertEquals("Bandung", ArinInternetEngine.extractWeatherCity("Cuaca di Bandung hari ini?"))
        assertEquals("Surabaya", ArinInternetEngine.extractWeatherCity("Cek cuaca di kota Surabaya sekarang"))

        val html = """
            <html><head><title>Berita &amp; Sains</title><style>body{color:red}</style></head>
            <body><script>alert(1)</script><h1>Halo Dunia</h1><p>Isi ringkas artikel web.</p></body></html>
        """.trimIndent()
        val (title, text) = ArinInternetEngine.extractHtmlTitleAndText(html)
        assertEquals("Berita & Sains", title)
        assertTrue(text.contains("Halo Dunia"))
        assertTrue(text.contains("Isi ringkas artikel web."))
        assertFalse(text.contains("alert(1)"))
        assertFalse(text.contains("color:red"))
    }

    @Test
    fun `mci engine falls back to live internet engine checks status and reads urls`() = runBlocking {
        val fakeInternet = object : ArinInternetEngine() {
            override fun checkConnectivity() = NetworkConnectivityStatus(true, "Wi-Fi", "Terhubung ke internet (Wi-Fi).")
            override suspend fun searchLive(rawQuery: String) = InternetSearchResult(
                ok = true,
                query = stripSearchPrefix(rawQuery),
                summary = "Hasil internet langsung untuk: ${stripSearchPrefix(rawQuery)}",
                sources = listOf(
                    InternetSourceItem(
                        title = "Indonesia",
                        snippet = "Negara kepulauan di Asia Tenggara.",
                        url = "https://id.wikipedia.org/wiki/Indonesia",
                        provider = "Wikipedia ID"
                    )
                ),
                providerUsed = "Wikipedia ID"
            )

            override suspend fun fetchUrlSummary(rawUrl: String) = InternetSearchResult(
                ok = true,
                query = rawUrl,
                summary = "Ringkasan dari $rawUrl: konten terbaca.",
                sources = listOf(InternetSourceItem("Halaman Web", "konten terbaca", rawUrl, "Web Reader")),
                providerUsed = "Web Reader"
            )
        }

        val failingGemini = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ) = ArinAiResponse(
                replyText = "GEMINI_API_KEY belum terdeteksi di server",
                expression = ArinExpression.BERPIKIR,
                isPlaceholderResponse = true,
                routeSource = BrainRouteSource.INTERNET_BRAIN,
                httpStatusCode = 500,
                errorMessage = "GEMINI_API_KEY belum terdeteksi di server"
            )
        }

        val engine = MciArinEngine(failingGemini, fakeInternet)
        val settings = repository.getSettingsSnapshot(userId)
        val modules = repository.getBrainModulesSnapshot(userId)

        // 1. Cek internet command
        val checkRes = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "Cek internet sekarang",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertEquals(BrainRouteSource.INTERNET_BRAIN, checkRes.routeSource)
        assertTrue(checkRes.replyText.contains("Internet aktif", ignoreCase = true))

        // 2. Search falls back to live internet engine even when Gemini key is missing
        val searchRes = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "Cari di internet: Indonesia",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertEquals(BrainRouteSource.INTERNET_BRAIN, searchRes.routeSource)
        assertFalse(searchRes.isPlaceholderResponse)
        assertTrue(searchRes.replyText.contains("Hasil internet langsung"))
        assertEquals("Internet", searchRes.learnedKnowledgeVault?.first)

        // 3. Direct URL triggers URL reader
        val urlRes = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "Tolong baca https://id.wikipedia.org/wiki/Indonesia",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertEquals(BrainRouteSource.INTERNET_BRAIN, urlRes.routeSource)
        assertTrue(urlRes.replyText.contains("konten terbaca"))
    }

    @Test
    fun `server router exposes internet status and search endpoints`() = runBlocking {
        val fakeInternet = object : ArinInternetEngine() {
            override fun checkConnectivity() = NetworkConnectivityStatus(true, "Seluler", "Terhubung ke internet (Seluler).")
            override suspend fun searchLive(rawQuery: String) = InternetSearchResult(
                ok = true,
                query = rawQuery,
                summary = "Temuan web untuk $rawQuery",
                sources = listOf(InternetSourceItem("Wiki", "Ringkas", "https://id.wikipedia.org/wiki/Test", "Wikipedia ID")),
                providerUsed = "Wikipedia ID"
            )
        }
        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = MciArinEngine(
                object : OnlineAiGateway {
                    override suspend fun answerWithGemini(
                        request: ArinAiRequest,
                        callName: String,
                        useGoogleSearch: Boolean,
                        customModulesPrompt: String
                    ) = ArinAiResponse("ok", ArinExpression.SENANG, false, BrainRouteSource.AI_ONLINE)
                },
                fakeInternet
            ),
            activeUserIdProvider = { userId },
            serverStateProvider = { HttpServerState(isRunning = true, port = 8080) },
            onDataMutated = {},
            internetEngine = fakeInternet
        )

        val statusRes = router.route(ArinHttpRequest("GET", "/internet/status", emptyMap(), emptyMap(), "", "127.0.0.1"))
        assertEquals(200, statusRes.statusCode)
        val statusJson = JSONObject(statusRes.body)
        assertTrue(statusJson.getBoolean("online"))
        assertTrue(statusJson.getBoolean("firewallActive"))
        assertEquals("Seluler", statusJson.getString("transport"))

        val mainStatusRes = router.route(ArinHttpRequest("GET", "/status", emptyMap(), emptyMap(), "", "127.0.0.1"))
        val mainServices = JSONObject(mainStatusRes.body).getJSONObject("serverServices")
        assertTrue(mainServices.getBoolean("internetOnline"))
        assertTrue(mainServices.getBoolean("firewallActive"))

        val badReq = router.route(ArinHttpRequest("POST", "/internet/search", emptyMap(), emptyMap(), "{}", "127.0.0.1"))
        assertEquals(400, badReq.statusCode)

        val searchRes = router.route(
            ArinHttpRequest("POST", "/internet/search", emptyMap(), emptyMap(), """{"query":"Indonesia"}""", "127.0.0.1")
        )
        assertEquals(200, searchRes.statusCode)
        val searchJson = JSONObject(searchRes.body)
        assertTrue(searchJson.getBoolean("ok"))
        assertEquals("Wikipedia ID", searchJson.getString("provider"))
        assertEquals(1, searchJson.getJSONArray("sources").length())

        // Verify per-IP firewall anti-spam rate limiter
        val testServer = ArinLocalHttpServer(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            onRequest = { ArinHttpResponse(200, "{}") }
        )
        val baseTime = 100_000L
        repeat(ArinLocalHttpServer.RATE_LIMIT_MAX_REQUESTS) { idx ->
            assertTrue(testServer.allowRequestFromIp("203.0.113.10", baseTime + idx))
        }
        assertFalse(testServer.allowRequestFromIp("203.0.113.10", baseTime + 500L))
        // Different IP is unaffected, and same IP recovers after the window
        assertTrue(testServer.allowRequestFromIp("203.0.113.11", baseTime + 500L))
        assertTrue(testServer.allowRequestFromIp("203.0.113.10", baseTime + ArinLocalHttpServer.RATE_LIMIT_WINDOW_MS + 1000L))
    }

    @Test
    fun `offline engine skips gemini calls and shows exact offline message`() = runBlocking {
        assertEquals(
            "Tidak ada koneksi internet. Silakan periksa jaringan Anda.",
            ArinInternetEngine.OFFLINE_MESSAGE
        )
        var geminiCalls = 0
        val spyGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse {
                geminiCalls++
                return ArinAiResponse("online", ArinExpression.SENANG, false, BrainRouteSource.AI_ONLINE)
            }
        }
        val offlineInternet = object : ArinInternetEngine() {
            override fun checkConnectivity() = NetworkConnectivityStatus(
                isOnline = false,
                transportLabel = "Offline",
                detail = ArinInternetEngine.OFFLINE_MESSAGE
            )
        }
        val settings = repository.getSettingsSnapshot(userId).copy(useOnlineForHardQuestions = true)
        val modules = repository.getBrainModulesSnapshot(userId)
        val engine = MciArinEngine(spyGateway, offlineInternet)

        val res = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "jelaskan teori relativitas umum secara mendalam",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertEquals(0, geminiCalls)
        assertTrue(res.replyText.contains("Tidak ada koneksi internet. Silakan periksa jaringan Anda."))
        assertEquals("Tidak ada koneksi internet. Silakan periksa jaringan Anda.", res.errorMessage)
    }
}
