package com.cso.chessshashka.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.cso.chessshashka.BuildConfig
import com.cso.chessshashka.engine.*
import com.cso.chessshashka.i18n.AppLocale
import com.cso.chessshashka.i18n.Strings
import com.cso.chessshashka.net.OnlineClient
import com.cso.chessshashka.net.OnlineRoomSnapshot
import com.cso.chessshashka.net.UserProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppTab { HOME, MATCH, RANKING, PROFILE }

private data class SkyPalette(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val primaryGrad: List<Color>,
    val primarySolid: Color,
    val primaryText: Color,
    val accentSoft: Color,
    val accentText: Color,
    val navBg: Color
)

private val SkyDay = SkyPalette(
    bg = Color(0xFFEEF6FF),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFE0EEFF),
    border = Color(0xFFC6DDFB),
    text = Color(0xFF0F172A),
    muted = Color(0xFF526580),
    primaryGrad = listOf(Color(0xFF0EA5E9), Color(0xFF2563EB)),
    primarySolid = Color(0xFF0284C7),
    primaryText = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFDBEAFE),
    accentText = Color(0xFF0369A1),
    navBg = Color(0xFFFFFFFF)
)

// Comfortable Twilight Slate-Blue Night Mode (never pitch black!)
private val SkyNight = SkyPalette(
    bg = Color(0xFF162238),
    surface = Color(0xFF1F2F4C),
    surfaceAlt = Color(0xFF283C5E),
    border = Color(0xFF364F7A),
    text = Color(0xFFF1F7FF),
    muted = Color(0xFFA0B8DB),
    primaryGrad = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
    primarySolid = Color(0xFF38BDF8),
    primaryText = Color(0xFF07172C),
    accentSoft = Color(0xFF223B61),
    accentText = Color(0xFF7DD3FC),
    navBg = Color(0xFF1A2842)
)

private fun formatClock(ms: Long): String {
    val sec = ((ms + 999) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(sec / 60, sec % 60)
}

@Composable
fun MainScreen(initialJoinCode: String? = null) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember { context.getSharedPreferences("cso_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val client = remember { OnlineClient() }
    val toneGen = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 45) }.getOrNull() }

    val serverUrl = remember {
        prefs.edit().remove("server_url").apply()
        BuildConfig.DEFAULT_SERVER_URL.trimEnd('/')
    }

    var isNight by remember { mutableStateOf(prefs.getBoolean("is_night", false)) }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound_enabled", true)) }
    var activeTab by remember {
        mutableStateOf(if (!initialJoinCode.isNullOrBlank()) AppTab.MATCH else AppTab.HOME)
    }
    var locale by remember {
        val saved = prefs.getString("locale", AppLocale.UZ_LATN.code)
        mutableStateOf(AppLocale.entries.firstOrNull { it.code == saved } ?: AppLocale.UZ_LATN)
    }

    // Ensure system status bar & nav bar icons match Day (dark icons) vs Night (light icons)
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !isNight
        controller.isAppearanceLightNavigationBars = !isNight
    }

    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var user by remember { mutableStateOf<UserProfile?>(null) }

    var selectedGame by remember { mutableStateOf("shashka") }
    var selectedTc by remember { mutableStateOf("3+2") }
    var homeModeTab by remember { mutableStateOf("online") } // "online" | "friend" | "bot"
    var playMode by remember { mutableStateOf("bot") }
    var localMatchActive by remember { mutableStateOf(false) }
    var botDifficulty by remember { mutableStateOf(BotDifficulty.MEDIUM) }
    var ranked by remember { mutableStateOf(false) }
    var flipped by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Local Bot states
    var localShashka by remember { mutableStateOf(ShashkaEngine.initialState()) }
    var localChess by remember { mutableStateOf(ChessEngine.initialState()) }
    var botThinking by remember { mutableStateOf(false) }

    // Online room state
    var onlineRoom by remember { mutableStateOf<OnlineRoomSnapshot?>(null) }
    var selectedSquare by remember { mutableStateOf<String?>(null) }
    var joinCodeInput by remember { mutableStateOf(initialJoinCode.orEmpty()) }

    // Modals
    var showMovesDialog by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }

    // Ranking state
    var rankingGame by remember { mutableStateOf("shashka") }
    var leaderboard by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var loadingLeaderboard by remember { mutableStateOf(false) }
    var leaderboardError by remember { mutableStateOf(false) }

    val targetPal = if (isNight) SkyNight else SkyDay
    val animBg by animateColorAsState(targetPal.bg, tween(260), label = "bg")
    val animSurface by animateColorAsState(targetPal.surface, tween(260), label = "surface")
    val animNavBg by animateColorAsState(targetPal.navBg, tween(260), label = "nav")
    val p = targetPal.copy(bg = animBg, surface = animSurface, navBg = animNavBg)

    fun t(key: String) = Strings.get(locale, key)

    fun playClick(capture: Boolean = false) {
        if (!soundEnabled) return
        runCatching {
            toneGen?.startTone(
                if (capture) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP,
                45
            )
        }
    }

    fun startLocalBotMatch() {
        playMode = "bot"
        onlineRoom = null
        selectedSquare = null
        flipped = false
        localShashka = ShashkaEngine.initialState()
        localChess = ChessEngine.initialState()
        localMatchActive = true
        statusMessage = null
        activeTab = AppTab.MATCH
    }

    fun refreshLeaderboard() {
        scope.launch {
            loadingLeaderboard = true
            leaderboardError = false
            val res = runCatching { client.fetchLeaderboard(serverUrl, rankingGame) }
            if (res.isSuccess) {
                leaderboard = res.getOrDefault(emptyList())
            } else {
                leaderboardError = true
            }
            loadingLeaderboard = false
        }
    }

    LaunchedEffect(Unit) {
        val result = client.ensureGuest(serverUrl, token)
        if (result != null) {
            token = result.first
            user = result.second
            prefs.edit().putString("token", result.first).apply()
            client.connectSocket(
                baseUrl = serverUrl,
                token = result.first,
                onQueue = { isSearching -> scope.launch { searching = isSearching } },
                onRoom = { snap ->
                    scope.launch {
                        onlineRoom = snap
                        playMode = "online"
                        localMatchActive = false
                        flipped = false
                        selectedGame = snap.gameType
                        selectedSquare = null
                        statusMessage = null
                        activeTab = AppTab.MATCH
                    }
                },
                onError = { code ->
                    scope.launch {
                        statusMessage = code
                        if (code == "RANKED_REQUIRES_LOGIN") {
                            showAuthDialog = true
                        }
                    }
                }
            )
            if (!initialJoinCode.isNullOrBlank()) {
                client.joinRoom(initialJoinCode)
            }
        }
    }

    LaunchedEffect(activeTab, rankingGame) {
        if (activeTab == AppTab.RANKING) {
            refreshLeaderboard()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            client.disconnect()
            toneGen?.release()
        }
    }

    val hasActiveMatch = (playMode == "online" && onlineRoom != null) || (playMode == "bot" && localMatchActive)
    val activeGameType = if (playMode == "online" && onlineRoom != null) onlineRoom!!.gameType else selectedGame
    val activeTurn = when {
        playMode == "online" && onlineRoom != null -> onlineRoom!!.turn
        activeGameType == "shashka" -> localShashka.turn
        else -> localChess.turn
    }
    val myColor: PlayerColor = when {
        playMode == "online" && onlineRoom != null && user != null -> {
            if (onlineRoom!!.black?.id == user!!.id) PlayerColor.B else PlayerColor.W
        }
        else -> PlayerColor.W
    }
    val orientation = if (!flipped) myColor else myColor.opposite()

    val currentShashkaBoard = when {
        playMode == "online" && onlineRoom?.shashkaBoard != null -> onlineRoom!!.shashkaBoard
        else -> localShashka.board
    }
    val currentChessBoard = remember(playMode, onlineRoom?.chessFen, localChess) {
        if (playMode == "online" && onlineRoom?.chessFen != null) {
            ChessEngine.fromFen(onlineRoom!!.chessFen!!).board
        } else {
            localChess.board
        }
    }
    val currentChessInCheck = if (playMode == "online" && onlineRoom != null) {
        onlineRoom!!.chessInCheck
    } else localChess.inCheck

    val activeStatus = when {
        playMode == "online" && onlineRoom != null -> onlineRoom!!.status
        activeGameType == "shashka" -> localShashka.status
        else -> localChess.status
    }
    val activeMoves = when {
        playMode == "online" && onlineRoom != null -> onlineRoom!!.moves
        activeGameType == "shashka" -> localShashka.moves
        else -> localChess.moves
    }

    val canInteract = hasActiveMatch && activeStatus == "active" && activeTurn == myColor && !botThinking

    val effectiveSelected = remember(playMode, onlineRoom, localShashka, selectedSquare, activeGameType) {
        if (activeGameType == "shashka") {
            val chain = if (playMode == "online") onlineRoom?.shashkaChain else localShashka.chainSquare?.let { it.r to it.c }
            if (chain != null) ShashkaEngine.coordToSq(Coord(chain.first, chain.second)) else selectedSquare
        } else selectedSquare
    }

    val legalTargets = remember(
        canInteract, activeGameType, effectiveSelected, playMode, onlineRoom, localShashka, localChess
    ) {
        if (!canInteract || effectiveSelected == null) return@remember emptyMap<String, Boolean>()
        if (activeGameType == "shashka") {
            val board = currentShashkaBoard ?: return@remember emptyMap()
            val chain = if (playMode == "online") onlineRoom?.shashkaChain?.let { Coord(it.first, it.second) } else localShashka.chainSquare
            val st = ShashkaState(board = board, turn = activeTurn, chainSquare = chain, status = "active")
            ShashkaEngine.getLegalSteps(st)
                .filter { it.from == effectiveSelected }
                .associate { it.to to it.isCapture }
        } else {
            val st = if (playMode == "online" && onlineRoom?.chessFen != null) {
                ChessEngine.fromFen(onlineRoom!!.chessFen!!)
            } else localChess
            ChessEngine.getLegalMoves(st, effectiveSelected).associate { it.to to it.isCapture }
        }
    }

    val mandatorySources = remember(canInteract, activeGameType, playMode, onlineRoom, localShashka) {
        if (!canInteract || activeGameType != "shashka") return@remember emptySet<String>()
        val board = currentShashkaBoard ?: return@remember emptySet()
        val chain = if (playMode == "online") onlineRoom?.shashkaChain?.let { Coord(it.first, it.second) } else localShashka.chainSquare
        val st = ShashkaState(board = board, turn = activeTurn, chainSquare = chain, status = "active")
        ShashkaEngine.getLegalSteps(st).filter { it.isCapture }.map { it.from }.toSet()
    }

    fun triggerLocalBotIfNeeded(nextIsShashka: Boolean) {
        scope.launch {
            botThinking = true
            delay(320)
            if (nextIsShashka) {
                val steps = ShashkaEngine.chooseBotTurn(localShashka, botDifficulty)
                if (steps != null) {
                    for ((idx, pair) in steps.withIndex()) {
                        val res = ShashkaEngine.applyStep(localShashka, pair.first, pair.second)
                        if (res != null) {
                            localShashka = res.first
                            playClick(true)
                        }
                        if (idx < steps.lastIndex) delay(240)
                    }
                }
            } else {
                val m = ChessEngine.chooseBotMove(localChess, botDifficulty)
                if (m != null) {
                    ChessEngine.applyMove(localChess, m.from, m.to, m.promotion)?.let {
                        localChess = it
                        playClick(m.isCapture)
                    }
                }
            }
            botThinking = false
        }
    }

    fun onSquareTap(sq: String) {
        if (!canInteract) return
        if (effectiveSelected != null && legalTargets.containsKey(sq)) {
            val isCap = legalTargets[sq] == true
            if (playMode == "online" && onlineRoom != null) {
                client.sendMove(onlineRoom!!.roomId, effectiveSelected, sq, if (activeGameType == "chess") 'q' else null)
                playClick(isCap)
                selectedSquare = null
            } else if (activeGameType == "shashka") {
                val res = ShashkaEngine.applyStep(localShashka, effectiveSelected, sq)
                if (res != null) {
                    localShashka = res.first
                    playClick(isCap)
                    selectedSquare = null
                    if (res.second && localShashka.status == "active") {
                        triggerLocalBotIfNeeded(true)
                    }
                }
            } else {
                val next = ChessEngine.applyMove(localChess, effectiveSelected, sq, 'q')
                if (next != null) {
                    localChess = next
                    playClick(isCap)
                    selectedSquare = null
                    if (localChess.status == "active") {
                        triggerLocalBotIfNeeded(false)
                    }
                }
            }
            return
        }

        if (activeGameType == "shashka") {
            if ((playMode == "online" && onlineRoom?.shashkaChain != null) ||
                (playMode == "bot" && localShashka.chainSquare != null)
            ) return
            val coord = ShashkaEngine.sqToCoord(sq) ?: return
            val p = currentShashkaBoard?.get(coord.r)?.get(coord.c)
            selectedSquare = if (ShashkaEngine.pieceColor(p) == activeTurn) sq else null
        } else {
            val files = "abcdefgh"
            val col = files.indexOf(sq[0])
            val row = 8 - (sq[1] - '0')
            val p = currentChessBoard[row][col]
            val pColor = when {
                p == null -> null
                p.isUpperCase() -> PlayerColor.W
                else -> PlayerColor.B
            }
            selectedSquare = if (pColor == activeTurn) sq else null
        }
    }

    MaterialTheme(
        colorScheme = if (isNight) darkColorScheme(
            background = p.bg,
            surface = p.surface,
            primary = p.primarySolid,
            onBackground = p.text,
            onSurface = p.text
        ) else lightColorScheme(
            background = p.bg,
            surface = p.surface,
            primary = p.primarySolid,
            onBackground = p.text,
            onSurface = p.text
        )
    ) {
        Scaffold(
            containerColor = p.bg,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(p.navBg)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(p.primaryGrad)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = p.primaryText, modifier = Modifier.size(19.dp))
                        }
                        Text(
                            text = t("appName"),
                            color = p.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Consistent Day/Night toggle: Sun = Day, Moon = Night
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(p.surfaceAlt)
                            .border(1.dp, p.border, RoundedCornerShape(20.dp))
                            .clickable {
                                isNight = !isNight
                                prefs.edit().putBoolean("is_night", isNight).apply()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = t("appearance"),
                            tint = p.primarySolid,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isNight) t("nightMode") else t("dayMode"),
                            color = p.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = p.navBg,
                    tonalElevation = 0.dp,
                    modifier = Modifier.border(0.7.dp, p.border)
                ) {
                    val navItems: List<Triple<AppTab, String, ImageVector>> = listOf(
                        Triple(AppTab.HOME, t("tabHome"), Icons.Default.Home),
                        Triple(AppTab.MATCH, t("tabMatch"), Icons.Default.GridView),
                        Triple(AppTab.RANKING, t("tabRanking"), Icons.Default.Leaderboard),
                        Triple(AppTab.PROFILE, t("tabProfile"), Icons.Default.Person)
                    )
                    navItems.forEach { (tab, label, icon) ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = label) },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = p.primarySolid,
                                selectedTextColor = p.primarySolid,
                                unselectedIconColor = p.muted,
                                unselectedTextColor = p.muted,
                                indicatorColor = p.accentSoft
                            )
                        )
                    }
                }
            }
        ) { padding ->
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 28 })
                        .togetherWith(fadeOut(tween(140)))
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                label = "tabTransition"
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> HomeScreen(
                        p = p,
                        t = ::t,
                        user = user,
                        selectedGame = selectedGame,
                        onSelectGame = { selectedGame = it },
                        homeModeTab = homeModeTab,
                        onSelectModeTab = { homeModeTab = it },
                        selectedTc = selectedTc,
                        onSelectTc = { selectedTc = it },
                        ranked = ranked,
                        onToggleRanked = { ranked = it },
                        searching = searching,
                        onFindMatch = {
                            if (searching) client.leaveQueue()
                            else client.joinQueue(selectedGame, selectedTc, ranked)
                        },
                        onCreateFriend = { client.createFriendRoom(selectedGame, selectedTc) },
                        joinCodeInput = joinCodeInput,
                        onJoinCodeChange = { joinCodeInput = it.uppercase() },
                        onJoinCode = { if (joinCodeInput.isNotBlank()) client.joinRoom(joinCodeInput) },
                        botDifficulty = botDifficulty,
                        onBotDifficultyChange = { botDifficulty = it },
                        onStartBot = ::startLocalBotMatch
                    )

                    AppTab.MATCH -> MatchScreen(
                        p = p,
                        t = ::t,
                        isNight = isNight,
                        hasActiveMatch = hasActiveMatch,
                        activeGameType = activeGameType,
                        playMode = playMode,
                        onlineRoom = onlineRoom,
                        botDifficulty = botDifficulty,
                        user = user,
                        orientation = orientation,
                        activeTurn = activeTurn,
                        myColor = myColor,
                        canInteract = canInteract,
                        activeStatus = activeStatus,
                        botThinking = botThinking,
                        statusMessage = statusMessage,
                        currentShashkaBoard = currentShashkaBoard,
                        currentChessBoard = currentChessBoard,
                        currentChessInCheck = currentChessInCheck,
                        effectiveSelected = effectiveSelected,
                        legalTargets = legalTargets,
                        mandatorySources = mandatorySources,
                        onSquareTap = ::onSquareTap,
                        onOpenMoves = { showMovesDialog = true },
                        onFlip = { flipped = !flipped },
                        onOfferDraw = { onlineRoom?.let { client.offerDraw(it.roomId) } },
                        onRespondDraw = { accept -> onlineRoom?.let { client.respondDraw(it.roomId, accept) } },
                        onResign = { onlineRoom?.let { client.resign(it.roomId) } },
                        onRematch = {
                            if (playMode == "online" && onlineRoom != null) client.rematch(onlineRoom!!.roomId)
                            else startLocalBotMatch()
                        },
                        onCopyInvite = {
                            onlineRoom?.let {
                                clipboard.setText(AnnotatedString("$serverUrl/play/${it.code}"))
                                statusMessage = t("copiedCode")
                            }
                        },
                        onStartQuickBot = ::startLocalBotMatch,
                        onGoHome = { activeTab = AppTab.HOME }
                    )

                    AppTab.RANKING -> RankingScreen(
                        p = p,
                        t = ::t,
                        rankingGame = rankingGame,
                        onSelectGame = { rankingGame = it },
                        leaderboard = leaderboard,
                        loading = loadingLeaderboard,
                        error = leaderboardError,
                        onRetry = ::refreshLeaderboard,
                        onPlayRanked = {
                            selectedGame = rankingGame
                            homeModeTab = "online"
                            ranked = true
                            activeTab = AppTab.HOME
                        }
                    )

                    AppTab.PROFILE -> ProfileScreen(
                        p = p,
                        t = ::t,
                        user = user,
                        isNight = isNight,
                        onToggleNight = {
                            isNight = !isNight
                            prefs.edit().putBoolean("is_night", isNight).apply()
                        },
                        soundEnabled = soundEnabled,
                        onToggleSound = {
                            soundEnabled = !soundEnabled
                            prefs.edit().putBoolean("sound_enabled", soundEnabled).apply()
                        },
                        locale = locale,
                        onSelectLocale = { loc ->
                            locale = loc
                            prefs.edit().putString("locale", loc.code).apply()
                        },
                        onOpenAuth = { showAuthDialog = true },
                        onSignOut = {
                            scope.launch {
                                prefs.edit().remove("token").apply()
                                token = null
                                val res = client.ensureGuest(serverUrl, null)
                                if (res != null) {
                                    token = res.first
                                    user = res.second
                                    prefs.edit().putString("token", res.first).apply()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showMovesDialog) {
        AlertDialog(
            onDismissRequest = { showMovesDialog = false },
            containerColor = p.surface,
            title = { Text(t("moves"), color = p.text, fontWeight = FontWeight.Bold) },
            text = {
                if (activeMoves.isEmpty()) {
                    Text(t("noMoves"), color = p.muted)
                } else {
                    Column(modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        activeMoves.chunked(2).forEachIndexed { idx, pair ->
                            Text(
                                text = "${idx + 1}. ${pair[0]}   ${pair.getOrElse(1) { "" }}",
                                color = p.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMovesDialog = false }) {
                    Text("OK", color = p.primarySolid, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showAuthDialog) {
        var isRegister by remember { mutableStateOf(true) }
        var username by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var authErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAuthDialog = false },
            containerColor = p.surface,
            title = {
                Text(
                    text = if (isRegister) t("register") else t("signIn"),
                    color = p.text,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.surfaceAlt)
                            .padding(4.dp)
                    ) {
                        listOf(true to t("register"), false to t("signIn")).forEach { (reg, lbl) ->
                            val on = isRegister == reg
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (on) p.surface else Color.Transparent)
                                    .clickable { isRegister = reg }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = if (on) p.primarySolid else p.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    if (isRegister) {
                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(t("username")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(t("email")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(t("password")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (authErr != null) Text(authErr!!, color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = client.auth(serverUrl, isRegister, username, email, password, token)
                            res.onSuccess { (newTok, newUser) ->
                                token = newTok
                                user = newUser
                                prefs.edit().putString("token", newTok).apply()
                                showAuthDialog = false
                            }.onFailure { authErr = it.message }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primarySolid, contentColor = p.primaryText)
                ) {
                    Text(if (isRegister) t("register") else t("signIn"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAuthDialog = false }) { Text(t("decline"), color = p.muted) }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    p: SkyPalette,
    t: (String) -> String,
    user: UserProfile?,
    selectedGame: String,
    onSelectGame: (String) -> Unit,
    homeModeTab: String,
    onSelectModeTab: (String) -> Unit,
    selectedTc: String,
    onSelectTc: (String) -> Unit,
    ranked: Boolean,
    onToggleRanked: (Boolean) -> Unit,
    searching: Boolean,
    onFindMatch: () -> Unit,
    onCreateFriend: () -> Unit,
    joinCodeInput: String,
    onJoinCodeChange: (String) -> Unit,
    onJoinCode: () -> Unit,
    botDifficulty: BotDifficulty,
    onBotDifficultyChange: (BotDifficulty) -> Unit,
    onStartBot: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean Greeting (no duplicate "Mehmon" in header!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t("welcomeBack"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = user?.username ?: t("guest"),
                    color = p.text,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (user?.isGuest != false) t("guest") else "ELO ${user.eloShashka}",
                    color = p.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Equal-Height Game Variant Cards with Vector Piece Emblems
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GameVariantCard(
                p = p,
                title = t("shashkaFull"),
                badge = "8×8 UZ",
                elo = "${user?.eloShashka ?: 1200} ELO",
                isShashka = true,
                selected = selectedGame == "shashka",
                onClick = { onSelectGame("shashka") },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            GameVariantCard(
                p = p,
                title = t("chessFull"),
                badge = "FIDE",
                elo = "${user?.eloChess ?: 1200} ELO",
                isShashka = false,
                selected = selectedGame == "chess",
                onClick = { onSelectGame("chess") },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Unified Play Hub Card (Online | Friend | Bot) — zero vertical clipping!
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x1A0F172A))
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Segmented Mode Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.surfaceAlt)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "online" to t("onlinePvp"),
                    "friend" to t("inviteFriend"),
                    "bot" to t("vsBot")
                ).forEach { (id, lbl) ->
                    val on = homeModeTab == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) p.surface else Color.Transparent)
                            .clickable { onSelectModeTab(id) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (on) p.primarySolid else p.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Shared Time Control Pills (for Online & Friend)
            if (homeModeTab != "bot") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("timeControl"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1+0", "3+2", "5+0", "10+0").forEach { tc ->
                            val on = selectedTc == tc
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (on) p.accentSoft else p.surfaceAlt)
                                    .border(1.dp, if (on) p.primarySolid else p.border, RoundedCornerShape(9.dp))
                                    .clickable { onSelectTc(tc) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = tc,
                                    color = if (on) p.accentText else p.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            when (homeModeTab) {
                "online" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (ranked) t("ranked") else t("casual"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = ranked,
                            onCheckedChange = onToggleRanked,
                            colors = SwitchDefaults.colors(checkedThumbColor = p.primaryText, checkedTrackColor = p.primarySolid)
                        )
                    }

                    if (searching) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.accentSoft)
                                .border(1.2.dp, p.primarySolid, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = p.primarySolid
                                )
                                Text(t("searching"), color = p.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onFindMatch) {
                                Text(t("cancel"), color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(p.primaryGrad))
                                .clickable(onClick = onFindMatch)
                                .padding(vertical = 15.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(t("playOnlineNow"), color = p.primaryText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                "friend" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(p.primaryGrad))
                            .clickable(onClick = onCreateFriend)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = p.primaryText, modifier = Modifier.size(18.dp))
                            Text(t("createLink"), color = p.primaryText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = onJoinCodeChange,
                            placeholder = { Text("A7K9P2", color = p.muted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = onJoinCode,
                            colors = ButtonDefaults.buttonColors(containerColor = p.surfaceAlt, contentColor = p.text),
                            border = BorderStroke(1.dp, p.border),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text(t("join"), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                "bot" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("vsBot"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                BotDifficulty.EASY to t("easy"),
                                BotDifficulty.MEDIUM to t("medium"),
                                BotDifficulty.HARD to t("hard")
                            ).forEach { (diff, lbl) ->
                                val on = botDifficulty == diff
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (on) p.accentSoft else p.surfaceAlt)
                                        .border(1.dp, if (on) p.primarySolid else p.border, RoundedCornerShape(9.dp))
                                        .clickable { onBotDifficultyChange(diff) }
                                        .padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(lbl, color = if (on) p.accentText else p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(p.primaryGrad))
                            .clickable(onClick = onStartBot)
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = p.primaryText, modifier = Modifier.size(18.dp))
                            Text(t("startBot"), color = p.primaryText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchScreen(
    p: SkyPalette,
    t: (String) -> String,
    isNight: Boolean,
    hasActiveMatch: Boolean,
    activeGameType: String,
    playMode: String,
    onlineRoom: OnlineRoomSnapshot?,
    botDifficulty: BotDifficulty,
    user: UserProfile?,
    orientation: PlayerColor,
    activeTurn: PlayerColor,
    myColor: PlayerColor,
    canInteract: Boolean,
    activeStatus: String,
    botThinking: Boolean,
    statusMessage: String?,
    currentShashkaBoard: Array<Array<Char?>>?,
    currentChessBoard: Array<Array<Char?>>,
    currentChessInCheck: Boolean,
    effectiveSelected: String?,
    legalTargets: Map<String, Boolean>,
    mandatorySources: Set<String>,
    onSquareTap: (String) -> Unit,
    onOpenMoves: () -> Unit,
    onFlip: () -> Unit,
    onOfferDraw: () -> Unit,
    onRespondDraw: (Boolean) -> Unit,
    onResign: () -> Unit,
    onRematch: () -> Unit,
    onCopyInvite: () -> Unit,
    onStartQuickBot: () -> Unit,
    onGoHome: () -> Unit
) {
    if (!hasActiveMatch) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.accentSoft)
                    .border(1.5.dp, p.primarySolid.copy(alpha = 0.4f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.GridView, contentDescription = null, tint = p.primarySolid, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(t("noActiveMatch"), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(t("noActiveMatchDesc"), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(p.primaryGrad))
                    .clickable(onClick = onGoHome)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t("tabHome"), color = p.primaryText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onStartQuickBot,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, p.border)
            ) {
                Icon(Icons.Default.SmartToy, contentDescription = null, tint = p.primarySolid, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("quickBot"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    val topName = when {
        playMode == "online" && onlineRoom != null -> {
            val seat = if (orientation == PlayerColor.W) onlineRoom.black else onlineRoom.white
            seat?.username ?: t("waitingFriend")
        }
        else -> "${if (activeGameType == "chess") "GrandBot" else "DamkaBot"} (${botDifficulty.name.lowercase()})"
    }
    val topRating = when {
        playMode == "online" && onlineRoom != null -> {
            val seat = if (orientation == PlayerColor.W) onlineRoom.black else onlineRoom.white
            seat?.rating ?: 1200
        }
        else -> when (botDifficulty) {
            BotDifficulty.EASY -> 950
            BotDifficulty.MEDIUM -> 1400
            BotDifficulty.HARD -> 1850
        }
    }
    val bottomName = user?.username ?: t("guest")
    val bottomRating = if (activeGameType == "chess") user?.eloChess ?: 1200 else user?.eloShashka ?: 1200

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            PlayerBarCard(
                p = p,
                name = topName,
                elo = topRating,
                clockText = if (playMode == "online" && onlineRoom != null) {
                    formatClock(if (orientation == PlayerColor.W) onlineRoom.blackTimeMs else onlineRoom.whiteTimeMs)
                } else "05:00",
                isActive = activeStatus == "active" && activeTurn != orientation
            )

            val bannerText = when {
                activeStatus == "white_wins" -> t("whiteWins")
                activeStatus == "black_wins" -> t("blackWins")
                activeStatus == "draw" -> t("draw")
                botThinking -> t("botThinking")
                activeGameType == "shashka" && mandatorySources.isNotEmpty() -> {
                    val hasChain = (playMode == "online" && onlineRoom?.shashkaChain != null)
                    if (hasChain) t("multiJump") else t("mustCapture")
                }
                statusMessage != null -> statusMessage
                else -> if (activeTurn == myColor) t("yourTurn") else t("oppTurn")
            }
            Text(
                text = bannerText,
                color = p.primarySolid,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Natural Walnut & Cream Maple Board — strictly 1:1 square, zero bottom clipping!
        MarbleBoard(
            gameType = activeGameType,
            orientation = orientation,
            turn = activeTurn,
            canInteract = canInteract,
            shashkaBoard = currentShashkaBoard,
            chessBoard = currentChessBoard,
            chessInCheck = currentChessInCheck,
            selectedSquare = effectiveSelected,
            legalTargets = legalTargets,
            mandatorySources = mandatorySources,
            lastMove = null,
            isNight = isNight,
            onSquareTap = onSquareTap
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlayerBarCard(
                p = p,
                name = bottomName,
                elo = bottomRating,
                clockText = if (playMode == "online" && onlineRoom != null) {
                    formatClock(if (orientation == PlayerColor.W) onlineRoom.whiteTimeMs else onlineRoom.blackTimeMs)
                } else "05:00",
                isActive = activeStatus == "active" && activeTurn == orientation
            )

            if (playMode == "online" && onlineRoom?.mode == "friend" && onlineRoom.status == "waiting") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.accentSoft)
                        .border(1.dp, p.primarySolid, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${t("joinCode")}: ${onlineRoom.code}",
                        color = p.accentText,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                    TextButton(onClick = onCopyInvite) {
                        Text(t("inviteFriend"), color = p.primarySolid, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (playMode == "online" && onlineRoom?.drawOfferBy != null && onlineRoom.drawOfferBy != myColor) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRespondDraw(true) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                    ) { Text(t("accept"), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    OutlinedButton(onClick = { onRespondDraw(false) }, modifier = Modifier.weight(1f)) {
                        Text(t("decline"), color = p.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenMoves) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = p.primarySolid, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("moves"), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onFlip) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("flip"), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (playMode == "online" && onlineRoom != null && activeStatus == "active") {
                    TextButton(onClick = onOfferDraw) {
                        Text(t("offerDraw"), color = p.primarySolid, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onResign) {
                        Text(t("resign"), color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = onRematch) {
                        Text(t("rematch"), color = p.primarySolid, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingScreen(
    p: SkyPalette,
    t: (String) -> String,
    rankingGame: String,
    onSelectGame: (String) -> Unit,
    leaderboard: List<UserProfile>,
    loading: Boolean,
    error: Boolean,
    onRetry: () -> Unit,
    onPlayRanked: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(t("tabRanking"), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            IconButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = t("retry"), tint = p.primarySolid)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.surfaceAlt)
                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("shashka" to t("shashka"), "chess" to t("chess")).forEach { (id, lbl) ->
                val on = rankingGame == id
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (on) p.surface else Color.Transparent)
                        .clickable { onSelectGame(id) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = if (on) p.primarySolid else p.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        when {
            loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.primarySolid)
                }
            }
            error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.surface)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(t("leaderboardEmpty"), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = p.primarySolid, contentColor = p.primaryText)
                    ) { Text(t("retry"), fontWeight = FontWeight.Bold) }
                }
            }
            leaderboard.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.surface)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = p.primarySolid, modifier = Modifier.size(36.dp))
                    Text(t("leaderboardEmpty"), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(p.primaryGrad))
                            .clickable(onClick = onPlayRanked)
                            .padding(horizontal = 20.dp, vertical = 11.dp)
                    ) {
                        Text(t("playOnlineNow"), color = p.primaryText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(leaderboard) { idx, player ->
                        val rankColor = when (idx) {
                            0 -> Color(0xFFF59E0B)
                            1 -> Color(0xFF94A3B8)
                            2 -> Color(0xFFB45309)
                            else -> p.primarySolid
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.surface)
                                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("#${idx + 1}", color = rankColor, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                Column {
                                    Text(player.username, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("${t("wins")}: ${player.wins} / ${player.gamesPlayed}", color = p.muted, fontSize = 11.sp)
                                }
                            }
                            Text(
                                text = "${if (rankingGame == "chess") player.eloChess else player.eloShashka}",
                                color = p.primarySolid,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    p: SkyPalette,
    t: (String) -> String,
    user: UserProfile?,
    isNight: Boolean,
    onToggleNight: () -> Unit,
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    locale: AppLocale,
    onSelectLocale: (AppLocale) -> Unit,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit
) {
    val games = user?.gamesPlayed ?: 0
    val wins = user?.wins ?: 0
    val winPct = if (games > 0) "${(wins * 100) / games}%" else "0%"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Player Identity Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(p.primaryGrad)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (user?.username ?: "G").take(1).uppercase(),
                        color = p.primaryText,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp
                    )
                }
                Column {
                    Text(user?.username ?: t("guest"), color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(
                        text = if (user?.isGuest != false) t("guest") else t("ranked"),
                        color = p.accentText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }
            if (user?.isGuest == false) {
                TextButton(onClick = onSignOut) {
                    Text(t("signOut"), color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Compact 2x2 Stats Grid (correct Win Rate subtitle!)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPillCard(p, t("shashka"), "${user?.eloShashka ?: 1200}", "ELO", Modifier.weight(1f))
                StatPillCard(p, t("chess"), "${user?.eloChess ?: 1200}", "ELO", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPillCard(p, t("games"), "$games", "${t("wins")}: $wins", Modifier.weight(1f))
                StatPillCard(p, t("winRate"), winPct, "$wins / $games", Modifier.weight(1f))
            }
        }

        // Compact Guest Account Upgrade Banner
        if (user?.isGuest != false) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.accentSoft)
                    .border(1.2.dp, p.primarySolid, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenAuth)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(t("saveRating"), color = p.accentText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(t("syncHint"), color = p.accentText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(p.primaryGrad))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(t("signIn"), color = p.primaryText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Compact Preferences Card — all 4 language buttons fit cleanly above bottom nav!
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t("appearance"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.surfaceAlt)
                        .border(1.dp, p.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleNight)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = null,
                        tint = p.primarySolid,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(if (isNight) t("nightMode") else t("dayMode"), color = p.primarySolid, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = p.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t("soundHaptics"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Switch(
                    checked = soundEnabled,
                    onCheckedChange = { onToggleSound() },
                    colors = SwitchDefaults.colors(checkedThumbColor = p.primaryText, checkedTrackColor = p.primarySolid)
                )
            }

            HorizontalDivider(color = p.border)

            Text(t("language"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppLocale.entries.forEach { loc ->
                    val on = locale == loc
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) p.accentSoft else p.surfaceAlt)
                            .border(1.dp, if (on) p.primarySolid else p.border, RoundedCornerShape(9.dp))
                            .clickable { onSelectLocale(loc) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = loc.nativeName,
                            color = if (on) p.accentText else p.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPillCard(
    p: SkyPalette,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(title, color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = p.primarySolid, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
        Text(subtitle, color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GameVariantCard(
    p: SkyPalette,
    title: String,
    badge: String,
    elo: String,
    isShashka: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) p.primarySolid else p.border,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) p.accentSoft else p.surfaceAlt)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badge,
                    color = if (selected) p.accentText else p.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // Custom Vector Emblem (Natural Walnut Shashka Disc vs Staunton Chess Piece)
            Canvas(modifier = Modifier.size(28.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.44f
                if (isShashka) {
                    drawCircle(color = Color(0xFF7D5236), radius = r, center = c)
                    drawCircle(color = Color(0xFFD9A441), radius = r * 0.72f, center = c, style = Stroke(width = 1.6f))
                    val crown = Path().apply {
                        moveTo(c.x - r * 0.38f, c.y + r * 0.28f)
                        lineTo(c.x - r * 0.44f, c.y - r * 0.18f)
                        lineTo(c.x - r * 0.15f, c.y + r * 0.04f)
                        lineTo(c.x, c.y - r * 0.36f)
                        lineTo(c.x + r * 0.15f, c.y + r * 0.04f)
                        lineTo(c.x + r * 0.44f, c.y - r * 0.18f)
                        lineTo(c.x + r * 0.38f, c.y + r * 0.28f)
                        close()
                    }
                    drawPath(crown, color = Color(0xFFF3C860))
                } else {
                    val w = size.width
                    val h = size.height
                    val knight = Path().apply {
                        moveTo(w * 0.25f, h * 0.85f)
                        lineTo(w * 0.78f, h * 0.85f)
                        cubicTo(w * 0.82f, h * 0.48f, w * 0.68f, h * 0.22f, w * 0.48f, h * 0.14f)
                        lineTo(w * 0.36f, h * 0.22f)
                        lineTo(w * 0.18f, h * 0.38f)
                        lineTo(w * 0.28f, h * 0.48f)
                        lineTo(w * 0.48f, h * 0.45f)
                        cubicTo(w * 0.50f, h * 0.58f, w * 0.34f, h * 0.66f, w * 0.25f, h * 0.85f)
                        close()
                    }
                    drawPath(knight, color = if (selected) p.primarySolid else p.muted)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = p.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2
            )
            Text(
                text = elo,
                color = p.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun PlayerBarCard(
    p: SkyPalette,
    name: String,
    elo: Int,
    clockText: String,
    isActive: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface)
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) p.primarySolid else p.border,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Brush.linearGradient(p.primaryGrad) else Brush.linearGradient(listOf(p.surfaceAlt, p.surfaceAlt))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    color = if (isActive) p.primaryText else p.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }
            Column {
                Text(name, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("$elo ELO", color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(if (isActive) p.primarySolid else p.surfaceAlt)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = clockText,
                color = if (isActive) p.primaryText else p.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
