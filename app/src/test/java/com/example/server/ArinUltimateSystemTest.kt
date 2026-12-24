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
import com.example.live.ArinLiveEngine
import com.example.live.LiveEvent
import com.example.live.LiveEventType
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinUltimateSystemTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var workspace: ArinWorkspaceManager
    private lateinit var repository: ArinRepository
    private lateinit var scope: CoroutineScope
    private lateinit var userId: String

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArinDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        workspace = ArinWorkspaceManager(context)
        repository = ArinRepository(db.arinDao(), OtakArinFileStore(context), workspace, SecurityEngine(context))
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        userId = repository.createAccount("Ultimate Admin", "").userId
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun `handles all 15 emotions spam cleanup memory merge and 3 bucket 100GB storage`() = runBlocking {
        // 1. All 15 emotions have valid labels, emojis, and TTS multipliers
        assertEquals(15, ArinExpression.entries.size)
        ArinExpression.entries.forEach { expr ->
            assertTrue(expr.labelId.isNotBlank())
            assertTrue(expr.badgeEmoji.isNotBlank())
            assertTrue(expr.rateMultiplier in 0.5f..1.8f)
            assertTrue(expr.pitchMultiplier in 0.5f..1.8f)
        }

        // 2. Spam detection + upsertMemory update tracking ("Perbarui Memori Lama")
        assertTrue(ArinRepository.isSpamMessage("slot gacor klik link https://spam.example"))
        assertTrue(ArinRepository.isSpamMessage("aaaaaaaaaaa"))
        assertFalse(ArinRepository.isSpamMessage("Halo Arin, apa kabar hari ini?"))

        val inserted = repository.upsertMemory(userId, "Kebiasaan", "Suka ngopi pagi sebelum kerja", 3, "chat")
        assertFalse(inserted)
        val updated = repository.upsertMemory(userId, "Kebiasaan", "Suka ngopi hitam pagi sebelum kerja", 4, "chat")
        assertTrue(updated)

        // Add spam + near-duplicate important chats
        repository.upsertMemory(userId, "Chat Penting", "klik link https://judi.example sekarang", 1, "chat")
        repository.upsertMemory(userId, "Chat Penting", "tolong ingat jadwal rapat proyek besok pagi", 4, "chat")
        repository.upsertMemory(userId, "Chat Penting", "tolong ingat jadwal rapat proyek besok pagi ya", 3, "chat")

        // 3. Cleanup removes spam & merges similar memories
        val (spamRemoved, mergedCount) = repository.deduplicateAndCleanMemories(userId)
        assertEquals(1, spamRemoved)
        assertEquals(1, mergedCount)

        // 4. Mirror files exist inside MemoryStorage_100GB
        val memDir = File(workspace.arinServerRoot, "MemoryStorage_100GB")
        val safeId = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        assertTrue(File(memDir, "nama_penonton_$safeId.json").exists())
        assertTrue(File(memDir, "riwayat_chat_$safeId.json").exists())
        assertTrue(File(memDir, "kebiasaan_pengguna_$safeId.json").exists())

        // 5. HTTP GET /status includes ultimateMemory and POST /memories/cleanup works
        val offlineGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse("Offline", ArinExpression.SENANG, true, BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR)
        }
        val aiEngine = MciArinEngine(offlineGateway)
        val router = ArinHttpRouter(
            repository = repository,
            aiEngine = aiEngine,
            activeUserIdProvider = { userId },
            serverStateProvider = { HttpServerState(isRunning = true, port = 8080) },
            onDataMutated = {}
        )
        val statusRes = router.route(ArinHttpRequest("GET", "/status", emptyMap(), emptyMap(), "", "127.0.0.1"))
        assertEquals(200, statusRes.statusCode)
        val ultimate = JSONObject(statusRes.body).getJSONObject("ultimateMemory")
        assertEquals("100 GB", ultimate.getString("quotaLabel"))
        assertTrue(ultimate.getInt("kebiasaanPengguna") >= 1)
        assertTrue(ultimate.getBoolean("autoLearningActive"))

        val cleanRes = router.route(ArinHttpRequest("POST", "/memories/cleanup", emptyMap(), emptyMap(), "{}", "127.0.0.1"))
        assertEquals(200, cleanRes.statusCode)
        assertTrue(JSONObject(cleanRes.body).getBoolean("ok"))
    }

    @Test
    fun `live engine greets JOIN viewers blocks spam and deduplicates viewer memories`() = runBlocking {
        val offlineGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse("Offline", ArinExpression.SENANG, true, BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR)
        }
        val liveEngine = ArinLiveEngine(
            scope = scope,
            repository = repository,
            aiEngine = MciArinEngine(offlineGateway),
            activeUserIdProvider = { userId },
            onExpressionChanged = {},
            onSpeakReply = {},
            onProcessingChanged = { _, _, _ -> }
        )

        // Penonton masuk (JOIN)
        val join1 = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.JOIN, uniqueId = "nadia01", nickname = "Nadia", source = "manual_test")
        )
        assertTrue(join1.arinReply.contains("Nadia"))
        assertEquals(1, liveEngine.stats.value.totalJoins)

        // Spam comment is automatically blocked
        val spam = liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.CHAT, uniqueId = "bot99", nickname = "Bot", message = "slot gacor klik link https://bad.example")
        )
        assertEquals("Spam Diblokir", spam.routeLabel)
        assertTrue(spam.arinReply.isBlank())

        // Same viewer interacts again -> updates existing LIVE Viewer memory instead of duplicating
        liveEngine.processEventNow(
            LiveEvent(type = LiveEventType.CHAT, uniqueId = "nadia01", nickname = "Nadia", message = "Halo Arin!")
        )
        val nadiaMemories = repository.getMemoriesSnapshot(userId)
            .filter { it.category == "LIVE Viewer" && it.content.contains("@nadia01") }
        assertEquals(1, nadiaMemories.size)
    }
}
