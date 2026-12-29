package com.imran.framegen.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.framegen.engine.DeviceStats
import com.imran.framegen.ui.theme.AmberWarn
import com.imran.framegen.ui.theme.BgDark
import com.imran.framegen.ui.theme.BorderDark
import com.imran.framegen.ui.theme.CardDark
import com.imran.framegen.ui.theme.CyanAccent
import com.imran.framegen.ui.theme.MintGlow
import com.imran.framegen.ui.theme.RoseAlert
import com.imran.framegen.ui.theme.SurfaceDark
import com.imran.framegen.ui.theme.TextPrimary
import com.imran.framegen.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun MonitorScreen(
    stats: DeviceStats,
    isHi: Boolean,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Device Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stats.model.ifBlank { "Android Device" }, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${stats.socModel} • ${stats.androidVersion}", color = CyanAccent, fontSize = 11.sp)
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MintGlow)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniTile(
                        title = if (isHi) "सक्रिय डिस्प्ले" else "Active Hz",
                        value = "${stats.activeRefreshRateHz.roundToInt()} Hz",
                        accent = if (stats.activeRefreshRateHz >= 115f) MintGlow else AmberWarn,
                        icon = Icons.Rounded.Speed,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        title = if (isHi) "बैटरी तापमान" else "Batt Temp",
                        value = "${String.format("%.1f", stats.batteryTempC)}°C",
                        accent = if (stats.batteryTempC >= 42f) RoseAlert else CyanAccent,
                        icon = Icons.Rounded.BatteryChargingFull,
                        modifier = Modifier.weight(1f)
                    )
                }

                val ramFrac = if (stats.totalRamMb > 0) stats.usedRamMb.toFloat() / stats.totalRamMb.toFloat() else 0f
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("RAM", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = String.format("%.1f / %.1f GB", stats.usedRamMb / 1024.0, stats.totalRamMb / 1024.0),
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                LinearProgressIndicator(
                    progress = { ramFrac.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = CyanAccent,
                    trackColor = SurfaceDark
                )

                Text(
                    text = if (isHi) {
                        "सपोर्टेड रिफ़्रेश रेट: ${stats.supportedRefreshRates.joinToString(" / ") { "${it.roundToInt()}Hz" }}\nहार्डवेयर H.264 एनकोडर (1080p Max): ~${stats.maxAvc1080pFps} FPS"
                    } else {
                        "Supported Refresh Rates: ${stats.supportedRefreshRates.joinToString(" / ") { "${it.roundToInt()}Hz" }}\nHW H.264 Encoder (1080p Max): ~${stats.maxAvc1080pFps} FPS"
                    },
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                Button(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark, contentColor = MintGlow),
                    border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHi) "Display Settings खोलें (120Hz चुनें)" else "Open Display Settings (120Hz)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // OnePlus 11 Smooth Gaming Guide
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isHi) "OnePlus 11 (Snapdragon 8 Gen 2) बेस्ट सेटिंग्स" else "OnePlus 11 Optimal Settings",
                    color = MintGlow,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isHi) {
                        "• Screen Refresh Rate को High (120 Hz) पर सेट करें।\n" +
                            "• Battery में High Performance Mode ऑन रखें।\n" +
                            "• PUBG Mobile में Graphics: Smooth → Ultra Extreme (120 FPS) ऑफ़िशियल है।\n" +
                            "• BGMI में Smooth + 90 FPS सबसे स्मूथ और पूरी तरह बैन-फ़्री है।\n" +
                            "• iQOO 15R का 144 FPS उसके अलग Q2 डिस्प्ले चिप से आता है; कोई सामान्य APK लाइव गेम में बिना लैग/बैन वह नहीं कर सकता।"
                    } else {
                        "• Set Screen Refresh Rate to High (120 Hz).\n" +
                            "• Enable High Performance Mode in Battery settings.\n" +
                            "• PUBG Mobile supports official 120 FPS (Smooth + Ultra Extreme).\n" +
                            "• BGMI runs smoothly at 90 FPS (ban-free).\n" +
                            "• iQOO 15R achieves 144 FPS via its dedicated Q2 hardware display chip."
                    },
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Safety Badge
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MintGlow.copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MintGlow, modifier = Modifier.size(28.dp))
                Text(
                    text = if (isHi) {
                        "100% सुरक्षित व बैन-फ़्री: यह ऐप किसी भी गेम की फ़ाइल या मेमोरी से छेड़छाड़ नहीं करता — केवल रिकॉर्ड किए गए वीडियो और आपके डिस्प्ले का उपयोग करता है।"
                    } else {
                        "100% Safe & Ban-Free: Never modifies any game files or memory — operates purely on recorded videos and your display."
                    },
                    color = TextPrimary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun StatMiniTile(
    title: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = BgDark,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(title, color = TextSecondary, fontSize = 10.sp)
            }
            Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
        }
    }
}
