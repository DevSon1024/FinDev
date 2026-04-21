package com.exiahuang.filehub

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Method
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

class FileApiServer(port: Int, private val context: Context, lanEnabled: Boolean = false) : NanoHTTPD("0.0.0.0", port) {

    private val indexer = FileIndexer()
    val logs = mutableListOf<String>()
    private var theme: String = "dark"
    var lanEnabled: Boolean = lanEnabled
    var xlsxMaxMb: Int = 50
    var lanUser: String = ""
    var lanPass: String = ""
    var backgroundMediaPlayback: Boolean = true
    var useFileObserver: Boolean = true

    private var fileWatcher: FileWatcher? = null

    private fun restartWatcher() {
        fileWatcher?.stop()
        fileWatcher = null
        if (useFileObserver) {
            fileWatcher = FileWatcher(context, { indexer.indexedDirs }) {
                log("FileWatcher: change detected, rebuilding index")
                Thread { indexer.rebuild(null) }.start()
            }
            fileWatcher!!.start()
        }
    }

    private val allowedBaseDirs: Set<String> by lazy {
        indexer.indexedDirs.mapNotNull { dir ->
            try { File(dir).canonicalPath } catch (_: Exception) { null }
        }.toSet()
    }

    private fun isPathAllowed(path: String): Boolean {
        if (path.isBlank()) return false
        return try {
            val canonical = File(path).canonicalPath
            allowedBaseDirs.any { allowed -> canonical.startsWith(allowed) }
        } catch (_: Exception) { false }
    }

    // MIDI native playback via MediaPlayer
    private var midiPlayer: MediaPlayer? = null
    private var midiPath: String = ""

    private fun getRemoteIp(session: IHTTPSession): String {
        return try {
            val f = session.javaClass.getDeclaredField("remoteIp")
            f.isAccessible = true
            f.get(session) as? String ?: ""
        } catch (_: Exception) { "" }
    }

    private fun log(msg: String) {
        val entry = "[${java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())}] $msg"
        android.util.Log.d("FileHub", entry)
        synchronized(logs) { logs.add(entry); if (logs.size > 200) logs.removeAt(0) }
    }

    private fun logSensitive(msg: String, sensitiveData: String? = null) {
        val sanitized = if (sensitiveData != null && sensitiveData.isNotEmpty()) {
            msg.replace(sensitiveData, "***REDACTED***")
        } else {
            msg
        }
        log(sanitized)
    }

    fun triggerRebuildIfNeeded() {
        if (indexer.getStatus().getString("status") == "not_initialized") {
            log("triggerRebuildIfNeeded: starting rebuild")
            Thread {
                indexer.rebuild(null)
                restartWatcher()
            }.start()
        } else {
            log("triggerRebuildIfNeeded: skipped, status=${indexer.getStatus().getString("status")}")
        }
    }

    override fun stop() {
        fileWatcher?.stop()
        fileWatcher = null
        midiPlayer?.release()
        midiPlayer = null
        super.stop()
    }

    init {
        // Restore persisted settings
        val prefs = getPrefs()
        lanUser = prefs.getString("lanUser", "") ?: ""
        lanPass = prefs.getString("lanPass", "") ?: ""
        this.lanEnabled = prefs.getBoolean("lanEnabled", this.lanEnabled)
        this.backgroundMediaPlayback = prefs.getBoolean("backgroundMediaPlayback", true)
        this.useFileObserver = prefs.getBoolean("useFileObserver", true)

        val testDir = File("/storage/emulated/0")
        log("init: testDir exists=${testDir.exists()} canRead=${testDir.canRead()}")
        log("init: isExternalStorageManager=${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else "N/A (API<30)"}")
        // Log all network interfaces at startup
        try {
            java.net.NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { iface ->
                iface.inetAddresses.toList().forEach { addr ->
                    log("init: iface=${iface.name} addr=${addr.hostAddress} loopback=${addr.isLoopbackAddress}")
                }
            }
        } catch (e: Exception) { log("init: iface enum failed: ${e.message}") }
        if (testDir.exists() && testDir.canRead()) {
            log("init: starting immediate rebuild")
            Thread {
                indexer.rebuild(null)
                restartWatcher()
            }.start()
        } else {
            log("init: storage not readable, waiting for permission")
        }
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        val params = session.parameters

        val remoteIp = getRemoteIp(session)
        val isLocalhost = remoteIp.isEmpty() || remoteIp == "127.0.0.1" || remoteIp == "::1"

        log("serve: ${session.method} $uri from='$remoteIp' lanEnabled=$lanEnabled isLocalhost=$isLocalhost")

        if (!isLocalhost && !lanEnabled) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, "application/json",
                JSONObject().put("error", "LAN access disabled").toString())
        }

        // Basic Auth for LAN requests when credentials are configured
        if (!isLocalhost && lanUser.isNotEmpty()) {
            val auth = session.headers["authorization"] ?: ""
            val expected = "Basic " + android.util.Base64.encodeToString(
                "$lanUser:$lanPass".toByteArray(), android.util.Base64.NO_WRAP)
            if (auth != expected) {
                val r = newFixedLengthResponse(Response.Status.UNAUTHORIZED, "application/json",
                    JSONObject().put("error", "Unauthorized").toString())
                r.addHeader("WWW-Authenticate", "Basic realm=\"FileHub\"")
                return r
            }
        }

        return try { serveRequest(session, uri, params) } catch (e: Exception) {
            log("serve error: $uri -> ${e.message}")
            jsonResponse(JSONObject().put("error", e.message ?: "Internal error"), Response.Status.INTERNAL_ERROR)
        }
    }

    private fun serveRequest(session: IHTTPSession, uri: String, params: Map<String, List<String>>): Response {
        return when {
            uri == "/api/health" -> jsonResponse(JSONObject().put("ok", true))

            session.method == Method.OPTIONS -> {
                val r = newFixedLengthResponse(Response.Status.OK, "text/plain", "")
                r.addHeader("Access-Control-Allow-Origin", "*")
                r.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
                r.addHeader("Access-Control-Allow-Headers", "Content-Type")
                r
            }

            uri == "/api/lan-info" -> {
                val ip = if (lanEnabled) getLanIp() else "disabled"
                jsonResponse(JSONObject().put("ip", ip).put("port", listeningPort).put("lanEnabled", lanEnabled))
            }

            uri == "/api/search" -> {
                val query = params["query"]?.firstOrNull() ?: ""
                val type = params["searchType"]?.firstOrNull() ?: "string"
                val max = params["maxResults"]?.firstOrNull()?.toIntOrNull() ?: 100
                val searchInPath = params["searchInPath"]?.firstOrNull() == "true"
                val results = indexer.search(query, max, type, searchInPath)
                jsonResponse(results)
            }

            uri == "/api/status" -> jsonResponse(indexer.getStatus())

            uri == "/api/config" && session.method == Method.GET -> {
                jsonResponse(JSONObject().apply {
                    put("indexedDirectories", JSONArray(indexer.indexedDirs))
                    put("excludePatterns", JSONArray(indexer.excludePatterns))
                    put("theme", theme)
                    put("lanEnabled", lanEnabled)
                    put("useAdminMode", false)
                    put("address", "0.0.0.0:$listeningPort")
                    put("xlsxMaxMb", xlsxMaxMb)
                    put("servicePort", listeningPort)
                    put("lanUser", lanUser)
                    put("lanPassSet", lanPass.isNotEmpty())
                    put("backgroundMediaPlayback", backgroundMediaPlayback)
                    put("useFileObserver", useFileObserver)
                })
            }

            uri == "/api/config" && session.method == Method.POST -> {
                val body = JSONObject(readBody(session))
                val newDirs = body.optJSONArray("indexedDirectories")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: indexer.indexedDirs
                val newExclude = body.optJSONArray("excludePatterns")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: indexer.excludePatterns
                if (body.has("theme")) theme = body.getString("theme")
                if (body.has("lanUser")) lanUser = body.getString("lanUser")
                if (lanUser.isEmpty()) lanPass = ""
                else if (body.has("lanPass") && body.getString("lanPass").isNotEmpty()) lanPass = body.getString("lanPass")
                if (body.has("xlsxMaxMb")) xlsxMaxMb = body.getInt("xlsxMaxMb").coerceIn(1, 200)
                if (body.has("backgroundMediaPlayback")) backgroundMediaPlayback = body.getBoolean("backgroundMediaPlayback")
                val newUseFileObserver = if (body.has("useFileObserver")) body.getBoolean("useFileObserver") else useFileObserver

                // Persist LAN credentials
                val newLanEnabled = if (body.has("lanEnabled")) body.getBoolean("lanEnabled") else lanEnabled

                val dirsChanged = newDirs != indexer.indexedDirs
                val excludeChanged = newExclude != indexer.excludePatterns
                val lanChanged = newLanEnabled != lanEnabled
                val watcherChanged = newUseFileObserver != useFileObserver
                indexer.excludePatterns = newExclude
                lanEnabled = newLanEnabled
                useFileObserver = newUseFileObserver

                getPrefs().edit()
                    .putString("lanUser", lanUser)
                    .putString("lanPass", lanPass)
                    .putBoolean("lanEnabled", lanEnabled)
                    .putBoolean("backgroundMediaPlayback", backgroundMediaPlayback)
                    .putBoolean("useFileObserver", useFileObserver)
                    .apply()

                if (dirsChanged || excludeChanged) {
                    Thread { indexer.rebuild(newDirs) }.start()
                }
                if (watcherChanged || dirsChanged) restartWatcher()
                jsonResponse(JSONObject()
                    .put("success", true)
                    .put("indexing", dirsChanged || excludeChanged)
                    .put("lanChanged", lanChanged))
            }

            uri == "/api/rebuild" -> {
                val body = JSONObject(readBody(session))
                val dirs = body.optJSONArray("directories")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                }
                log("rebuild requested, dirs=$dirs")
                Thread { indexer.rebuild(dirs) }.start()
                jsonResponse(JSONObject().put("ok", true).put("indexing", true))
            }

            uri == "/api/debug" -> {
                val testDir = File("/storage/emulated/0")
                val lanIp = getLanIp()
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                val wifiConnected = (wifiManager?.connectionInfo?.networkId ?: -1) != -1
                val ifaceList = try {
                    java.net.NetworkInterface.getNetworkInterfaces()?.toList()
                        ?.flatMap { iface -> iface.inetAddresses.toList().map { "${iface.name}:${it.hostAddress}" } }
                        ?: emptyList()
                } catch (_: Exception) { emptyList() }
                // Test if server is reachable from itself on LAN IP
                val selfReachable = if (lanIp != "unknown") {
                    try {
                        val sock = java.net.Socket()
                        sock.connect(java.net.InetSocketAddress(lanIp, listeningPort), 500)
                        sock.close()
                        true
                    } catch (_: Exception) { false }
                } else false
                val info = JSONObject().apply {
                    put("androidSdk", Build.VERSION.SDK_INT)
                    put("isExternalStorageManager", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else true)
                    put("storageDirExists", testDir.exists())
                    put("storageDirCanRead", testDir.canRead())
                    put("indexStatus", indexer.getStatus())
                    put("lanEnabled", lanEnabled)
                    put("lanIp", lanIp)
                    put("listeningPort", listeningPort)
                    put("serverAlive", isAlive)
                    put("wifiConnected", wifiConnected)
                    put("networkInterfaces", JSONArray(ifaceList))
                    put("selfReachableOnLanIp", selfReachable)
                    put("lanUrl", if (lanIp != "unknown" && lanIp != "disabled") "http://$lanIp:$listeningPort" else "N/A")
                    put("logs", JSONArray(synchronized(logs) { logs.toList() }))
                }
                jsonResponse(info)
            }

            uri == "/api/preview" -> {
                val path = params["path"]?.firstOrNull()?.let {
                    try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
                } ?: return@serveRequest jsonResponse(JSONObject().put("success", false).put("error", "Missing path"), Response.Status.BAD_REQUEST)
                if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("success", false).put("error", "Access denied"), Response.Status.FORBIDDEN)
                jsonResponse(PreviewHelper.getPreview(path, xlsxMaxMb))
            }

            uri.startsWith("/api/midi/") -> {
                val action = uri.removePrefix("/api/midi/")
                when (action) {
                    "play" -> {
                        val path = params["path"]?.firstOrNull()
                            ?: return@serveRequest jsonResponse(JSONObject().put("error", "Missing path"), Response.Status.BAD_REQUEST)
                        if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("error", "Access denied"), Response.Status.FORBIDDEN)
                        try {
                            if (midiPath != path) {
                                midiPlayer?.release()
                                midiPlayer = MediaPlayer().apply {
                                    setDataSource(path)
                                    prepare()
                                }
                                midiPath = path
                            }
                            midiPlayer?.start()
                            jsonResponse(JSONObject().put("ok", true).put("playing", true))
                        } catch (e: Exception) {
                            jsonResponse(JSONObject().put("error", e.message ?: "Failed to play"), Response.Status.INTERNAL_ERROR)
                        }
                    }
                    "pause" -> {
                        midiPlayer?.pause()
                        jsonResponse(JSONObject().put("ok", true).put("playing", false))
                    }
                    "stop" -> {
                        midiPlayer?.stop()
                        midiPlayer?.release()
                        midiPlayer = null
                        midiPath = ""
                        jsonResponse(JSONObject().put("ok", true).put("playing", false))
                    }
                    "status" -> {
                        val playing = try { midiPlayer?.isPlaying == true } catch (_: Exception) { false }
                        val pos = try { midiPlayer?.currentPosition ?: 0 } catch (_: Exception) { 0 }
                        val dur = try { midiPlayer?.duration ?: 0 } catch (_: Exception) { 0 }
                        jsonResponse(JSONObject().put("playing", playing).put("position", pos).put("duration", dur).put("path", midiPath))
                    }
                    else -> jsonResponse(JSONObject().put("error", "Unknown action"), Response.Status.BAD_REQUEST)
                }
            }

            uri == "/api/file-stream" -> {
                val path = params["path"]?.firstOrNull()?.let {
                    try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
                } ?: return@serveRequest jsonResponse(JSONObject().put("error", "Missing path"), Response.Status.BAD_REQUEST)
                if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("error", "Access denied"), Response.Status.FORBIDDEN)
                val file = File(path)
                if (!file.exists() || !file.canRead()) return@serveRequest jsonResponse(JSONObject().put("error", "Not found or not readable"), Response.Status.NOT_FOUND)
                val ext = file.extension.lowercase()
                val mime = when (ext) {
                    "pdf" -> "application/pdf"
                    "svg" -> "image/svg+xml"
                    "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico" -> "image/$ext"
                    "doc" -> "application/msword"
                    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    "xls" -> "application/vnd.ms-excel"
                    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    "ppt" -> "application/vnd.ms-powerpoint"
                    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    "mp4", "mkv", "avi", "mov", "webm" -> "video/mp4"
                    "mp3", "aac", "m4a", "flac" -> "audio/mpeg"
                    "wav" -> "audio/wav"
                    "ogg" -> "audio/ogg"
                    "mid", "midi" -> "audio/midi"
                    "txt", "md", "htm", "html", "xml", "json", "js", "css" -> "text/$ext"
                    else -> "application/octet-stream"
                }
                try {
                    val resp = newChunkedResponse(Response.Status.OK, mime, FileInputStream(file))
                    resp.addHeader("Access-Control-Allow-Origin", "*")
                    resp
                } catch (e: Exception) {
                    jsonResponse(JSONObject().put("error", "Failed to stream file: ${e.message}"), Response.Status.INTERNAL_ERROR)
                }
            }

            uri == "/api/open-file" -> {
                val body = JSONObject(readBody(session))
                val path = body.optString("path")
                if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("success", false).put("error", "Access denied"), Response.Status.FORBIDDEN)
                openFile(path)
                jsonResponse(JSONObject().put("success", true))
            }

            uri == "/api/share-file" -> {
                val body = JSONObject(readBody(session))
                val path = body.optString("path")
                if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("success", false).put("error", "Access denied"), Response.Status.FORBIDDEN)
                shareFile(path)
                jsonResponse(JSONObject().put("success", true))
            }

            uri == "/api/file-info" -> {
                val path = params["path"]?.firstOrNull()?.let {
                    try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
                } ?: return@serveRequest jsonResponse(JSONObject().put("error", "Missing path"), Response.Status.BAD_REQUEST)
                if (!isPathAllowed(path)) return@serveRequest jsonResponse(JSONObject().put("error", "Access denied"), Response.Status.FORBIDDEN)
                val file = File(path)
                val info = JSONObject().apply {
                    put("size", file.length())
                    put("modified", file.lastModified())
                    put("created", file.lastModified())
                    put("accessed", file.lastModified())
                    put("isDirectory", file.isDirectory)
                    put("extension", ".${file.extension.lowercase()}")
                }
                jsonResponse(info)
            }

            else -> serveStatic(uri)
        }
    }

    private fun serveStatic(uri: String): Response {
        val path = if (uri == "/" || uri == "/index.html") "index.html" else uri.trimStart('/')
        return try {
            val bytes = context.assets.open("web/$path").use { it.readBytes() }
            val mime = when (path.substringAfterLast('.', "")) {
                "html" -> "text/html"
                "js", "mjs" -> "application/javascript"
                "css" -> "text/css"
                "json" -> "application/json"
                "png" -> "image/png"
                "svg" -> "image/svg+xml"
                else -> "application/octet-stream"
            }
            val r = newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
            // Hashed asset filenames (e.g. index-D9q2Xh_K.css) are immutable - cache forever
            if (path.matches(Regex(".*-[A-Za-z0-9_]{8,}\\.(css|js|mjs)$"))) {
                r.addHeader("Cache-Control", "public, max-age=31536000, immutable")
            } else {
                r.addHeader("Cache-Control", "public, max-age=3600")
            }
            r
        } catch (e: Exception) {
            // SPA fallback
            try {
                val bytes = context.assets.open("web/index.html").use { it.readBytes() }
                val r = newFixedLengthResponse(Response.Status.OK, "text/html", bytes.inputStream(), bytes.size.toLong())
                r.addHeader("Cache-Control", "no-cache")
                r
            } catch (e2: Exception) {
                newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
            }
        }
    }

    private fun getFileProviderUri(file: File): Uri =
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun openFile(path: String) {
        val file = File(path)
        val uri = try {
            getFileProviderUri(file)
        } catch (e: Exception) {
            log("openFile: FileProvider failed: ${e.message}")
            return
        }
        val mime = getMimeForFile(file)
        log("openFile: mime=$mime")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            log("openFile: startActivity failed: ${e.message}, trying chooser")
            try {
                context.startActivity(Intent.createChooser(intent, file.name).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (e2: Exception) {
                log("openFile: chooser also failed: ${e2.message}")
            }
        }
    }

    private fun shareFile(path: String) {
        try {
            val file = File(path)
            val uri = getFileProviderUri(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = getMimeForFile(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {}
    }

    private fun getMimeForFile(file: File): String {
        val ext = file.extension.lowercase()
        // Try system MimeTypeMap first (covers hundreds of types)
        val systemMime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (!systemMime.isNullOrEmpty()) return systemMime
        // Fallback for common types not always in MimeTypeMap
        return when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "md" -> "text/markdown"
            "kt", "kts" -> "text/plain"
            "ts", "tsx", "jsx" -> "text/plain"
            "yaml", "yml" -> "text/plain"
            "toml", "ini", "cfg" -> "text/plain"
            else -> "*/*"
        }
    }

    private fun getLanIp(): String {
        return try {
            // Try WifiManager first (most reliable on Android)
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            val wifiIp = wifiManager?.connectionInfo?.ipAddress
            if (wifiIp != null && wifiIp != 0) {
                return android.text.format.Formatter.formatIpAddress(wifiIp)
            }
            // Fallback: enumerate network interfaces
            java.net.NetworkInterface.getNetworkInterfaces()?.toList()
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
                ?.hostAddress ?: "unknown"
        } catch (_: Exception) { "unknown" }
    }

    private fun getPrefs() = try {
        val masterKey = androidx.security.crypto.MasterKey.Builder(context)
            .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
            .build()
        androidx.security.crypto.EncryptedSharedPreferences.create(
            context, "filehub_secure",
            masterKey,
            androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        context.getSharedPreferences("filehub", android.content.Context.MODE_PRIVATE)
    }

    private fun readBody(session: IHTTPSession): String {
        // Try content-length first
        val contentLength = session.headers["content-length"]?.toIntOrNull()
            ?: session.headers["Content-Length"]?.toIntOrNull()
        if (contentLength != null && contentLength > 0) {
            val buf = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = session.inputStream.read(buf, read, contentLength - read)
                if (n < 0) break
                read += n
            }
            val result = String(buf, 0, read, Charsets.UTF_8)
            log("readBody: contentLength=$contentLength read=$read")
            return result
        }
        // Fallback: use NanoHTTPD parseBody (re-encode from ISO-8859-1 to UTF-8)
        val map = mutableMapOf<String, String>()
        try {
            session.parseBody(map)
            val raw = map["postData"] ?: "{}"
            val result = String(raw.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
            log("readBody: fallback parseBody success")
            return result
        } catch (e: Exception) {
            log("readBody: parseBody failed: ${e.message}")
            return "{}"
        }
    }

    private fun jsonResponse(obj: JSONObject, status: Response.Status = Response.Status.OK): Response {
        val r = newFixedLengthResponse(status, "application/json", obj.toString())
        r.addHeader("Access-Control-Allow-Origin", "*")
        return r
    }
}
