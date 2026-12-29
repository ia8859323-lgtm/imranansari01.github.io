package com.imran.jarvis.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.jarvis.core.GeminiModel
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.core.SettingTarget
import com.imran.jarvis.ui.JarvisUiState
import com.imran.jarvis.ui.theme.AlertRose
import com.imran.jarvis.ui.theme.ArcBlue
import com.imran.jarvis.ui.theme.ArcCyan
import com.imran.jarvis.ui.theme.BorderCyan
import com.imran.jarvis.ui.theme.CardSlate
import com.imran.jarvis.ui.theme.OkEmerald
import com.imran.jarvis.ui.theme.PanelDark
import com.imran.jarvis.ui.theme.SpaceBg
import com.imran.jarvis.ui.theme.TextHi
import com.imran.jarvis.ui.theme.TextMid
import com.imran.jarvis.ui.theme.WarnAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AssistantTab(
    state: JarvisUiState,
    isHandsFreeLive: Boolean,
    onToggleHandsFree: (Boolean) -> Unit,
    onMicToggle: () -> Unit,
    onSendText: (String) -> Unit,
    onCancelTask: () -> Unit,
    onConfirmDecision: (Boolean) -> Unit
) {
    var input by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hands-Free Always-Listen Hero Toggle Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isHandsFreeLive) OkEmerald.copy(alpha = 0.14f) else CardSlate
            ),
            border = BorderStroke(1.2.dp, if (isHandsFreeLive) OkEmerald else BorderCyan)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Hearing,
                        contentDescription = null,
                        tint = if (isHandsFreeLive) OkEmerald else ArcCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isHandsFreeLive) "● LIVE सुन रहा हूँ (Hands-Free)" else "लगातार लाइव सुनें (1-बार चालू करें)",
                            color = if (isHandsFreeLive) OkEmerald else TextHi,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.isWakeWordRequired) "बार-बार दबाने की ज़रूरत नहीं — सिर्फ़ \"जार्विस\" बोलें" else "बिना Wake-Word के हर कमांड तुरंत चलेगा",
                            color = TextMid,
                            fontSize = 10.sp
                        )
                    }
                }
                Switch(
                    checked = isHandsFreeLive,
                    onCheckedChange = onToggleHandsFree,
                    colors = SwitchDefaults.colors(checkedThumbColor = SpaceBg, checkedTrackColor = OkEmerald)
                )
            }
        }

        // Animated Arc-Reactor Voice Orb Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(
                1.dp,
                when {
                    state.orbState == OrbState.LISTENING || isHandsFreeLive -> OkEmerald
                    state.orbState == OrbState.THINKING -> WarnAmber
                    else -> BorderCyan
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ArcReactorOrb(state = if (isHandsFreeLive && state.orbState == OrbState.IDLE) OrbState.LISTENING else state.orbState, onClick = onMicToggle)
                val statusLabel = when (state.orbState) {
                    OrbState.IDLE -> if (isHandsFreeLive) "सुन रहा हूँ — \"जार्विस...\" बोलिए" else if (state.isAgentRunning) state.statusText else "बोलने के लिए ऑर्ब दबाएँ"
                    OrbState.LISTENING -> "सुन रहा हूँ..."
                    OrbState.THINKING -> state.statusText.ifBlank { "सोच रहा हूँ..." }
                    OrbState.SPEAKING -> "बोल रहा हूँ..."
                }
                Text(
                    text = statusLabel,
                    color = if (state.orbState == OrbState.LISTENING || isHandsFreeLive) OkEmerald else ArcCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                if (state.activePlan.isNotBlank()) {
                    Text(
                        text = "🧭 ${state.activePlan}",
                        color = ArcBlue,
                        fontSize = 11.sp
                    )
                }
                if (state.isAgentRunning && state.currentStep > 0) {
                    LinearProgressIndicator(
                        progress = { (state.currentStep.toFloat() / state.maxSteps.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(0.75f).height(5.dp).clip(RoundedCornerShape(4.dp)),
                        color = ArcCyan,
                        trackColor = PanelDark
                    )
                    OutlinedButton(
                        onClick = onCancelTask,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AlertRose)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = AlertRose, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("टास्क रोकें", color = AlertRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (state.partialTranscript.isNotBlank()) {
                    Text(
                        text = "\"${state.partialTranscript}\"",
                        color = TextHi,
                        fontSize = 12.sp
                    )
                }
                val modeLine = if (state.geminiApiKey.isNotBlank()) {
                    "🧠 ${state.selectedModel.displayName} • ${if (state.isVisionEnabled) "Vision" else "Tree"} • ${if (state.isPointerArrowEnabled) "120Hz Arrow" else "No Arrow"}"
                } else {
                    "⚡ Offline Mode (API Key जोड़कर AI Vision चलाएँ)"
                }
                Text(text = modeLine, color = TextMid, fontSize = 10.sp)
            }
        }

        // Inline Confirmation Gate Card for Post / Comment Submit / Send / Delete
        state.pendingConfirm?.let { confirm ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WarnAmber.copy(alpha = 0.14f)),
                border = BorderStroke(1.5.dp, WarnAmber)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("⚠️ पुष्टि ज़रूरी (Safety Confirm)", color = WarnAmber, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text(confirm.prompt, color = TextHi, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onConfirmDecision(true) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OkEmerald, contentColor = SpaceBg)
                        ) {
                            Text("✓ हाँ, पूरा करें", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onConfirmDecision(false) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AlertRose)
                        ) {
                            Text("✕ रोकें", color = AlertRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Quick Voice & YouTube Command Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "लाइक करो",
                "डबल टैप",
                "नीचे स्क्रॉल करो",
                "ऊपर स्क्रॉल करो",
                "कमेंट खोलो",
                "सब्सक्राइब करो",
                "YouTube खोलो",
                "टॉर्च चालू करो",
                "बैटरी बताओ"
            ).forEach { cmd ->
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSendText(cmd) },
                    shape = RoundedCornerShape(12.dp),
                    color = PanelDark,
                    border = BorderStroke(1.dp, BorderCyan)
                ) {
                    Text(
                        text = cmd,
                        color = ArcCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Command Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("आदेश लिखें (उदा: लाइक करो और कमेंट लिखो)...", color = TextMid, fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PanelDark,
                    unfocusedContainerColor = PanelDark,
                    focusedBorderColor = ArcCyan,
                    unfocusedBorderColor = BorderCyan,
                    focusedTextColor = TextHi,
                    unfocusedTextColor = TextHi
                )
            )
            Surface(
                onClick = {
                    val t = input.trim()
                    if (t.isNotEmpty()) {
                        input = ""
                        onSendText(t)
                    }
                },
                shape = CircleShape,
                color = ArcCyan,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = SpaceBg, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Chat Transcript
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.messages.takeLast(24).reversed().forEach { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (msg.fromUser) ArcBlue.copy(alpha = 0.14f) else CardSlate,
                    border = BorderStroke(1.dp, if (msg.fromUser) ArcBlue.copy(alpha = 0.4f) else BorderCyan)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (msg.fromUser) "आप" else "Imran Jarvis",
                                color = if (msg.fromUser) ArcBlue else ArcCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            msg.tag?.let {
                                Text(it, color = OkEmerald, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(msg.text, color = TextHi, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArcReactorOrb(state: OrbState, onClick: () -> Unit) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val pulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val rot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot"
    )
    val orbColor = when (state) {
        OrbState.LISTENING -> OkEmerald
        OrbState.THINKING -> WarnAmber
        OrbState.SPEAKING -> ArcBlue
        OrbState.IDLE -> ArcCyan
    }

    Box(
        modifier = Modifier
            .size(124.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(124.dp)) {
            val r = (size.minDimension / 2f) * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbColor.copy(alpha = 0.35f), Color.Transparent)
                ),
                radius = r
            )
            drawArc(
                color = orbColor.copy(alpha = 0.85f),
                startAngle = rot,
                sweepAngle = 220f,
                useCenter = false,
                style = Stroke(width = 6f)
            )
            drawArc(
                color = ArcBlue.copy(alpha = 0.55f),
                startAngle = -rot * 1.4f,
                sweepAngle = 140f,
                useCenter = false,
                style = Stroke(width = 4f)
            )
            drawCircle(color = PanelDark, radius = 32.dp.toPx())
            drawCircle(color = orbColor, radius = 32.dp.toPx(), style = Stroke(width = 3f))
        }
        Icon(
            imageVector = if (state == OrbState.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
            contentDescription = "Speak",
            tint = orbColor,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
fun ControlTab(
    state: JarvisUiState,
    isAccessibilityOn: Boolean,
    isOverlayRunning: Boolean,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleVision: (Boolean) -> Unit,
    onTogglePointerArrow: (Boolean) -> Unit,
    onToggleAutoVerify: (Boolean) -> Unit,
    onOpenAccessibility: () -> Unit,
    onDirectAction: (JarvisAction, String) -> Unit
) {
    var torchOn by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Screen Operator Setup Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, if (isAccessibilityOn) OkEmerald else WarnAmber)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (isAccessibilityOn) OkEmerald else WarnAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Screen Operator (Accessibility)", color = TextHi, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = if (isAccessibilityOn) "ON" else "OFF",
                        color = if (isAccessibilityOn) OkEmerald else WarnAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "v3.0 में Hybrid Smart Scroll, Multi-Window क्लिक, Clipboard टाइपिंग फ़ॉलबैक और GestureResultCallback सत्यापन जोड़ा गया है।",
                    color = TextMid,
                    fontSize = 11.sp
                )
                Button(
                    onClick = onOpenAccessibility,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAccessibilityOn) OkEmerald else WarnAmber,
                        contentColor = SpaceBg
                    )
                ) {
                    Text(
                        text = if (isAccessibilityOn) "✓ चालू है (सेटिंग खोलें)" else "Accessibility चालू करें",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Floating Mini-HUD + 120Hz Pointer Arrow + Vision + Auto-Verify
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, BorderCyan)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToggleRow(
                    title = "फ़्लोटिंग Jarvis Mini-HUD",
                    subtitle = "YouTube या किसी भी ऐप के बाहर से ही बोलें/चलाएँ",
                    checked = isOverlayRunning,
                    accent = ArcCyan,
                    onCheckedChange = onToggleOverlay
                )
                ToggleRow(
                    icon = Icons.Rounded.NearMe,
                    title = "120Hz पॉइंटर ऐरो & बॉक्स",
                    subtitle = "GPU-Accelerated चमकता ऐरो, डबल-टैप रिपल और टारगेट बॉक्स",
                    checked = state.isPointerArrowEnabled,
                    accent = ArcCyan,
                    onCheckedChange = onTogglePointerArrow
                )
                ToggleRow(
                    icon = Icons.Rounded.RemoveRedEye,
                    title = "लाइव स्क्रीन-विज़न (Android 11+)",
                    subtitle = "Gemini को स्क्रीन दिखाकर सटीक आइकन टैप कराएँ",
                    checked = state.isVisionEnabled,
                    accent = OkEmerald,
                    onCheckedChange = onToggleVision
                )
                ToggleRow(
                    icon = Icons.Rounded.Verified,
                    title = "ऑटो-वेरिफ़ाई (Self-Correct)",
                    subtitle = "टैप/स्क्रॉल के बाद स्क्रीन बदली या नहीं यह जाँचे",
                    checked = state.isAutoVerifyEnabled,
                    accent = ArcBlue,
                    onCheckedChange = onToggleAutoVerify
                )
            }
        }

        // Hardware & Touch Test Grid
        Text("त्वरित फ़ोन और टच-टेस्ट कंट्रोल", color = ArcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile(
                label = if (torchOn) "टॉर्च बंद" else "टॉर्च चालू",
                icon = Icons.Rounded.FlashlightOn,
                accent = if (torchOn) WarnAmber else ArcCyan,
                modifier = Modifier.weight(1f)
            ) {
                torchOn = !torchOn
                onDirectAction(JarvisAction.SetTorch(torchOn), "TORCH")
            }
            QuickTile("वॉल्यूम +", Icons.AutoMirrored.Rounded.VolumeUp, ArcCyan, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.VolumeAdjust("up"), "VOLUME")
            }
            QuickTile("ब्राइटनेस +", Icons.Rounded.Brightness6, ArcBlue, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.BrightnessAdjust("up"), "BRIGHTNESS")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("नीचे स्क्रॉल", Icons.Rounded.ArrowDownward, ArcBlue, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.Scroll("down"), "SCROLL")
            }
            QuickTile("ऊपर स्क्रॉल", Icons.Rounded.ArrowUpward, ArcBlue, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.Scroll("up"), "SCROLL")
            }
            QuickTile("डबल-टैप", Icons.Rounded.Favorite, AlertRose, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.DoubleTapAt(500f, 500f, true, "Double Tap"), "DOUBLE TAP")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("लाइक टैप", Icons.Rounded.ThumbUp, OkEmerald, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.TapText("Like"), "LIKE")
            }
            QuickTile("स्क्रीनशॉट", Icons.Rounded.Screenshot, OkEmerald, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.GlobalNav(GlobalNavAction.SCREENSHOT), "NAV")
            }
            QuickTile("नोटिफिकेशन", Icons.Rounded.Notifications, ArcCyan, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.GlobalNav(GlobalNavAction.NOTIFICATIONS), "NAV")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("बैटरी / RAM", Icons.Rounded.BatteryChargingFull, OkEmerald, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.DeviceStatus, "STATUS")
            }
            QuickTile("होम", Icons.Rounded.Home, TextHi, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.GlobalNav(GlobalNavAction.HOME), "NAV")
            }
            QuickTile("फ़ोन लॉक", Icons.Rounded.Lock, AlertRose, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.GlobalNav(GlobalNavAction.LOCK_SCREEN), "NAV")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("Wi-Fi", Icons.Rounded.CheckCircle, ArcCyan, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.OpenSetting(SettingTarget.WIFI), "SETTING")
            }
            QuickTile("120Hz डिस्प्ले", Icons.Rounded.Warning, WarnAmber, Modifier.weight(1f)) {
                onDirectAction(JarvisAction.OpenSetting(SettingTarget.DISPLAY), "SETTING")
            }
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            icon?.let {
                Icon(it, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Column {
                Text(title, color = TextHi, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = TextMid, fontSize = 10.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = SpaceBg, checkedTrackColor = accent)
        )
    }
}

@Composable
private fun QuickTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = CardSlate,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, color = TextHi, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun BrainTab(
    state: JarvisUiState,
    onSaveKey: (String) -> Unit,
    onTestApi: () -> Unit,
    onSelectModel: (GeminiModel) -> Unit,
    onSetWakeWord: (Boolean) -> Unit,
    onSetHindi: (Boolean) -> Unit,
    onSetTts: (Boolean) -> Unit,
    onClearHistory: () -> Unit
) {
    var keyDraft by remember(state.geminiApiKey) { mutableStateOf(state.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Latest Gemini Brain", color = TextHi, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = OkEmerald.copy(alpha = 0.16f)) {
                        Text(
                            text = "v1/interactions",
                            color = OkEmerald,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "लेटेस्ट Gemini Interactions API (`gemini-helium` डिफ़ॉल्ट)। Google AI Studio से अपनी निजी Key यहाँ सेव करें और 'कनेक्शन टेस्ट' से जाँचें।",
                    color = TextMid,
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("Gemini API Key (AIza...)", color = TextMid, fontSize = 11.sp) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = TextMid
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PanelDark,
                        unfocusedContainerColor = PanelDark,
                        focusedBorderColor = ArcCyan,
                        unfocusedBorderColor = BorderCyan,
                        focusedTextColor = TextHi,
                        unfocusedTextColor = TextHi
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveKey(keyDraft) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = SpaceBg)
                    ) {
                        Text("Key सेव करें", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (keyDraft.trim() != state.geminiApiKey) onSaveKey(keyDraft)
                            onTestApi()
                        },
                        enabled = !state.isTestingApi,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OkEmerald)
                    ) {
                        Text(
                            if (state.isTestingApi) "टेस्टिंग..." else "API टेस्ट करें",
                            color = OkEmerald,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                state.apiTestResult?.let { res ->
                    Text(
                        text = res,
                        color = if (res.startsWith("✓")) OkEmerald else AlertRose,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Model Selector Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, BorderCyan)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gemini मॉडल चुनें", color = ArcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                GeminiModel.entries.forEach { model ->
                    val selected = model == state.selectedModel
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectModel(model) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ArcCyan.copy(alpha = 0.14f) else PanelDark,
                        border = BorderStroke(1.dp, if (selected) ArcCyan else BorderCyan)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(model.displayName, color = if (selected) ArcCyan else TextHi, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(model.subtitle, color = TextMid, fontSize = 10.sp)
                            }
                            Text(
                                text = if (selected) "✓ ${model.shortBadge}" else model.shortBadge,
                                color = if (selected) OkEmerald else TextMid,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, BorderCyan)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleRow(
                    title = "Wake-Word फ़िल्टर (\"जार्विस\")",
                    subtitle = "चालू रखने पर फ़ालतू बातचीत इग्नोर होगी — सिर्फ़ ज़रूरी आदेश चलेंगे",
                    checked = state.isWakeWordRequired,
                    accent = OkEmerald,
                    onCheckedChange = onSetWakeWord
                )
                ToggleRow(
                    title = "हिंदी वॉइस (hi-IN)",
                    subtitle = "बंद करने पर English (en-IN) उपयोग होगी",
                    checked = state.isHindiVoice,
                    accent = ArcCyan,
                    onCheckedChange = onSetHindi
                )
                ToggleRow(
                    title = "बोलकर जवाब दें (TTS)",
                    subtitle = "बोलते समय Hands-Free माइक अपने-आप म्यूट रहेगा",
                    checked = state.isTtsEnabled,
                    accent = OkEmerald,
                    onCheckedChange = onSetTts
                )
                OutlinedButton(
                    onClick = onClearHistory,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AlertRose.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = AlertRose, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("चैट और एक्शन लॉग साफ़ करें", color = AlertRose, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SafetyTab(
    state: JarvisUiState,
    onToggleConfirmBeforePost: (Boolean) -> Unit
) {
    val fmt = remember { SimpleDateFormat("hh:mm:ss a", Locale("en", "IN")) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = OkEmerald.copy(alpha = 0.09f)),
            border = BorderStroke(1.dp, OkEmerald.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = OkEmerald, modifier = Modifier.size(28.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("सक्रिय सुरक्षा लॉक (Anti-Misclick + Vision Guard)", color = OkEmerald, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "UPI / बैंक ऐप्स (GPay, PhonePe, Paytm, BHIM, ICICI, HDFC, SBI, Axis), ImranCoinWallet, और किसी भी पासवर्ड/PIN/OTP फ़ील्ड में ऑटो-क्लिक, टाइप और स्क्रीनशॉट-विज़न हमेशा ब्लॉक रहेगा।",
                        color = TextHi,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.6f))
        ) {
            ToggleRow(
                title = "Post / Send / Delete से पहले पूछें",
                subtitle = "YouTube कमेंट पोस्ट, मैसेज भेजने या डिलीट करने से पहले HUD पर Confirm बटन दिखेगा",
                checked = state.isConfirmBeforePost,
                accent = WarnAmber,
                onCheckedChange = onToggleConfirmBeforePost
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.dp, BorderCyan)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("प्रोटेक्टेड ऐप्स (${JarvisSafetyGuard.PROTECTED_PACKAGES.size})", color = ArcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = JarvisSafetyGuard.PROTECTED_PACKAGES.joinToString("\n• ", prefix = "• "),
                    color = TextMid,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Text("लाइव एक्शन लॉग (${state.actionLogs.size})", color = ArcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (state.actionLogs.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CardSlate),
                border = BorderStroke(1.dp, BorderCyan)
            ) {
                Text("अभी कोई एक्शन नहीं चला है।", color = TextMid, fontSize = 11.sp, modifier = Modifier.padding(14.dp))
            }
        } else {
            state.actionLogs.forEach { log ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CardSlate,
                    border = BorderStroke(1.dp, if (log.success) OkEmerald.copy(alpha = 0.4f) else AlertRose.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = (if (log.success) "✓ " else "✕ ") + log.actionLabel,
                                color = if (log.success) OkEmerald else AlertRose,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(fmt.format(Date(log.timestampMs)), color = TextMid, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(log.detail, color = TextHi, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
