package app.oneos.settings

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.oneos.design.GlassIconButton
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.PrimaryButton
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.rememberHaptics
import app.oneos.generation.BridgePairing
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

/** Liest den QR-Code der Bridge mit der Kamera. Bilder bleiben auf dem Gerät. */
@Composable
fun PairingScanner(onPaired: (BridgePairing) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.CAMERA) }

    Box(modifier.fillMaxSize().background(if (granted) Color.Black else Theme.colors.ground)) {
        if (granted) {
            CameraView(onPaired)
            Viewfinder()
        } else if (asked) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Glyph(Glyphs.Scan, size = 36.dp, color = Theme.colors.accent)
                Text(stringResource(R.string.scan_denied), style = Theme.type.title, align = TextAlign.Center)
                Text(stringResource(R.string.scan_denied_text), color = Theme.colors.inkSoft, align = TextAlign.Center)
                PrimaryButton(stringResource(R.string.bridge_manual), onBack)
            }
        }
        GlassIconButton(
            Glyphs.Close,
            stringResource(R.string.close),
            onBack,
            Modifier.statusBarsPadding().padding(start = 14.dp, top = 8.dp),
        )
    }
}

@Composable
private fun CameraView(onPaired: (BridgePairing) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptics = rememberHaptics()
    val found by rememberUpdatedState(onPaired)
    val view = remember { PreviewView(context) }
    LaunchedEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val cameras = ProcessCameraProvider.awaitInstance(context)
        val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val reader = QrReader()
        var done = false
        analysis.setAnalyzer(executor) { frame ->
            val pairing = frame.use { reader.read(it) }?.let(BridgePairing::parse) ?: return@setAnalyzer
            context.mainExecutor.execute {
                if (done) return@execute
                done = true
                haptics.confirm()
                found(pairing)
            }
        }
        try {
            cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            kotlinx.coroutines.awaitCancellation()
        } finally {
            cameras.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

internal class QrReader {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
    }

    fun read(frame: ImageProxy): String? {
        val plane = frame.planes[0]
        val luminance = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
        return read(luminance, plane.rowStride, frame.width, frame.height)
    }

    fun read(luminance: ByteArray, stride: Int, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(luminance, stride, height, 0, 0, width, height, false)
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: NotFoundException) {
            null
        } finally {
            reader.reset()
        }
    }
}

@Composable
private fun Viewfinder() {
    Box(
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
            drawRect(Color.Black.copy(alpha = 0.5f))
            val side = 264.dp.toPx()
            val corner = Offset((size.width - side) / 2f, (size.height - side) / 2f)
            val radius = CornerRadius(34.dp.toPx())
            val area = androidx.compose.ui.geometry.Size(side, side)
            drawRoundRect(Color.Transparent, corner, area, radius, blendMode = BlendMode.Clear)
            drawRoundRect(Color.White, corner, area, radius, style = Stroke(3.dp.toPx()))
        },
    )
    Box(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.scan_hint),
            color = Color.White,
            align = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(36.dp),
        )
    }
}
