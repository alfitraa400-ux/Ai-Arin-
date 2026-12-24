package com.example.cloud

import com.example.data.local.ChatMessageEntity
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.UnknownException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.EOFException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArinFirebaseAiGatewayTest {

    private fun msg(id: Long, sender: String, text: String, ts: Long = id * 1_000L) =
        ChatMessageEntity(
            id = id,
            userId = "u1",
            sender = sender,
            text = text,
            expression = "SENANG",
            timestamp = ts
        )

    private fun makeUnknownException(cause: Throwable): UnknownException {
        val ctor = UnknownException::class.java.getDeclaredConstructor(
            String::class.java,
            Throwable::class.java
        )
        ctor.isAccessible = true
        return ctor.newInstance("Something unexpected happened.", cause)
    }

    @Test
    fun sanitizeChatHistory_handlesDescOrderDropsCurrentAndEnforcesAlternatingTurns() {
        // Simulates Room ORDER BY timestamp DESC, id DESC (newest first)
        val descHistory = listOf(
            msg(7, "USER", "Pesan terbaru sekarang"), // newly persisted current message
            msg(6, "USER", "Pesan user sebelumnya tanpa balasan"),
            msg(5, "ARIN", "Jawaban Arin kedua"),
            msg(4, "ARIN", "Jawaban Arin lanjutan"),
            msg(3, "USER", "Pertanyaan kedua"),
            msg(2, "ARIN", "   "), // blank, should be ignored
            msg(1, "USER", "Pertanyaan pertama"),
            msg(0, "ARIN", "Sapaan awal tanpa user") // leading model, should be dropped
        )

        val cleaned = ArinFirebaseAiGateway.sanitizeChatHistory(
            recentHistory = descHistory,
            currentUserMessage = "Pesan terbaru sekarang",
            maxTurns = 8
        )

        assertEquals(2, cleaned.size)
        assertEquals(listOf("user", "model"), cleaned.map { it.role })
        val mergedUser = (cleaned[0].parts.first() as TextPart).text
        assertTrue(mergedUser.contains("Pertanyaan pertama"))
        assertTrue(mergedUser.contains("Pertanyaan kedua"))
        val mergedModel = (cleaned[1].parts.first() as TextPart).text
        assertTrue(mergedModel.contains("Jawaban Arin lanjutan"))
        assertTrue(mergedModel.contains("Jawaban Arin kedua"))
    }

    @Test
    fun sanitizeChatHistory_emptyWhenOnlyCurrentOrModelMessages() {
        val onlyCurrent = listOf(msg(1, "USER", "Halo Arin"))
        assertTrue(
            ArinFirebaseAiGateway.sanitizeChatHistory(onlyCurrent, "Halo Arin").isEmpty()
        )
        val onlyModel = listOf(msg(1, "ARIN", "Selamat datang!"))
        assertTrue(
            ArinFirebaseAiGateway.sanitizeChatHistory(onlyModel, "Halo Arin").isEmpty()
        )
    }

    @Test
    fun unknownExceptionClassification_andDescribeFailure_unwrapsRootCause() {
        val networkErr = makeUnknownException(EOFException("Unexpected end of stream"))
        assertTrue(ArinFirebaseAiGateway.isTransientThrowable(networkErr))
        assertTrue(ArinFirebaseAiGateway.shouldRetryStreamAsUnary(networkErr))
        assertEquals("EOFException: Unexpected end of stream", ArinFirebaseAiGateway.describeFailure(networkErr))

        val ioErr = makeUnknownException(IOException("Connection reset by peer"))
        assertTrue(ArinFirebaseAiGateway.isTransientThrowable(ioErr))
        assertTrue(ArinFirebaseAiGateway.shouldRetryStreamAsUnary(ioErr))

        val appCheckErr = makeUnknownException(IllegalStateException("App Check token is invalid (403)"))
        assertFalse(ArinFirebaseAiGateway.isTransientThrowable(appCheckErr))
        assertFalse(ArinFirebaseAiGateway.shouldRetryStreamAsUnary(appCheckErr))
        assertEquals("IllegalStateException: App Check token is invalid (403)", ArinFirebaseAiGateway.describeFailure(appCheckErr))

        val badRequestErr = makeUnknownException(IllegalArgumentException("HTTP 400 invalid argument"))
        assertFalse(ArinFirebaseAiGateway.shouldRetryStreamAsUnary(badRequestErr))
    }

    @Test
    fun generateTextWithUnaryFallback_retriesTransientStreamFailureButNotAppCheck() = runBlocking {
        var unaryCalled = false
        val recovered = ArinFirebaseAiGateway.generateTextWithUnaryFallback(
            streamCall = { throw makeUnknownException(EOFException("stream closed")) },
            unaryCall = {
                unaryCalled = true
                """{"replyText":"Halo"}"""
            }
        )
        assertTrue(unaryCalled)
        assertEquals("""{"replyText":"Halo"}""", recovered)

        var unaryCalledForAuth = false
        try {
            ArinFirebaseAiGateway.generateTextWithUnaryFallback(
                streamCall = { throw makeUnknownException(SecurityException("HTTP 403 App Check failed")) },
                unaryCall = {
                    unaryCalledForAuth = true
                    "should not run"
                }
            )
            fail("Expected App Check UnknownException to be rethrown")
        } catch (expected: UnknownException) {
            assertFalse(unaryCalledForAuth)
        }
    }

    @Test
    fun generateTextWithUnaryFallback_recoversFromPartialStreamJsonDecodingException() = runBlocking {
        var unaryCalled = false
        val recovered = ArinFirebaseAiGateway.generateTextWithUnaryFallback(
            streamCall = { onChunk ->
                onChunk("{\"replyText\":\"Halo")
                throw makeUnknownException(
                    IllegalStateException(
                        "Expected end of the object '}', but had 'EOF' instead at path: \$\nJSON input: {"
                    )
                )
            },
            unaryCall = {
                unaryCalled = true
                """{"replyText":"Halo lengkap"}"""
            }
        )
        assertTrue(unaryCalled)
        assertEquals("""{"replyText":"Halo lengkap"}""", recovered)
    }
}
