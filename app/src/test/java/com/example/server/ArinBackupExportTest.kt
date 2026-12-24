package com.example.server

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.data.local.ArinDatabase
import com.example.data.local.ArinRepository
import com.example.data.local.OtakArinFileStore
import com.example.model.ArinExpression
import com.example.model.MessageSender
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinBackupExportTest {

    private lateinit var context: Context
    private lateinit var db: ArinDatabase
    private lateinit var repository: ArinRepository
    private lateinit var sourceUserId: String
    private lateinit var targetUserId: String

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
        sourceUserId = repository.createAccount("Sumber Backup", "").userId
        targetUserId = repository.createAccount("HP Baru", "").userId
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `portable backup export and restore preserves memories words knowledge chats and settings`() = runBlocking {
        repository.upsertMemory(sourceUserId, "Nama", "Alfi", 5, "chat")
        repository.teachKnowledge(sourceUserId, "halo arin", "Halo Alfi, siap bantu!", "manual")
        repository.upsertKnowledgeEntry(sourceUserId, "Umum", "Oppo Reno 6", "RAM 8+8 GB mode dingin", "manual")
        repository.addMessage(sourceUserId, MessageSender.USER, "Arin simpan catatanku", ArinExpression.SENANG)
        repository.addMessage(sourceUserId, MessageSender.ARIN, "Siap Alfi, sudah kusimpan!", ArinExpression.SAYANG)
        val srcSettings = repository.getSettingsSnapshot(sourceUserId)
        repository.updateSettings(
            srcSettings.copy(
                developerName = "Alfi Studio",
                casualMode = false,
                speechRate = 1.1f,
                themeMode = "LIGHT"
            )
        )

        val exportedJson = repository.exportPlainBackupJson(sourceUserId)
        assertTrue(exportedJson.contains("Alfi"))
        assertTrue(exportedJson.contains("RAM 8+8 GB mode dingin"))
        assertTrue(exportedJson.contains("Arin simpan catatanku"))

        val summary = repository.restoreFromExternalContent(targetUserId, exportedJson, "arin_backup.json")
        assertTrue(summary, summary.contains("1 kata"))
        assertTrue(summary, summary.contains("4 info"))
        assertTrue(summary, summary.contains("3 chat"))

        // Re-importing the exact same backup should not duplicate chat messages
        val secondSummary = repository.restoreFromExternalContent(targetUserId, exportedJson, "arin_backup.json")
        assertTrue(secondSummary, secondSummary.contains("0 chat"))

        assertTrue(repository.getMemoriesSnapshot(targetUserId).any { it.content == "Alfi" })
        assertTrue(repository.getLearnedSnapshot(targetUserId).any { it.triggerPhrase == "halo arin" })
        assertTrue(repository.getKnowledgeEntriesSnapshot(targetUserId).any { it.title == "Oppo Reno 6" })
        val restoredMessages = repository.getRecentMessages(targetUserId)
        assertTrue(restoredMessages.any { it.text == "Arin simpan catatanku" })
        assertTrue(restoredMessages.any { it.text == "Siap Alfi, sudah kusimpan!" })
        val restoredSettings = repository.getSettingsSnapshot(targetUserId)
        assertEquals("Alfi Studio", restoredSettings.developerName)
        assertEquals(false, restoredSettings.casualMode)
        assertEquals(1.1f, restoredSettings.speechRate, 0.01f)
        assertEquals("LIGHT", restoredSettings.themeMode)
    }
}
