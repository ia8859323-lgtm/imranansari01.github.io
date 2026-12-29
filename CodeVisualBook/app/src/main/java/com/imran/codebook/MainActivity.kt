package com.imran.codebook

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.codebook.ui.BookTab
import com.imran.codebook.ui.BookViewModel
import com.imran.codebook.ui.screens.ChapterReaderScreen
import com.imran.codebook.ui.screens.ChaptersListScreen
import com.imran.codebook.ui.screens.LibraryHomeScreen
import com.imran.codebook.ui.screens.ProgressScreen
import com.imran.codebook.ui.screens.SandboxMixScreen
import com.imran.codebook.ui.theme.BorderGlow
import com.imran.codebook.ui.theme.CodeVisualTheme
import com.imran.codebook.ui.theme.CyanGlow
import com.imran.codebook.ui.theme.EmeraldOk
import com.imran.codebook.ui.theme.PanelDark
import com.imran.codebook.ui.theme.SpaceBg
import com.imran.codebook.ui.theme.TextHi
import com.imran.codebook.ui.theme.TextMid

class MainActivity : ComponentActivity() {

    private val viewModel: BookViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060B16")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060B16"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            CodeVisualTheme {
                CodeVisualApp(viewModel)
            }
        }
    }
}

@Composable
private fun CodeVisualApp(viewModel: BookViewModel) {
    val state by viewModel.state.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMsg) {
        state.toastMsg?.let { msg ->
            snackbarHost.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = state.activeTab == BookTab.LIBRARY && (state.activePage != null || state.selectedLang != null)) {
        viewModel.navigateBack()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        containerColor = SpaceBg,
        snackbarHost = {
            SnackbarHost(snackbarHost) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = EmeraldOk,
                    contentColor = SpaceBg,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        topBar = {
            Surface(color = PanelDark, shadowElevation = 4.dp) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CODEVISUAL BOOK", color = TextHi, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text("v${BuildConfig.VERSION_NAME} • ऑफ़लाइन एनिमेटेड कोडिंग बुक", color = EmeraldOk, fontSize = 10.sp)
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = CyanGlow.copy(alpha = 0.14f)) {
                            Text(
                                text = "LVL ${state.progress.level}",
                                color = CyanGlow,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderGlow))
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = PanelDark) {
                listOf(
                    Triple(BookTab.LIBRARY, "किताबें", Icons.Rounded.MenuBook),
                    Triple(BookTab.SANDBOX, "मिक्स लैब", Icons.Rounded.Science),
                    Triple(BookTab.PROGRESS, "प्रोग्रेस", Icons.Rounded.EmojiEvents)
                ).forEach { (tab, label, icon) ->
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(21.dp)) },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SpaceBg,
                            selectedTextColor = CyanGlow,
                            indicatorColor = CyanGlow,
                            unselectedIconColor = TextMid,
                            unselectedTextColor = TextMid
                        )
                    )
                }
            }
        }
    ) { padding ->
        val scrollState = rememberScrollState()
        LaunchedEffect(state.activeTab, state.selectedLang, state.activePage) {
            scrollState.scrollTo(0)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(14.dp)
        ) {
            AnimatedContent(
                targetState = Triple(state.activeTab, state.selectedLang, state.activePage?.id),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "book_nav"
            ) { (tab, lang, _) ->
                when (tab) {
                    BookTab.LIBRARY -> when {
                        state.activePage != null -> ChapterReaderScreen(
                            page = state.activePage!!,
                            state = state,
                            onBack = { viewModel.navigateBack() },
                            onPrev = { viewModel.moveRelativePage(-1) },
                            onNext = { viewModel.moveRelativePage(1) },
                            onToggleRead = { viewModel.toggleRead(state.activePage!!.id) },
                            onToggleBookmark = { viewModel.toggleBookmark(state.activePage!!.id) },
                            onCopyCodeToast = { viewModel.showToast("✓ कोड कॉपी हो गया!") },
                            onExperimentEvaluated = { res, key -> viewModel.recordExperiment(res, key) }
                        )
                        lang != null -> ChaptersListScreen(
                            lang = lang,
                            state = state,
                            onBack = { viewModel.navigateBack() },
                            onOpenPage = { viewModel.openPage(it) }
                        )
                        else -> LibraryHomeScreen(
                            state = state,
                            onSearchChange = { viewModel.updateSearch(it) },
                            onOpenLanguage = { viewModel.openLanguage(it) },
                            onOpenPage = { viewModel.openPage(it) }
                        )
                    }
                    BookTab.SANDBOX -> SandboxMixScreen(
                        state = state,
                        onLanguageChange = { viewModel.setSandboxLang(it) },
                        onExperimentEvaluated = { res, key -> viewModel.recordExperiment(res, key) }
                    )
                    BookTab.PROGRESS -> ProgressScreen(
                        state = state,
                        onOpenPage = { viewModel.openPage(it) }
                    )
                }
            }
        }
    }
}
