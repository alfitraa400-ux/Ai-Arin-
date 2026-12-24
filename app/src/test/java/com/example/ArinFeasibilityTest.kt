package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.diagnosis.SelfDiagnosisEngine
import com.example.arinai.security.SecurityEngine
import com.example.data.ai.ArinAiRequest
import com.example.data.ai.ArinAiResponse
import com.example.data.ai.BrainRouteSource
import com.example.data.ai.MciArinEngine
import com.example.data.ai.OnlineAiGateway
import com.example.data.local.ArinDatabase
import com.example.data.local.ArinRepository
import com.example.data.local.OtakArinFileStore
import com.example.model.ArinCoreCatalog
import com.example.model.ArinExpression
import com.example.data.ai.TimeCalendarBrain
import com.example.voice.ArinVoiceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinFeasibilityTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var workspace: ArinWorkspaceManager
    private lateinit var security: SecurityEngine
    private lateinit var repository: ArinRepository
    private lateinit var testScope: CoroutineScope
    private lateinit var voiceController: ArinVoiceController
    private lateinit var userId: String

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArinDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        workspace = ArinWorkspaceManager(context)
        security = SecurityEngine(context)
        val otakStore = OtakArinFileStore(context)
        repository = ArinRepository(db.arinDao(), otakStore, workspace, security)
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        voiceController = ArinVoiceController(context, testScope)
        userId = repository.createAccount("Arin QA Tester", "").userId
    }

    @After
    fun tearDown() {
        voiceController.release()
        testScope.cancel()
        db.close()
    }

    @Test
    fun `100GB quota and legacy 90GB migration work cleanly`() = runBlocking {
        assertEquals(
            100L * 1024L * 1024L * 1024L,
            ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES
        )
        assertTrue(ArinCoreCatalog.arinServerSubfolders.contains("MemoryStorage_100GB"))
        assertFalse(ArinCoreCatalog.arinServerSubfolders.contains("MemoryStorage_90GB"))

        // Simulate legacy 90GB directory & configs
        val oldDir = File(workspace.arinServerRoot, "MemoryStorage_90GB").apply { mkdirs() }
        File(oldDir, "legacy_memory.json").writeText("""{"migrated":true}""", Charsets.UTF_8)

        val mciConfig = File(workspace.arinAiRoot, "Config/mci_config.json").apply {
            parentFile?.mkdirs()
            writeText(
                JSONObject().apply {
                    put("storageQuotaBytes", 90L * 1024L * 1024L * 1024L)
                    put("storageQuotaLabel", "90 GB")
                }.toString(2),
                Charsets.UTF_8
            )
        }
        val srvConfig = File(workspace.arinServerRoot, "ConfigServer/server_config.json").apply {
            parentFile?.mkdirs()
            writeText(
                JSONObject().apply {
                    put("memoryStorageCapacityGB", 90)
                }.toString(2),
                Charsets.UTF_8
            )
        }

        workspace.ensureWorkspaceStructure()

        // Verify migration & auto-upgrade
        assertTrue(File(workspace.arinServerRoot, "MemoryStorage_100GB/legacy_memory.json").exists())
        val updatedMci = JSONObject(mciConfig.readText(Charsets.UTF_8))
        assertEquals("100 GB", updatedMci.getString("storageQuotaLabel"))
        assertEquals(ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES, updatedMci.getLong("storageQuotaBytes"))

        val updatedSrv = JSONObject(srvConfig.readText(Charsets.UTF_8))
        assertEquals(100, updatedSrv.getInt("memoryStorageCapacityGB"))

        val stats = repository.computeStorageStats(userId)
        assertEquals(ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES, stats.targetQuotaBytes)
    }

    @Test
    fun `171 plus brain modules including cinema drama and character brains work offline`() = runBlocking {
        val modules = repository.getBrainModulesSnapshot(userId)
        assertTrue("Expected at least 171 modules, got ${modules.size}", modules.size >= 171)

        val quotaGuardian = modules.firstOrNull { it.moduleId == 109 }
        assertNotNull(quotaGuardian)
        assertEquals("100GB Quota Guardian", quotaGuardian!!.name)

        val cinemaNames = (166..171).mapNotNull { id -> modules.firstOrNull { it.moduleId == id } }
        assertEquals(6, cinemaNames.size)
        cinemaNames.forEach { mod ->
            assertTrue("Module ${mod.name} should have a default prompt rule", mod.customPromptRule.isNotBlank())
            assertTrue(mod.enabled)
        }

        val engine = MciArinEngine(offlineFailingGateway())
        val response = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "Mulai mode film dan drama film bareng aku dong",
                inputSource = "chat",
                settings = repository.getSettingsSnapshot(userId),
                memories = repository.getMemoriesSnapshot(userId),
                learnedKnowledge = repository.getLearnedSnapshot(userId),
                knowledgeEntries = repository.getKnowledgeEntriesSnapshot(userId),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertFalse(response.replyText.isBlank())
        assertTrue(
            "Expected cinema/drama reply, got: ${response.replyText}",
            response.replyText.contains("Drama", ignoreCase = true) ||
                response.replyText.contains("Karakter", ignoreCase = true) ||
                response.replyText.contains("adegan", ignoreCase = true)
        )
    }

    @Test
    fun `auto learning storage and smart offline knowledge recall work end to end`() = runBlocking {
        // 1. Save learned knowledge (simulating API-learned entry)
        repository.upsertKnowledgeEntry(
            userId = userId,
            domain = "Sains",
            title = "Fotosintesis Tumbuhan Hijau",
            content = "Fotosintesis mengubah cahaya matahari, air, dan karbon dioksida menjadi glukosa serta oksigen di kloroplas.",
            source = "API Auto-Learn"
        )
        // 2. Teach phrase directly
        repository.teachKnowledge(userId, "salam andalan", "Halo jagoan, Arin siap bantu!", "manual")

        val engine = MciArinEngine(offlineFailingGateway())
        val settings = repository.getSettingsSnapshot(userId)
        val modules = repository.getBrainModulesSnapshot(userId)
        val knowledge = repository.getKnowledgeEntriesSnapshot(userId)
        val phrases = repository.getLearnedSnapshot(userId)

        // Recall API-learned knowledge offline using natural phrasing
        val knowledgeReply = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "Tolong jelaskan proses fotosintesis tumbuhan hijau",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = phrases,
                knowledgeEntries = knowledge,
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertTrue(
            "Expected recalled knowledge content, got: ${knowledgeReply.replyText}",
            knowledgeReply.replyText.contains("kloroplas", ignoreCase = true)
        )

        // Recall taught phrase offline
        val phraseReply = engine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = "salam andalan",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = phrases,
                knowledgeEntries = knowledge,
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        assertTrue(phraseReply.replyText.contains("Halo jagoan", ignoreCase = true))

        // Verify online studyTopicViaApi returns structured learning payloads
        val learningGateway = object : OnlineAiGateway {
            override suspend fun answerWithGemini(
                request: ArinAiRequest,
                callName: String,
                useGoogleSearch: Boolean,
                customModulesPrompt: String
            ): ArinAiResponse = ArinAiResponse(
                replyText = "Gravitasi adalah gaya tarik-menarik antar massa benda di alam semesta.",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.AI_ONLINE,
                learnedNewFact = Triple("Minat", "Suka topik fisika", 4),
                learnedNewPhrase = Triple("apa itu gravitasi", "Gaya tarik antar benda bermassa.", "api_auto_learn"),
                learnedKnowledgeVault = Triple("Sains", "Hukum Gravitasi", "Setiap benda bermassa saling tarik-menarik.")
            )
        }
        val studyRes = MciArinEngine(learningGateway).studyTopicViaApi(
            request = ArinAiRequest(
                userId = userId,
                userMessage = "gravitasi",
                settings = settings,
                memories = emptyList(),
                learnedKnowledge = emptyList(),
                knowledgeEntries = emptyList(),
                brainModules = modules,
                recentHistory = emptyList(),
                clock = TimeCalendarBrain.nowSnapshot()
            ),
            domain = "Sains",
            topic = "Hukum Gravitasi",
            callName = "Tester"
        )
        assertNotNull(studyRes.learnedKnowledgeVault)
        assertNotNull(studyRes.learnedNewPhrase)
        assertNotNull(studyRes.learnedNewFact)
    }

    @Test
    fun `security encryption and self diagnosis report 100GB healthy state`() = runBlocking {
        val secret = "Data rahasia Arin Server 100GB"
        val encrypted = security.encryptPayload(userId, secret)
        assertFalse(encrypted == secret)
        assertEquals(secret, security.decryptPayload(userId, encrypted))

        val settings = repository.getSettingsSnapshot(userId).copy(useOnlineForHardQuestions = false)
        val modules = repository.getBrainModulesSnapshot(userId)
        val diagnosis = SelfDiagnosisEngine(context, workspace, security).runDiagnostics(
            settings = settings,
            modules = modules,
            voiceController = voiceController
        )
        assertEquals(modules.size, diagnosis.totalModuleCount)
        val quotaCheck = diagnosis.checks.firstOrNull { it.name.contains("100 GB") }
        assertNotNull(quotaCheck)
        assertTrue(quotaCheck!!.ok)
        assertTrue(quotaCheck.detail.contains("102.400 MB"))
        assertTrue("Folder structure check should pass", diagnosis.checks.first().ok)
    }

    private fun offlineFailingGateway(): OnlineAiGateway = object : OnlineAiGateway {
        override suspend fun answerWithGemini(
            request: ArinAiRequest,
            callName: String,
            useGoogleSearch: Boolean,
            customModulesPrompt: String
        ): ArinAiResponse = ArinAiResponse(
            replyText = "[Respons Placeholder Lokal]",
            expression = ArinExpression.BERPIKIR,
            isPlaceholderResponse = true,
            routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
        )
    }
}
