package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.MultiAgentOrchestrator
import com.example.data.AgentRole
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

private val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "🔥", "👏")

@Composable
fun LiveCaptionBar(
    agent: AgentRole,
    captionText: String,
    isThinking: Boolean,
    draftMessage: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onRaiseHand: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBengali = MultiAgentOrchestrator.containsBengali(captionText)
    val bodyFont = if (isBengali) BengaliFontFamily else MaterialTheme.typography.bodyMedium.fontFamily
    var showEmojiPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Translucent Live Caption Box matching reference layout
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioGlass.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, StudioGlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(agent.avatarRes)
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(agent.accent.copy(alpha = 0.65f), agent.bgBottom)
                                )
                            )
                            .border(1.dp, agent.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = agent.avatarRes,
                            contentDescription = agent.displayName,
                            placeholder = previewPainter,
                            error = previewPainter,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp)
                            .size(14.dp)
                    ) {
                        AgentMiniBadge(role = agent, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                if (isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = agent.accent,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = agent.accent,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("${agent.displayName}: ")
                        }
                        withStyle(SpanStyle(color = TextPrimary)) {
                            append(captionText)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = bodyFont,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Compact floating emoji picker right above the input bar
        AnimatedVisibility(
            visible = showEmojiPicker,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.End)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xEE141826),
                border = BorderStroke(1.dp, StudioGlassBorder),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    REACTION_EMOJIS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("emoji_pick_$emoji")
                                .clip(CircleShape)
                                .clickable {
                                    showEmojiPicker = false
                                    onEmojiSelected(emoji)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }
        }

        // Compact text-input bar with Raise Hand (✋), Emoji (😊), and Send (➤) buttons
        Surface(
            shape = CircleShape,
            color = StudioVoid.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, StudioGlassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (draftMessage.isEmpty()) {
                        Text(
                            text = stringResource(R.string.caption_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = draftMessage,
                        onValueChange = onDraftChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontFamily = if (MultiAgentOrchestrator.containsBengali(draftMessage)) {
                                BengaliFontFamily
                            } else {
                                MaterialTheme.typography.bodyMedium.fontFamily
                            }
                        ),
                        cursorBrush = SolidColor(agent.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (!isThinking) onSend() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("message_input")
                    )
                }

                // Raise Hand (✋) circular button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("raise_hand_button")
                        .clip(CircleShape)
                        .clickable(onClick = {
                            showEmojiPicker = false
                            onRaiseHand()
                        }),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x33F59E0B))
                            .border(1.dp, Color(0x88FBBF24), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "✋", fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                // Emoji Reaction (😊) circular button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("emoji_picker_button")
                        .clip(CircleShape)
                        .clickable { showEmojiPicker = !showEmojiPicker },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (showEmojiPicker) Color(0x5538BDF8) else Color(0x28FFFFFF))
                            .border(
                                1.dp,
                                if (showEmojiPicker) Color(0xFF38BDF8) else Color(0x33FFFFFF),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "😊", fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                // Send (➤) circular button
                IconButton(
                    onClick = {
                        showEmojiPicker = false
                        onSend()
                    },
                    enabled = draftMessage.isNotBlank() && !isThinking,
                    modifier = Modifier.testTag("send_message_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (draftMessage.isNotBlank() && !isThinking) agent.accent else Color(0x28FFFFFF)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send),
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
