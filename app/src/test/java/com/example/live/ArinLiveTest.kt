package com.example.live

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
import com.example.model.ArinExpression
import com.example.server.ArinHttpRequest
import com.example.server.ArinHttpRouter
import com.example.server.HttpServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinLiveTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var repository: ArinRepository
    private lateinit var scope: CoroutineScope
    private lateinit var userId: String
    private val spokenTexts = mutableListOf<String>()
    private val expressions = mutableListOf<ArinExpression>()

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
        userId = repository.createAccount("LIVE Admin", "").userId
        spokenTexts.clear()
        expressions.clear()
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun `parses TikFinity chat gift follow and like JSON payloads`() {
        val chat = ArinLiveConnector.parseTikFinityEvent(
            """{"event":"chat","data":{"uniqueId":"raka99","nickname":"Raka","comment":"Halo Arin!"}}"""
        )
        assertNotNull(chat)
        assertEquals(LiveEventType.CHAT, chat!!.type)
        assertEquals("Raka", chat.displayName)
        assertEquals("Halo Arin!", chat.message)

        val gift = ArinLiveConnector.parseTikFinityEvent(
            """{"event":"gift","data":{"uniqueId":"sinta","nickname":"Sinta","giftName":"Singa","repeatCount":2,"diamondCount":50}}"""
        )
        assertNotNull(gift)
        assertEquals(LiveEventType.GIFT, gift!!.type)
        assertEquals(2, gift.repeatCount)
        assertEquals(100, gift.coinValue)

        val follow = ArinLiveConnector.parseTikFinityEvent(
            """{"type":"follow","username":"budi_live","displayName":"Budi"}"""
        )
        assertNotNull(follow)
        assertEquals(LiveEventType.FOLLOW, follow!!.type)
        assertEquals("Budi", follow.displayName)

        val like = ArinLiveConnector.parseTikFinityEvent(
            """{"event":"like","data":{"uniqueId":"ani","nickname":"Ani","likeCount":15}}"""
        )
        assertNotNull(like)
        assertEquals(LiveEventType.LIKE, like!!.type)
        assertEquals(15, like.likeCount)
    }

    @Test
    fun `live engine replies remembers viewer names triggers TTS and serves webhook`() = runBlocking {
        val fakeGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Halo $callName! Aku lagi bahas tips AI seru nih!",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.AI_ONLINE
            )
        }
        val aiEngine = MciArinEngine(fakeGateway)
        val connector = ArinLiveConnector(scope) {}
        val liveEngine = ArinLiveEngine(
            scope = scope,
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            onExpressionChanged = { expressions.add(it) },
            onSpeakReply = { spokenTexts.add(it) },
            onProcessingChanged = { _, _, _ -> }
        )

        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            serverStateProvider = { HttpServerState(isRunning = true, port = 8080) },
            onDataMutated = {},
            liveConnector = connector,
            liveEngine = liveEngine
        )

        // Push TikFinity webhook chat event
        val chatRes = router.route(
            ArinHttpRequest(
                method = "POST",
                path = "/live/event",
                queryParams = emptyMap(),
                headers = emptyMap(),
                body = """{"event":"chat","data":{"uniqueId":"raka99","nickname":"Raka","comment":"Halo Arin lagi bahas apa?"}}""",
                clientIp = "127.0.0.1"
            )
        )
        assertEquals(200, chatRes.statusCode)
        val chatJson = JSONObject(chatRes.body)
        assertTrue(chatJson.getBoolean("ok"))
        assertTrue(chatJson.getString("reply").contains("Raka", ignoreCase = true))
        assertTrue(chatJson.getBoolean("spokeViaTts"))
        val coreJson = chatJson.getJSONObject("arinCore")
        assertEquals(6, coreJson.getJSONArray("stages").length())
        assertTrue(coreJson.getString("voiceTone").contains("TTS"))
        assertTrue(coreJson.getString("avatarCue").isNotBlank())
        assertEquals(1, spokenTexts.size)

        // Push gift event -> big gift triggers KAGET expression + thank-you TTS
        val giftRes = router.route(
            ArinHttpRequest(
                method = "POST",
                path = "/live/event",
                queryParams = emptyMap(),
                headers = emptyMap(),
                body = """{"event":"gift","data":{"uniqueId":"raka99","nickname":"Raka","giftName":"Mawar Sultan","repeatCount":5,"diamondCount":20}}""",
                clientIp = "127.0.0.1"
            )
        )
        assertEquals(200, giftRes.statusCode)
        val giftJson = JSONObject(giftRes.body)
        assertEquals("KAGUM", giftJson.getString("expression"))
        assertTrue(giftJson.getString("reply").contains("Mawar Sultan"))
        assertEquals(2, spokenTexts.size)

        // Check viewer memory persisted in Room
        val memories = repository.getMemoriesSnapshot(userId)
        assertTrue(memories.any { it.category == "LIVE Viewer" && it.content.contains("Raka") })

        // Check GET /live/status
        val statusRes = router.route(
            ArinHttpRequest("GET", "/live/status", emptyMap(), emptyMap(), "", "127.0.0.1")
        )
        assertEquals(200, statusRes.statusCode)
        val statusJson = JSONObject(statusRes.body)
        assertEquals(1, statusJson.getInt("rememberedViewers"))
        assertEquals(1, statusJson.getJSONObject("stats").getInt("chats"))
        assertEquals(5, statusJson.getJSONObject("stats").getInt("gifts"))

        connector.release()
    }

    @Test
    fun `detects and responds to all four positive emotion modes in LIVE`() = runBlocking {
        // Direct keyword detection checks for all 4 positive modes
        assertEquals(ArinExpression.SAYANG, MciArinEngine.detectPositiveEmotion("makasih sudah selalu dukung arin"))
        assertEquals(ArinExpression.MALU, MciArinEngine.detectPositiveEmotion("arin cantik banget dan keren deh"))
        assertEquals(ArinExpression.SALTING, MciArinEngine.detectPositiveEmotion("wkwk lucu banget, gombal dikit dong"))
        assertEquals(ArinExpression.KAGUM, MciArinEngine.detectPositiveEmotion("aku punya ide bagus, penonton ramai nih"))

        val offlineGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Placeholder offline",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = true,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }
        val aiEngine = MciArinEngine(offlineGateway)
        val liveEngine = ArinLiveEngine(
            scope = scope,
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            onExpressionChanged = { expressions.add(it) },
            onSpeakReply = { spokenTexts.add(it) },
            onProcessingChanged = { _, _, _ -> }
        )

        // 1. SAYANG: returning/supporting follow event
        val followEntry = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.FOLLOW, uniqueId = "dina", nickname = "Dina")
        )
        assertEquals(ArinExpression.SAYANG, followEntry.arinExpression)
        assertTrue(followEntry.arinReply.contains("Arin", ignoreCase = true))

        // 2. MALU: compliment in chat
        val maluEntry = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.CHAT, uniqueId = "dina", nickname = "Dina", message = "Arin kamu baik banget dan cantik!")
        )
        assertEquals(ArinExpression.MALU, maluEntry.arinExpression)
        assertTrue(maluEntry.arinReply.contains("malu", ignoreCase = true))

        // 3. SALTING: funny joke / surprising question in chat
        val saltingEntry = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.CHAT, uniqueId = "bima", nickname = "Bima", message = "Wkwk pertanyaan receh nih, boleh gombal nggak?")
        )
        assertEquals(ArinExpression.SALTING, saltingEntry.arinExpression)
        assertTrue(saltingEntry.arinReply.contains("bingung", ignoreCase = true) || saltingEntry.arinReply.contains("kaget", ignoreCase = true))

        // 4. KAGUM: great idea / achievement / busy crowd in chat
        val kagumEntry = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.CHAT, uniqueId = "sari", nickname = "Sari", message = "Wah penonton ramai banget, aku punya ide keren buat live!")
        )
        assertEquals(ArinExpression.KAGUM, kagumEntry.arinExpression)
        assertTrue(kagumEntry.arinReply.contains("semangat", ignoreCase = true) || kagumEntry.arinReply.contains("keren", ignoreCase = true))
        assertEquals(6, kagumEntry.coreTrace?.steps?.size)
        assertTrue(kagumEntry.coreTrace?.avatarCue?.contains("bintang", ignoreCase = true) == true)
    }
}
