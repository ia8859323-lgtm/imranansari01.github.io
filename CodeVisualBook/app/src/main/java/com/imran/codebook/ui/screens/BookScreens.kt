package com.imran.codebook.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.codebook.data.BookRepository
import com.imran.codebook.model.ChapterPage
import com.imran.codebook.model.ExperimentPreset
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixResult
import com.imran.codebook.model.MixValueType
import com.imran.codebook.ui.BookUiState
import com.imran.codebook.ui.components.ConceptVisualizerCard
import com.imran.codebook.ui.components.MixExperimentCard
import com.imran.codebook.ui.theme.AmberWarn
import com.imran.codebook.ui.theme.BorderGlow
import com.imran.codebook.ui.theme.CardSlate
import com.imran.codebook.ui.theme.CodeBg
import com.imran.codebook.ui.theme.CyanGlow
import com.imran.codebook.ui.theme.EmeraldOk
import com.imran.codebook.ui.theme.PanelDark
import com.imran.codebook.ui.theme.RoseErr
import com.imran.codebook.ui.theme.SpaceBg
import com.imran.codebook.ui.theme.TextHi
import com.imran.codebook.ui.theme.TextMid
import com.imran.codebook.ui.theme.VioletGlow

@Composable
fun LibraryHomeScreen(
    state: BookUiState,
    onSearchChange: (String) -> Unit,
    onOpenLanguage: (LangId) -> Unit,
    onOpenPage: (ChapterPage) -> Unit
) {
    val totalPages = BookRepository.allPages.size
    val readCount = state.progress.readPageIds.size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero Progress Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.2.dp, CyanGlow.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("8 भाषाएँ • $totalPages एनिमेटेड पेज", color = CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("हर कोड को देखकर & खेलकर सीखें", color = TextHi, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = EmeraldOk.copy(alpha = 0.16f)) {
                        Text(
                            text = "LVL ${state.progress.level} • ${state.progress.xp} XP",
                            color = EmeraldOk,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { (readCount.toFloat() / totalPages.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = EmeraldOk,
                    trackColor = PanelDark
                )
                Text(
                    "पढ़े गए पेज: $readCount / $totalPages  •  मिक्स एक्सपेरिमेंट: ${state.progress.experimentsRun}",
                    color = TextMid,
                    fontSize = 10.sp
                )
            }
        }

        // Global Search Bar
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = CyanGlow) },
            placeholder = { Text("कोई टॉपिक खोजें (उदा: Pointer, Loop, SQL, Flex)...", color = TextMid, fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = PanelDark,
                unfocusedContainerColor = PanelDark,
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = BorderGlow,
                focusedTextColor = TextHi,
                unfocusedTextColor = TextHi
            )
        )

        if (state.searchQuery.isNotBlank()) {
            val matches = BookRepository.search(state.searchQuery)
            Text("खोज परिणाम (${matches.size})", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (matches.isEmpty()) {
                Text("कोई चैप्टर नहीं मिला। दूसरा शब्द आज़माएँ।", color = TextMid, fontSize = 12.sp)
            } else {
                matches.forEach { page ->
                    ChapterListCard(
                        page = page,
                        isRead = page.id in state.progress.readPageIds,
                        isBookmarked = page.id in state.progress.bookmarkedIds,
                        onClick = { onOpenPage(page) }
                    )
                }
            }
        } else {
            Text("कोडिंग भाषाएँ (Subjects)", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            BookRepository.allLanguages.forEach { lang ->
                val pages = BookRepository.pagesFor(lang)
                val done = pages.count { it.id in state.progress.readPageIds }
                val accent = Color(lang.accentHex)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenLanguage(lang) },
                    shape = RoundedCornerShape(16.dp),
                    color = CardSlate,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lang.badge, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lang.title, color = TextHi, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                Text(lang.taglineHi, color = TextMid, fontSize = 10.5.sp)
                            }
                            Text(
                                text = "$done/${pages.size}",
                                color = if (done == pages.size) EmeraldOk else accent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text("कहाँ यूज़: ${lang.usedForHi}", color = accent.copy(alpha = 0.85f), fontSize = 10.sp)
                        LinearProgressIndicator(
                            progress = { (done.toFloat() / pages.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                            color = accent,
                            trackColor = PanelDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChaptersListScreen(
    lang: LangId,
    state: BookUiState,
    onBack: () -> Unit,
    onOpenPage: (ChapterPage) -> Unit
) {
    val accent = Color(lang.accentHex)
    val pages = BookRepository.pagesFor(lang)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(36.dp).clip(CircleShape).background(PanelDark)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = CyanGlow)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("${lang.title} • ${pages.size} अध्याय", color = accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(lang.taglineHi, color = TextMid, fontSize = 11.sp)
            }
        }
        pages.forEach { page ->
            ChapterListCard(
                page = page,
                isRead = page.id in state.progress.readPageIds,
                isBookmarked = page.id in state.progress.bookmarkedIds,
                onClick = { onOpenPage(page) }
            )
        }
    }
}

@Composable
private fun ChapterListCard(
    page: ChapterPage,
    isRead: Boolean,
    isBookmarked: Boolean,
    onClick: () -> Unit
) {
    val accent = Color(page.lang.accentHex)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = CardSlate,
        border = BorderStroke(1.dp, if (isRead) EmeraldOk.copy(alpha = 0.5f) else BorderGlow)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text("${page.number}", color = accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(page.titleHi, color = TextHi, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("${page.lang.badge} • ${page.titleEn} • ${page.animKind.labelHi}", color = TextMid, fontSize = 10.sp)
            }
            if (isBookmarked) Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
            if (isRead) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ChapterReaderScreen(
    page: ChapterPage,
    state: BookUiState,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleRead: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyCodeToast: () -> Unit,
    onExperimentEvaluated: (MixResult, String) -> Unit
) {
    val accent = Color(page.lang.accentHex)
    val isRead = page.id in state.progress.readPageIds
    val isBookmarked = page.id in state.progress.bookmarkedIds
    val clipboard = LocalClipboardManager.current
    val siblings = BookRepository.pagesFor(page.lang)
    val idx = siblings.indexOfFirst { it.id == page.id }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Page Header
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(36.dp).clip(CircleShape).background(PanelDark)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = CyanGlow)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("${page.lang.title} • पेज ${page.number}/${siblings.size}", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(page.titleHi, color = TextHi, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Bookmark",
                    tint = if (isBookmarked) AmberWarn else TextMid
                )
            }
        }

        // 1. TOP LIVE ANIMATED VISUALIZER
        ConceptVisualizerCard(
            animKind = page.animKind,
            accent = accent,
            stepsHi = page.visualStepsHi,
            pageKey = page.id
        )

        // 2. SIMPLE HINDI EXPLANATION
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CardSlate,
            border = BorderStroke(1.dp, BorderGlow)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("📖 आसान भाषा में समझें (${page.titleEn})", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(page.summaryHi, color = TextHi, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }

        // 3. REAL CODE BLOCK (COPYABLE)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CodeBg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${page.lang.badge} उदाहरण कोड", color = accent, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                            clipboard.setText(AnnotatedString(page.codeSnippet))
                            onCopyCodeToast()
                        },
                        color = PanelDark
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(13.dp))
                            Text("कॉपी", color = CyanGlow, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    text = page.codeSnippet,
                    color = EmeraldOk,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 18.sp
                )
            }
        }

        // 4. WHERE IT'S USED + COMMON MISTAKE
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = EmeraldOk.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("🌍 कहाँ और कैसे यूज़ होता है?", color = EmeraldOk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Text(page.usedWhereHi, color = TextHi, fontSize = 11.5.sp)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = RoseErr.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, RoseErr.copy(alpha = 0.45f))
        ) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = RoseErr, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("आम गलती (बचें!)", color = RoseErr, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(page.commonMistakeHi, color = TextHi, fontSize = 11.5.sp)
                }
            }
        }

        // 5. EMBEDDED EXPERIMENTAL MIX-LAB GAME ON EVERY PAGE
        MixExperimentCard(
            lang = page.lang,
            presets = page.presets,
            cardKey = page.id,
            onExperimentEvaluated = onExperimentEvaluated
        )

        // 6. Mark Complete + Prev/Next Page Controls
        Button(
            onClick = onToggleRead,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRead) PanelDark else EmeraldOk,
                contentColor = if (isRead) EmeraldOk else SpaceBg
            ),
            border = if (isRead) BorderStroke(1.dp, EmeraldOk) else null
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRead) "✓ यह पेज पूरा पढ़ा हुआ है" else "पेज पूरा मार्क करें (+25 XP)", fontWeight = FontWeight.Bold)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onPrev,
                enabled = idx > 0,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderGlow)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("पिछला पेज", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = onNext,
                enabled = idx in 0 until siblings.lastIndex,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CyanGlow)
            ) {
                Text("अगला पेज", color = CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun SandboxMixScreen(
    state: BookUiState,
    onLanguageChange: (LangId) -> Unit,
    onExperimentEvaluated: (MixResult, String) -> Unit
) {
    val crossLangPresets = listOf(
        ExperimentPreset("\"5\" + 5 तुलना", "5", MixValueType.STRING, MixOperator.PLUS, "5", MixValueType.INT),
        ExperimentPreset("5 / 2 भाग", "5", MixValueType.INT, MixOperator.DIVIDE, "2", MixValueType.INT),
        ExperimentPreset("10 / 0 क्रैश या Infinity?", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
        ExperimentPreset("null.length सुरक्षा", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
        ExperimentPreset("'A' + 1 ASCII जादू", "A", MixValueType.CHAR, MixOperator.PLUS, "1", MixValueType.INT),
        ExperimentPreset("[1,2] + [3,4] लिस्ट", "[1,2]", MixValueType.LIST, MixOperator.PLUS, "[3,4]", MixValueType.LIST),
        ExperimentPreset("5 === \"5\" Strict", "5", MixValueType.INT, MixOperator.STRICT_EQ, "5", MixValueType.STRING),
        ExperimentPreset("बाहर का इंडेक्स [9]", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "9", MixValueType.INT)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = VioletGlow.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("🧪 फ्री कोड मिक्स सैंडबॉक्स", color = VioletGlow, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "ऊपर से भाषा बदलें (Python ↔ JS ↔ Kotlin ↔ Java ↔ C++ ↔ SQL) और वही कोड मिक्स करके देखें कि हर भाषा अलग रिज़ल्ट या एरर क्यों देती है!",
                    color = TextHi,
                    fontSize = 11.5.sp
                )
            }
        }
        MixExperimentCard(
            lang = state.sandboxLang,
            presets = crossLangPresets,
            cardKey = "global_sandbox",
            allowLanguageSwitch = true,
            onLanguageChange = onLanguageChange,
            onExperimentEvaluated = onExperimentEvaluated
        )
    }
}

@Composable
fun ProgressScreen(
    state: BookUiState,
    onOpenPage: (ChapterPage) -> Unit
) {
    val p = state.progress
    val totalPages = BookRepository.allPages.size
    val bookmarkedPages = BookRepository.allPages.filter { it.id in p.bookmarkedIds }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = CardSlate),
            border = BorderStroke(1.2.dp, AmberWarn.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(40.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("लेवल ${p.level} • ${p.levelTitleHi}", color = AmberWarn, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("कुल XP: ${p.xp} • अगले लेवल में ${150 - (p.xp % 150)} XP बाक़ी", color = TextMid, fontSize = 11.sp)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("पढ़े गए पेज", "${p.readPageIds.size}/$totalPages", EmeraldOk, Modifier.weight(1f))
            StatTile("एक्सपेरिमेंट", "${p.experimentsRun}", CyanGlow, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("एरर खोजे!", "${p.errorsDiscovered}", RoseErr, Modifier.weight(1f))
            StatTile("सही कॉम्बो", "${p.uniqueCombos.size}", VioletGlow, Modifier.weight(1f))
        }

        Text("★ बुकमार्क किए गए पेज (${bookmarkedPages.size})", color = AmberWarn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (bookmarkedPages.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CardSlate,
                border = BorderStroke(1.dp, BorderGlow)
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = TextMid)
                    Text("किसी भी पेज के ऊपर ★ आइकन दबाकर यहाँ सेव करें।", color = TextMid, fontSize = 11.5.sp)
                }
            }
        } else {
            bookmarkedPages.forEach { page ->
                ChapterListCard(
                    page = page,
                    isRead = page.id in p.readPageIds,
                    isBookmarked = true,
                    onClick = { onOpenPage(page) }
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CardSlate,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = accent, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            Text(label, color = TextMid, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
