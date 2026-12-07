package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.QrCodeUtils
import com.example.core.UriParser
import com.example.i18n.LocalStrings
import com.example.model.ProtocolType
import com.example.model.SecurityMode
import com.example.model.TransportType
import com.example.model.VpnProfile
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorDialog(
    initial: VpnProfile?,
    onSave: (VpnProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val base = initial ?: VpnProfile(
        protocol = ProtocolType.VLESS.key,
        security = SecurityMode.REALITY.key,
        flow = "xtls-rprx-vision",
        fingerprint = "chrome",
        transport = TransportType.TCP.key,
        port = 443,
        spiderX = "/"
    )

    var name by remember { mutableStateOf(base.name) }
    var protocol by remember { mutableStateOf(base.protocolEnum) }
    var address by remember { mutableStateOf(base.address) }
    var port by remember { mutableStateOf(base.port.toString()) }
    var uuid by remember { mutableStateOf(base.uuid) }
    var flow by remember { mutableStateOf(base.flow) }
    var security by remember { mutableStateOf(base.securityEnum) }
    var sni by remember { mutableStateOf(base.sni) }
    var fingerprint by remember { mutableStateOf(base.fingerprint) }
    var publicKey by remember { mutableStateOf(base.publicKey) }
    var shortId by remember { mutableStateOf(base.shortId) }
    var spiderX by remember { mutableStateOf(base.spiderX) }
    var transport by remember { mutableStateOf(base.transportEnum) }
    var path by remember { mutableStateOf(base.transportPath) }
    var hostHeader by remember { mutableStateOf(base.transportHost) }
    var serviceName by remember { mutableStateOf(base.serviceName) }
    var alpn by remember { mutableStateOf(base.alpn) }
    var allowInsecure by remember { mutableStateOf(base.allowInsecure) }
    var ssMethod by remember { mutableStateOf(base.extraParams?.get("method") ?: "aes-256-gcm") }
    var wgAddress by remember { mutableStateOf(base.extraParams?.get("localAddress") ?: "172.16.0.2/32") }
    var wgReserved by remember { mutableStateOf(base.extraParams?.get("reserved") ?: "0,0,0") }

    val canSave = address.isNotBlank() && (port.toIntOrNull() in 1..65535)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(if (initial == null) strings.newProfileTitle else strings.editProfileTitle)
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close)
                        }
                    },
                    actions = {
                        TextButton(
                            enabled = canSave,
                            onClick = {
                                val extra = buildMap<String, String> {
                                    if (protocol == ProtocolType.SHADOWSOCKS) put("method", ssMethod)
                                    if (protocol == ProtocolType.WIREGUARD || protocol == ProtocolType.WARP) {
                                        put("localAddress", wgAddress)
                                        put("reserved", wgReserved)
                                    }
                                }.ifEmpty { null }
                                val built = base.copy(
                                    name = name.trim().ifBlank { "${address.trim()}:$port" },
                                    protocol = protocol.key,
                                    address = address.trim(),
                                    port = port.toIntOrNull()?.coerceIn(1, 65535) ?: 443,
                                    uuid = uuid.trim(),
                                    flow = flow.trim(),
                                    security = security.key,
                                    sni = sni.trim(),
                                    fingerprint = fingerprint.trim(),
                                    publicKey = publicKey.trim(),
                                    shortId = shortId.trim(),
                                    spiderX = spiderX.trim(),
                                    transport = transport.key,
                                    transportPath = path.trim(),
                                    transportHost = hostHeader.trim(),
                                    serviceName = serviceName.trim(),
                                    alpn = alpn.trim(),
                                    allowInsecure = allowInsecure,
                                    extraParams = extra
                                )
                                onSave(built.copy(rawUri = UriParser.buildUri(built)))
                            },
                            modifier = Modifier.testTag("save_profile_button")
                        ) {
                            Text(strings.save)
                        }
                    }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(strings.fieldProtocol, style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProtocolType.entries.forEach { p ->
                            FilterChip(
                                selected = protocol == p,
                                onClick = {
                                    protocol = p
                                    if (p == ProtocolType.WIREGUARD || p == ProtocolType.WARP) {
                                        security = SecurityMode.NONE
                                        transport = TransportType.UDP
                                        if (port == "443") port = "2408"
                                    } else if (p == ProtocolType.HYSTERIA2) {
                                        security = SecurityMode.TLS
                                        transport = TransportType.UDP
                                    }
                                },
                                label = { Text(p.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.fieldName) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_name_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(strings.fieldAddress) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2.2f)
                                .testTag("editor_address_input")
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit).take(5) },
                            label = { Text(strings.fieldPort) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_port_input")
                        )
                    }

                    OutlinedTextField(
                        value = uuid,
                        onValueChange = { uuid = it },
                        label = { Text(strings.fieldUuid) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_uuid_input")
                    )

                    if (protocol == ProtocolType.SHADOWSOCKS) {
                        OutlinedTextField(
                            value = ssMethod,
                            onValueChange = { ssMethod = it },
                            label = { Text("Cipher Method (e.g. 2022-blake3-aes-128-gcm)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (protocol == ProtocolType.WIREGUARD || protocol == ProtocolType.WARP) {
                        OutlinedTextField(
                            value = publicKey,
                            onValueChange = { publicKey = it },
                            label = { Text(strings.fieldPublicKey) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = wgAddress,
                            onValueChange = { wgAddress = it },
                            label = { Text(strings.warpIpv4) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = wgReserved,
                            onValueChange = { wgReserved = it },
                            label = { Text(strings.warpReserved) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        if (protocol == ProtocolType.VLESS) {
                            OutlinedTextField(
                                value = flow,
                                onValueChange = { flow = it },
                                label = { Text(strings.fieldFlow) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text(strings.fieldSecurity, style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SecurityMode.entries.forEach { sec ->
                                FilterChip(
                                    selected = security == sec,
                                    onClick = { security = sec },
                                    label = { Text(sec.label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        if (security != SecurityMode.NONE) {
                            OutlinedTextField(
                                value = sni,
                                onValueChange = { sni = it },
                                label = { Text(strings.fieldSni) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = fingerprint,
                                onValueChange = { fingerprint = it },
                                label = { Text(strings.fieldFingerprint) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (security == SecurityMode.REALITY) {
                                OutlinedTextField(
                                    value = publicKey,
                                    onValueChange = { publicKey = it },
                                    label = { Text(strings.fieldPublicKey) },
                                    singleLine = true,
                                    textStyle = MonoTextStyle,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = shortId,
                                        onValueChange = { shortId = it },
                                        label = { Text(strings.fieldShortId) },
                                        singleLine = true,
                                        textStyle = MonoTextStyle,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = spiderX,
                                        onValueChange = { spiderX = it },
                                        label = { Text(strings.fieldSpiderX) },
                                        singleLine = true,
                                        textStyle = MonoTextStyle,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = alpn,
                                onValueChange = { alpn = it },
                                label = { Text(strings.fieldAlpn) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.fieldAllowInsecure, style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = allowInsecure, onCheckedChange = { allowInsecure = it })
                            }
                        }

                        Text(strings.fieldTransport, style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TransportType.entries.forEach { t ->
                                FilterChip(
                                    selected = transport == t,
                                    onClick = { transport = t },
                                    label = { Text(t.label) }
                                )
                            }
                        }

                        when (transport) {
                            TransportType.WS, TransportType.HTTPUPGRADE, TransportType.H2, TransportType.XHTTP -> {
                                OutlinedTextField(
                                    value = path,
                                    onValueChange = { path = it },
                                    label = { Text(strings.fieldPath) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = hostHeader,
                                    onValueChange = { hostHeader = it },
                                    label = { Text(strings.fieldHost) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            TransportType.GRPC -> {
                                OutlinedTextField(
                                    value = serviceName,
                                    onValueChange = { serviceName = it },
                                    label = { Text(strings.fieldServiceName) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            else -> Unit
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
fun QrShareDialog(
    title: String,
    uriContent: String,
    onCopied: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    val matrix = remember(uriContent) { QrCodeUtils.encodeQrMatrix(uriContent, 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .size(230.dp)
                        .padding(4.dp)
                ) {
                    if (matrix != null) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        ) {
                            val cellW = size.width / matrix.width.toFloat()
                            val cellH = size.height / matrix.height.toFloat()
                            for (y in 0 until matrix.height) {
                                for (x in 0 until matrix.width) {
                                    if (matrix.get(x, y)) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(x * cellW, y * cellH),
                                            size = Size(cellW + 0.5f, cellH + 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    text = uriContent.take(96) + if (uriContent.length > 96) "…" else "",
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(uriContent))
                onCopied()
            }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.copyUri)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
