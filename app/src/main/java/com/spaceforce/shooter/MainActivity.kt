package com.spaceforce.shooter

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.view.KeyEvent
import android.view.Window
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.min
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { SPLASH, MENU, LEVELS, HANGAR, SETTINGS, BATTLE }
private enum class Overlay { PAUSE, COMPLETE, FAILED }
private val amber = Color(0xffffc266)
private val cream = Color(0xffffedcf)
private val blue = Color(0xff91ddff)
private val panel = Color(0xe6091423)
private val armor = Color(0xff4eff9d)

internal class MainActivity : ComponentActivity() {
    private lateinit var art: Art
    private lateinit var audio: Audio
    private lateinit var progress: Progress
    private var screen by mutableStateOf(Screen.SPLASH)
    private var active by mutableStateOf(false)
    private var overlay by mutableStateOf<Overlay?>(null)
    private var combat by mutableStateOf<Combat?>(null)
    private var cleared by mutableIntStateOf(0)
    private var reward by mutableIntStateOf(0)
    private var hud by mutableStateOf(Hud())
    private var error by mutableStateOf(false)
    private var savePending by mutableStateOf(false)
    private var preview by mutableIntStateOf(0)
    private var chapter by mutableIntStateOf(0)
    private val held = mutableSetOf<Int>()

    private data class Hud(
        val hp: Float = 1f, val score: Int = 0, val energy: Float = 100f, val charges: Int = 3,
        val warning: Boolean = false, val boss: Float? = null, val intro: Boolean = true,
        val detail: String = ""
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (resources.configuration.smallestScreenWidthDp < 600 &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val original = window.callback
        window.callback = object : Window.Callback by original {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                handleKeyEvent(event) || original.dispatchKeyEvent(event)
        }
        enableEdgeToEdge()
        immersive()
        art = Art(this)
        audio = Audio(this)
        progress = Progress(this)
        setContent {
            val data by progress.state.collectAsState(initial = Progress.State())
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { art.preload() }
                delay(370)
                screen = Screen.MENU
            }
            LaunchedEffect(data.music, data.sound, screen, overlay, hud.warning, hud.boss != null) {
                audio.effectsEnabled = data.sound
                val track = when {
                    !data.music || screen == Screen.SPLASH || overlay == Overlay.PAUSE -> null
                    screen != Screen.BATTLE || overlay != null -> "menu"
                    hud.warning || hud.boss != null -> "boss_track"
                    else -> "battle"
                }
                audio.soundtrack(track)
            }
            BackHandler(screen != Screen.MENU && screen != Screen.SPLASH) { back() }
            Box(Modifier.fillMaxSize().background(Color(0xff060d1a))) {
                when (screen) {
                    Screen.SPLASH -> Splash()
                    Screen.MENU -> Menu(data)
                    Screen.LEVELS -> Levels(data)
                    Screen.HANGAR -> Hangar(data)
                    Screen.SETTINGS -> Settings(data)
                    Screen.BATTLE -> combat?.let { battle -> key(battle) { Battle(battle, data) } }
                }
            }
        }
    }

    private fun immersive() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive() else clearKeys()
    }

    override fun onResume() {
        super.onResume()
        active = true
        audio.foreground(true)
    }

    override fun onPause() {
        active = false
        if (screen == Screen.BATTLE && overlay == null && combat?.outcome == Outcome.RUNNING) {
            overlay = Overlay.PAUSE
        }
        clearKeys()
        audio.foreground(false)
        super.onPause()
    }

    override fun onDestroy() {
        audio.close()
        super.onDestroy()
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        val battle = combat
        if (screen != Screen.BATTLE || overlay != null || battle == null || battle.outcome != Outcome.RUNNING) {
            return false
        }
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                if (down) held.add(code) else held.remove(code)
                battle.dx = axis(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A)
                battle.dy = axis(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W)
            }
            KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_P -> {
                if (down && event.repeatCount == 0) when (code) {
                    KeyEvent.KEYCODE_Q -> battle.activateShield()
                    KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_SPACE -> battle.special()
                    else -> back()
                }
            }
            else -> return false
        }
        return true
    }

    private fun axis(a: Int, b: Int, c: Int, d: Int) =
        (if (a in held || b in held) 1 else 0) - (if (c in held || d in held) 1 else 0)

    private fun clearKeys() {
        held.clear()
        combat?.let { it.dx = 0; it.dy = 0; it.stopAiming() }
    }

    private fun home() {
        if (savePending) return
        clearKeys()
        screen = Screen.MENU
        overlay = null
        combat = null
    }

    private fun back() {
        when (screen) {
            Screen.BATTLE -> when (overlay) {
                Overlay.PAUSE -> overlay = null
                null -> if (combat?.outcome == Outcome.RUNNING) { clearKeys(); overlay = Overlay.PAUSE }
                else -> home()
            }
            else -> home()
        }
    }

    private fun start(number: Int, data: Progress.State) {
        if (number !in 1..50 || savePending) return
        clearKeys()
        overlay = null
        combat = Combat(campaign[number - 1], data.selected, data.upgrades[data.selected], audio::play)
        hud = Hud()
        screen = Screen.BATTLE
    }

    private fun updateHud(battle: Combat) {
        hud = Hud(battle.hp / battle.maxHp, battle.score, battle.energy, battle.charges,
            battle.bossWarning > 0, battle.boss?.let { it.hp / it.maxHp },
            battle.elapsed < 3.15f, battle.objectiveDetail)
    }

    private fun finish(battle: Combat) {
        if (combat !== battle || overlay != null) return
        if (battle.outcome == Outcome.COMPLETE) {
            cleared = when {
                battle.hp >= battle.maxHp * .72f -> 3
                battle.hp >= battle.maxHp * .38f -> 2
                else -> 1
            }
            reward = 24 + battle.mission.number * 2 + cleared * 12 + if (battle.mission.boss) 85 else 0
            overlay = Overlay.COMPLETE
            savePending = true
            lifecycleScope.launch {
                try { progress.complete(battle.mission.number, cleared, battle.score, reward) }
                catch (_: java.io.IOException) { error = true }
                finally { savePending = false }
            }
        } else overlay = Overlay.FAILED
    }

    @Composable
    private fun Splash() {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(painter = androidx.compose.ui.res.painterResource(R.mipmap.launcher_art), contentDescription = null,
                modifier = Modifier.size(190.dp))
            Label("SPACE FORCE", 27, amber, Modifier.align(Alignment.Center).offset(y = 125.dp))
        }
    }

    @Composable
    private fun Menu(data: Progress.State) {
        ArtImage("space_5", Modifier.fillMaxSize(), ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x64020a14), Color.Transparent, Color(0xf007111f)))))
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(20.dp)) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(25.dp)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Brand()
                        ShipPreview(data.selected, Modifier.fillMaxWidth().height(150.dp))
                    }
                    MenuButtons(data, Modifier.weight(.75f))
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Brand()
                    ShipPreview(data.selected, Modifier.fillMaxWidth().weight(1f, fill = true))
                    MenuButtons(data, Modifier.widthIn(max = 320.dp).fillMaxWidth())
                }
            }
        }
    }

    @Composable
    private fun Brand() {
        Label("SPACE", 52, Color(0xffe0eaf4), italic = true)
        Label("FORCE", 51, amber, Modifier.offset(y = (-14).dp), italic = true)
    }

    @Composable
    private fun MenuButtons(data: Progress.State, modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Button("PLAY", Modifier.fillMaxWidth()) { start(data.unlocked, data) }
            Button("LEVELS", Modifier.fillMaxWidth()) { chapter = (data.unlocked - 1) / 10; screen = Screen.LEVELS }
            Button("HANGAR", Modifier.fillMaxWidth()) { preview = data.selected; screen = Screen.HANGAR }
            Button("SETTINGS", Modifier.fillMaxWidth()) { screen = Screen.SETTINGS }
        }
    }

    @Composable
    private fun ShipPreview(ship: Int, modifier: Modifier) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "hangar")
        val drift by transition.floatPulse(-6f, 6f, 1400, "idle")
        Box(modifier, contentAlignment = Alignment.Center) {
            val preview = Modifier.fillMaxHeight(.70f).fillMaxWidth(.90f)
                .graphicsLayer { translationY = drift.dp.toPx(); rotationZ = drift * .22f }
            ArtImage("ship_$ship", preview)
        }
    }

    @Composable
    private fun Levels(data: Progress.State) = Deck("LEVELS", "space_$chapter") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            chapters.indices.forEach { index ->
                Button("${index + 1}", Modifier.weight(1f), 44.dp, selected = index == chapter,
                    description = chapters[index]) { chapter = index }
            }
        }
        Label(chapters[chapter], 26, amber)
        repeat(5) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                repeat(2) { col ->
                    val mission = campaign[chapter * 10 + row * 2 + col]
                    val stars = data.stars[mission.number - 1]
                    Button("${mission.number}  ${"★".repeat(stars)}${"☆".repeat(3 - stars)}", Modifier.weight(1f),
                        55.dp, enabled = mission.number <= data.unlocked, selected = mission.boss,
                        description = "Mission ${mission.number}, ${mission.name}, $stars stars") {
                        start(mission.number, data)
                    }
                }
            }
        }
    }

    @Composable
    private fun Hangar(data: Progress.State) = Deck("HANGAR", "space_5") {
        Label("${data.rewards} credits", 16, amber)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Button("‹", Modifier.width(48.dp), 50.dp, description = "Previous ship") { preview = (preview + 7) % 8 }
            ShipPreview(preview, Modifier.weight(1f).height(168.dp))
            Button("›", Modifier.width(48.dp), 50.dp, description = "Next ship") { preview = (preview + 1) % 8 }
        }
        Label(ships[preview], 25, cream)
        val owned = data.owns(preview)
        Button(
            if (data.selected == preview) "EQUIPPED" else if (owned) "EQUIP" else "UNLOCK · ${shipCosts[preview]}",
            Modifier.fillMaxWidth(), enabled = data.selected != preview && (owned || data.rewards >= shipCosts[preview]),
            selected = data.selected == preview
        ) {
            val ship = preview
            edit { progress.select(ship) }
        }
        listOf("Weapons", "Armor", "Engine", "Shield").forEachIndexed { index, name ->
            val level = data.upgrades[preview][index]
            val cost = upgradeCost(level)
            Row(Modifier.fillMaxWidth().background(panel).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(name, 15, cream)
                    Meter((level + 1) / 6f, Modifier.fillMaxWidth().height(5.dp), armor)
                }
                Button(if (level >= 5) "MAX" else "UPGRADE · $cost", Modifier.width(137.dp), 43.dp,
                    enabled = owned && level < 5 && data.rewards >= cost) {
                    val ship = preview
                    edit { progress.upgrade(ship, index) }
                }
            }
        }
    }

    @Composable
    private fun Settings(data: Progress.State) = Deck("SETTINGS", "space_5") {
        Button("MUSIC · ${if (data.music) "ON" else "OFF"}", Modifier.fillMaxWidth(), selected = data.music, centerLabelInSprite = true) {
            edit { progress.changeMusic() }
        }
        Button("SOUND EFFECTS · ${if (data.sound) "ON" else "OFF"}", Modifier.fillMaxWidth(), selected = data.sound, centerLabelInSprite = true) {
            edit { progress.changeSound() }
        }
    }

    private fun edit(action: suspend () -> Unit) {
        lifecycleScope.launch {
            try { action() } catch (_: java.io.IOException) { error = true }
        }
    }

    @Composable
    private fun Deck(title: String, background: String, content: @Composable ColumnScope.() -> Unit) {
        ArtImage(background, Modifier.fillMaxSize(), ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color(0xb3030b16)).windowInsetsPadding(WindowInsets.displayCutout),
            contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight().widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Button("BACK", Modifier.width(82.dp), 47.dp, action = ::home)
                    Label(title, 28, amber, Modifier.weight(1f))
                }
                content()
                if (error) Label("Local progress could not be saved.", 14, amber)
            }
        }
    }

    @Composable
    private fun Battle(battle: Combat, data: Progress.State) {
        val status = overlay
        AndroidView(
            factory = { context -> BattleView(context, battle, art, ::updateHud, ::finish) },
            modifier = Modifier.fillMaxSize(),
            update = { it.running = status == null && active }
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 11.dp, vertical = 9.dp)) {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Column(Modifier.weight(1f).background(panel).padding(8.dp)) {
                        Label("ARMOR", 12, blue)
                        Meter(hud.hp, Modifier.fillMaxWidth().height(6.dp), armor)
                    }
                    Column(Modifier.weight(1f).background(panel).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Label("LEVEL ${battle.mission.number}", 12, blue)
                        Label(hud.score.toString(), 18, cream)
                    }
                    Button("Ⅱ", Modifier.width(58.dp), 46.dp, description = "Pause", enabled = status == null) { back() }
                }
                if (!hud.warning && hud.boss == null && status == null) {
                    val caption = if (hud.intro) {
                        if (!data.training && battle.mission.number == 1) "Drag to fly · Weapons fire automatically"
                        else battle.mission.objective.display
                    } else hud.detail
                    Label(caption, 13, cream, Modifier.align(Alignment.CenterHorizontally).background(panel).padding(5.dp))
                }
                hud.boss?.let {
                    Label(bosses[battle.mission.chapter], 14, amber)
                    Meter(it, Modifier.fillMaxWidth().height(7.dp), Color(0xffff5b4d))
                }
            }
            if (status == null) Row(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Button("SHIELD ${hud.energy.toInt()}", Modifier.width(114.dp), 47.dp, selected = true,
                    enabled = hud.energy >= 38, centerLabelInSprite = true) { battle.activateShield() }
                Button("SPECIAL ${hud.charges}", Modifier.width(114.dp), 47.dp, enabled = hud.charges > 0) { battle.special() }
            }
            if (hud.warning && status == null) {
                Box(Modifier.align(Alignment.Center).widthIn(max = 420.dp).fillMaxWidth().height(166.dp), contentAlignment = Alignment.Center) {
                    MechanicalSurface("warning", Modifier.matchParentSize(), framed = true)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Label("BOSS INCOMING", 22, Color(0xffff7368))
                        Label(bosses[battle.mission.chapter], 21, cream)
                    }
                }
            }
        }
        if (status != null) Result(status, battle, data)
    }

    @Composable
    private fun Result(status: Overlay, battle: Combat, data: Progress.State) {
        val number = battle.mission.number
        val arrived = remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { arrived.value = true }
        val scale by animateFloatAsState(if (arrived.value) 1f else .92f, label = "popup")
        Box(Modifier.fillMaxSize().background(Color(0x66000000)).windowInsetsPadding(WindowInsets.displayCutout)
            .padding(16.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 414.dp).fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }) {
                MechanicalSurface(if (status == Overlay.FAILED) "warning" else "panel", Modifier.matchParentSize(), framed = true)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (status) {
                        Overlay.PAUSE -> {
                            Label("PAUSED", 25, amber)
                            Button("RESUME", Modifier.fillMaxWidth()) { overlay = null }
                            Button("RESTART", Modifier.fillMaxWidth()) { start(number, data) }
                            Button("MAIN MENU", Modifier.fillMaxWidth(), action = ::home)
                        }
                        Overlay.COMPLETE -> {
                            Label("MISSION COMPLETE", 24, amber)
                            Label("★".repeat(cleared) + "☆".repeat(3 - cleared), 29, amber)
                            Label("Score ${battle.score}  ·  +$reward credits", 15, cream)
                            if (number < 50) Button("NEXT LEVEL", Modifier.fillMaxWidth(), 47.dp, enabled = !savePending) {
                                start(number + 1, data)
                            }
                            if (number == 50) Label("Campaign complete", 16, blue)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Button("REPLAY", Modifier.weight(1f), 45.dp, enabled = !savePending) { start(number, data) }
                                Button("HOME", Modifier.weight(1f), 45.dp, enabled = !savePending, action = ::home)
                            }
                            if (error) Label("Local progress could not be saved.", 14, amber)
                        }
                        Overlay.FAILED -> {
                            Label("MISSION FAILED", 24, Color(0xffff7464))
                            Label("Score ${battle.score}", 17, cream)
                            Button("RETRY", Modifier.fillMaxWidth()) { start(number, data) }
                            Button("HOME", Modifier.fillMaxWidth(), action = ::home)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ArtImage(name: String, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
        val image = remember(name) { art.get(name).asImageBitmap() }
        Image(image, null, modifier, contentScale = scale)
    }

    @Composable
    private fun MechanicalSurface(name: String, modifier: Modifier, framed: Boolean = false) {
        val image = remember(name) { art.get(name).asImageBitmap() }
        Canvas(modifier) {
            val w = size.width.toInt()
            val h = size.height.toInt()
            if (w < 3 || h < 3) return@Canvas
            if (!framed) {
                val edge = (image.width * .14f).toInt()
                val width = min(w / 3, (edge * h.toFloat() / image.height).toInt()).coerceAtLeast(1)
                drawImage(image, IntOffset.Zero, IntSize(edge, image.height), IntOffset.Zero, IntSize(width, h))
                drawImage(image, IntOffset(edge, 0), IntSize(image.width - edge * 2, image.height),
                    IntOffset(width, 0), IntSize(w - width * 2, h))
                drawImage(image, IntOffset(image.width - edge, 0), IntSize(edge, image.height),
                    IntOffset(w - width, 0), IntSize(width, h))
                return@Canvas
            }
            val srcX = (image.width * .14f).toInt()
            val srcY = (image.height * .22f).toInt()
            val dstX = min(w / 3, 28.dp.roundToPx()).coerceAtLeast(1)
            val dstY = min(h / 3, 28.dp.roundToPx()).coerceAtLeast(1)
            val sx = intArrayOf(0, srcX, image.width - srcX, image.width)
            val sy = intArrayOf(0, srcY, image.height - srcY, image.height)
            val dx = intArrayOf(0, dstX, w - dstX, w)
            val dy = intArrayOf(0, dstY, h - dstY, h)
            for (row in 0..2) for (col in 0..2) {
                drawImage(image, IntOffset(sx[col], sy[row]), IntSize(sx[col + 1] - sx[col], sy[row + 1] - sy[row]),
                    IntOffset(dx[col], dy[row]), IntSize(dx[col + 1] - dx[col], dy[row + 1] - dy[row]))
            }
        }
    }

    @Composable
    private fun Button(label: String, modifier: Modifier, height: Dp = 54.dp, enabled: Boolean = true,
        selected: Boolean = false, description: String? = null, centerLabelInSprite: Boolean = false,
        action: () -> Unit) {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val focused by source.collectIsFocusedAsState()
        val depth by animateFloatAsState(if (pressed) .96f else 1f, label = "press")
        val image = when {
            !enabled -> "disabled"
            pressed -> "pressed"
            focused -> "focused"
            selected -> "selected"
            else -> "button"
        }
        val sweep = androidx.compose.animation.core.rememberInfiniteTransition(label = "rim")
        val light = sweep.floatPulse(-.35f, 1.25f, 1700, "scan")
        Box(modifier.height(height)
            .then(if (description != null) Modifier.describe(description) else Modifier)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) {
                audio.button()
                action()
            }
            .graphicsLayer { scaleX = depth; scaleY = depth }
            .clipToBounds(), contentAlignment = Alignment.Center) {
            val spriteHeight = if (centerLabelInSprite) remember(image) { art.get(image).height } else 0
            val fragmentCutoff = when (image) {
                "selected", "focused" -> 244
                else -> spriteHeight
            }
            val surfaceModifier = Modifier.matchParentSize().then(
                if (fragmentCutoff < spriteHeight) Modifier.drawWithCache {
                    val bottom = size.height * fragmentCutoff / spriteHeight
                    onDrawWithContent { clipRect(bottom = bottom) { this@onDrawWithContent.drawContent() } }
                } else Modifier
            )
            MechanicalSurface(image, surfaceModifier)
            if (enabled && !pressed) Canvas(Modifier.matchParentSize()) {
                val x = light.value * size.width
                val y = size.height * .32f
                drawLine(Color(0x66fff2b6), androidx.compose.ui.geometry.Offset(x, y),
                    androidx.compose.ui.geometry.Offset(x + 12.dp.toPx(), y), strokeWidth = 1.dp.toPx())
            }
            val labelSize = if (height < 50.dp) 13 else 16
            val labelColor = if (enabled) cream else Color(0xffa8b2be)
            if (centerLabelInSprite) {
                Box(Modifier.matchParentSize().semantics { text = AnnotatedString(label) }.drawWithCache {
                    // All button states share the same inner panel rows in their source artwork.
                    val panelTop = size.height * 65f / spriteHeight
                    val panelBottom = size.height * 175f / spriteHeight
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        color = labelColor.toArgb()
                        textSize = labelSize.sp.toPx()
                    }
                    val bounds = Rect()
                    paint.getTextBounds(label, 0, label.length, bounds)
                    val availableWidth = size.width * .76f - 8.dp.toPx()
                    val availableHeight = panelBottom - panelTop - 6.dp.toPx()
                    val fit = min(1f, min(availableWidth / bounds.width(), availableHeight / bounds.height()))
                    paint.textSize *= fit.coerceAtLeast(.1f)
                    paint.getTextBounds(label, 0, label.length, bounds)
                    val x = size.width / 2f - bounds.exactCenterX()
                    val baseline = (panelTop + panelBottom) / 2f - bounds.exactCenterY()
                    onDrawBehind { drawContext.canvas.nativeCanvas.drawText(label, x, baseline, paint) }
                })
            } else {
                Label(label, labelSize, labelColor)
            }
        }
    }
}

@Composable
private fun Meter(value: Float, modifier: Modifier, fill: Color) {
    Box(modifier.background(Color(0xff111c29)).border(1.dp, Color(0xff536274))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0f, 1f)).background(fill))
    }
}

@Composable
private fun Label(value: String, size: Int, color: Color, modifier: Modifier = Modifier, italic: Boolean = false) {
    BasicText(value, modifier, style = TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.SansSerif, textAlign = TextAlign.Center,
        fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else null), maxLines = 2)
}

@Composable
private fun InfiniteTransition.floatPulse(from: Float, to: Float, duration: Int, label: String) =
    animateFloat(from, to, infiniteRepeatable(tween(duration), RepeatMode.Reverse), label)

private fun Modifier.describe(label: String) = semantics { contentDescription = label }
