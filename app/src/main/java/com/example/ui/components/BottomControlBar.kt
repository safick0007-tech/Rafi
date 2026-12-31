package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioGlassStrong
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BottomControlBar(
    isListening: Boolean,
    isCameraOn: Boolean,
    savedFilesCount: Int = 0,
    onMicClick: () -> Unit,
    onCameraClick: () -> Unit,
    onUploadClick: () -> Unit,
    onFilesClick: () -> Unit,
    onEndClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudioCircleControl(
            icon = if (isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
            label = stringResource(R.string.label_mic),
            contentDescription = stringResource(R.string.cd_mic),
            containerColor = if (isListening) LiveGreen else StudioGlassStrong.copy(alpha = 0.85f),
            borderColor = if (isListening) LiveGreen else StudioGlassBorder,
            iconTint = TextPrimary,
            onClick = onMicClick,
            testTag = "control_mic_button"
        )
        StudioCircleControl(
            icon = if (isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
            label = stringResource(R.string.label_camera),
            contentDescription = stringResource(R.string.cd_camera),
            containerColor = StudioGlassStrong.copy(alpha = 0.85f),
            borderColor = if (isCameraOn) StudioGlassBorder else EndCallRed.copy(alpha = 0.65f),
            iconTint = if (isCameraOn) TextPrimary else TextSecondary,
            onClick = onCameraClick,
            testTag = "control_camera_button"
        )
        StudioCircleControl(
            icon = Icons.Rounded.Upload,
            label = stringResource(R.string.label_upload),
            contentDescription = stringResource(R.string.cd_upload),
            containerColor = StudioGlassStrong.copy(alpha = 0.85f),
            borderColor = StudioGlassBorder,
            iconTint = TextPrimary,
            onClick = onUploadClick,
            testTag = "control_upload_button"
        )
        StudioCircleControl(
            icon = Icons.Outlined.Folder,
            label = stringResource(R.string.label_files),
            contentDescription = stringResource(R.string.cd_files),
            containerColor = StudioGlassStrong.copy(alpha = 0.85f),
            borderColor = if (savedFilesCount > 0) LiveGreen.copy(alpha = 0.65f) else StudioGlassBorder,
            iconTint = if (savedFilesCount > 0) LiveGreen else TextPrimary,
            badgeCount = savedFilesCount,
            onClick = onFilesClick,
            testTag = "control_files_button"
        )
        StudioCircleControl(
            icon = Icons.Rounded.CallEnd,
            label = stringResource(R.string.label_end),
            contentDescription = stringResource(R.string.cd_end),
            containerColor = EndCallRed,
            borderColor = EndCallRed.copy(alpha = 0.8f),
            iconTint = Color.White,
            onClick = onEndClick,
            testTag = "control_end_button"
        )
    }
}

@Composable
private fun StudioCircleControl(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    containerColor: Color,
    borderColor: Color,
    iconTint: Color,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    testTag: String
) {
    val animatedBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(200),
        label = "ctrl_bg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .testTag(testTag)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = animatedBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.size(50.dp)
            ) {
                Box(
                    modifier = Modifier.background(Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = LiveGreen,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        ),
                        color = Color(0xFF061016),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.1.sp
            ),
            color = TextSecondary,
            maxLines = 1
        )
    }
}
