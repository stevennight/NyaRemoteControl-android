package app.nya.remote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import app.nya.remote.core.DiscoveredHost
import app.nya.remote.core.PairingLink
import app.nya.remote.data.Host

/** What the devices page asks for. */
interface DeviceActions {
    /** Connect to [address] (or a pairing link in it); [name] names a host that is not saved yet. */
    fun connect(address: String, name: String? = null)
    /** Connect with a pairing link (no further confirmation); [name] names a new host. */
    fun connectLink(link: PairingLink, name: String? = null)
    /** Scan a pairing QR code (asks for the camera when needed), then connect. */
    fun scanQr()
    fun hostSettings(h: Host)
    fun copyAddress(h: Host)
    fun installUpdate()
}

@Composable
fun DevicesScreen(model: LauncherModel, actions: DeviceActions, padding: PaddingValues) {
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Host?>(null) }
    var editingAddress by remember { mutableStateOf<Host?>(null) }
    var deleting by remember { mutableStateOf<Host?>(null) }
    var address by remember { mutableStateOf("") }
    val hosts = model.book.hosts.sortedByDescending { it.lastConnected }
    val discovered = model.discoveredHosts.filter { d -> model.book.byFingerprint(d.fingerprint) == null }
    val hasRelays = model.config.relays.any { it.enabled && it.server.isNotBlank() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(250.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 12.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("设备", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("  ${hosts.size} 台", color = muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (hasRelays) {
                    OutlinedButton(
                        onClick = model::refreshDiscovery,
                        enabled = !model.refreshingDiscovery,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(if (model.refreshingDiscovery) "刷新中…" else "刷新在线")
                    }
                    Spacer(Modifier.width(8.dp))
                }
                OutlinedButton(onClick = actions::scanQr, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(QrScanIcon, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("扫码")
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { adding = true }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加设备")
                }
            }
        }
        val u = model.update
        if (u.state == "available" || u.state == "downloading" || u.state == "installing") {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val text = when (u.state) {
                    "available" -> "有新版本 ${u.latest}（当前 ${app.nya.remote.BuildConfig.VERSION_NAME}）"
                    "downloading" -> "正在下载 ${u.latest}：${u.progress}%"
                    else -> u.message
                }
                Banner(text) {
                    if (u.state == "available") TextButton(onClick = actions::installUpdate) { Text("立即更新") }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            QuickConnect(address, { address = it }) { actions.connect(address.trim()) }
        }
        if (hosts.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("已保存的设备", color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            }
        }
        items(hosts, key = { it.id }) { h ->
            val online = if (model.hasPresenceKey && h.paired) {
                model.onlineFingerprints.contains(h.fingerprint?.lowercase())
            } else {
                null
            }
            DeviceCard(
                h,
                online = online,
                onConnect = {
                    val target = if (h.isFpOnly && !h.fingerprint.isNullOrBlank()) "fp:${h.fingerprint}" else h.address
                    actions.connect(target)
                },
                onSettings = { actions.hostSettings(h) },
                onEditAddress = { editingAddress = h },
                onRename = { renaming = h },
                onCopy = { actions.copyAddress(h) },
                onDelete = { deleting = h },
            )
        }
        item(key = "add") { AddCard(hosts.isEmpty() && discovered.isEmpty()) { adding = true } }
        if (discovered.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "发现的在线设备（同设备簿口令 · 离线后未配对设备自动隐藏）",
                    color = muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            items(discovered, key = { "disc-${it.fingerprint}" }) { d ->
                DiscoveredDeviceCard(d) {
                    actions.connect("fp:${d.fingerprint}", d.name.ifBlank { null })
                }
            }
        }
    }

    if (adding) {
        AddDialog(
            onDismiss = { adding = false },
            onSave = { a, n -> model.changeHosts { it.add(a, n) }.also { if (it == null) adding = false } },
            onConnect = { a, n ->
                adding = false
                actions.connect(a, n.ifBlank { null })
            },
            onConnectLink = { l, n ->
                adding = false
                actions.connectLink(l, n.ifBlank { null })
            },
            onScan = {
                adding = false
                actions.scanQr()
            },
        )
    }
    renaming?.let { h ->
        RenameDialog(h, onDismiss = { renaming = null }) { name ->
            model.changeHosts { it.rename(h.id, name) }.also { if (it == null) renaming = null }
        }
    }
    editingAddress?.let { h ->
        EditAddressDialog(h, onDismiss = { editingAddress = null }) { newAddr ->
            model.changeHosts { it.setAddress(h.id, newAddr) }.also { if (it == null) editingAddress = null }
        }
    }
    deleting?.let { h ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除设备") },
            text = { Text("删除“${h.displayName}”？之后再连接需要重新配对。") },
            confirmButton = {
                TextButton(onClick = {
                    model.changeHosts { it.remove(h.id) }
                    deleting = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun QuickConnect(address: String, onChange: (String) -> Unit, onGo: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            address,
            { onChange(it.trim()) },
            Modifier.weight(1f),
            placeholder = { Text("输入直连 IP、fp:设备指纹 或粘贴配对链接直接连接", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (address.isNotBlank()) onGo() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Button(onClick = onGo, enabled = address.isNotBlank()) { Text("连接") }
    }
}

@Composable
private fun DeviceCard(
    h: Host,
    online: Boolean?,
    onConnect: () -> Unit,
    onSettings: () -> Unit,
    onEditAddress: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val hu = hue(h.displayName)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(Color.hsl(hu, 0.45f, 0.42f), Color.hsl((hu + 40) % 360, 0.40f, 0.22f))))
                .clickable(onClick = onConnect),
            contentAlignment = Alignment.Center,
        ) {
            Text(h.displayName.take(1).uppercase(), color = Color.White.copy(alpha = 0.9f), fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Filled.PlayArrow, "连接 ${h.displayName}", Modifier.align(Alignment.BottomEnd).padding(8.dp).size(22.dp), tint = Color.White.copy(alpha = 0.75f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(h.displayName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (h.customName && h.serverName.isNotBlank() && h.serverName != h.name) {
                Text("被控端名称：${h.serverName}", color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    h.addressDisplay,
                    color = muted,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (online == true) Chip("在线", ChipKind.OK) else if (online == false) Chip("离线")
                if (h.paired) Chip("已配对", ChipKind.OK) else Chip("未配对", ChipKind.WARN)
                if (h.settings != null) Chip("单独设置")
            }
            val sub = buildString {
                if (h.paired) {
                    append("上次连接：${ago(h.lastConnected)}")
                    if (!h.isFpOnly && !h.fingerprintShort.isNullOrBlank()) {
                        append(" · ID ${h.fingerprintShort}")
                    }
                } else {
                    append("第一次连接需要配对码")
                }
            }
            Text(sub, color = muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onConnect, Modifier.weight(1f)) { Text("连接") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "更多") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("连接设置") }, onClick = { menu = false; onSettings() })
                    DropdownMenuItem(text = { Text(if (h.isFpOnly) "设置直连 IP" else "修改直连 IP") }, onClick = { menu = false; onEditAddress() })
                    DropdownMenuItem(text = { Text("改名") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text(if (h.isFpOnly) "复制设备 ID" else "复制地址") }, onClick = { menu = false; onCopy() })
                    DropdownMenuItem(text = { Text("删除", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(d: DiscoveredHost, onConnect: () -> Unit) {
    val label = d.name.ifBlank { "ID · ${d.fingerprintShort}" }
    val hu = hue(label)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(Color.hsl(hu, 0.42f, 0.38f), Color.hsl((hu + 40) % 360, 0.36f, 0.20f))))
                .clickable(onClick = onConnect),
            contentAlignment = Alignment.Center,
        ) {
            Text(label.take(1).uppercase(), color = Color.White.copy(alpha = 0.9f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ID · ${d.fingerprintShort}", color = muted, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                Chip("在线", ChipKind.OK)
                if (d.platform.isNotBlank()) Chip(d.platform)
            }
            val detail = if (d.lanAddrs.isNotEmpty()) "内网：${d.lanAddrs.first()} · 节点 ${d.relay}" else "中继节点：${d.relay}"
            Text(detail, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(onClick = onConnect, Modifier.fillMaxWidth()) { Text("配对连接") }
    }
}

@Composable
private fun AddCard(empty: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (empty) 180.dp else 236.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, null, Modifier.size(28.dp), tint = muted)
        Text("添加设备", color = muted, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        if (empty) {
            Text(
                "输入被控端的地址（Tailscale / EasyTier 等组网后的 IP），或扫描被控端“本机”页上的配对二维码",
                color = muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** A pairing link on the clipboard (read once, when the add dialog opens: Android 12+ shows a toast). */
private fun clipboardLink(context: Context): PairingLink? = try {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val d = cm.primaryClipDescription
    if (d == null || !(d.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || d.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML))) {
        null
    } else {
        PairingLink.find(cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString())
    }
} catch (_: Exception) {
    null
}

@Composable
private fun AddDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> String?,
    onConnect: (String, String) -> Unit,
    onConnectLink: (PairingLink, String) -> Unit,
    onScan: () -> Unit,
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pasted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        clipboardLink(context)?.let {
            if (address.isEmpty()) {
                address = it.link
                pasted = true
            }
        }
    }
    val link = remember(address) { PairingLink.find(address) }
    val brokenLink = link == null && PairingLink.mayContain(address)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加设备") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "被控端的地址（Tailscale / EasyTier 等组网后的 IP，可带端口），第一次连接时输入被控端显示的配对码；" +
                        "或粘贴被控端“本机”页上的配对链接、点右侧图标扫描配对二维码。",
                    fontSize = 13.5.sp,
                    color = muted,
                )
                OutlinedTextField(
                    address,
                    {
                        address = it.trim()
                        pasted = false
                        error = null
                    },
                    label = { Text("地址或配对链接") },
                    placeholder = { Text("100.64.0.2 或 host:47100") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    trailingIcon = {
                        IconButton(onClick = onScan) { Icon(QrScanIcon, "扫描配对二维码") }
                    },
                )
                if (link != null) {
                    LinkSummary(link, if (pasted) "已从剪贴板识别配对链接：连接时自动配对" else "已识别配对链接：连接时自动配对")
                } else if (brokenLink) {
                    Text("配对链接无效或不完整（复制时少了一部分？）", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("名称（可选）") },
                    placeholder = { Text("不填则使用被控端自己设置的名称") },
                    singleLine = true,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Row {
                // A pairing link pairs while connecting: nothing to save without connecting.
                if (link == null) {
                    TextButton(onClick = { error = onSave(address, name) }, enabled = address.isNotBlank() && !brokenLink) { Text("仅保存") }
                }
                TextButton(
                    onClick = { if (link != null) onConnectLink(link, name.trim()) else onConnect(address, name.trim()) },
                    enabled = address.isNotBlank() && !brokenLink,
                ) { Text("连接") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** What a pairing link connects to. */
@Composable
private fun LinkSummary(link: PairingLink, headline: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(headline, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        if (link.name.isNotBlank()) Text(link.name, fontSize = 13.5.sp)
        Text(link.addresses.joinToString("\n"), fontSize = 12.5.sp, fontFamily = FontFamily.Monospace, color = muted)
    }
}

/**
 * A `nyaremote://` link was opened from another app: ask before connecting
 * (a link from someone else would send them this phone's keyboard input,
 * clipboard and files).
 */
@Composable
fun LinkConfirmDialog(link: PairingLink, onConnect: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配对链接") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("通过配对链接连接 ${link.label}？", fontSize = 15.sp)
                Text(link.addresses.joinToString("\n"), fontSize = 12.5.sp, fontFamily = FontFamily.Monospace, color = muted)
                Text(
                    "连接后，你在手机上的键盘输入、剪贴板和发送的文件都会传到这台电脑。只打开你自己或信任的人发来的链接。",
                    fontSize = 13.sp,
                    color = muted,
                )
            }
        },
        confirmButton = { TextButton(onClick = onConnect) { Text("连接") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** Scan frame: four corners and a line (the core icon set has no QR icon). */
val QrScanIcon: ImageVector by lazy {
    ImageVector.Builder("QrScan", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3f, 8f); lineTo(3f, 3f); lineTo(8f, 3f)
            moveTo(16f, 3f); lineTo(21f, 3f); lineTo(21f, 8f)
            moveTo(21f, 16f); lineTo(21f, 21f); lineTo(16f, 21f)
            moveTo(8f, 21f); lineTo(3f, 21f); lineTo(3f, 16f)
            moveTo(7f, 12f); lineTo(17f, 12f)
        }
    }.build()
}

@Composable
private fun RenameDialog(h: Host, onDismiss: () -> Unit, onSave: (String) -> String?) {
    var name by remember { mutableStateOf(if (h.customName) h.name else "") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("改名") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(h.addressDisplay, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = muted)
                OutlinedTextField(name, { name = it }, placeholder = { Text(h.serverName.ifBlank { h.addressDisplay }) }, singleLine = true)
                Text(
                    (if (h.serverName.isNotBlank()) "被控端自己设置的名称是“${h.serverName}”。" else "") +
                        "留空则使用被控端的名称" + (if (h.serverName.isBlank()) "（连接后获取）" else "") + "，被控端改名后这里也跟着变。",
                    fontSize = 12.5.sp,
                    color = muted,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(name) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun EditAddressDialog(h: Host, onDismiss: () -> Unit, onSave: (String) -> String?) {
    var addr by remember { mutableStateOf(if (h.isFpOnly) "" else h.address) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("直连 IP / 域名（可选）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "同一台设备可同时拥有设备 ID 与可选直连地址（不会拆成两条记录）。多个地址用英文逗号分隔，例如 192.168.1.20, home.example.com:47100；已配对设备留空则仅按设备 ID 寻址。",
                    fontSize = 13.sp,
                    color = muted,
                )
                OutlinedTextField(
                    addr,
                    {
                        addr = it
                        error = null
                    },
                    label = { Text("直连地址") },
                    placeholder = { Text("192.168.1.20, ddns:47100（可留空）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (h.lastDirectAddr.isNotBlank()) {
                    Text("上次成功直连地址：${h.lastDirectAddr}", fontSize = 12.sp, color = muted, fontFamily = FontFamily.Monospace)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(addr) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
