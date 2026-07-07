package com.example.filedrop.server

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.plugins.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.Collections

/**
 * A local HTTP server using Ktor CIO to share one or more files over the local network.
 * Optimized for high-speed local transfers with a 128KB buffer.
 */
class FileServer(private val context: Context) {

    private var server: ApplicationEngine? = null
    private val currentFileUris = Collections.synchronizedList(mutableListOf<Uri>())
    private val currentFileNames = Collections.synchronizedList(mutableListOf<String>())
    private var downloadName: String = "file"
    private var lastUpdateTimestamp = System.currentTimeMillis()
    private var currentTimerValue: String? = null
    private var currentMode: SendingMode = SendingMode.ZIP
    
    private val _connectionCount = MutableStateFlow(0)
    val connectionCount: StateFlow<Int> = _connectionCount.asStateFlow()

    private val _transferSpeed = MutableStateFlow("0 B/s")
    val transferSpeed: StateFlow<String> = _transferSpeed.asStateFlow()

    private val _transferProgress = MutableStateFlow(0f)
    val transferProgress: StateFlow<Float> = _transferProgress.asStateFlow()

    private val _totalBytesSentFlow = MutableStateFlow(0L)
    val totalBytesSentFlow: StateFlow<Long> = _totalBytesSentFlow.asStateFlow()

    private val _connectedDevices = MutableStateFlow<Set<String>>(emptySet())
    val connectedDevices: StateFlow<Set<String>> = _connectedDevices.asStateFlow()

    enum class DownloadStatus { STARTING, DOWNLOADING, COMPLETED, CANCELED }

    data class DownloadInfo(
        val fileName: String,
        val totalBytes: Long,
        val bytesSent: Long = 0L,
        val progress: Float = 0f,
        val status: DownloadStatus = DownloadStatus.STARTING
    )

    data class DeviceInfo(
        val ip: String,
        val name: String,
        val totalProgress: Float = 0f,
        val downloads: Map<String, DownloadInfo> = emptyMap(),
        val lastActive: Long = System.currentTimeMillis()
    )

    private val _deviceInfoList = MutableStateFlow<List<DeviceInfo>>(emptyList())
    val deviceInfoList: StateFlow<List<DeviceInfo>> = _deviceInfoList.asStateFlow()

    private val _hotspotInfo = MutableStateFlow<HotspotInfo?>(null)
    val hotspotInfo: StateFlow<HotspotInfo?> = _hotspotInfo.asStateFlow()
    
    private val deviceStats = ConcurrentHashMap<String, DeviceInfo>()

    private var totalSizeBytes = 0L
    private var totalBytesSent = 0L
    private var totalBytesSharedInLastSecond = 0L
    private var lastSpeedUpdate = 0L

    private val hotspotManager = HotspotManager(context)

    data class HotspotInfo(val ssid: String, val password: String)

    suspend fun start(fileUris: List<Uri>, fileNames: List<String>, mode: SendingMode = SendingMode.ZIP, pin: String? = null, useHotspot: Boolean = false, customName: String? = null): String? {
        stop() 

        if (useHotspot) {
            val credentials = hotspotManager.startHotspot()
            if (credentials == null) {
                Log.e("FileServer", "Failed to start hotspot or timed out")
            } else {
                _hotspotInfo.value = HotspotInfo(credentials.ssid, credentials.password)
                // Give the system a moment to assign an IP to the interface
                delay(1500)
            }
        }

        currentFileUris.clear()
        currentFileUris.addAll(fileUris)
        currentFileNames.clear()
        currentFileNames.addAll(fileNames)
        downloadName = customName ?: if (fileUris.size == 1) fileNames[0] else "EliteDrop_Files.zip"
        lastUpdateTimestamp = System.currentTimeMillis()
        currentMode = mode
        
        // Calculate total size for progress tracking
        totalSizeBytes = fileUris.sumOf { uri ->
            getFileSizeFromUri(uri)
        }
        totalBytesSent = 0L
        _transferProgress.value = 0f

        return try {
            var ip: String? = null
            // Retry finding IP address more times if using hotspot, and give it more time to settle
            repeat(if (useHotspot) 10 else 3) {
                ip = getLocalIpAddress()
                if (ip != null) return@repeat
                delay(1000)
            }

            if (ip == null) {
                Log.e("FileServer", "Could not find local IP address")
                return null
            }

            // Bind to 0.0.0.0 to listen on all interfaces
            val engine = embeddedServer(CIO, port = PORT, host = "0.0.0.0") {
                routing {
                    get("/") {
                        trackConnection(call)
                        val userPin = call.parameters["pin"]
                        if (pin != null && userPin != pin) {
                            showPinDialog(call, userPin != null)
                            return@get
                        }

                        if (currentFileUris.size == 1 && currentMode != SendingMode.WEBSITE) {
                            showAutoDownloadHtml(call, pin)
                        } else {
                            showWebPortalHtml(call, pin)
                        }
                    }

                    get("/heartbeat") {
                        trackConnection(call)
                        val json = "{\"version\": \"$lastUpdateTimestamp\", \"timer\": \"${currentTimerValue ?: ""}\"}"
                        call.respondText(json, ContentType.Application.Json)
                    }

                    get("/thumb/{index}") {
                        val index = call.parameters["index"]?.toIntOrNull()
                        if (index != null && index in currentFileUris.indices) {
                            serveThumbnail(call, currentFileUris[index])
                        } else {
                            call.respond(HttpStatusCode.NotFound)
                        }
                    }

                    get("/download") {
                        trackConnection(call)
                        val userPin = call.parameters["pin"]
                        if (pin != null && userPin != pin) return@get call.respond(HttpStatusCode.Unauthorized, "Invalid PIN")
                        
                        if (currentFileUris.isEmpty()) return@get call.respond(HttpStatusCode.NotFound)
                        
                        val host = call.request.origin.remoteHost
                        if (currentFileUris.size == 1) {
                            serveFile(call, 0, host)
                        } else {
                            serveZip(call, host)
                        }
                    }

                    get("/file/{index}") {
                        trackConnection(call)
                        val userPin = call.parameters["pin"]
                        if (pin != null && userPin != pin) return@get call.respond(HttpStatusCode.Unauthorized, "Invalid PIN")
                        val index = call.parameters["index"]?.toIntOrNull()
                        val host = call.request.origin.remoteHost
                        if (index != null && index in currentFileUris.indices) serveFile(call, index, host) else call.respond(HttpStatusCode.NotFound)
                    }
                }
            }
            server = engine
            engine.start(wait = false)
            
            Log.d("FileServer", "Server started on IP: $ip")
            
            if (mode == SendingMode.ZIP && currentFileUris.size > 1) "http://$ip:$PORT/download" 
            else "http://$ip:$PORT/"
        } catch (e: Exception) { 
            Log.e("FileServer", "Failed to start server", e)
            null 
        }
    }

    private suspend fun showPinDialog(call: ApplicationCall, isError: Boolean) {
        val pinHtml = """
            <!DOCTYPE html><html><head>
            <meta name='viewport' content='width=device-width, initial-scale=1.0'>
            <style>
                body { font-family: sans-serif; background: #0A0A0A; color: white; display: flex; justify-content: center; align-items: center; height: 100vh; margin: 0; }
                .box { background: #1A1A1A; padding: 40px; border-radius: 32px; text-align: center; border: 2px solid #008080; width: 90%; max-width: 400px; box-shadow: 0 20px 50px rgba(0,0,0,0.5); }
                .security-tip { background: rgba(255, 165, 0, 0.1); border: 1px solid rgba(255, 165, 0, 0.3); color: #FFA500; padding: 12px; border-radius: 12px; font-size: 13px; margin-bottom: 25px; text-align: left; line-height: 1.4; }
                h1 { color: #008080; font-weight: 800; margin-bottom: 10px; }
                p { color: #888; margin-bottom: 30px; }
                input { background: #252525; border: 2px solid #333; color: white; padding: 15px; border-radius: 12px; font-size: 24px; width: 100%; text-align: center; margin-bottom: 25px; box-sizing: border-box; letter-spacing: 10px; }
                input:focus { border-color: #008080; outline: none; }
                button { background: #008080; color: white; border: none; padding: 15px 30px; border-radius: 12px; font-weight: bold; cursor: pointer; width: 100%; font-size: 16px; transition: transform 0.2s; }
                button:active { transform: scale(0.98); }
                .error { color: #FF5252; margin-top: 15px; font-weight: bold; }
            </style></head><body>
            <div class='box'>
                <div class='security-tip'>
                    <b>Note:</b> Since this is a direct offline transfer, your browser might show a "security" warning. It is 100% safe to click <b>Keep</b> or <b>Allow</b>.
                </div>
                <h1>Secure Access</h1>
                <p>Enter the 4-digit PIN shown on the sender device</p>
                <form action='/' method='get'>
                    <input type='password' name='pin' maxlength='4' pattern='\d*' inputmode='numeric' autofocus placeholder='****'><br>
                    <button type='submit'>Unlock & Download</button>
                    ${if (isError) "<p class='error'>Incorrect PIN. Try again.</p>" else ""}
                </form>
            </div>
            </body></html>
        """.trimIndent()
        call.respondText(pinHtml, ContentType.Text.Html)
    }

    private suspend fun showAutoDownloadHtml(call: ApplicationCall, pin: String?) {
        val html = """
            <!DOCTYPE html><html><head>
            <meta name='viewport' content='width=device-width, initial-scale=1.0'>
            <style>
                body { font-family: sans-serif; background: #0A0A0A; color: white; display: flex; justify-content: center; align-items: center; height: 100vh; margin: 0; text-align: center; }
                .loader { border: 6px solid #1A1A1A; border-top: 6px solid #008080; border-radius: 50%; width: 60px; height: 60px; animation: spin 1s cubic-bezier(0.68, -0.55, 0.265, 1.55) infinite; margin: 30px auto; }
                .security-tip { background: rgba(255, 165, 0, 0.1); border: 1px solid rgba(255, 165, 0, 0.3); color: #FFA500; padding: 12px; border-radius: 12px; font-size: 13px; margin: 20px auto; max-width: 300px; text-align: left; line-height: 1.4; }
                @keyframes spin { 0% { transform: rotate(0deg); } 100% { transform: rotate(360deg); } }
                h1 { color: #008080; font-weight: 800; }
                p { color: #888; }
                a { color: #008080; text-decoration: none; font-weight: bold; border-bottom: 2px solid transparent; }
                a:hover { border-bottom-color: #008080; }
            </style>
            <script>setTimeout(function() { window.location.href='/download?pin=${pin ?: ""}'; }, 1500); setInterval(() => { fetch('/heartbeat'); }, 5000);</script>
            </head><body><div>
                <h1>Elite Drop</h1>
                <div class='loader'></div>
                <div class='security-tip'>
                    <b>Tip:</b> If your browser flags this download, it's just because it's a direct local transfer. It is safe to click <b>Keep</b>.
                </div>
                <p>Syncing data at high speed...</p>
                <p>If the download doesn't start, <a href='/download?pin=${pin ?: ""}'>click here</a>.</p>
            </div></body></html>
        """.trimIndent()
        call.respondText(html, ContentType.Text.Html)
    }

    private suspend fun showWebPortalHtml(call: ApplicationCall, pin: String?) {
        val html = buildString {
            append("<!DOCTYPE html><html><head>")
            append("<meta name='viewport' content='width=device-width, initial-scale=1.0'>")
            append("<style>")
            append("body { font-family: sans-serif; background: #0A0A0A; color: white; padding: 20px; margin: 0; }")
            append(".container { max-width: 1000px; margin: auto; }")
            append("h1 { color: #008080; text-align: center; margin: 40px 0; font-size: 2.5rem; font-weight: 800; }")
            append(".download-all-btn { background: #008080; color: white; border: none; padding: 15px 30px; border-radius: 12px; font-size: 16px; font-weight: bold; cursor: pointer; display: block; margin: 0 auto 40px; transition: all 0.2s; box-shadow: 0 10px 20px rgba(0,128,128,0.2); }")
            append(".download-all-btn:hover { transform: translateY(-2px); box-shadow: 0 15px 25px rgba(0,128,128,0.3); }")
            append(".grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 20px; margin-bottom: 30px; }")
            append(".card { background: #1A1A1A; border-radius: 20px; overflow: hidden; border: 1px solid #252525; transition: border-color 0.2s; }")
            append(".card:hover { border-color: #008080; }")
            append(".thumb { width: 100%; aspect-ratio: 16/10; background: #050505; cursor: pointer; position: relative; display: flex; align-items: center; justify-content: center; }")
            append(".thumb img { width: 100%; height: 100%; object-fit: cover; }")
            append(".play-overlay { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; background: rgba(0,0,0,0.3); font-size: 40px; }")
            append(".card-info { padding: 15px; }")
            append(".card-name { font-size: 14px; margin-bottom: 15px; display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #888; }")
            append(".dl-btn { background: #252525; color: white; text-decoration: none; padding: 12px; border-radius: 10px; font-size: 14px; font-weight: bold; display: block; text-align: center; transition: all 0.2s; border: 1px solid #333; }")
            append(".dl-btn:hover { background: #008080; border-color: #008080; }")
            append(".list { display: flex; flex-direction: column; gap: 12px; }")
            append(".item { background: #1A1A1A; padding: 16px; border-radius: 16px; display: flex; align-items: center; border: 1px solid #252525; }")
            append(".item-icon { width: 50px; height: 50px; background: #0A0A0A; border-radius: 12px; display: flex; align-items: center; justify-content: center; margin-right: 20px; font-size: 26px; }")
            append(".item-name { flex: 1; font-size: 16px; color: #eee; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }")
            append(".item-dl { background: transparent; color: #008080; text-decoration: none; padding: 10px 20px; border-radius: 10px; font-size: 14px; font-weight: bold; border: 1px solid #008080; transition: all 0.2s; }")
            append(".item-dl:hover { background: #008080; color: white; }")
            append(".modal { display: none; position: fixed; z-index: 1000; inset: 0; background: rgba(0,0,0,0.98); align-items: center; justify-content: center; }")
            append(".modal-content { max-width: 95%; max-height: 90vh; border-radius: 12px; }")
            append(".close { position: absolute; top: 20px; right: 30px; color: white; font-size: 40px; cursor: pointer; }")
            append(".security-tip { background: rgba(255, 165, 0, 0.1); border: 1px solid rgba(255, 165, 0, 0.3); color: #FFA500; padding: 16px; border-radius: 16px; font-size: 14px; margin-bottom: 30px; line-height: 1.5; border-left: 4px solid #FFA500; }")
            append(".update-banner { display: none; position: fixed; top: 20px; left: 50%; transform: translateX(-50%); background: #008080; color: white; padding: 12px 24px; border-radius: 50px; font-weight: bold; box-shadow: 0 10px 30px rgba(0,0,0,0.5); z-index: 2000; cursor: pointer; animation: slideDown 0.5s cubic-bezier(0.68, -0.55, 0.265, 1.55); }")
            append(".timer-banner { display: none; position: fixed; bottom: 20px; right: 20px; background: rgba(255, 82, 82, 0.9); color: white; padding: 10px 20px; border-radius: 12px; font-weight: bold; font-family: monospace; font-size: 16px; box-shadow: 0 8px 20px rgba(0,0,0,0.3); z-index: 1000; border: 1px solid rgba(255,255,255,0.2); }")
            append(".session-ended { display: none; position: fixed; inset: 0; background: #0A0A0A; color: white; z-index: 3000; flex-direction: column; align-items: center; justify-content: center; text-align: center; padding: 20px; }")
            append(".session-ended h1 { color: #FF5252; margin-bottom: 10px; }")
            append("@keyframes slideDown { from { top: -100px; } to { top: 20px; } }")
            append("</style>")
            append("</head><body><div class='container'>")
            append("<div id='endScreen' class='session-ended'><h1>Session Ended</h1><p>The sender has closed this transfer session.</p></div>")
            append("<div id='updateBanner' class='update-banner' onclick='location.reload()'>New files added! Refresh to see them.</div>")
            append("<div id='timerBanner' class='timer-banner'>Auto-stop: 00:00</div>")
            append("<h1>Elite Drop</h1>")
            append("<div class='security-tip'>")
            append("<b>Safe Transfer:</b> Your browser may flag these downloads because they are coming directly from a local device. This is normal for high-speed offline sharing. It is safe to click <b>Keep</b> or <b>Continue</b>.")
            append("</div>")
            append("<button class='download-all-btn' onclick='downloadAll()'>Download All Files</button>")
            
            val mediaIdx = mutableListOf<Int>()
            val otherIdx = mutableListOf<Int>()
            synchronized(currentFileUris) {
                currentFileUris.forEachIndexed { i, uri ->
                    val mime = this@FileServer.context.contentResolver.getType(uri) ?: ""
                    if (mime.startsWith("image/") || mime.startsWith("video/")) mediaIdx.add(i) else otherIdx.add(i)
                }
            }
            
            if (mediaIdx.isNotEmpty()) {
                append("<div class='grid'>")
                mediaIdx.forEach { i ->
                    val mime = this@FileServer.context.contentResolver.getType(currentFileUris[i]) ?: ""
                    append("<div class='card' onclick=\"openMedia($i, '$mime')\">")
                    append("<div class='thumb'>")
                    append("<img src='/thumb/$i' onerror=\"this.style.opacity='0'\">")
                    if (mime.startsWith("video/")) append("<div class='play-overlay'>▶</div>")
                    append("</div>")
                    append("<div class='card-info'><span class='card-name'>${currentFileNames[i]}</span>")
                    append("<a href='/file/$i?pin=${pin ?: ""}' class='dl-btn' onclick='event.stopPropagation()'>Download</a>")
                    append("</div></div>")
                }
                append("</div>")
            }
            
            if (otherIdx.isNotEmpty()) {
                append("<div class='list'>")
                otherIdx.forEach { i ->
                    val name = currentFileNames[i]
                    val icon = when {
                        name.endsWith(".apk", true) -> "📱"
                        name.endsWith(".mp3", true) || name.endsWith(".wav", true) -> "🎵"
                        name.endsWith(".pdf", true) -> "📄"
                        else -> "📁"
                    }
                    append("<div class='item'>")
                    append("<div class='item-icon'>$icon</div>")
                    append("<div class='item-name'>$name</div>")
                    append("<a href='/file/$i?pin=${pin ?: ""}' class='item-dl'>Download</a>")
                    append("</div>")
                }
                append("</div>")
            }
            
            append("</div>")
            append("<div id='modal' class='modal' onclick='closeModal()'><span class='close'>&times;</span><div id='mBody' onclick='event.stopPropagation()'></div></div>")
            append("<script>")
            append("function downloadAll() { const links = document.querySelectorAll('.dl-btn, .item-dl'); links.forEach((link, index) => { setTimeout(() => { const a = document.createElement('a'); a.href = link.href; a.download = ''; document.body.appendChild(a); a.click(); document.body.removeChild(a); }, index * 500); }); }")
            append("function openMedia(i, mime) { const b = document.getElementById('mBody'); b.innerHTML = ''; if (mime.startsWith('video/')) b.innerHTML = '<video controls autoplay src=\"/file/'+i+'?pin=${pin ?: ""}\" class=\"modal-content\"></video>'; else b.innerHTML = '<img src=\"/file/'+i+'?pin=${pin ?: ""}\" class=\"modal-content\">'; document.getElementById('modal').style.display = 'flex'; }")
            append("function closeModal() { document.getElementById('modal').style.display = 'none'; document.getElementById('mBody').innerHTML = ''; }")
            append("let currentVer = '$lastUpdateTimestamp';")
            append("function checkUpdates() { fetch('/heartbeat').then(r => r.json()).then(data => {")
            append("  if(data.version !== currentVer) document.getElementById('updateBanner').style.display = 'block';")
            append("  const tb = document.getElementById('timerBanner');")
            append("  if(data.timer) { tb.innerText = 'Auto-stop: ' + data.timer; tb.style.display = 'block'; }")
            append("  else { tb.style.display = 'none'; }")
            append("}).catch(err => {")
            append("  document.getElementById('endScreen').style.display = 'flex';")
            append("}); }")
            append("document.addEventListener('keydown', (e) => { if(e.key === 'Escape') closeModal(); }); setInterval(checkUpdates, 1000);")
            append("</script></body></html>")
        }
        call.respondText(html, ContentType.Text.Html)
    }

    private suspend fun serveThumbnail(call: ApplicationCall, uri: Uri) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bitmap = context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
                call.respondBytes(out.toByteArray(), ContentType.Image.JPEG)
            } else {
                call.respond(HttpStatusCode.NotImplemented)
            }
        } catch (e: Exception) {
            call.respond(HttpStatusCode.NotFound)
        }
    }

    private suspend fun serveZip(call: ApplicationCall, host: String) {
        call.response.header(HttpHeaders.ContentDisposition, ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, downloadName).toString())
        call.respondOutputStream(ContentType.Application.Zip) {
            ZipOutputStream(this).use { zipOut ->
                synchronized(currentFileUris) {
                    currentFileUris.forEachIndexed { i, uri ->
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            zipOut.putNextEntry(ZipEntry(currentFileNames[i]))
                            runBlocking {
                                trackTransfer(host, downloadName, input, zipOut)
                            }
                            zipOut.closeEntry()
                        }
                    }
                }
            }
        }
    }

    private suspend fun serveFile(call: ApplicationCall, index: Int, host: String) {
        val (uri, name) = synchronized(currentFileUris) {
            if (index in currentFileUris.indices) {
                currentFileUris[index] to currentFileNames[index]
            } else null
        } ?: return call.respond(HttpStatusCode.NotFound)

        val inputStream = context.contentResolver.openInputStream(uri) ?: return call.respond(HttpStatusCode.InternalServerError)
        val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
        
        call.response.header(HttpHeaders.ContentDisposition, ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name).toString())
        call.response.header("X-Content-Type-Options", "nosniff")
        call.respondOutputStream(ContentType.parse(mimeType)) { 
            inputStream.use { trackTransfer(host, name, it, this) }
        }
    }

    private fun trackConnection(call: ApplicationCall) {
        val host = call.request.origin.remoteHost
        val ua = call.request.headers["User-Agent"] ?: "Unknown Device"
        val deviceName = when {
            ua.contains("Android") -> "Android Phone"
            ua.contains("iPhone") || ua.contains("iPad") -> "iOS Device"
            ua.contains("Windows") -> "Windows PC"
            ua.contains("Macintosh") -> "macOS PC"
            ua.contains("Linux") -> "Linux PC"
            else -> "Remote Device"
        }
        
        val existing = deviceStats[host]
        if (existing == null) {
            deviceStats[host] = DeviceInfo(ip = host, name = deviceName, lastActive = System.currentTimeMillis())
        } else {
            deviceStats[host] = existing.copy(lastActive = System.currentTimeMillis())
        }
        updateConnectionCount()
    }

    private fun updateConnectionCount() {
        val now = System.currentTimeMillis()
        deviceStats.entries.removeIf { now - it.value.lastActive > 20000 }
        _connectionCount.value = deviceStats.size
        _connectedDevices.value = deviceStats.values.map { it.name }.toSet()
        _deviceInfoList.value = deviceStats.values.toList()
    }

    private suspend fun trackTransfer(host: String, fileName: String, input: InputStream, output: java.io.OutputStream) {
        val buffer = ByteArray(BUFFER_SIZE)
        var bytesRead: Int
        
        var fileTotalSize = 0L
        try {
            val idx = synchronized(currentFileNames) { currentFileNames.indexOf(fileName) }
            if (idx != -1) {
                val uri = synchronized(currentFileUris) { currentFileUris[idx] }
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use {
                    if (it.moveToFirst()) fileTotalSize = it.getLong(0)
                }
            } else if (fileName == downloadName) {
                fileTotalSize = totalSizeBytes
            }
        } catch (e: Exception) {}

        updateDownloadState(host, fileName, DownloadStatus.DOWNLOADING, 0L, fileTotalSize)

        try {
            while (input.read(buffer).also { bytesRead = it } != -1) {
                output.write(buffer, 0, bytesRead)
                totalBytesSharedInLastSecond += bytesRead
                totalBytesSent += bytesRead
                
                val currentDevice = deviceStats[host]
                if (currentDevice != null) {
                    val currentFile = currentDevice.downloads[fileName]
                    val newBytesSent = (currentFile?.bytesSent ?: 0L) + bytesRead
                    updateDownloadState(host, fileName, DownloadStatus.DOWNLOADING, newBytesSent, fileTotalSize)
                }
                
                updateSpeedAndProgress()
            }
            updateDownloadState(host, fileName, DownloadStatus.COMPLETED, fileTotalSize, fileTotalSize)
        } catch (e: java.io.IOException) {
            updateDownloadState(host, fileName, DownloadStatus.CANCELED, -1L, fileTotalSize)
        } finally {
            updateSpeedAndProgress()
        }
    }

    private fun updateDownloadState(host: String, fileName: String, status: DownloadStatus, bytesSent: Long, total: Long) {
        val current = deviceStats[host] ?: return
        val downloads = current.downloads.toMutableMap()
        
        val existing = downloads[fileName]
        val actualBytesSent = if (bytesSent == -1L) existing?.bytesSent ?: 0L else bytesSent
        
        downloads[fileName] = DownloadInfo(
            fileName = fileName,
            totalBytes = total,
            bytesSent = actualBytesSent,
            progress = if (total > 0) (actualBytesSent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f,
            status = status
        )
        
        val sumBytes = downloads.values.sumOf { it.bytesSent }
        val sumTotal = downloads.values.sumOf { it.totalBytes }
        val totalProgress = if (sumTotal > 0) (sumBytes.toFloat() / sumTotal.toFloat()).coerceIn(0f, 1f) else 0f
        
        deviceStats[host] = current.copy(
            downloads = downloads,
            totalProgress = totalProgress,
            lastActive = System.currentTimeMillis()
        )
    }

    private fun updateSpeedAndProgress() {
        val now = System.currentTimeMillis()
        if (now - lastSpeedUpdate >= 1000) {
            _transferSpeed.value = formatSpeed(totalBytesSharedInLastSecond)
            totalBytesSharedInLastSecond = 0
            lastSpeedUpdate = now
            
            _totalBytesSentFlow.value = totalBytesSent
            
            if (totalSizeBytes > 0) {
                val progress = totalBytesSent.toFloat() / totalSizeBytes.toFloat()
                _transferProgress.value = progress.coerceIn(0f, 1f)
            }

            _deviceInfoList.value = deviceStats.values.toList()
        }
    }

    fun addFiles(uris: List<Uri>, names: List<String>) {
        uris.forEachIndexed { index, uri ->
            if (!currentFileUris.contains(uri)) {
                currentFileUris.add(uri)
                currentFileNames.add(names[index])
                totalSizeBytes += getFileSizeFromUri(uri)
            }
        }
        if (currentFileUris.size > 1) {
            currentMode = SendingMode.WEBSITE
        }
        lastUpdateTimestamp = System.currentTimeMillis()
    }

    fun setTimer(value: String?) {
        currentTimerValue = value
    }

    private fun getFileSizeFromUri(uri: Uri): Long {
        var size = 0L
        try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (sizeIndex != -1) size = cursor.getLong(sizeIndex)
                }
            }
        } catch (e: Exception) {
            Log.e("FileServer", "Error getting file size", e)
        }
        return size
    }

    private fun formatSpeed(bytes: Long): String = when {
        bytes <= 0 -> "0 B/s"
        bytes < 1024 -> "$bytes B/s"
        bytes < 1048576 -> "%.1f KB/s".format(bytes / 1024.0)
        else -> "%.1f MB/s".format(bytes / 1048576.0)
    }

    fun stop() {
        server?.stop(500, 1000)
        server = null
        currentFileUris.clear()
        currentFileNames.clear()
        deviceStats.clear()
        _connectionCount.value = 0
        _transferSpeed.value = "0 B/s"
        _transferProgress.value = 0f
        _totalBytesSentFlow.value = 0L
        totalBytesSent = 0
        totalSizeBytes = 0
        _connectedDevices.value = emptySet()
        _deviceInfoList.value = emptyList()
        
        hotspotManager.stopHotspot()
        _hotspotInfo.value = null
    }

    private fun getLocalIpAddress(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            val allAddresses = mutableListOf<Pair<String, String>>()

            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        allAddresses.add(intf.name to host)
                    }
                }
            }

            val commonHotspotIps = setOf(
                "192.168.43.1", "192.168.44.1", "192.168.45.1", 
                "192.168.47.1", "192.168.48.1", "192.168.49.1", "192.168.50.1"
            )
            allAddresses.find { it.second in commonHotspotIps }?.let { return it.second }

            val hotspotKeywords = listOf("ap", "softap", "wlan1", "p2p", "swlan", "wigig")
            allAddresses.find { addr -> 
                hotspotKeywords.any { keyword -> addr.first.contains(keyword, ignoreCase = true) } 
            }?.let { return it.second }

            allAddresses.find { it.first.contains("wlan0", ignoreCase = true) }?.let { return it.second }

            allAddresses.find { addr ->
                addr.second.startsWith("192.168.") || 
                addr.second.startsWith("10.") || 
                addr.second.startsWith("172.")
            }?.let { return it.second }

            return allAddresses.firstOrNull()?.second
        } catch (e: Exception) { 
            Log.e("FileServer", "Error finding IP", e)
        }
        return null
    }

    companion object {
        const val PORT = 8080
        private const val BUFFER_SIZE = 128 * 1024
    }
}
