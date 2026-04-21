package com.exiahuang.filehub

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var server: FileApiServer
    private lateinit var webView: WebView
    private val PORT get() = getSharedPreferences("filehub", MODE_PRIVATE).getInt("servicePort", 6543).also {
        android.util.Log.d("FileHub", "MainActivity: using PORT=$it")
    }
    private val REQ_STORAGE = 1
    private val REQ_MANAGE_ALL = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val rootView = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        server = FileApiServer(PORT, applicationContext)
        server.start()
        android.util.Log.d("FileHub", "Server started, listeningPort=${server.listeningPort}, isAlive=${server.isAlive}")

        webView = findViewById<WebView>(R.id.webview)
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = false
        settings.userAgentString = settings.userAgentString + " FileHub"
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.loadUrl("http://127.0.0.1:$PORT/index.html")

        requestStoragePermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        server.stop()
    }

    override fun onPause() {
        super.onPause()
        // Do NOT call webView.onPause() — keeps media playing in background
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
        val hasAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        if (hasAccess) server.triggerRebuildIfNeeded()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            server.triggerRebuildIfNeeded()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-play-pause'))", null)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-play'))", null)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-pause'))", null)
                true
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-stop'))", null)
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-next'))", null)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('media-previous'))", null)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:$packageName")
                )
                startActivityForResult(intent, REQ_MANAGE_ALL)
            }
        } else {
            val perm = Manifest.permission.READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(perm), REQ_STORAGE)
            }
        }
    }
}
