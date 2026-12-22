package com.th0rgal.razrairdrop

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.th0rgal.razrairdrop.ui.theme.LocalOrbPalette
import com.th0rgal.razrairdrop.ui.theme.OrbPalette
import com.th0rgal.razrairdrop.ui.theme.RazrAirDropTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.BLUETOOTH_ADVERTISE] == true) {
            AirDropController.readCachedState()?.let { state ->
                AirDropBleWake.setDiscoverableActive(applicationContext, state.discoverable)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val missingPermissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_ADVERTISE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
        }
        if (missingPermissions.isNotEmpty()) {
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }

        setContent {
            val useDark = isSystemInDarkTheme()
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (useDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
            }

            RazrAirDropTheme(darkTheme = useDark) {
                AirDropHomeScreen()
            }
        }
    }
}

/** Authentic Apple AirDrop concentric wave glyph drawn on Canvas. */
@Composable
fun AirDropGlyph(
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 2.4.dp,
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height * 0.54f
        val maxR = size.minDimension * 0.44f
        val sw = strokeWidth.toPx()

        for (i in 1..3) {
            val r = maxR * (i / 3f)
            drawArc(
                color = color,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
        drawCircle(
            color = color,
            radius = (sw * 0.72f).coerceAtLeast(2.2f),
            center = Offset(cx, cy),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AirDropHomeScreen() {
    val palette = LocalOrbPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialCached = remember { AirDropController.readCachedState() }
    var state by remember { mutableStateOf(initialCached ?: AirDropState()) }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scannedPeers by remember { mutableStateOf<List<AirDropPeer>>(emptyList()) }
    var feedback by remember { mutableStateOf<String?>(null) }

    var nameInput by remember { mutableStateOf(state.deviceName) }
    var dirInput by remember { mutableStateOf(state.downloadDir) }
    var dirDisplayInput by remember { mutableStateOf(formatFriendlyStoragePath(state.downloadDir)) }
    var channelInput by remember { mutableIntStateOf(state.channel) }
    var autoStartInput by remember { mutableStateOf(state.autoStart) }
    var configDirty by remember { mutableStateOf(false) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLogsSheet by remember { mutableStateOf(false) }
    var logsText by remember { mutableStateOf("") }

    fun syncInputsFrom(s: AirDropState) {
        if (!configDirty) {
            nameInput = s.deviceName
            dirInput = s.downloadDir
            dirDisplayInput = formatFriendlyStoragePath(s.downloadDir)
            channelInput = s.channel
            autoStartInput = s.autoStart
        }
    }

    fun applyState(s: AirDropState, syncInputs: Boolean = true) {
        state = s
        if (syncInputs) syncInputsFrom(s)
        AirDropBleWake.setDiscoverableActive(context, s.discoverable)
    }

    LaunchedEffect(Unit) {
        initialCached?.let { AirDropBleWake.setDiscoverableActive(context, it.discoverable) }
        var initial = AirDropController.getStatus()
        if (initial.moduleInstalled && initial.rootAvailable && !initial.discoverable) {
            val targetMode = initial.preferredMode.takeIf { it != ReceiveMode.OFF } ?: ReceiveMode.ASK
            initial = AirDropController.setMode(targetMode, context)
        }
        applyState(initial)
        while (true) {
            delay(3000)
            if (!busy && !scanning) {
                val fresh = AirDropController.readCachedState() ?: AirDropController.getStatus()
                applyState(fresh)
            }
        }
    }

    val effectivePeers = remember(state.peers, scannedPeers) {
        val byKey = linkedMapOf<String, AirDropPeer>()
        scannedPeers.forEach { byKey[it.mac ?: it.id] = it }
        state.peers.forEach { p ->
            val key = p.mac ?: p.id
            val existing = byKey[key]
            byKey[key] = if (existing == null) p else existing.copy(
                name = existing.name.ifBlank { p.name },
                rssi = p.rssi ?: existing.rssi,
            )
        }
        byKey.values.toList()
    }

    val activeAccent by animateColorAsState(
        targetValue = when {
            !state.rootAvailable || !state.moduleInstalled -> palette.red
            state.discoverable -> palette.blue
            else -> palette.fgSubtle
        },
        animationSpec = tween(280),
        label = "accent",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (palette.isDark) {
                        listOf(Color(0xFF060B14), palette.bg, palette.bg)
                    } else {
                        listOf(Color(0xFFEAF2FF), palette.bg, palette.bg)
                    }
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ── Top Bar: Clickable app name (top-left) opens Settings ─────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val titleInteraction = remember { MutableInteractionSource() }
                val titlePressed by titleInteraction.collectIsPressedAsState()
                val titleScale by animateFloatAsState(
                    targetValue = if (titlePressed) 0.96f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessHigh),
                    label = "titleScale",
                )

                Row(
                    modifier = Modifier
                        .graphicsLayer { scaleX = titleScale; scaleY = titleScale }
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = titleInteraction,
                            indication = null,
                            onClick = { showSettingsSheet = true },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(activeAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AirDropGlyph(
                            color = activeAccent,
                            modifier = Modifier.size(19.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    Text(
                        text = "AirDrop",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.fgStrong,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Open AirDrop settings",
                        tint = palette.fgMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Subtle channel pill (also clickable for quick settings)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surface.copy(alpha = if (palette.isDark) 0.72f else 0.9f))
                        .border(1.dp, palette.border.copy(alpha = 0.65f), CircleShape)
                        .clickable { showSettingsSheet = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    busy || scanning -> palette.amber
                                    state.discoverable -> palette.green
                                    else -> palette.fgSubtle
                                }
                            ),
                    )
                    Text(
                        text = "Ch ${state.channel}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.fgStrong,
                    )
                }
            }

            // ── Center AirDrop Radar Hero ─────────────────────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AirDropRadarHero(
                    discoverable = state.discoverable,
                    scanning = scanning || busy,
                    accent = activeAccent,
                    palette = palette,
                    onClick = {
                        if (!scanning && !busy && state.moduleInstalled) {
                            scope.launch {
                                scanning = true
                                feedback = null
                                val (found, err) = AirDropController.browse(5)
                                scannedPeers = found
                                if (err != null) feedback = err
                                applyState(AirDropController.getStatus(), syncInputs = false)
                                scanning = false
                            }
                        }
                    },
                )

                Spacer(Modifier.height(18.dp))

                AnimatedContent(
                    targetState = when {
                        !state.rootAvailable -> "Root Access Required"
                        !state.moduleInstalled -> "Module Not Installed"
                        busy -> "Updating AirDrop…"
                        scanning -> "Looking for nearby devices…"
                        state.discoverable -> state.deviceName
                        else -> "AirDrop is Off"
                    },
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                    label = "heroTitle",
                ) { title ->
                    Text(
                        text = title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        color = palette.fgStrong,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = when {
                        !state.rootAvailable -> "Grant Superuser in KernelSU Manager"
                        !state.moduleInstalled -> "Install the S23 AirDrop module and reboot"
                        scanning -> "Scanning AWDL Ch ${state.channel} (${state.freq} MHz)"
                        state.discoverable && state.mode == ReceiveMode.AUTO ->
                            "Everyone · Auto-accepting to ${formatFriendlyStoragePath(state.downloadDir)}"
                        state.discoverable ->
                            "Everyone · Asking before saving files"
                        else -> "Tap a mode below to become discoverable"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.fgMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )

                val banner = feedback ?: state.lastError.takeIf { it.isNotBlank() }
                AnimatedVisibility(visible = banner != null) {
                    Text(
                        text = banner.orEmpty(),
                        fontSize = 12.sp,
                        color = if (state.lastError.isNotBlank() && feedback == null) palette.red else palette.fgMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp, start = 20.dp, end = 20.dp),
                    )
                }

                // Nearby discovered peer avatars
                Spacer(Modifier.height(26.dp))

                AnimatedVisibility(
                    visible = effectivePeers.isNotEmpty(),
                    enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                    exit = fadeOut(tween(160)),
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(effectivePeers, key = { it.mac ?: it.id }) { peer ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.width(84.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(palette.surface)
                                        .border(1.5.dp, palette.blue.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = when (peer.kind) {
                                            DeviceKind.PHONE -> Icons.Rounded.Smartphone
                                            DeviceKind.LAPTOP -> Icons.Rounded.LaptopMac
                                            DeviceKind.TABLET -> Icons.Rounded.TabletMac
                                            DeviceKind.OTHER -> Icons.Rounded.Devices
                                        },
                                        contentDescription = peer.displayTitle,
                                        tint = palette.blue,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Text(
                                    text = peer.displayTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.fgStrong,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                peer.rssi?.let { rssi ->
                                    Text(
                                        text = "$rssi dBm",
                                        fontSize = 11.sp,
                                        color = palette.fgSubtle,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Bottom Mode Switcher (Apple AirDrop segmented pill) ───────────
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(18.dp),
                color = palette.surface.copy(alpha = if (palette.isDark) 0.88f else 0.96f),
                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        ReceiveMode.OFF to "Off",
                        ReceiveMode.ASK to "Ask First",
                        ReceiveMode.AUTO to "Auto-Accept",
                    ).forEach { (mode, label) ->
                        val selected = state.mode == mode
                        val bg by animateColorAsState(
                            targetValue = if (selected) {
                                if (mode == ReceiveMode.OFF) palette.surfaceHover else palette.blue
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(220),
                            label = "modeBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) {
                                if (mode == ReceiveMode.OFF) palette.fgStrong else Color.White
                            } else {
                                palette.fgMuted
                            },
                            animationSpec = tween(220),
                            label = "modeFg",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .clickable(enabled = !busy && state.moduleInstalled) {
                                    scope.launch {
                                        busy = true
                                        feedback = null
                                        applyState(AirDropController.setMode(mode, context))
                                        busy = false
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // ── Apple AirDrop-style Incoming Receiving Prompt Overlay ─────────────
        AnimatedVisibility(
            visible = state.pendingRequest.isNotBlank(),
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.9f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + slideInVertically(initialOffsetY = { it / 8 }),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.94f) + slideOutVertically(targetOffsetY = { it / 8 }),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 18.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(palette.blue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AirDropGlyph(
                                color = palette.blue,
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 2.8.dp,
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "AirDrop",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.fgStrong,
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = state.pendingRequest,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.fgMuted,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(22.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        AirDropController.declineIncoming(context)
                                        applyState(AirDropController.getStatus(), syncInputs = false)
                                        busy = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.red),
                            ) {
                                Text("Decline", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        AirDropController.acceptIncoming(context)
                                        applyState(AirDropController.getStatus(), syncInputs = false)
                                        busy = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.blue,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text("Accept", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // ── Settings Bottom Sheet (Opened by clicking top-left "AirDrop") ─────
        if (showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "AirDrop Settings",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.fgStrong,
                            )
                            Text(
                                text = if (state.driverLoaded) {
                                    "AWDL Driver active · Ch ${state.channel} (${state.freq} MHz)"
                                } else {
                                    "Stock Wi-Fi driver active"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.driverLoaded) palette.green else palette.amber,
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    applyState(AirDropController.getStatus())
                                    busy = false
                                }
                            },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status", tint = palette.fgMuted)
                        }
                    }

                    HorizontalDivider(color = palette.border)

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it; configDirty = true },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )

                    val internalStorageHint = formatInternalStoragePath(dirInput)
                    OutlinedTextField(
                        value = dirDisplayInput,
                        onValueChange = { typed ->
                            dirDisplayInput = typed
                            dirInput = resolveRealStoragePath(typed)
                            configDirty = true
                        },
                        label = { Text("Download Directory") },
                        supportingText = {
                            Text(internalStorageHint, fontSize = 11.sp, color = palette.fgSubtle)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val normalizedDir = dirInput
                            .replace(Regex("^/storage/emulated/0"), "/sdcard")
                            .trimEnd('/')
                        listOf(
                            "/sdcard/Download/AirDrop" to "Downloads/AirDrop",
                            "/sdcard/Download" to "Downloads",
                        ).forEach { (preset, label) ->
                            FilterChip(
                                selected = normalizedDir == preset,
                                onClick = {
                                    dirInput = preset
                                    dirDisplayInput = label
                                    configDirty = true
                                },
                                label = { Text(label, fontSize = 12.sp) },
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader("AWDL SOCIAL CHANNEL")
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(
                                149 to "Ch 149 (5 GHz · Recommended)",
                                44 to "Ch 44 (5 GHz · EU/Global)",
                                6 to "Ch 6 (2.4 GHz)",
                            ).forEach { (ch, label) ->
                                FilterChip(
                                    selected = channelInput == ch,
                                    onClick = { channelInput = ch; configDirty = true },
                                    label = { Text(label, fontSize = 12.sp) },
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = configDirty) {
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    applyState(
                                        AirDropController.setConfig(
                                            deviceName = nameInput,
                                            downloadDir = dirInput,
                                            channel = channelInput,
                                            autoStart = true,
                                            context = context,
                                        ),
                                        syncInputs = false,
                                    )
                                    configDirty = false
                                    feedback = "Settings saved"
                                    busy = false
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.blue,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text("Save Settings", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider(color = palette.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    feedback = "Reloading AWDL driver…"
                                    applyState(AirDropController.loadDriver(force = true), syncInputs = false)
                                    feedback = if (state.driverLoaded) "AWDL driver reloaded" else state.lastError
                                    busy = false
                                }
                            },
                            enabled = !busy && state.moduleInstalled,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reload Driver", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                showSettingsSheet = false
                                showLogsSheet = true
                                scope.launch {
                                    logsText = "Loading logs…"
                                    logsText = AirDropController.readLogs()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Logs", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // ── Logs Bottom Sheet ─────────────────────────────────────────────────
        if (showLogsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showLogsSheet = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader("DAEMON & RADIO LOGS")
                        TextButton(onClick = { scope.launch { logsText = AirDropController.readLogs() } }) {
                            Text("Refresh", color = palette.blue)
                        }
                    }
                    if (state.awdlStatus.isNotBlank()) {
                        Text(
                            text = state.awdlStatus,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = palette.green,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 380.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bg)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = logsText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = palette.fgMuted,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** Concentric pulsing Apple AirDrop radar emblem (transform + alpha only). */
@Composable
private fun AirDropRadarHero(
    discoverable: Boolean,
    scanning: Boolean,
    accent: Color,
    palette: OrbPalette,
    onClick: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val ring1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (scanning) 1400 else 2400, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring1",
    )
    val ring2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (scanning) 1400 else 2400,
                delayMillis = if (scanning) 460 else 800,
                easing = LinearOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring2",
    )
    val ring3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (scanning) 1400 else 2400,
                delayMillis = if (scanning) 920 else 1600,
                easing = LinearOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring3",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )

    Box(
        modifier = Modifier.size(210.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (discoverable || scanning) {
            listOf(ring1, ring2, ring3).forEach { progress ->
                val s = 0.45f + progress * 0.55f
                val a = (1f - progress) * if (scanning) 0.42f else 0.25f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = s
                            scaleY = s
                            alpha = a
                        }
                        .border(width = 1.5.dp, color = accent, shape = CircleShape),
                )
            }
        }

        // Core AirDrop button circle
        Box(
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (discoverable) 0.22f else 0.1f),
                            palette.surface,
                        )
                    )
                )
                .border(1.5.dp, accent.copy(alpha = if (discoverable) 0.55f else 0.25f), CircleShape)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            AirDropGlyph(
                color = accent,
                modifier = Modifier.size(56.dp),
                strokeWidth = 3.2.dp,
            )
        }
    }
}

private fun formatFriendlyStoragePath(realPath: String): String {
    val normalized = realPath.trim().trimEnd('/')
    val rel = when {
        normalized == "/sdcard" || normalized == "/storage/emulated/0" -> ""
        normalized.startsWith("/sdcard/") -> normalized.removePrefix("/sdcard/")
        normalized.startsWith("/storage/emulated/0/") -> normalized.removePrefix("/storage/emulated/0/")
        else -> return normalized
    }
    return when {
        rel.isEmpty() -> "Internal storage"
        rel == "Download" -> "Downloads"
        rel.startsWith("Download/") -> "Downloads/${rel.removePrefix("Download/")}"
        else -> "Internal storage/$rel"
    }
}

private fun formatInternalStoragePath(realPath: String): String {
    val normalized = realPath.trim().trimEnd('/')
    val rel = when {
        normalized == "/sdcard" || normalized == "/storage/emulated/0" -> ""
        normalized.startsWith("/sdcard/") -> normalized.removePrefix("/sdcard/")
        normalized.startsWith("/storage/emulated/0/") -> normalized.removePrefix("/storage/emulated/0/")
        else -> return normalized
    }
    return if (rel.isEmpty()) "Internal storage" else "Internal storage/$rel"
}

private fun resolveRealStoragePath(displayOrRealPath: String): String {
    val trimmed = displayOrRealPath.trim().trimEnd('/')
    return when {
        trimmed.isEmpty() -> "/sdcard/Download/AirDrop"
        trimmed.startsWith("/") -> trimmed
        trimmed.equals("Internal storage", ignoreCase = true) -> "/sdcard"
        trimmed.startsWith("Internal storage/", ignoreCase = true) ->
            "/sdcard/${trimmed.substring("Internal storage/".length)}"
        trimmed.equals("Downloads", ignoreCase = true) -> "/sdcard/Download"
        trimmed.startsWith("Downloads/", ignoreCase = true) ->
            "/sdcard/Download/${trimmed.substring("Downloads/".length)}"
        else -> "/sdcard/$trimmed"
    }
}

@Composable
private fun SectionHeader(text: String) {
    val palette = LocalOrbPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = palette.fgSubtle,
    )
}
