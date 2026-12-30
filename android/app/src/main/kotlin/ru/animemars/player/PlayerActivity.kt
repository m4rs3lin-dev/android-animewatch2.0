package ru.animemars.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.animemars.app
import ru.animemars.core.Episode
import ru.animemars.core.StreamType
import ru.animemars.core.Title
import ru.animemars.core.VideoStream
import ru.animemars.theme.AppTheme
import ru.animemars.theme.PlayerStyle
import ru.animemars.theme.ThemeConfig
import ru.animemars.ui.formatTime

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    private var episode by mutableStateOf<Episode?>(null)
    private var streams by mutableStateOf<List<VideoStream>>(emptyList())
    private var quality by mutableStateOf<String?>(null)
    private var error by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var playing by mutableStateOf(false)
    private var position by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)
    private var inPip by mutableStateOf(false)
    private var loadJob: Job? = null
    private var loadedTitle: Title? = null
    private var preferred: String? = null
    private var ready = false
    private var seekStep = 10

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PlaybackSession.title == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()

        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("AnimeMars/1.0")
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (!isPlaying) saveProgress()
                updatePip()
            }

            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) ready = true
                if (state == Player.STATE_ENDED) {
                    saveProgress()
                    move(1)
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                loading = false
                error = "Не удалось воспроизвести: ${e.errorCodeName}"
            }
        })

        setContent {
            val config by app.prefs.theme.collectAsStateWithLifecycle(ThemeConfig())
            seekStep = config.player.seekStep
            AppTheme(config) { PlayerScreen(config.player) }
        }
        load(PlaybackSession.index)

        lifecycleScope.launch {
            var tick = 0
            while (true) {
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0)
                if (player.isPlaying && ++tick % 10 == 0) saveProgress()
                delay(500)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        load(PlaybackSession.index)
    }

    private fun load(index: Int) {
        val target = PlaybackSession.episodes.getOrNull(index) ?: return
        val title = PlaybackSession.title ?: return
        saveProgress()
        loadedTitle = title
        ready = false
        player.stop()
        player.clearMediaItems()
        PlaybackSession.index = index
        episode = target
        loading = true
        error = null
        streams = emptyList()
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            try {
                val list = app.aggregator.streams(target).filter { it.type != StreamType.EMBED }
                val stream = list.firstOrNull { it.quality == preferred } ?: list.firstOrNull()
                    ?: throw IllegalStateException("у серии нет видеопотоков")
                streams = list
                val start = PlaybackSession.resumePosition(app.library.position(title.key, target.number))
                play(stream, start)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loading = false
                error = "Ошибка загрузки: ${e.message}"
            }
        }
    }

    private fun play(stream: VideoStream, startMs: Long) {
        quality = stream.quality
        error = null
        val item = MediaItem.Builder().setUri(stream.url)
        if (stream.type == StreamType.HLS) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        player.setMediaItem(item.build(), startMs)
        player.prepare()
        player.play()
    }

    private fun saveProgress() {
        // Не PlaybackSession: там уже может быть следующий тайтл.
        val title = loadedTitle ?: return
        val current = episode ?: return
        if (!ready || !::player.isInitialized) return
        val pos = player.currentPosition
        val total = player.duration.coerceAtLeast(0)
        // Отдельная область: запись должна завершиться и после закрытия плеера.
        app.ioScope.launch { app.library.save(title, current, pos, total) }
    }

    private fun move(delta: Int) {
        val next = PlaybackSession.index + delta
        if (next in PlaybackSession.episodes.indices) load(next)
    }

    private fun seekBy(seconds: Int) {
        val max = player.duration.coerceAtLeast(0)
        player.seekTo((player.currentPosition + seconds * 1000L).coerceIn(0, max))
    }

    private fun hideBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private val pipSupported get() = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun pipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(playing)
        return builder.build()
    }

    private fun updatePip() {
        if (pipSupported) runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (pipSupported) runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && playing) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (!inPip) hideBars()
    }

    override fun onStop() {
        super.onStop()
        if (::player.isInitialized) {
            saveProgress()
            player.pause()
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    @Composable
    private fun PlayerScreen(style: PlayerStyle) {
        var controls by remember { mutableStateOf(true) }
        var locked by remember { mutableStateOf(false) }
        var hint by remember { mutableStateOf<String?>(null) }
        var speed by remember { mutableFloatStateOf(1f) }
        var interaction by remember { mutableIntStateOf(0) }
        val audio = remember { getSystemService(AUDIO_SERVICE) as AudioManager }

        LaunchedEffect(controls, playing, interaction) {
            if (controls && playing) {
                delay(4000)
                controls = false
            }
        }
        LaunchedEffect(hint) {
            if (hint != null) {
                delay(900)
                hint = null
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { context -> PlayerView(context).apply { useController = false; player = this@PlayerActivity.player } },
                modifier = Modifier.fillMaxSize(),
            )
            if (inPip) return@Box

            // Жесты: тап — кнопки, двойной тап — перемотка, свайпы — перемотка, яркость и громкость.
            Box(
                Modifier.fillMaxSize().safeGesturesPadding()
                    .pointerInput(locked, style.seekStep) {
                        detectTapGestures(
                            onTap = { controls = !controls },
                            onDoubleTap = {
                                if (locked) return@detectTapGestures
                                val forward = it.x > size.width / 2
                                seekBy(if (forward) style.seekStep else -style.seekStep)
                                hint = "${if (forward) "+" else "−"}${style.seekStep} с"
                            },
                        )
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        var horizontal: Boolean? = null
                        var startX = 0f
                        var seekMs = 0f
                        var level = 0f
                        detectDragGestures(
                            onDragStart = { startX = it.x; horizontal = null },
                            onDragEnd = {
                                if (horizontal == true) seekBy((seekMs / 1000).toInt())
                            },
                        ) { change, drag ->
                            change.consume()
                            if (horizontal == null) {
                                horizontal = kotlin.math.abs(drag.x) > kotlin.math.abs(drag.y)
                                seekMs = 0f
                                level = if (startX < size.width / 2) {
                                    window.attributes.screenBrightness.takeIf { it >= 0 } ?: 0.5f
                                } else {
                                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                                        audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                }
                            }
                            if (horizontal == true) {
                                seekMs += drag.x / size.width * 120_000
                                hint = "${if (seekMs >= 0) "+" else "−"}${formatTime(kotlin.math.abs(seekMs).toLong())}"
                            } else {
                                level = (level - drag.y / size.height).coerceIn(0f, 1f)
                                if (startX < size.width / 2) {
                                    window.attributes = window.attributes.apply { screenBrightness = level.coerceAtLeast(0.01f) }
                                    hint = "Яркость ${(level * 100).toInt()}%"
                                } else {
                                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).toInt(), 0)
                                    hint = "Громкость ${(level * 100).toInt()}%"
                                }
                            }
                        }
                    }
            )

            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
            error?.let { message ->
                Column(
                    Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.8f)).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(message, color = Color.White)
                    Row {
                        TextButton({ load(PlaybackSession.index) }) { Text("Повторить") }
                        TextButton({ finish() }) { Text("Закрыть") }
                    }
                }
            }
            hint?.let {
                Text(
                    it, Modifier.align(Alignment.TopCenter).padding(top = 72.dp)
                        .background(Color.Black.copy(alpha = 0.6f)).padding(12.dp),
                    color = Color.White, style = MaterialTheme.typography.titleLarge,
                )
            }

            // Пропуск опенинга / эндинга по таймингам источника.
            val seconds = position / 1000
            val opening = episode?.opening
            val ending = episode?.ending
            val hasNext = PlaybackSession.index + 1 < PlaybackSession.episodes.size
            val skip = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(end = 16.dp, bottom = 96.dp)
            if (!locked && opening != null && seconds >= opening.start && seconds < opening.end) {
                Button({ player.seekTo(opening.end * 1000L) }, skip) { Text("Пропустить опенинг") }
            } else if (!locked && ending != null && seconds >= ending.start && seconds < ending.end) {
                if (hasNext) Button({ move(1) }, skip) { Text("Следующая серия") }
                else Button({ player.seekTo(ending.end * 1000L) }, skip) { Text("Пропустить эндинг") }
            }

            if (controls && locked) {
                IconButton({ locked = false }, Modifier.align(Alignment.CenterStart).padding(24.dp)) {
                    Icon(Icons.Default.Lock, "Разблокировать", tint = Color.White)
                }
            }
            if (controls && !locked) {
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f))
                        .safeDrawingPadding().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            PlaybackSession.title?.title.orEmpty(), color = Color.White, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            "Серия ${episode?.label} · ${episode?.voice?.name}",
                            color = Color.LightGray, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Menu(quality ?: "Качество", streams.map { it.quality }) { q ->
                        preferred = q
                        streams.firstOrNull { it.quality == q }?.let { play(it, player.currentPosition) }
                        interaction++
                    }
                    Menu("${speed}x", listOf("0.5x", "0.75x", "1.0x", "1.25x", "1.5x", "1.75x", "2.0x")) {
                        speed = it.dropLast(1).toFloat()
                        player.setPlaybackSpeed(speed)
                        interaction++
                    }
                    IconButton({ locked = true }) { Icon(Icons.Default.LockOpen, "Заблокировать", tint = Color.White) }
                    if (pipSupported) IconButton({ enterPip() }) {
                        Icon(Icons.Default.PictureInPictureAlt, "Картинка в картинке", tint = Color.White)
                    }
                }

                val buttons: @Composable (Modifier) -> Unit = { modifier ->
                    TransportButtons(
                        style, playing,
                        hasPrevious = PlaybackSession.index > 0, hasNext = hasNext,
                        onPrevious = { move(-1) },
                        onBack = { seekBy(-style.seekStep); interaction++ },
                        onToggle = { if (player.isPlaying) player.pause() else player.play() },
                        onForward = { seekBy(style.seekStep); interaction++ },
                        onNext = { move(1) },
                        modifier = modifier,
                    )
                }
                if (style.layout == "center") buttons(Modifier.align(Alignment.Center))
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f))
                        .safeDrawingPadding().padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (style.layout != "center") buttons(Modifier.padding(top = 4.dp))
                    SeekBar(if (duration > 0) position.toFloat() / duration else 0f, style) {
                        player.seekTo((it * duration).toLong())
                        interaction++
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), color = Color.White)
                        Text(formatTime(duration), color = Color.White)
                    }
                }
            }
        }
    }

    @Composable
    private fun Menu(label: String, options: List<String>, onSelect: (String) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box {
            TextButton({ open = true }) { Text(label, color = Color.White) }
            DropdownMenu(open, { open = false }) {
                options.forEach { o -> DropdownMenuItem({ Text(o) }, { open = false; onSelect(o) }) }
            }
        }
    }
}
