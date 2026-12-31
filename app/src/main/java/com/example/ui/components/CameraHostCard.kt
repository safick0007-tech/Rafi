package com.example.ui.components

import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CameraHostCard(
    isCameraOn: Boolean,
    hasCameraPermission: Boolean,
    projectTitle: String,
    isListening: Boolean,
    micLevel: Float = 0f,
    isHearingVoice: Boolean = false,
    trendCount: Int = 0,
    onOpenTrends: () -> Unit = {},
    onRegisterFrameCapture: ((() -> Bitmap?)?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val isLiveVisionActive = isCameraOn && hasCameraPermission && !LocalInspectionMode.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(StudioVoid)
            .border(1.dp, StudioGlassBorder, shape)
    ) {
        if (isLiveVisionActive) {
            FrontCameraPreview(
                onRegisterFrameCapture = onRegisterFrameCapture,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Sleek creator studio fallback image when camera is off or awaiting permission
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_creator_studio)
            } else {
                null
            }
            AsyncImage(
                model = R.drawable.img_creator_studio,
                contentDescription = stringResource(R.string.camera_off_title),
                placeholder = previewPainter,
                error = previewPainter,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                StudioVoid.copy(alpha = 0.25f),
                                StudioVoid.copy(alpha = 0.55f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioVoid.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideocamOff,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.camera_off_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.camera_off_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Top-left CREATOR (HOST) pill badge matching reference image
        Surface(
            shape = CircleShape,
            color = Color(0x99121622),
            border = BorderStroke(1.dp, Color(0x44FFFFFF)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Text(
                text = stringResource(R.string.badge_creator_host),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }

        // Subtle live indicator chip top-right showing mic level meter & hearing confirmation
        val statusAccent = when {
            isHearingVoice -> Color(0xFFFBBF24)
            isListening -> Color(0xFF22C55E)
            else -> Color(0xFF60A5FA)
        }
        val statusLabel = when {
            isHearingVoice -> stringResource(R.string.badge_hearing_you)
            isListening -> "LISTENING…"
            else -> projectTitle.take(20)
        }
        Surface(
            shape = CircleShape,
            color = if (isHearingVoice) Color(0xCC1E1A0B) else Color(0x88121622),
            border = BorderStroke(
                width = if (isHearingVoice) 1.5.dp else 1.dp,
                color = if (isListening || isHearingVoice) statusAccent.copy(alpha = 0.85f) else Color(0x33FFFFFF)
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .testTag("mic_status_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isListening || isHearingVoice) {
                    val lvl = micLevel.coerceIn(0f, 1f)
                    val barHeights = listOf(
                        (4f + lvl * 8f).dp,
                        (5f + lvl * 12f).dp,
                        (4f + lvl * 9f).dp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.height(14.dp)
                    ) {
                        barHeights.forEach { barH ->
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(barH)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(statusAccent)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusAccent)
                    )
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = if (isHearingVoice) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isHearingVoice) statusAccent else TextPrimary,
                    maxLines = 1
                )
            }
        }
        // Bottom-left Vision ON badge when live camera is active
        if (isCameraOn && hasCameraPermission) {
            Surface(
                shape = CircleShape,
                color = Color(0xAA0B1822),
                border = BorderStroke(1.dp, Color(0xAA22D3EE)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = "👁️ ${stringResource(R.string.badge_vision_on)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = Color(0xFF67E8F9),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        // Bottom-right Live YouTube & Facebook Trend Radar pill (48dp touch target)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .minimumInteractiveComponentSize()
                .testTag("open_trends_button")
                .clip(CircleShape)
                .clickable(onClick = onOpenTrends),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = if (trendCount > 0) Color(0xCC1E293B) else Color(0xAA18181B),
                border = BorderStroke(
                    1.dp,
                    if (trendCount > 0) Color(0xCC34D399) else Color(0xAAFB923C)
                )
            ) {
                Text(
                    text = if (trendCount > 0) {
                        "🔥 $trendCount ${stringResource(R.string.badge_trends)}"
                    } else {
                        "🔥 ${stringResource(R.string.badge_trends)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = if (trendCount > 0) Color(0xFF6EE7B7) else Color(0xFFFDBA74),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun FrontCameraPreview(
    onRegisterFrameCapture: ((() -> Bitmap?)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        onRegisterFrameCapture { previewView.bitmap }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var provider: ProcessCameraProvider? = null
        val listener = Runnable {
            try {
                val cameraProvider = providerFuture.get()
                provider = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (e: Exception) {
                Log.w("CameraHostCard", "CameraX bind failed: ${e.message}")
            }
        }
        providerFuture.addListener(listener, executor)
        onDispose {
            onRegisterFrameCapture(null)
            try {
                provider?.unbindAll()
            } catch (_: Exception) {
                // Safe unbind
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
