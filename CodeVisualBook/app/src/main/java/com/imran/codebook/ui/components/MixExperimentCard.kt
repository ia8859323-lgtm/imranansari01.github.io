package com.imran.codebook.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.codebook.engine.CodeExperimentEngine
import com.imran.codebook.model.ExperimentPreset
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixResult
import com.imran.codebook.model.MixValueType
import com.imran.codebook.model.MixVerdict
import com.imran.codebook.ui.theme.BorderGlow
import com.imran.codebook.ui.theme.CardSlate
import com.imran.codebook.ui.theme.CodeBg
import com.imran.codebook.ui.theme.CyanGlow
import com.imran.codebook.ui.theme.EmeraldOk
import com.imran.codebook.ui.theme.PanelDark
import com.imran.codebook.ui.theme.SpaceBg
import com.imran.codebook.ui.theme.TextHi
import com.imran.codebook.ui.theme.TextMid
import com.imran.codebook.ui.theme.VioletGlow
import kotlin.math.roundToInt

/**
 * Interactive Experimental Mix-Lab Game embedded on every chapter page AND global Sandbox.
 * Mix ANY data types & operators, watch the animated verdict reaction, and learn WHY it works,
 * coerces, or throws a real error!
 */
@Composable
fun MixExperimentCard(
    lang: LangId,
    presets: List<ExperimentPreset>,
    cardKey: String,
    allowLanguageSwitch: Boolean = false,
    onLanguageChange: ((LangId) -> Unit)? = null,
    onExperimentEvaluated: (MixResult, String) -> Unit
) {
    val initial = presets.firstOrNull()
    var leftType by remember(cardKey) { mutableStateOf(initial?.leftType ?: MixValueType.STRING) }
    var leftVal by remember(cardKey) { mutableStateOf(initial?.leftValue ?: "5") }
    var operator by remember(cardKey) { mutableStateOf(initial?.operator ?: MixOperator.PLUS) }
    var rightType by remember(cardKey) { mutableStateOf(initial?.rightType ?: MixValueType.INT) }
    var rightVal by remember(cardKey) { mutableStateOf(initial?.rightValue ?: "5") }

    var result by remember(cardKey, lang) {
        mutableStateOf(CodeExperimentEngine.evaluate(lang, leftVal, leftType, operator, rightVal, rightType))
    }
    var runTrigger by remember { mutableStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(runTrigger) {
        if (runTrigger > 0 && result.verdict == MixVerdict.ERROR) {
            listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    fun runMix(lVal: String, lType: MixValueType, op: MixOperator, rVal: String, rType: MixValueType) {
        val evaluated = CodeExperimentEngine.evaluate(lang, lVal, lType, op, rVal, rType)
        result = evaluated
        runTrigger++
        onExperimentEvaluated(evaluated, "${lang.badge}:${lType.shortName}:${op.symbol}:${rType.shortName}")
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardSlate,
        border = BorderStroke(1.2.dp, VioletGlow.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Science, contentDescription = null, tint = VioletGlow, modifier = Modifier.size(20.dp))
                Column {
                    Text("एक्सपेरिमेंट मिक्स-लैब (गेम ज़ोन)", color = TextHi, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text("कोई भी कोड/डेटा मिक्स करें और देखें: सही, चेतावनी या एरर!", color = TextMid, fontSize = 10.sp)
                }
            }

            // Optional Language Switcher (used in global Sandbox to compare same mix across languages!)
            if (allowLanguageSwitch && onLanguageChange != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LangId.entries.forEach { item ->
                        val selected = item == lang
                        val accent = Color(item.accentHex)
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onLanguageChange(item) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.22f) else PanelDark,
                            border = BorderStroke(1.dp, if (selected) accent else BorderGlow)
                        ) {
                            Text(
                                item.title,
                                color = if (selected) accent else TextMid,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 1-Tap Experiment Presets
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                leftVal = preset.leftValue
                                leftType = preset.leftType
                                operator = preset.operator
                                rightVal = preset.rightValue
                                rightType = preset.rightType
                                runMix(preset.leftValue, preset.leftType, preset.operator, preset.rightValue, preset.rightType)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = PanelDark,
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "⚡ ${preset.title}",
                                color = CyanGlow,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Left Operand Type Picker + Value Input
            Text("1) बायाँ डेटा (Left Input)", color = TextMid, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            TypeChipRow(selected = leftType) { newType ->
                leftType = newType
                leftVal = defaultValueFor(newType)
            }
            OutlinedTextField(
                value = leftVal,
                onValueChange = { leftVal = it },
                singleLine = true,
                label = { Text("वैल्यू (${leftType.shortName})", color = TextMid, fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CodeBg,
                    unfocusedContainerColor = CodeBg,
                    focusedBorderColor = Color(leftType.badgeHex),
                    unfocusedBorderColor = BorderGlow,
                    focusedTextColor = TextHi,
                    unfocusedTextColor = TextHi
                )
            )

            // Operator Selector
            Text("2) ऑपरेटर / एक्शन चुनें", color = TextMid, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MixOperator.entries.forEach { op ->
                    val sel = op == operator
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { operator = op },
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) VioletGlow else PanelDark,
                        border = BorderStroke(1.dp, if (sel) VioletGlow else BorderGlow)
                    ) {
                        Text(
                            text = op.symbol,
                            color = if (sel) SpaceBg else TextHi,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Right Operand (hidden for unary .length)
            if (operator != MixOperator.METHOD_LEN) {
                Text(
                    if (operator == MixOperator.INDEX) "3) इंडेक्स / चाबी (Key)" else "3) दायाँ डेटा (Right Input)",
                    color = TextMid, fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
                TypeChipRow(selected = rightType) { newType ->
                    rightType = newType
                    rightVal = defaultValueFor(newType)
                }
                OutlinedTextField(
                    value = rightVal,
                    onValueChange = { rightVal = it },
                    singleLine = true,
                    label = { Text("वैल्यू (${rightType.shortName})", color = TextMid, fontSize = 10.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CodeBg,
                        unfocusedContainerColor = CodeBg,
                        focusedBorderColor = Color(rightType.badgeHex),
                        unfocusedBorderColor = BorderGlow,
                        focusedTextColor = TextHi,
                        unfocusedTextColor = TextHi
                    )
                )
            }

            // Run Experiment Button
            Button(
                onClick = { runMix(leftVal, leftType, operator, rightVal, rightType) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = SpaceBg)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("मिक्स करें & रिज़ल्ट देखें (+10 XP)", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }

            // Animated Result Reaction Card
            val vColor = Color(result.verdict.hex)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                shape = RoundedCornerShape(14.dp),
                color = vColor.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, vColor)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(result.verdict.labelHi, color = vColor, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Text(result.outputType, color = TextMid, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CodeBg)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "${lang.badge}> ${result.codePreview}\n⇒ ${result.outputValue}",
                            color = vColor,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text("क्यों? ${result.reasonHi}", color = TextHi, fontSize = 11.5.sp)
                    Text("कहाँ यूज़ होगा: ${result.usedWhereHi}", color = TextMid, fontSize = 10.5.sp)
                    Text("💡 टिप: ${result.tipHi}", color = CyanGlow, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TypeChipRow(selected: MixValueType, onSelect: (MixValueType) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MixValueType.entries.forEach { t ->
            val col = Color(t.badgeHex)
            val isSel = t == selected
            Surface(
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(t) },
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) col.copy(alpha = 0.25f) else PanelDark,
                border = BorderStroke(1.dp, if (isSel) col else BorderGlow)
            ) {
                Text(
                    text = t.shortName,
                    color = if (isSel) col else TextMid,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun defaultValueFor(type: MixValueType): String = when (type) {
    MixValueType.STRING -> "5"
    MixValueType.INT -> "5"
    MixValueType.FLOAT -> "2.5"
    MixValueType.BOOLEAN -> "true"
    MixValueType.NULL -> "null"
    MixValueType.LIST -> "[10,20,30]"
    MixValueType.MAP -> "{\"name\":\"Imran\"}"
    MixValueType.CHAR -> "A"
}
