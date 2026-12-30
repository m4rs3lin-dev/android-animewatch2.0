package ru.animemars.player

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.animemars.app
import ru.animemars.core.Episode

/** Официальный плеер Kodik внутри WebView; позиция приходит через postMessage. */
class KodikActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var label: TextView
    private lateinit var fullscreen: FrameLayout
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var episode: Episode? = null
    private var position = 0L
    private var duration = 0L
    private var lastSaved = 0L
    private var loadJob: Job? = null

    private inner class Bridge {
        @JavascriptInterface
        fun time(seconds: Double) = runOnUiThread {
            position = (seconds * 1000).toLong()
            if (kotlin.math.abs(position - lastSaved) > 5_000) save()
        }

        @JavascriptInterface
        fun duration(seconds: Double) = runOnUiThread { duration = (seconds * 1000).toLong() }

        @JavascriptInterface
        fun ended() = runOnUiThread {
            save()
            move(1)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PlaybackSession.title == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            addJavascriptInterface(Bridge(), "Mars")
            webViewClient = object : WebViewClient() {
                // Реклама не должна уводить со страницы плеера.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customView = view
                    customCallback = callback
                    fullscreen.addView(view)
                    fullscreen.visibility = View.VISIBLE
                }

                override fun onHideCustomView() = exitFullscreen()
            }
        }
        fullscreen = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }

        fun button(text: String, action: () -> Unit) = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(28, 16, 28, 16)
            setOnClickListener { action() }
        }
        label = button("") {}
        val bar = LinearLayout(this).apply {
            setBackgroundColor(Color.argb(150, 0, 0, 0))
            addView(button("✕") { finish() })
            addView(button("⏮") { move(-1) })
            addView(label)
            addView(button("⏭") { move(1) })
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addView(fullscreen, FrameLayout.LayoutParams(-1, -1))
        })
        onBackPressedDispatcher.addCallback(this) { if (customView != null) exitFullscreen() else finish() }
        load(PlaybackSession.index)
    }

    private fun exitFullscreen() {
        val view = customView ?: return
        customView = null
        fullscreen.removeView(view)
        fullscreen.visibility = View.GONE
        customCallback?.onCustomViewHidden()
    }

    private fun move(delta: Int) {
        val next = PlaybackSession.index + delta
        if (next in PlaybackSession.episodes.indices) load(next)
    }

    private fun load(index: Int) {
        val target = PlaybackSession.episodes.getOrNull(index) ?: return
        val title = PlaybackSession.title ?: return
        save()
        PlaybackSession.index = index
        episode = null
        position = 0
        duration = 0
        lastSaved = 0
        label.text = "Серия ${target.label} · ${target.voice.name}"
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            try {
                var url = app.aggregator.streams(target).first().url
                val start = PlaybackSession.resumePosition(app.library.position(title.key, target.number)) / 1000
                if (start > 0) url += (if ('?' in url) "&" else "?") + "start_from=$start"
                episode = target
                web.loadDataWithBaseURL("https://animemars.app/", page(url), "text/html", "utf-8", null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@KodikActivity, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun page(url: String): String {
        val safe = url.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
        return """
            <!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body{margin:0;background:#000;height:100%}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style>
            <iframe id="p" src="$safe" allow="autoplay *; fullscreen *" allowfullscreen></iframe>
            <script>
            window.addEventListener('message', function(e) {
              if (e.source !== document.getElementById('p').contentWindow || !e.data) return;
              var k = e.data.key, v = Number(e.data.value) || 0;
              if (k === 'kodik_player_time_update') Mars.time(v);
              else if (k === 'kodik_player_duration_update') Mars.duration(v);
              else if (k === 'kodik_player_video_ended') Mars.ended();
            });
            </script>
        """.trimIndent()
    }

    private fun save() {
        val title = PlaybackSession.title ?: return
        val current = episode ?: return
        if (position <= 0) return
        lastSaved = position
        val pos = position
        val total = duration
        app.ioScope.launch { app.library.save(title, current, pos, total) }
    }

    override fun onPause() {
        super.onPause()
        if (::web.isInitialized) {
            save()
            web.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.onResume()
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
