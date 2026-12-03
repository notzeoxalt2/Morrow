package com.nuvio.app.features.player

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

actual object LocalStreamProxy {
    private val log = Logger.withTag("LocalStreamProxy")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var boundPort: Int = 0

    @Volatile
    private var isStarted: Boolean = false

    private data class DashSession(
        val baseUrl: String,
        val headers: Map<String, String>,
    )

    private val dashSessions = object : LinkedHashMap<String, DashSession>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DashSession>): Boolean = size > 256
    }
    private val nextDashSessionId = java.util.concurrent.atomic.AtomicLong(1L)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    actual fun start(): Int {
        if (isStarted && boundPort > 0) return boundPort
        synchronized(this) {
            if (isStarted && boundPort > 0) return boundPort
            try {
                val ss = ServerSocket(0, 100, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                boundPort = ss.localPort
                isStarted = true
                log.i { "LocalStreamProxy active on 127.0.0.1:$boundPort" }
                scope.launch { acceptLoop(ss) }
            } catch (e: Throwable) {
                log.e(e) { "Failed to start LocalStreamProxy" }
            }
        }
        return boundPort
    }

    actual fun getPort(): Int = boundPort

    actual fun isRunning(): Boolean = isStarted && boundPort > 0 && serverSocket?.isClosed == false

    actual fun wrapUrl(targetUrl: String, headers: Map<String, String>?): String {
        if (targetUrl.isBlank()) return targetUrl
        // Hosts that ignore Range always go through the proxy so its download-ahead cache can make them seekable.
        if (headers.isNullOrEmpty() && !com.nuvio.app.features.streams.isKnownUnseekableUrl(targetUrl)) return targetUrl
        if (boundPort > 0 && (targetUrl.startsWith("http://127.0.0.1:$boundPort/stream?") || targetUrl.startsWith("http://localhost:$boundPort/stream?"))) return targetUrl
        val port = start()
        if (port <= 0) return targetUrl

        val encodedUrl = URLEncoder.encode(targetUrl, "UTF-8")
        val encodedHeaders = encodeHeaders(headers.orEmpty())
        return "http://127.0.0.1:$port/stream?url=$encodedUrl&h=$encodedHeaders"
    }

    internal fun withVideoQuality(targetUrl: String, headers: Map<String, String>, quality: VideoQuality): String {
        if (!targetUrl.startsWith("http", ignoreCase = true)) return targetUrl
        val isWrapped = targetUrl.startsWith("http://127.0.0.1:$boundPort/stream?") || targetUrl.startsWith("http://localhost:$boundPort/stream?")
        val inheritedHeaders = if (isWrapped) decodeHeaders(targetUrl.substringAfter("&h=", "").substringBefore('&')) else emptyMap()
        val original = if (isWrapped) {
            runCatching { URLDecoder.decode(targetUrl.substringAfter("url=").substringBefore("&h="), "UTF-8") }.getOrDefault(targetUrl)
        } else targetUrl
        val effectiveHeaders = inheritedHeaders + headers

        // Progressive media has no child playlist or rendition list to rewrite. mpv receives the
        // same request headers separately via http-header-fields, so let it handle Range requests
        // and buffering directly instead of copying the entire file through the local JVM proxy.
        // Keep playlist directives proxied because they require Morrow-specific rewriting.
        val needsPlaylistRewrite = effectiveHeaders.keys.any {
            it.equals(PLAYLIST_XOR_HEADER, ignoreCase = true) ||
                it.equals("X-Morrow-Video-Quality", ignoreCase = true)
        }
        // Exception: hosts known to ignore Range stay proxied so the seek cache can serve byte ranges.
        if (isProgressiveMediaUrl(original) && !needsPlaylistRewrite &&
            !com.nuvio.app.features.streams.isKnownUnseekableUrl(original)
        ) return original

        return wrapUrl(original, effectiveHeaders + ("X-Morrow-Video-Quality" to quality.id))
    }

    private fun isProgressiveMediaUrl(url: String): Boolean {
        val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
        return PROGRESSIVE_MEDIA_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }
    }

    private val PROGRESSIVE_MEDIA_EXTENSIONS = setOf(
        ".mp4", ".m4v", ".mov", ".mkv", ".webm", ".avi", ".flv", ".mpg", ".mpeg",
    )

    private fun encodeHeaders(headers: Map<String, String>): String {
        val raw = headers.entries.joinToString(";;") { "${it.key}::${it.value}" }
        val bytes = raw.toByteArray(StandardCharsets.UTF_8)
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder()
        var bitCount = 0
        var bits = 0
        for (b in bytes) {
            bits = (bits shl 8) or (b.toInt() and 0xFF)
            bitCount += 8
            while (bitCount >= 6) {
                bitCount -= 6
                sb.append(table[(bits ushr bitCount) and 0x3F])
            }
        }
        if (bitCount > 0) {
            sb.append(table[(bits shl (6 - bitCount)) and 0x3F])
        }
        return sb.toString().replace("+", "-").replace("/", "_")
    }

    private fun decodeHeaders(encoded: String): Map<String, String> {
        if (encoded.isBlank()) return emptyMap()
        try {
            val clean = encoded.replace("-", "+").replace("_", "/")
            val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val bytes = ArrayList<Byte>()
            var bits = 0
            var bitCount = 0
            for (char in clean) {
                val idx = table.indexOf(char)
                if (idx >= 0) {
                    bits = (bits shl 6) or idx
                    bitCount += 6
                    if (bitCount >= 8) {
                        bitCount -= 8
                        bytes.add(((bits ushr bitCount) and 0xFF).toByte())
                    }
                }
            }
            val raw = bytes.toByteArray().decodeToString()
            return raw.split(";;").mapNotNull { entry ->
                val parts = entry.split("::", limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank()) parts[0] to parts[1] else null
            }.toMap()
        } catch (_: Throwable) {
            return emptyMap()
        }
    }

    private suspend fun acceptLoop(ss: ServerSocket) = withContext(Dispatchers.IO) {
        while (!ss.isClosed) {
            try {
                val socket = ss.accept()
                launch { handleClient(socket) }
            } catch (_: Throwable) {
                if (ss.isClosed) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 30_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                val firstLine = reader.readLine() ?: return

                val parts = firstLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val pathAndQuery = parts[1]

                // Read client headers (e.g. Range)
                var rangeHeader: String? = null
                var headerLine: String?
                while (reader.readLine().also { headerLine = it } != null) {
                    if (headerLine.isNullOrBlank()) break
                    val hl = headerLine ?: break
                    if (hl.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = hl.substringAfter(":").trim()
                    }
                }

                if (pathAndQuery.startsWith("/ping")) {
                    val body = "OK"
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${body.length}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n$body"
                    s.getOutputStream().write(resp.toByteArray(StandardCharsets.UTF_8))
                    s.getOutputStream().flush()
                    return
                }

                val resolvedRequest: Pair<String, Map<String, String>>? = when {
                    pathAndQuery.startsWith("/stream?") -> {
                        val query = pathAndQuery.substringAfter("/stream?")
                        var targetUrl = ""
                        var encodedHeaders = ""
                        query.split("&").forEach { param ->
                            val kv = param.split("=", limit = 2)
                            if (kv.size == 2) {
                                if (kv[0] == "url") {
                                    targetUrl = runCatching { URLDecoder.decode(kv[1], "UTF-8") }.getOrDefault(kv[1])
                                } else if (kv[0] == "h") {
                                    encodedHeaders = kv[1]
                                }
                            }
                        }
                        if (targetUrl.isBlank()) {
                            val badReq = "HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            s.getOutputStream().write(badReq.toByteArray(StandardCharsets.UTF_8))
                            s.getOutputStream().flush()
                            return
                        }
                        targetUrl to decodeHeaders(encodedHeaders)
                    }
                    pathAndQuery.startsWith("/dash/") -> {
                        val afterDash = pathAndQuery.removePrefix("/dash/")
                        val sessionId = afterDash.substringBefore('/')
                        val relativePath = afterDash.substringAfter('/', missingDelimiterValue = "")
                        val session = synchronized(dashSessions) { dashSessions[sessionId] }
                        if (session == null) {
                            null
                        } else {
                            val target = if (relativePath.isEmpty()) session.baseUrl else resolveRelativeUrl(session.baseUrl, relativePath)
                            target to session.headers
                        }
                    }
                    else -> null
                }

                if (resolvedRequest == null) {
                    val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    s.getOutputStream().write(notFound.toByteArray(StandardCharsets.UTF_8))
                    s.getOutputStream().flush()
                    return
                }

                try {
                    proxyRequest(s, method, resolvedRequest.first, resolvedRequest.second, rangeHeader)
                } catch (e: java.io.IOException) {
                    log.w { "Stream proxy upstream request failed: ${e.javaClass.simpleName}" }
                    s.getOutputStream().write(
                        "HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.UTF_8)
                    )
                }
            }
        } catch (_: Throwable) {
            // Client closed connection (normal during seek / stop)
        }
    }

    private fun proxyRequest(
        socket: Socket,
        method: String,
        targetUrl: String,
        headers: Map<String, String>,
        rangeHeader: String?,
    ) {
        val reqBuilder = Request.Builder().url(targetUrl)
            // Avoid OkHttp adding gzip transparently; player manifests must stay byte-for-byte readable.
            .header("Accept-Encoding", "identity")
        if (method.equals("HEAD", ignoreCase = true)) {
            reqBuilder.head()
        } else {
            reqBuilder.get()
        }

        headers.forEach { (name, value) ->
            if (!name.equals(PLAYLIST_XOR_HEADER, ignoreCase = true) &&
                !name.equals("X-Morrow-Video-Quality", ignoreCase = true) &&
                !name.equals("Host", ignoreCase = true) &&
                !name.equals("Connection", ignoreCase = true) &&
                !name.equals("Content-Length", ignoreCase = true) &&
                !name.equals("Transfer-Encoding", ignoreCase = true) &&
                !name.equals("Accept-Encoding", ignoreCase = true) &&
                !name.equals("Range", ignoreCase = true)
            ) {
                reqBuilder.header(name, value)
            }
        }
        val targetPath = runCatching { URI(targetUrl).path.orEmpty() }.getOrDefault("")
        val isHlsRoute = targetPath.endsWith(".m3u8", ignoreCase = true) ||
            targetPath.startsWith("/m3u8/", ignoreCase = true) ||
            runCatching { URI(targetUrl).rawQuery.orEmpty().split("&").any { it.equals("t.m3u8", ignoreCase = true) } }.getOrDefault(false)
        val isDashRoute = targetPath.endsWith(".mpd", ignoreCase = true)
        val isManifestRoute = isHlsRoute || isDashRoute
        // Playlist resolvers reject byte ranges; media segments still need Range for seeking.
        if (!rangeHeader.isNullOrBlank() && !isManifestRoute) {
            reqBuilder.header("Range", rangeHeader)
        }

        val isHeadRequest = method.equals("HEAD", ignoreCase = true)
        // Download-ahead cache for hosts that ignore Range. Normal range-capable streams only pay
        // a map lookup here (and a status-code check below).
        if (!isManifestRoute && runCatching { SeekAheadCache.isCacheMode(targetUrl, headers) }.getOrDefault(false) &&
            SeekAheadCache.serve(socket.getOutputStream(), method, targetUrl, headers, rangeHeader, httpClient, null)
        ) return

        val upstreamCall = httpClient.newCall(reqBuilder.build()).execute()
        if (!isManifestRoute && !isHeadRequest &&
            runCatching { SeekAheadCache.shouldSwitch(targetUrl, rangeHeader, upstreamCall) }.getOrDefault(false) &&
            SeekAheadCache.serve(socket.getOutputStream(), method, targetUrl, headers, rangeHeader, httpClient, upstreamCall)
        ) return

        upstreamCall.use { upstreamResp ->
        val code = upstreamResp.code
        val message = upstreamResp.message.ifBlank { "OK" }
        val contentType = upstreamResp.header("Content-Type", "").orEmpty()
        val canInspectBody = code in 200..299 && !method.equals("HEAD", ignoreCase = true)
        val peekBytes = if (canInspectBody) upstreamResp.peekBody(256).bytes() else ByteArray(0)
        val peekText = peekBytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trimStart()

        val isM3u8 = contentType.contains("mpegurl", ignoreCase = true) ||
            isHlsRoute ||
            (canInspectBody && (peekText.startsWith("#EXTM3U") || isXorEncodedPlaylistPrefix(peekText, contentType, headers)))

        val isMpd = !isM3u8 && (
            contentType.contains("dash+xml", ignoreCase = true) ||
                isDashRoute ||
                (canInspectBody && peekText.contains("<MPD", ignoreCase = true))
            )

        // Some relays label PNG-wrapped TS as video/mp2t or octet-stream.
        // Inspect the signature; the decoder also requires aligned TS packets after IEND.
        val segmentOffset = if (!isM3u8 && !isMpd && canInspectBody &&
            peekBytes.size >= 8 &&
            peekBytes.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(),0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a))) {
            pngWrappedTransportStreamOffset(upstreamResp.peekBody(64L * 1024).bytes())
        } else null
        val out = socket.getOutputStream()

        if (isM3u8 && canInspectBody) {
            val bodyText = decodePlaylist(upstreamResp.body?.string().orEmpty(), headers)
            val quality = headers.entries.firstOrNull { it.key.equals("X-Morrow-Video-Quality", ignoreCase = true) }?.value
            val selected = quality?.let { selectHlsQuality(bodyText, VideoQuality.fromId(it)) } ?: bodyText
            val rewritten = rewriteM3u8(selected, upstreamResp.request.url.toString(), headers)
            val bodyBytes = rewritten.toByteArray(StandardCharsets.UTF_8)

            val head = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/vnd.apple.mpegurl\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Headers: *\r\n" +
                "Connection: close\r\n\r\n"
            out.write(head.toByteArray(StandardCharsets.UTF_8))
            out.write(bodyBytes)
            out.flush()
        } else if (isMpd && canInspectBody) {
            val rewritten = rewriteMpd(upstreamResp.body?.string().orEmpty(), upstreamResp.request.url.toString(), headers)
            val bodyBytes = rewritten.toByteArray(StandardCharsets.UTF_8)

            val head = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/dash+xml\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Headers: *\r\n" +
                "Connection: close\r\n\r\n"
            out.write(head.toByteArray(StandardCharsets.UTF_8))
            out.write(bodyBytes)
            out.flush()
        } else {
            val statusLine = if (segmentOffset != null) "HTTP/1.1 200 OK\r\n" else "HTTP/1.1 $code $message\r\n"
            val sb = StringBuilder(statusLine)
            upstreamResp.headers.forEach { (name, value) ->
                if (segmentOffset != null && (name.equals("Content-Type", true) ||
                    name.equals("Content-Length", true) || name.equals("Content-Range", true) ||
                    name.equals("Content-Encoding", true))) return@forEach
                if (!name.equals("Transfer-Encoding", ignoreCase = true) &&
                    !name.equals("Connection", ignoreCase = true)) {
                    sb.append("$name: $value\r\n")
                }
            }
            if (segmentOffset != null) {
                sb.append("Content-Type: video/mp2t\r\n")
                upstreamResp.body?.contentLength()?.takeIf { it >= segmentOffset }?.let {
                    sb.append("Content-Length: ${it - segmentOffset}\r\n")
                }
            }
            sb.append("Access-Control-Allow-Origin: *\r\n")
            sb.append("Access-Control-Allow-Headers: *\r\n")
            sb.append("Connection: close\r\n\r\n")
            out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
            out.flush()

            if (!method.equals("HEAD", ignoreCase = true)) {
                upstreamResp.body?.byteStream()?.use { input ->
                    if (segmentOffset != null) {
                        var remaining = segmentOffset.toLong()
                        while (remaining > 0) {
                            val skipped = input.skip(remaining)
                            if (skipped > 0) remaining -= skipped
                            else if (input.read() >= 0) remaining--
                            else throw java.io.IOException("Truncated wrapped HLS segment")
                        }
                    }
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        out.write(buffer, 0, bytesRead)
                    }
                    out.flush()
                }
            }
        }
        }
    }

    // Internal provider directive for the public player's encoded playlist format.
    // This is consumed locally and never sent to a media host or applied to segments.
    private const val PLAYLIST_XOR_HEADER = "X-Morrow-Playlist-Xor"

    private fun decodePlaylist(content: String, headers: Map<String, String>): String {
        val marker = headers.entries.firstOrNull { it.key.equals(PLAYLIST_XOR_HEADER, ignoreCase = true) }?.value
            ?: return content
        val key = try { java.util.Base64.getDecoder().decode(marker) }
            catch (_: IllegalArgumentException) { throw java.io.IOException("Invalid playlist configuration") }
        if (key.size != 32) throw java.io.IOException("Invalid playlist configuration")
        if (content.trimStart().startsWith("#EXTM3U")) return content
        val bytes = try { java.util.Base64.getDecoder().decode(content.filterNot { it.isWhitespace() }) }
            catch (_: IllegalArgumentException) { throw java.io.IOException("Invalid encoded playlist") }
        if (bytes.size > 2 * 1024 * 1024) throw java.io.IOException("Encoded playlist exceeds limit")
        for (i in bytes.indices) bytes[i] = (bytes[i].toInt() xor key[i % key.size].toInt()).toByte()
        val decoded = bytes.toString(StandardCharsets.UTF_8)
        if (!decoded.trimStart().startsWith("#EXTM3U")) throw java.io.IOException("Invalid decoded playlist")
        return decoded
    }

    private fun rewriteM3u8(
        content: String,
        baseUrl: String,
        headers: Map<String, String>,
    ): String {
        val lines = content.lines()
        val sb = StringBuilder()
        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> sb.append("\n")
                trimmed.startsWith("#") -> {
                    // Audio, subtitles, iframe variants, keys and init segments all carry URI attributes.
                    val rewritten = Regex("""\bURI=["']([^"']+)["']""").replace(trimmed) { mr ->
                        val resolved = resolveRelativeUrl(baseUrl, mr.groupValues[1])
                        if (resolved.startsWith("https://", true) || resolved.startsWith("http://", true)) {
                            """URI="${wrapUrl(resolved, headers)}""""
                        } else {
                            mr.value
                        }
                    }
                    sb.append(rewritten).append("\n")
                }
                else -> {
                    val resolved = resolveRelativeUrl(baseUrl, trimmed)
                    sb.append(wrapUrl(resolved, headers)).append("\n")
                }
            }
        }
        return sb.toString()
    }

    private fun isXorEncodedPlaylistPrefix(
        peekText: String,
        contentType: String,
        headers: Map<String, String>,
    ): Boolean {
        val marker = headers.entries.firstOrNull { it.key.equals(PLAYLIST_XOR_HEADER, ignoreCase = true) }?.value
            ?: return false
        if (contentType.startsWith("video/", ignoreCase = true) || contentType.startsWith("audio/", ignoreCase = true)) {
            return false
        }
        val key = try { java.util.Base64.getDecoder().decode(marker) } catch (_: IllegalArgumentException) { return false }
        if (key.size != 32) return false
        val b64Sample = peekText.filterNot { it.isWhitespace() }.take(12)
        if (b64Sample.length < 12) return false
        val sampleBytes = try { java.util.Base64.getDecoder().decode(b64Sample) } catch (_: IllegalArgumentException) { return false }
        if (sampleBytes.size < 7) return false
        for (i in 0 until 7) {
            sampleBytes[i] = (sampleBytes[i].toInt() xor key[i].toInt()).toByte()
        }
        return sampleBytes.copyOfRange(0, 7).toString(StandardCharsets.US_ASCII) == "#EXTM3U"
    }

    private fun registerDashSession(baseUrl: String, headers: Map<String, String>): String {
        val id = nextDashSessionId.getAndIncrement().toString()
        synchronized(dashSessions) {
            dashSessions[id] = DashSession(baseUrl = baseUrl, headers = headers)
        }
        return id
    }

    private fun rewriteMpd(
        content: String,
        baseUrl: String,
        headers: Map<String, String>,
    ): String {
        val port = start()
        if (port <= 0) return content
        val hasSegments = content.contains("<SegmentTemplate", ignoreCase = true) ||
            content.contains("<SegmentList", ignoreCase = true) ||
            content.contains("<SegmentURL", ignoreCase = true)
        var rewritten = Regex("""(<BaseURL(?:\s+[^>]*)?>)([^<]+)(</BaseURL>)""", RegexOption.IGNORE_CASE)
            .replace(content) { mr ->
                val raw = mr.groupValues[2].trim().replace("&amp;", "&")
                val resolved = resolveRelativeUrl(baseUrl, raw)
                val looksLikeSingleFile = !resolved.endsWith('/') && (
                    !hasSegments ||
                        Regex("""\.(?:mp4|m4v|m4a|m4s|webm|mkv)(?:$|\?)""", RegexOption.IGNORE_CASE).containsMatchIn(resolved)
                    )
                val proxied = if (looksLikeSingleFile) {
                    escapeXmlAttr(wrapUrl(resolved, headers))
                } else {
                    val sessionId = registerDashSession(resolved, headers)
                    "http://127.0.0.1:$port/dash/$sessionId/"
                }
                "${mr.groupValues[1]}$proxied${mr.groupValues[3]}"
            }
        if (!rewritten.contains("<BaseURL", ignoreCase = true)) {
            val sessionId = registerDashSession(baseUrl, headers)
            val mpdTag = Regex("""<MPD\b[^>]*>""", RegexOption.IGNORE_CASE).find(rewritten)
            if (mpdTag != null) {
                val replacement = if (mpdTag.value.endsWith("/>")) mpdTag.value
                else "${mpdTag.value}\n  <BaseURL>http://127.0.0.1:$port/dash/$sessionId/</BaseURL>"
                rewritten = rewritten.replaceRange(mpdTag.range, replacement)
            }
        }
        rewritten = Regex("""\b(media|initialization|sourceURL)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .replace(rewritten) { mr ->
                val attr = mr.groupValues[1]
                val rawVal = mr.groupValues[2].trim().replace("&amp;", "&")
                val absVal = when {
                    rawVal.startsWith("http://", ignoreCase = true) || rawVal.startsWith("https://", ignoreCase = true) -> rawVal
                    rawVal.startsWith("//") -> "https:$rawVal"
                    else -> return@replace mr.value
                }
                val proxied = if ('$' in absVal) {
                    val beforeDollar = absVal.substringBefore('$')
                    val prefix = if ('/' in beforeDollar) beforeDollar.substringBeforeLast('/') + "/" else baseUrl
                    val suffix = absVal.removePrefix(prefix)
                    val sessionId = registerDashSession(prefix, headers)
                    "http://127.0.0.1:$port/dash/$sessionId/$suffix"
                } else {
                    escapeXmlAttr(wrapUrl(absVal, headers))
                }
                """$attr="$proxied""""
            }
        return rewritten
    }

    private fun escapeXmlAttr(value: String): String = value.replace("&", "&amp;")

    private fun resolveRelativeUrl(baseUrl: String, rel: String): String {
        val trimmed = rel.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return try {
            inheritParentQuery(baseUrl, trimmed, URI(baseUrl).resolve(trimmed).toString())
        } catch (_: Throwable) {
            if (trimmed.startsWith("//")) return "https:$trimmed"
            val baseDir = baseUrl.substringBeforeLast("/") + "/"
            baseDir + trimmed.removePrefix("/")
        }
    }

    /**
     * Relative playlist/segment links without their own query inherit the parent
     * playlist's query (signed-token hosts such as the S5V player 403 otherwise).
     */
    private fun inheritParentQuery(baseUrl: String, rel: String, resolved: String): String {
        if (rel.contains('?') || rel.startsWith("http://", true) || rel.startsWith("https://", true)) return resolved
        // "t.m3u8" only marks the parent as a playlist; inheriting it would make every
        // media segment look like a playlist (no Range, body rewritten as text).
        val parentQuery = runCatching { URI(baseUrl).rawQuery }.getOrNull()
            ?.split("&")
            ?.filterNot { it.equals("t.m3u8", ignoreCase = true) }
            ?.joinToString("&")
            ?.takeIf { it.isNotBlank() } ?: return resolved
        if (resolved.contains('?')) return resolved
        return "$resolved?$parentQuery"
    }
}
