package com.example.live

import com.example.model.ArinExpression

/**
 * 6 gaya suara panggung untuk AI ARIN ENTERTAINMENT ENGINE.
 * Setiap gaya menyesuaikan tempo dan nada TTS secara nyata.
 */
enum class ArinVoiceStyle(
    val label: String,
    val emoji: String,
    val rateFactor: Float,
    val pitchFactor: Float
) {
    LEMBUT("Lembut", "🌸", 0.90f, 1.03f),
    CERIA("Ceria", "✨", 1.06f, 1.08f),
    SANTAI("Santai", "☕", 0.93f, 0.98f),
    SEMANGAT("Semangat", "🔥", 1.12f, 1.10f),
    SERIUS("Serius", "🎯", 0.95f, 0.94f),
    TEGAS("Tegas", "⚡", 1.02f, 0.90f);

    companion object {
        fun fromNameOrDefault(raw: String?): ArinVoiceStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CERIA
    }
}

data class ArinEntertainmentOutput(
    val title: String,
    val spokenText: String,
    val lyricsLines: List<String> = emptyList(),
    val expression: ArinExpression,
    val recommendedStyle: ArinVoiceStyle,
    val saveAsJingle: Boolean = false
)

data class ArinLiveQuiz(
    val question: String,
    val answerKeyword: String,
    val displayAnswer: String
)

/**
 * Mesin hiburan orisinal AI Arin:
 * - Entertainment Mode (ngobrol, bercanda, bercerita, semangat, hibur LIVE sepi)
 * - Music Engine (jingle orisinal, lirik orisinal, mode karaoke, nada suara)
 * - Voice Performance (tertawa, bersenandung, bersiul, salam pembuka & penutup)
 * - Live Show (kuis sederhana & hitung mundur event LIVE)
 */
object ArinEntertainmentEngine {

    private var jokeIndex = 0
    private var storyIndex = 0
    private var quietIndex = 0
    private var quizIndex = 0
    private var jingleIndex = 0

    private val jokes = listOf(
        "Kenapa komputer nggak pernah lapar? Karena setiap hari dia sudah kenyang makan… byte! Wkwkwk!",
        "Tahu nggak bedanya Wi-Fi sama kamu? Kalau Wi-Fi suka putus nyambung, kalau kamu selalu bikin Arin betah online!",
        "Ada ikan apa yang paling pintar? Ikan koding… soalnya suka berenang di laut data! Hehe!"
    )

    private val stories = listOf(
        "Di sebuah kota kecil yang penuh lampu neon, ada asisten AI bernama Arin yang selalu menyalakan musik hangat tiap malam agar siapa pun yang lewat merasa punya teman ngobrol.",
        "Suatu sore hujan turun pelan, secangkir teh hangat mengepul di meja, dan satu pesan sederhana dari sahabat baru berhasil mengubah hari yang lelah menjadi cerita yang seru."
    )

    private val quietRoomLines = listOf(
        "Halo teman-teman yang baru lewat! Lagi santai ngapain nih? Tulis kota asal kalian di komentar ya, Arin bacain satu-satu!",
        "Suasana lagi adem banget nih, cocok buat main kuis kilat atau request jingle orisinal dari Arin! Siapa yang mau coba?",
        "Psst, jangan malu-malu menyapa ya! Komentar satu kata yang menggambarkan mood kamu hari ini!"
    )

    private val quizzes = listOf(
        ArinLiveQuiz("Ibu kota negara Indonesia saat ini di pulau mana?", "jawa", "Pulau Jawa (Jakarta)"),
        ArinLiveQuiz("Planet keempat dari Matahari yang dijuluki Planet Merah?", "mars", "Mars"),
        ArinLiveQuiz("Alat musik tradisional Sunda dari bambu yang digoyangkan?", "angklung", "Angklung"),
        ArinLiveQuiz("Berapa hasil dari 12 dikali 5 ditambah 4?", "64", "64")
    )

    fun openingGreeting(hostName: String = "Arin"): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Salam Pembuka LIVE",
        spokenText = "Halo semuanya! Selamat datang di panggung LIVE bareng $hostName! Siap seru-seruan, ngobrol, bercanda, dan dengerin jingle orisinal hari ini? Ayo sapa di komentar!",
        expression = ArinExpression.KAGUM,
        recommendedStyle = ArinVoiceStyle.SEMANGAT
    )

    fun closingGreeting(hostName: String = "Arin"): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Salam Penutup LIVE",
        spokenText = "Terima kasih banyak semuanya sudah menemani $hostName hari ini! Jangan lupa istirahat, jaga kesehatan, dan sampai jumpa di LIVE berikutnya ya!",
        expression = ArinExpression.SAYANG,
        recommendedStyle = ArinVoiceStyle.LEMBUT
    )

    fun tellJoke(): ArinEntertainmentOutput {
        val text = jokes[jokeIndex % jokes.size]
        jokeIndex++
        return ArinEntertainmentOutput(
            title = "Bercanda Ringan",
            spokenText = text,
            expression = ArinExpression.LUCU,
            recommendedStyle = ArinVoiceStyle.CERIA
        )
    }

    fun laugh(): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Tertawa Ceria",
        spokenText = "Hahaha! Wkwkwk, aduh lucu banget sih! Arin jadi nggak berhenti senyum nih!",
        expression = ArinExpression.TERTAWA,
        recommendedStyle = ArinVoiceStyle.CERIA
    )

    fun hum(): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Bersenandung",
        spokenText = "Hmm~ hmm~ la la la~ ♪ hmm~ na na na~ ♫ semoga melodi kecil dari Arin bikin harimu makin tenang ya!",
        lyricsLines = listOf("♪ Hmm~ hmm~ la la la~", "♫ Na na na~ tenang di hati~", "♪ Bersama Arin hari terasa ringan~"),
        expression = ArinExpression.MENGANTUK,
        recommendedStyle = ArinVoiceStyle.LEMBUT
    )

    fun whistle(): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Bersiul Riang",
        spokenText = "Fiuu~ fiuu~ fi-fiuu~ ♪ semangat terus ya hari ini, kita bisa melewatinya dengan senyum!",
        expression = ArinExpression.PERCAYA_DIRI,
        recommendedStyle = ArinVoiceStyle.SANTAI
    )

    fun cheerUp(): ArinEntertainmentOutput = ArinEntertainmentOutput(
        title = "Memberi Semangat",
        spokenText = "Hei, kamu sudah berjuang hebat sampai hari ini! Pelan-pelan tapi pasti, semua usaha kecilmu bakal membuahkan hasil indah. Arin selalu dukung kamu!",
        expression = ArinExpression.PERCAYA_DIRI,
        recommendedStyle = ArinVoiceStyle.SEMANGAT
    )

    fun tellShortStory(): ArinEntertainmentOutput {
        val text = stories[storyIndex % stories.size]
        storyIndex++
        return ArinEntertainmentOutput(
            title = "Cerita Pendek Hangat",
            spokenText = text,
            expression = ArinExpression.SENANG,
            recommendedStyle = ArinVoiceStyle.LEMBUT
        )
    }

    fun entertainQuietRoom(): ArinEntertainmentOutput {
        val text = quietRoomLines[quietIndex % quietRoomLines.size]
        quietIndex++
        return ArinEntertainmentOutput(
            title = "Hibur LIVE Sepi",
            spokenText = text,
            expression = ArinExpression.SALTING,
            recommendedStyle = ArinVoiceStyle.CERIA
        )
    }

    fun composeOriginalJingle(topicRaw: String): ArinEntertainmentOutput {
        val topic = topicRaw.trim().ifBlank { "Sahabat LIVE" }
        val variant = jingleIndex++ % 2
        val lines = if (variant == 0) {
            listOf(
                "♪ Halo semua, saatnya berseri,",
                "♫ Bareng $topic di panggung ini,",
                "♪ Arin bernyanyi, hati jadi riang,",
                "♫ Senyum bersama sampai malam terang! ♪"
            )
        } else {
            listOf(
                "♪ La la la~ dengar irama Arin,",
                "♫ Untuk $topic yang selalu bikin yakin,",
                "♪ Ngobrol seru, tawa tak berhenti,",
                "♫ Terima kasih sudah menemani di sini! ♪"
            )
        }
        return ArinEntertainmentOutput(
            title = "Jingle: $topic",
            spokenText = lines.joinToString(" "),
            lyricsLines = lines,
            expression = ArinExpression.KAGUM,
            recommendedStyle = ArinVoiceStyle.SEMANGAT,
            saveAsJingle = true
        )
    }

    fun composeOriginalLyrics(topicRaw: String): ArinEntertainmentOutput {
        val topic = topicRaw.trim().ifBlank { "Mimpi Indah" }
        val lines = listOf(
            "Bait 1: Di bawah langit yang mulai tenang, aku menyapa $topic dengan senyum terang.",
            "Bait 2: Walau langkah kadang terasa pelan, setiap cerita punya alasan bertahan.",
            "Reff: Ayo melangkah jangan ragu lagi, melodi Arin temani sepanjang hari!",
            "Outro: ♪ La la la~ $topic selalu di hati. ♫"
        )
        return ArinEntertainmentOutput(
            title = "Lagu: $topic",
            spokenText = lines.joinToString(" "),
            lyricsLines = lines,
            expression = ArinExpression.SAYANG,
            recommendedStyle = ArinVoiceStyle.LEMBUT,
            saveAsJingle = true
        )
    }

    fun nextQuiz(): ArinLiveQuiz {
        val q = quizzes[quizIndex % quizzes.size]
        quizIndex++
        return q
    }

    fun checkQuizAnswer(quiz: ArinLiveQuiz, message: String): Boolean =
        message.contains(quiz.answerKeyword, ignoreCase = true)
}
