package app.nya.remote

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.nya.remote.core.PairingLink
import app.nya.remote.core.forLink
import app.nya.remote.data.Host
import app.nya.remote.session.SessionActivity
import app.nya.remote.ui.AboutScreen
import app.nya.remote.ui.ConnSettingsScreen
import app.nya.remote.ui.DeviceActions
import app.nya.remote.ui.DevicesScreen
import app.nya.remote.ui.LinkConfirmDialog
import app.nya.remote.ui.LauncherModel
import app.nya.remote.ui.NyaTheme
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/** The launcher: devices, connection settings, about (the Windows client's main page, for a phone). */
class MainActivity : ComponentActivity(), DeviceActions {
    private lateinit var model: LauncherModel

    private enum class Page(val label: String, val icon: ImageVector) {
        DEVICES("设备", Icons.Filled.Home),
        SETTINGS("连接设置", Icons.Filled.Settings),
        ABOUT("关于与诊断", Icons.Filled.Info),
    }

    /** Page and settings scope, set from a device's menu. */
    private val page = mutableStateOf(Page.DEVICES)
    private val scope = mutableStateOf<String?>(null)

    /** A `nyaremote://` link opened from another app, waiting for the user's yes. */
    private val offered = mutableStateOf<PairingLink?>(null)
    /** An error shown as a dialog (not a pairing QR code…). */
    private val problem = mutableStateOf<String?>(null)

    private val scanner = registerForActivityResult(ScanContract()) { r -> onScanned(r.contents) }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchScanner() else Toast.makeText(this, "没有相机权限，无法扫码", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = LauncherModel(this)
        savedInstanceState?.getString("page")?.let { p -> Page.entries.find { it.name == p }?.let { page.value = it } }
        scope.value = savedInstanceState?.getString("scope")
        offered.value = PairingLink.find(savedInstanceState?.getString("offered"))
        problem.value = savedInstanceState?.getString("problem")
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            NyaTheme {
                offered.value?.let { l ->
                    LinkConfirmDialog(
                        l,
                        onConnect = {
                            offered.value = null
                            connectLink(l)
                        },
                        onDismiss = { offered.value = null },
                    )
                }
                problem.value?.let { m ->
                    AlertDialog(
                        onDismissRequest = { problem.value = null },
                        text = { Text(m) },
                        confirmButton = { TextButton(onClick = { problem.value = null }) { Text("知道了") } },
                    )
                }
                BackHandler(page.value != Page.DEVICES) { page.value = Page.DEVICES }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= 720.dp
                    if (wide) {
                        Row(Modifier.fillMaxSize()) {
                            NavigationRail(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))) {
                                Page.entries.forEach { p ->
                                    NavigationRailItem(
                                        selected = page.value == p,
                                        onClick = { open(p) },
                                        icon = { Icon(p.icon, null) },
                                        label = { Text(p.label) },
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical)),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Box(Modifier.widthIn(max = 1100.dp)) { Content(PaddingValues()) }
                            }
                        }
                    } else {
                        Scaffold(
                            containerColor = MaterialTheme.colorScheme.background,
                            bottomBar = {
                                NavigationBar {
                                    Page.entries.forEach { p ->
                                        NavigationBarItem(
                                            selected = page.value == p,
                                            onClick = { open(p) },
                                            icon = { Icon(p.icon, null) },
                                            label = { Text(p.label) },
                                        )
                                    }
                                }
                            },
                        ) { pad ->
                            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                                Content(pad)
                            }
                        }
                    }
                }
            }
        }
        if (model.config.checkUpdates) model.checkUpdate()
    }

    @androidx.compose.runtime.Composable
    private fun Content(pad: PaddingValues) {
        Box(Modifier.fillMaxSize().padding(top = 0.dp)) {
            when (page.value) {
                Page.DEVICES -> DevicesScreen(model, this@MainActivity, pad)
                Page.SETTINGS -> ConnSettingsScreen(model, scope.value, { scope.value = it }, pad)
                Page.ABOUT -> AboutScreen(model, ::installUpdate, pad)
            }
        }
    }

    private fun open(p: Page) {
        if (p == Page.SETTINGS && page.value != Page.SETTINGS) scope.value = null
        page.value = p
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page.value.name)
        outState.putString("scope", scope.value)
        outState.putString("offered", offered.value?.link)
        outState.putString("problem", problem.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** Opened through a `nyaremote://pair?…` link (browser, chat app): ask first, then connect. */
    private fun handleLink(intent: Intent?) {
        val data = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        if (!data.scheme.equals(PairingLink.SCHEME, ignoreCase = true)) return
        // Not again after the activity is recreated from history.
        setIntent(Intent(intent).setAction(Intent.ACTION_MAIN).setData(null))
        val link = PairingLink.find(data.toString())
        if (link == null) {
            problem.value = "配对链接无效或不完整（复制时少了一部分？）"
            return
        }
        page.value = Page.DEVICES
        offered.value = link
    }

    override fun onResume() {
        super.onResume()
        model.reload()
    }

    // ------------------------------------------------------------ DeviceActions

    override fun connect(address: String, name: String?) {
        if (address.isBlank()) return
        // A pasted pairing link: pair with its code while connecting.
        PairingLink.find(address)?.let { return connectLink(it, name) }
        if (PairingLink.mayContain(address)) {
            problem.value = "配对链接无效或不完整（复制时少了一部分？）"
            return
        }
        // A saved host may also be picked by its fingerprint (`fp:...`) or name.
        val host = model.book.byAddress(address) ?: model.book.hosts.find { it.name == address }
        val target = when {
            host == null -> address
            host.isFpOnly && !host.fingerprint.isNullOrBlank() -> "fp:${host.fingerprint}"
            else -> host.address
        }
        startActivity(SessionActivity.intent(this, target, if (host == null) name else null))
    }

    override fun connectLink(link: PairingLink, name: String?) {
        // A saved host with the link's certificate: its address first, its settings.
        val saved = model.book.forLink(link)
        startActivity(SessionActivity.intent(this, link, saved?.address, if (saved == null) name else null))
    }

    override fun scanQr() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchScanner()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchScanner() {
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("扫描被控端“本机”页上的配对二维码")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
        try {
            scanner.launch(options)
        } catch (e: Exception) {
            problem.value = "无法打开相机：${e.message}"
        }
    }

    /** A scanned QR code (null: cancelled): connect right away, the user just chose this host. */
    private fun onScanned(text: String?) {
        if (text.isNullOrBlank()) return
        val link = PairingLink.find(text)
        if (link == null) {
            problem.value = if (PairingLink.mayContain(text)) "配对二维码里的链接无效或不完整" else "不是 NyaRemoteControl 配对二维码"
            return
        }
        connectLink(link)
    }

    override fun hostSettings(h: Host) {
        scope.value = h.id
        page.value = Page.SETTINGS
    }

    override fun copyAddress(h: Host) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = if (h.isFpOnly && !h.fingerprint.isNullOrBlank()) "fp:${h.fingerprint}" else h.address
        cm.setPrimaryClip(ClipData.newPlainText("地址", text))
        Toast.makeText(this, if (h.isFpOnly) "已复制设备 ID" else "已复制地址", Toast.LENGTH_SHORT).show()
    }

    override fun installUpdate() = model.installUpdate(this)
}
