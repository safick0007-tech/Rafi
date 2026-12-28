package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AgentRole
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AgentGrid(
    activeSpeakingAgent: AgentRole?,
    lockedAgent: AgentRole?,
    onAgentClick: (AgentRole) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AgentRole.entries.chunked(2).forEach { rowAgents ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowAgents.forEach { role ->
                    AgentCard(
                        role = role,
                        isActive = activeSpeakingAgent == role,
                        isLocked = lockedAgent == role,
                        onClick = { onAgentClick(role) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentCard(
    role: AgentRole,
    isActive: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val borderWidth by animateDpAsState(
        targetValue = when {
            isActive -> 2.dp
            isLocked -> 1.8.dp
            else -> 1.1.dp
        },
        animationSpec = tween(220),
        label = "card_border_w"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isActive -> role.accent
            isLocked -> Color.White.copy(alpha = 0.9f)
            else -> role.borderColor
        },
        animationSpec = tween(220),
        label = "card_border_c"
    )

    val glowModifier = if (isActive) {
        Modifier.shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = role.accent,
            spotColor = role.accent
        )
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .then(glowModifier)
            .testTag("agent_card_${role.id}")
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (isActive) {
                        listOf(role.bgTop.copy(alpha = 1f), role.bgBottom)
                    } else {
                        listOf(role.bgTop.copy(alpha = 0.88f), role.bgBottom.copy(alpha = 0.95f))
                    }
                )
            )
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        val avatarSize = (maxHeight * 0.44f).coerceIn(42.dp, 62.dp)

        // Subtle radial glow behind avatar
        Box(
            modifier = Modifier
                .size(avatarSize * 1.45f)
                .align(Alignment.TopCenter)
                .offset(y = (-2).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            role.accent.copy(alpha = if (isActive) 0.40f else 0.18f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Top-left ACTIVE or LOCKED pill badge
        if (isActive) {
            Surface(
                shape = CircleShape,
                color = role.accent,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    text = stringResource(R.string.status_active),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            // Top-right animated sound-wave equalizer icon
            AnimatedWaveform(
                color = role.accent.copy(alpha = 0.95f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
            )
        } else if (isLocked) {
            Surface(
                shape = CircleShape,
                color = Color(0xCCFFFFFF),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color(0xFF0B0D15),
                        modifier = Modifier.size(9.dp)
                    )
                    Text(
                        text = stringResource(R.string.status_locked),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = Color(0xFF0B0D15)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Circular halo + 3D Bear Mascot + mini platform/role badge
            Box(
                modifier = Modifier.size(avatarSize + 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(role.avatarRes)
                } else {
                    null
                }
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    role.accent.copy(alpha = 0.72f),
                                    role.accent.copy(alpha = 0.32f)
                                )
                            )
                        )
                        .border(
                            width = if (isActive) 2.dp else 1.2.dp,
                            color = role.accent.copy(alpha = if (isActive) 1f else 0.75f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = role.avatarRes,
                        contentDescription = role.displayName,
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier
                            .size(avatarSize * 0.96f)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }

                // Bottom-right mini role badge icon matching reference image
                AgentMiniBadge(
                    role = role,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = role.personName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp
                ),
                color = TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = role.roleName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 13.sp
                ),
                color = if (isActive) Color.White else role.accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = role.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp
                ),
                color = if (isActive) TextPrimary.copy(alpha = 0.85f) else TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AgentMiniBadge(
    role: AgentRole,
    modifier: Modifier = Modifier
) {
    val size = 20.dp
    Surface(
        shape = CircleShape,
        color = when (role) {
            AgentRole.RESEARCH -> Color(0xFF14532D)
            AgentRole.SCRIPT -> Color(0xFF0E7490)
            AgentRole.YOUTUBE -> Color(0xFFDC2626)
            AgentRole.FACEBOOK -> Color(0xFF2563EB)
            AgentRole.THUMBNAIL -> Color(0xFFD97706)
            AgentRole.EDITOR -> Color(0xFF6D28D9)
        },
        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.9f)),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (role == AgentRole.FACEBOOK) {
                Text(
                    text = "f",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            } else {
                Icon(
                    imageVector = when (role) {
                        AgentRole.RESEARCH -> Icons.Rounded.Search
                        AgentRole.SCRIPT -> Icons.Rounded.Edit
                        AgentRole.YOUTUBE -> Icons.Rounded.PlayArrow
                        AgentRole.FACEBOOK -> Icons.Rounded.Search
                        AgentRole.THUMBNAIL -> Icons.Rounded.Image
                        AgentRole.EDITOR -> Icons.Rounded.Movie
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun AnimatedWaveform(
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val bars = listOf(0, 120, 240, 160, 60).mapIndexed { idx, delayMs ->
        transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420 + idx * 45, delayMillis = delayMs),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$idx"
        )
    }

    Row(
        modifier = modifier.height(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        bars.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((16f * frac.value).dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
