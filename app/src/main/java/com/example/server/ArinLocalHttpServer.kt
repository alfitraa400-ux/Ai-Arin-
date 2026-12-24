package com.example.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class HttpRequestLogItem(
    val id: Long,
    val method: String,
    val path: String,
    val statusCode: Int,
    val durationMs: Long,
    val clientIp: String,
    val timestampMs: Long
)

data class HttpServerState(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val hostIp: String = "127.0.0.1",
    val autoStart: Boolean = true,
    val apiToken: String = "",
    val allowLan: Boolean = true,
    val startedAtMs: Long = 0L,
    val requestCount: Long = 0L,
    val blockedRequestsCount: Long = 0L,
    val recentRequests: List<HttpRequestLogItem> = emptyList(),
    val lastError: String? = null
) {
    val baseUrl: String
        get() = "http://${if (allowLan) hostIp else "127.0.0.1"}:$port"

    val loopbackUrl: String
        get() = "http://127.0.0.1:$port"
}

data class ArinHttpRequest(
    val method: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
    val clientIp: String
)

data class ArinHttpResponse(
    val statusCode: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8"
)

class ArinLocalHttpServer(
    private val scope: CoroutineScope,
    private val onRequest: suspend (ArinHttpRequest) -> ArinHttpResponse,
    private val onServerEvent: (tag: String, message: String) -> Unit = { _, _ -> }
) {
    private val _state = MutableStateFlow(HttpServerState(hostIp = resolveLocalIpAddress()))
    val state: StateFlow<HttpServerState> = _state.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var requestIdCounter = 0L
    private val rateLimitBuckets = java.util.concurrent.ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun updateConfigPreview(port: Int, autoStart: Boolean, apiToken: String, allowLan: Boolean) {
        _state.update {
            it.copy(
                port = port.coerceIn(1024, 65535),
                autoStart = autoStart,
                apiToken = apiToken.trim(),
                allowLan = allowLan,
                hostIp = resolveLocalIpAddress()
            )
        }
    }

    fun start(
        port: Int = _state.value.port,
        apiToken: String = _state.value.apiToken,
        autoStart: Boolean = _state.value.autoStart,
        allowLan: Boolean = _state.value.allowLan
    ) {
        val safePort = port.coerceIn(1024, 65535)
        val cleanToken = apiToken.trim()
        stopInternal(silent = true)

        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val bindAddress = if (allowLan) {
                    InetAddress.getByName("0.0.0.0")
                } else {
                    InetAddress.getByName("127.0.0.1")
                }
                val socket = ServerSocket(safePort, 50, bindAddress)
                socket.reuseAddress = true
                serverSocket = socket
                val ip = resolveLocalIpAddress()
                _state.update {
                    it.copy(
                        isRunning = true,
                        port = safePort,
                        hostIp = ip,
                        autoStart = autoStart,
                        apiToken = cleanToken,
                        allowLan = allowLan,
                        startedAtMs = System.currentTimeMillis(),
                        lastError = null
                    )
                }
                onServerEvent("HTTP_SERVER", "Arin Server aktif di http://${if (allowLan) ip else "127.0.0.1"}:$safePort")

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        handleClient(client, cleanToken)
                    }
                }
            } catch (err: Exception) {
                val message = err.localizedMessage ?: "Gagal membuka port $safePort"
                _state.update {
                    it.copy(
                        isRunning = false,
                        port = safePort,
                        hostIp = resolveLocalIpAddress(),
                        autoStart = autoStart,
                        apiToken = cleanToken,
                        allowLan = allowLan,
                        lastError = message
                    )
                }
                onServerEvent("HTTP_ERROR", message)
            }
        }
    }

    fun stop() {
        stopInternal(silent = false)
    }

    fun restart() {
        val current = _state.value
        onServerEvent("AUTO_RECOVERY", "Me-restart Arin Server di port ${current.port}...")
        start(
            port = current.port,
            apiToken = current.apiToken,
            autoStart = current.autoStart,
            allowLan = current.allowLan
        )
    }

    internal fun allowRequestFromIp(clientIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val bucket = rateLimitBuckets.computeIfAbsent(clientIp) { ArrayDeque() }
        synchronized(bucket) {
            val cutoff = nowMs - RATE_LIMIT_WINDOW_MS
            while (bucket.isNotEmpty() && bucket.first() < cutoff) {
                bucket.removeFirst()
            }
            if (bucket.size >= RATE_LIMIT_MAX_REQUESTS) {
                return false
            }
            bucket.addLast(nowMs)
            return true
        }
    }

    private fun stopInternal(silent: Boolean) {
        val wasRunning = _state.value.isRunning
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.update {
            it.copy(
                isRunning = false,
                startedAtMs = 0L,
                hostIp = resolveLocalIpAddress()
            )
        }
        if (!silent && wasRunning) {
            onServerEvent("HTTP_SERVER", "Arin Server dihentikan.")
        }
    }

    fun clearRequestLogs() {
        _state.update { it.copy(recentRequests = emptyList(), requestCount = 0L) }
    }

    suspend fun performLoopbackTest(
        method: String,
        path: String,
        bodyJson: String? = null
    ): Result<Pair<Int, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val current = _state.value
            val normalizedPath = if (path.startsWith("/")) path else "/$path"
            if (!current.isRunning) {
                throw IllegalStateException("Server sedang berhenti. Nyalakan server terlebih dahulu.")
            }
            val url = URL("${current.loopbackUrl}$normalizedPath")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method.uppercase()
                connectTimeout = 5000
                readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                if (current.apiToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${current.apiToken}")
                }
                if (method.equals("POST", ignoreCase = true)) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    val payload = (bodyJson?.takeIf { it.isNotBlank() } ?: "{}")
                        .toByteArray(StandardCharsets.UTF_8)
                    outputStream.use { it.write(payload) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            code to prettyFormatIfJson(text)
        }
    }

    private suspend fun handleClient(socket: Socket, requiredToken: String) {
        val startMs = System.currentTimeMillis()
        val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
        var reqMethod = "UNKNOWN"
        var reqPath = "/"
        var statusCode = 500

        try {
            socket.soTimeout = 10_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input)
            if (headerBytes.isEmpty()) {
                socket.close()
                return
            }

            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty() || lines[0].isBlank()) {
                socket.close()
                return
            }

            val requestLineParts = lines[0].trim().split(" ")
            if (requestLineParts.size < 2) {
                writeResponse(output, ArinHttpResponse(400, jsonError("Permintaan HTTP tidak valid")))
                statusCode = 400
                return
            }

            reqMethod = requestLineParts[0].uppercase()
            val rawTarget = requestLineParts[1]
            val qIdx = rawTarget.indexOf('?')
            reqPath = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
            val queryParams = if (qIdx >= 0) parseQueryParams(rawTarget.substring(qIdx + 1)) else emptyMap()

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1_048_576) ?: 0
            val body = if (contentLength > 0) readFixedBytes(input, contentLength) else ""

            val response = if (reqMethod == "OPTIONS") {
                ArinHttpResponse(204, "")
            } else if (!allowRequestFromIp(clientIp)) {
                _state.update { it.copy(blockedRequestsCount = it.blockedRequestsCount + 1L) }
                onServerEvent("FIREWALL", "Rate limit memblokir sementara IP $clientIp (anti-spam).")
                ArinHttpResponse(
                    statusCode = 429,
                    body = jsonError("Terlalu banyak permintaan dari $clientIp. Firewall anti-spam aktif, coba lagi beberapa detik.")
                )
            } else if (requiredToken.isNotBlank() && !isPublicPath(reqPath) && !isAuthorized(headers, requiredToken)) {
                ArinHttpResponse(
                    statusCode = 401,
                    body = jsonError("Token API tidak valid. Sertakan header Authorization: Bearer <token> atau X-API-Key.")
                )
            } else {
                try {
                    onRequest(
                        ArinHttpRequest(
                            method = reqMethod,
                            path = reqPath,
                            queryParams = queryParams,
                            headers = headers,
                            body = body,
                            clientIp = clientIp
                        )
                    )
                } catch (err: Exception) {
                    ArinHttpResponse(500, jsonError(err.localizedMessage ?: "Kesalahan internal server"))
                }
            }

            statusCode = response.statusCode
            writeResponse(output, response)
        } catch (_: Exception) {
            runCatching {
                writeResponse(
                    socket.getOutputStream(),
                    ArinHttpResponse(500, jsonError("Koneksi klien terputus atau timeout"))
                )
            }
        } finally {
            runCatching { socket.close() }
            if (reqMethod != "UNKNOWN") {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val logItem = HttpRequestLogItem(
                    id = ++requestIdCounter,
                    method = reqMethod,
                    path = reqPath,
                    statusCode = statusCode,
                    durationMs = elapsed,
                    clientIp = clientIp,
                    timestampMs = System.currentTimeMillis()
                )
                _state.update { st ->
                    st.copy(
                        requestCount = st.requestCount + 1L,
                        recentRequests = (listOf(logItem) + st.recentRequests).take(40)
                    )
                }
            }
        }
    }

    private fun isPublicPath(path: String): Boolean = path == "/health"

    private fun isAuthorized(headers: Map<String, String>, token: String): Boolean {
        val auth = headers["authorization"].orEmpty()
        if (auth.startsWith("Bearer ", ignoreCase = true) && auth.substring(7).trim() == token) {
            return true
        }
        val apiKey = headers["x-api-key"].orEmpty().trim()
        return apiKey == token
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        var matched = 0
        var b: Int
        var total = 0
        while (total < 32_768) {
            b = input.read()
            if (b == -1) break
            out.write(b)
            total++
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        return out.toByteArray()
    }

    private fun readFixedBytes(input: BufferedInputStream, length: Int): String {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return String(buf, 0, offset, StandardCharsets.UTF_8)
    }

    private fun writeResponse(output: java.io.OutputStream, response: ArinHttpResponse) {
        val bodyBytes = response.body.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (response.statusCode) {
            200 -> "OK"
            201 -> "Created"
            204 -> "No Content"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            429 -> "Too Many Requests"
            else -> "Internal Server Error"
        }
        val headers = buildString {
            append("HTTP/1.1 ${response.statusCode} $statusText\r\n")
            append("Content-Type: ${response.contentType}\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization, X-API-Key\r\n")
            append("Connection: close\r\n")
            append("Server: ArinServer/8.0\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        if (bodyBytes.isNotEmpty()) {
            output.write(bodyBytes)
        }
        output.flush()
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null
                else {
                    val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                    val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                    k to v
                }
            }.toMap()
    }

    private fun prettyFormatIfJson(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("{") -> runCatching { JSONObject(trimmed).toString(2) }.getOrDefault(raw)
            trimmed.startsWith("[") -> runCatching { org.json.JSONArray(trimmed).toString(2) }.getOrDefault(raw)
            else -> raw
        }
    }

    companion object {
        const val RATE_LIMIT_MAX_REQUESTS = 60
        const val RATE_LIMIT_WINDOW_MS = 10_000L

        fun jsonError(message: String): String =
            JSONObject().put("ok", false).put("error", message).toString(2)

        fun resolveLocalIpAddress(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                while (interfaces.hasMoreElements()) {
                    val iface = interfaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    val addresses = iface.inetAddresses
                    while (addresses.hasMoreElements()) {
                        val addr = addresses.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            return@runCatching addr.hostAddress ?: "127.0.0.1"
                        }
                    }
                }
                "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }
    }
}
