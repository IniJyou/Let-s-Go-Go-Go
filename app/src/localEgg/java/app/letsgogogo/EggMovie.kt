package app.letsgogogo

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** One player per reveal, prepared silently during the opening. All player calls run on the UI thread. */
internal class EggMovie : EggPlayback {
    @Composable
    override fun Frame(timer: Float, offset: Offset) = EggSequence(timer, offset, this)

    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private var closed = false
    private var prepared = false
    private var started = false
    var rendered by mutableStateOf(false)
        private set
    override var failed = false
        private set
    override var finished = false
        private set

    fun attach(view: TextureView) {
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                if (closed) return
                runCatching {
                    surface = Surface(texture)
                    val p = MediaPlayer()
                    player = p
                    p.setSurface(surface)
                    requireNotNull(view.resources.openRawResourceFd(EggResources.video)).use { fd ->
                        p.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    }
                    p.setOnPreparedListener { prepared = true }
                    p.setOnErrorListener { _, _, _ -> failed = true; true }
                    p.setOnCompletionListener { finished = true }
                    p.prepareAsync()
                }.onFailure { failed = true }
            }
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
                if (started && !closed) rendered = true
            }
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                if (!closed && !finished) failed = true
                close()
                return true
            }
        }
    }

    override fun playhead(): Int {
        val p = player ?: return 0
        if (!prepared || closed) return 0
        return runCatching {
            if (!started) {
                p.start()
                started = true
            }
            p.currentPosition.coerceIn(0, 3650)
        }.getOrElse { failed = true; 0 }
    }

    override fun close() {
        if (closed) return
        closed = true
        player?.release()
        player = null
        surface?.release()
        surface = null
    }
}

// Use the actual first frame until the first texture update. No extra hold or white flash.
private fun firstFrame(resources: Resources): ImageBitmap? = runCatching {
    val frames = MediaMetadataRetriever()
    try {
        requireNotNull(resources.openRawResourceFd(EggResources.video)).use { fd ->
            frames.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            frames.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.asImageBitmap()
        }
    } finally {
        frames.release()
    }
}.getOrNull()

@Composable
internal fun EggSequence(t: Float, from: Offset, player: EggMovie) {
    DisposableEffect(player) { onDispose { player.close() } }
    val resources = LocalContext.current.resources
    val comic by produceState<ImageBitmap?>(null, player) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(resources, EggResources.comic,
                    BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
            }.getOrNull()
        }
    }
    val poster by produceState<ImageBitmap?>(null, player) {
        value = withContext(Dispatchers.IO) { firstFrame(resources) }
    }
    val returning = t.phase(5450, 5800)
    val retract = returning * returning * (3f - 2f * returning)
    // The title follows media time, not wall time, even if the first frame arrives late.
    val impact = t.phase(2595, 2805)
    val decay = (1f - impact) * (1f - impact)
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        translationX = (from.x - size.width / 2) * retract + sin(31f * impact) * decay * size.width * .018f
        translationY = (from.y - size.height / 2) * retract + sin(41f * impact) * decay * size.width * .023f
        scaleX = 1f - (1f - 84.dp.toPx() / size.width) * retract
        scaleY = scaleX
        alpha = t.phase(555, 695) * (1f - t.phase(5640, 5790))
    }.background(Color.White)) {
        val frameWidth = minOf(maxWidth, maxHeight * .77f * 778f / 1080f)
        val frameHeight = frameWidth * 1080f / 778f
        val margin = maxOf(maxHeight * .025f, (maxHeight - maxWidth * 1.55f) * .35f)
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = margin)
            .size(frameWidth, frameHeight)) {
            AndroidView(
                factory = { context -> TextureView(context).also(player::attach) },
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (t < 1800) .001f else 1f }
            )
            if (t >= 1800 && !player.rendered) poster?.let {
                Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        if (t < 1800) {
            val camera = 1.005f + .095f * t.phase(600, 1800)
            Box(Modifier.matchParentSize().background(Color.White)) {
                comic?.let {
                    Image(it, null, Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.81f)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(.58f, .3f)
                            scaleX = camera
                            scaleY = camera
                        }, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                }
            }
        }
        val title = minOf(maxWidth, maxHeight * .52f)
        if (t < 1800) {
            val first = t.phase(690, 915)
            Image(painterResource(R.drawable.egg_heaven), "天上天下",
                Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .05f).width(title * .5f)
                    .graphicsLayer {
                        rotationZ = -2f
                        alpha = first
                        translationY = -16.dp.toPx() * (1f - first)
                        scaleX = 1.14f - .14f * first
                        scaleY = scaleX
                    })
        }
        if (t < 2595) {
            val second = t.phase(1100, 1320)
            Row(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .129f).graphicsLayer {
                alpha = second
                rotationZ = -2f
                translationY = 9.dp.toPx() * (1f - second)
                scaleX = 1.19f - .19f * second
                scaleY = scaleX
            }, verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.egg_only), "唯我", Modifier.width(title * .26f))
                Text("……", color = Color.Black, fontSize = 23.sp, fontWeight = FontWeight.Black)
            }
        } else {
            Column(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .055f).graphicsLayer {
                scaleX = 1f + .55f * exp(-5.2f * impact) * cos(9f * impact)
                scaleY = scaleX
                rotationZ = -3f
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.egg_domain), "領域展開", Modifier.width(title * .54f))
                Spacer(Modifier.height(this@BoxWithConstraints.maxHeight * .012f))
                Image(painterResource(R.drawable.egg_laughter), "無量笑處", Modifier.width(title * .82f))
            }
        }
    }
}
