package com.faracreative.workvault

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faracreative.workvault.export.Exporter
import com.faracreative.workvault.pc.PcState
import com.faracreative.workvault.ui.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    private fun lockOn() = com.faracreative.workvault.data.Repo.settings.lockOn.value &&
        (getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure
    fun markUnlocked() { locked = false; stoppedAt = System.currentTimeMillis() }
    fun authIntent(): Intent? = (getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).createConfirmDeviceCredentialIntent("WorkVault terkunci", "Buka dengan kunci layar HP")

    override fun onStop() { super.onStop(); stoppedAt = System.currentTimeMillis() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked = lockOn()
        handleIntent(intent)
        if (!Repo0.settings.onboardingDone && savedInstanceState == null) vm.sheet = Sheet.Onboard
        setContent {
            val theme by vm.settings.theme.collectAsStateWithLifecycle()
            val font by vm.settings.fontScale.collectAsStateWithLifecycle()
            WvTheme(theme, font) { Root(vm) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) vm.checkClipboard(getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIntent(intent) }

    private fun handleIntent(i: Intent?) {
        if (i?.getBooleanExtra("openUpdate", false) == true) vm.sheet = Sheet.Control("update")
        val id = i?.getLongExtra("openId", -1L) ?: -1L
        if (id > 0) vm.openDetail(id)
    }

    override fun onResume() {
        super.onResume()
        if (lockOn()) {
            if (com.faracreative.workvault.data.Repo.settings.blockShot.value) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            if (!locked && stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > com.faracreative.workvault.data.Repo.settings.lockSec.value * 1000L) locked = true
        } else { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE); locked = false }
        com.faracreative.workvault.work.Jobs.enrichLinks(this)
        com.faracreative.workvault.update.Updater.maybeCheck(this)
        vm.reconcile()
        vm.refreshHealth(); vm.onResumeCheck(); vm.scanQuick(); Exporter.clearOld(this)
    }
}

private object Repo0 { val settings get() = com.faracreative.workvault.data.Repo.settings }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Root(vm: MainViewModel) {
    val w = Wv
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pc by PcState.state.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<ToastMsg?>(null) }

    // ikon bilah status mengikuti tema
    val activity = ctx as ComponentActivity
    SideEffect {
        val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        c.isAppearanceLightStatusBars = !w.dark; c.isAppearanceLightNavigationBars = !w.dark
    }
    LaunchedEffect(Unit) { vm.toasts.collect { toast = it } }
    LaunchedEffect(toast?.seq) { if (toast != null) { delay(if (toast?.action != null) 5500 else 3200); toast = null } }
    // Kembali bertingkat: pilihan -> pencarian -> filter -> (di Beranda) tekan 2x untuk keluar.
    var lastBack by remember { mutableStateOf(0L) }
    val scrolls = remember { HashMap<String, androidx.compose.foundation.ScrollState>() }
    LaunchedEffect(vm.sheet == null) { if (vm.sheet == null) scrolls.clear() }
    BackHandler {
        val sh = vm.sheet
        when {
            // di dalam lembar: ke lembar induk, lalu ke halaman utama Pengaturan, baru menutup lembar
            sh != null -> when {
                vm.sheetParent != null -> vm.sheetBack()
                sh == Sheet.Add && vm.addStep != "menu" -> vm.addStep = "menu"
                sh is Sheet.Control && sh.page != "main" && vm.controlFromMain -> vm.sheet = Sheet.Control("main")
                else -> vm.sheet = null
            }
            vm.selection.isNotEmpty() -> vm.clearSelection()
            vm.searchOpen -> { vm.searchOpen = false; vm.query = "" }
            vm.filtersActive -> vm.clearFilters()
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) activity.finish() else { lastBack = now; vm.toast("Tekan Kembali sekali lagi untuk keluar") }
            }
        }
    }

    val actions = remember(vm) {
        HomeActions(
            share = { ids -> vm.dialog = Dlg.Share(ids) },
            compare = { ids -> vm.sheet = Sheet.Compare(ids); vm.clearSelection() },
            export = { ids, title -> vm.sheet = Sheet.Export(ids, title); vm.clearSelection() },
        )
    }

    Box(Modifier.fillMaxSize().background(w.bg)) {
        if (!(activity as MainActivity).locked) HomeScreen(vm, pc, actions)

        // Lembar bawah buatan sendiri (bukan jendela terpisah) supaya tombol Kembali ditangani satu tempat dan tanpa animasi (hemat baterai).
        val sheet = vm.sheet
        if (sheet != null) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val maxH = maxHeight * 0.92f
                Box(Modifier.fillMaxSize().background(w.overlay).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { vm.sheet = null })
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxH).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(w.s1)
                        .border(1.dp, w.bd2, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        .pointerInput(Unit) { detectTapGestures { } }
                        .imePadding().navigationBarsPadding(),
                ) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), Alignment.Center) { Box(Modifier.width(42.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(w.bd2)) }
                    key(sheetKey(sheet)) {
                        // posisi gulir tiap halaman diingat: kembali dari sub-halaman Pengaturan tetap di posisi semula, tidak melompat ke atas
                        val skey = sheetKey(sheet)
                        val ss = scrolls.getOrPut(skey) { androidx.compose.foundation.ScrollState(0) }
                        SideEffect { val keep = setOf(skey, "cmain", vm.sheetParent?.let { sheetKey(it) }); scrolls.keys.retainAll { it in keep } }
                        Column(Modifier.verticalScroll(ss)) {
                            when (sheet) {
                                is Sheet.Detail -> DetailSheet(vm, sheet.id, actions)
                                Sheet.Add -> AddSheet(vm)
                                Sheet.Pc -> PcSheet(vm, pc)
                                is Sheet.Control -> ControlSheet(vm, sheet.page)
                                is Sheet.Compare -> CompareSheet(vm, sheet.ids)
                                is Sheet.Export -> ExportSheet(vm, sheet.ids, sheet.title)
                                Sheet.Onboard -> OnboardSheet(vm)
                                Sheet.Filter -> FilterSheet(vm)
                                Sheet.Folders -> FoldersSheet(vm)
                            }
                        }
                    }
                }
            }
        }
        // Toast digambar PALING ATAS (setelah lembar bawah) supaya tidak tertutup lembar/scrim, dan dibuat besar serta kontras agar terbaca jelas.
        toast?.let { t ->
            val onSheet = vm.sheet != null
            Row(Modifier.align(if (onSheet) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if (onSheet) Modifier.statusBarsPadding().padding(top = 10.dp) else Modifier.navigationBarsPadding().padding(bottom = 86.dp))
                .padding(horizontal = 14.dp).fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp)).background(if (w.dark) w.card2 else androidx.compose.ui.graphics.Color(0xFF111827)).border(1.dp, w.pr, RoundedCornerShape(16.dp))
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                T(t.text, 14.5, Bold, androidx.compose.ui.graphics.Color(0xFFF8FAFC), modifier = Modifier.weight(1f).padding(vertical = 4.dp), lineHeight = 21)
                if (t.action != null) Box(Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(w.pr).clickable { toast = null; t.onAction?.invoke() }.padding(horizontal = 14.dp), Alignment.Center) { T(t.action, 13.5, Bold, w.onpr) }
            }
        }
        if (!(activity as MainActivity).locked) { vm.preview?.let { PreviewScreen(vm, it) }; DialogHost(vm) }
        if ((activity as MainActivity).locked) LockScreen(activity)
    }
}

@Composable
private fun LockScreen(activity: MainActivity) {
    val w = Wv
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) activity.markUnlocked()
    }
    fun ask() { val i = activity.authIntent(); if (i == null) activity.markUnlocked() else try { launcher.launch(i) } catch (_: Exception) { activity.markUnlocked() } }
    LaunchedEffect(Unit) { ask() }
    BackHandler { activity.finish() }
    Column(Modifier.fillMaxSize().background(w.bg).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { }.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(w.grad), Alignment.Center) { T("W", 38, androidx.compose.ui.text.font.FontWeight.ExtraBold, w.onpr) }
        Spacer(Modifier.height(18.dp))
        T("WorkVault terkunci", 20, Bold)
        Spacer(Modifier.height(6.dp))
        T("Buka dengan PIN, pola, atau sidik jari HP-mu.", 14, color = w.mu)
        Spacer(Modifier.height(22.dp))
        Btn("Buka kunci", { ask() }, kind = BtnKind.Pri)
    }
}

private fun sheetKey(s: Sheet): String = when (s) {
    is Sheet.Detail -> "d${s.id}"; Sheet.Add -> "add"; Sheet.Pc -> "pc"; is Sheet.Control -> "c${s.page}"; is Sheet.Compare -> "cmp"; is Sheet.Export -> "exp"; Sheet.Onboard -> "onb"; Sheet.Filter -> "flt"; Sheet.Folders -> "fld"
}
