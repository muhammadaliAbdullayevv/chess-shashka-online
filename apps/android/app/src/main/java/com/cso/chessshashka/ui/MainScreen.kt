package com.cso.chessshashka.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.cso.chessshashka.net.EmoteEvent
import com.cso.chessshashka.net.OnlineClient
import com.cso.chessshashka.net.OnlineRoomSnapshot
import com.cso.chessshashka.net.UserProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppScreen { HOME, MATCHMAKING, ARENA, RANKING, PROFILE }

private data class ClubPalette(
    val bgBase: Color,
    val bgGlow: Color,
    val checkDark: Color,
    val checkLight: Color,
    val watermark: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val emeraldTop: Color,
    val emerald: Color,
    val emeraldLip: Color,
    val emeraldSoft: Color,
    val emeraldText: Color,
    val indigoTop: Color,
    val indigo: Color,
    val indigoLip: Color,
    val amberTop: Color,
    val amber: Color,
    val amberText: Color,
    val amberSoft: Color,
    val dockBg: Color
)

private val NightClub = ClubPalette(
    bgBase = Color(0xFF141816),
    bgGlow = Color(0x451D5C3E),
    checkDark = Color(0x07FFFFFF),
    checkLight = Color(0x02FFFFFF),
    watermark = Color(0x0CEBDCBE),
    surface = Color(0xEB222925),
    surfaceAlt = Color(0xFF2C3530),
    border = Color(0xFF3C4942),
    text = Color(0xFFF5F2EB),
    muted = Color(0xFFB5C4BA),
    emeraldTop = Color(0xFF22A06B),
    emerald = Color(0xFF167A50),
    emeraldLip = Color(0xFF0E5336),
    emeraldSoft = Color(0x2834D399),
    emeraldText = Color(0xFF6EE7B7),
    indigoTop = Color(0xFF3B82F6),
    indigo = Color(0xFF1D4ED8),
    indigoLip = Color(0xFF1E3A8A),
    amberTop = Color(0xFFE5A93B),
    amber = Color(0xFFC2821B),
    amberText = Color(0xFF1F1302),
    amberSoft = Color(0x26E5A93B),
    dockBg = Color(0xF21C221F)
)

private val DayClub = ClubPalette(
    bgBase = Color(0xFFECE5D8),
    bgGlow = Color(0xB8FFFDF8),
    checkDark = Color(0x0B6E482A),
    checkLight = Color(0x1EFFFFFF),
    watermark = Color(0x0B5C3A21),
    surface = Color(0xF2FFFCF6),
    surfaceAlt = Color(0xFFEFE6D7),
    border = Color(0xFFD6C7B2),
    text = Color(0xFF1F1812),
    muted = Color(0xFF635345),
    emeraldTop = Color(0xFF22A06B),
    emerald = Color(0xFF167A50),
    emeraldLip = Color(0xFF0E5336),
    emeraldSoft = Color(0xFFE1F2EA),
    emeraldText = Color(0xFF146643),
    indigoTop = Color(0xFF3B82F6),
    indigo = Color(0xFF1D4ED8),
    indigoLip = Color(0xFF1E3A8A),
    amberTop = Color(0xFFE5A93B),
    amber = Color(0xFFC2821B),
    amberText = Color(0xFF1F1302),
    amberSoft = Color(0xFFF8ECD4),
    dockBg = Color(0xF5FFFCF6)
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

    var isNight by remember { mutableStateOf(prefs.getBoolean("is_night", true)) }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound_enabled", true)) }
    var emotesMuted by remember { mutableStateOf(prefs.getBoolean("emotes_muted", false)) }
    var breakReminders by remember { mutableStateOf(prefs.getBoolean("break_reminders", false)) }
    var showBreakDialog by remember { mutableStateOf(false) }

    var activeScreen by remember {
        mutableStateOf(if (!initialJoinCode.isNullOrBlank()) AppScreen.ARENA else AppScreen.HOME)
    }
    var locale by remember {
        val saved = prefs.getString("locale", AppLocale.UZ_LATN.code)
        mutableStateOf(AppLocale.entries.firstOrNull { it.code == saved } ?: AppLocale.UZ_LATN)
    }

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !isNight
        controller.isAppearanceLightNavigationBars = !isNight
    }

    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var user by remember { mutableStateOf<UserProfile?>(null) }

    var selectedGame by remember { mutableStateOf("shashka") }
    var selectedTc by remember { mutableStateOf("3+2") } // 3+2, 5+0, 10+0
    var playMode by remember { mutableStateOf("bot") }
    var botDifficulty by remember { mutableStateOf(BotDifficulty.MEDIUM) }
    var flipped by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var searchElapsedSec by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Local Bot states + Undo stack
    var localShashka by remember { mutableStateOf(ShashkaEngine.initialState()) }
    var localChess by remember { mutableStateOf(ChessEngine.initialState()) }
    var shashkaUndoStack by remember { mutableStateOf<List<ShashkaState>>(emptyList()) }
    var chessUndoStack by remember { mutableStateOf<List<ChessState>>(emptyList()) }
    var botThinking by remember { mutableStateOf(false) }

    // Online room state & emotes
    var onlineRoom by remember { mutableStateOf<OnlineRoomSnapshot?>(null) }
    var selectedSquare by remember { mutableStateOf<String?>(null) }
    var joinCodeInput by remember { mutableStateOf(initialJoinCode.orEmpty()) }
    var activeEmote by remember { mutableStateOf<EmoteEvent?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Modals
    var showMovesDialog by remember { mutableStateOf(false) }
    var showEmotesDialog by remember { mutableStateOf(false) }
    var showResignConfirm by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }

    // Ranking state
    var rankingGame by remember { mutableStateOf("shashka") }
    var leaderboard by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var loadingLeaderboard by remember { mutableStateOf(false) }
    var leaderboardError by remember { mutableStateOf(false) }

    val p = if (isNight) NightClub else DayClub
    fun t(key: String) = Strings.get(locale, key)

    fun formatEmoteLabel(raw: String): String = when (raw) {
        "nice_move" -> t("emote_nice_move")
        "good_luck" -> t("emote_good_luck")
        "well_played" -> t("emote_well_played")
        "thanks" -> t("emote_thanks")
        else -> raw
    }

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
        shashkaUndoStack = emptyList()
        chessUndoStack = emptyList()
        statusMessage = null
        activeScreen = AppScreen.ARENA
    }

    fun undoBotMove() {
        if (playMode != "bot" || botThinking) return
        if (selectedGame == "shashka" && shashkaUndoStack.isNotEmpty()) {
            localShashka = shashkaUndoStack.last()
            shashkaUndoStack = shashkaUndoStack.dropLast(1)
            selectedSquare = null
        } else if (selectedGame == "chess" && chessUndoStack.isNotEmpty()) {
            localChess = chessUndoStack.last()
            chessUndoStack = chessUndoStack.dropLast(1)
            selectedSquare = null
        }
    }

    fun refreshLeaderboard() {
        scope.launch {
            loadingLeaderboard = true
            leaderboardError = false
            val res = runCatching { client.fetchLeaderboard(serverUrl, rankingGame) }
            if (res.isSuccess) leaderboard = res.getOrDefault(emptyList())
            else leaderboardError = true
            loadingLeaderboard = false
        }
    }

    // Live clock & matchmaking timer ticker
    LaunchedEffect(activeScreen, searching) {
        if (searching) searchElapsedSec = 0
        while (activeScreen == AppScreen.ARENA || searching) {
            delay(500)
            nowMs = System.currentTimeMillis()
        }
    }
    LaunchedEffect(searching) {
        while (searching) {
            delay(1000)
            searchElapsedSec += 1
        }
    }

    // Optional 30-min Break / Prayer reminder (OFF by default)
    LaunchedEffect(breakReminders) {
        if (!breakReminders) return@LaunchedEffect
        while (breakReminders) {
            delay(30 * 60 * 1000L)
            showBreakDialog = true
        }
    }

    // Auto-dismiss incoming emote banner
    LaunchedEffect(activeEmote) {
        if (activeEmote != null) {
            delay(2800)
            activeEmote = null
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
                onQueue = { isSearching ->
                    scope.launch {
                        searching = isSearching
                        if (isSearching) activeScreen = AppScreen.MATCHMAKING
                    }
                },
                onRoom = { snap ->
                    scope.launch {
                        searching = false
                        onlineRoom = snap
                        playMode = "online"
                        flipped = false
                        selectedGame = snap.gameType
                        selectedSquare = null
                        statusMessage = null
                        activeScreen = AppScreen.ARENA
                    }
                },
                onEmote = { ev ->
                    scope.launch {
                        if (!emotesMuted) activeEmote = ev
                    }
                },
                onError = { code ->
                    scope.launch {
                        statusMessage = code
                        if (code == "RANKED_REQUIRES_LOGIN") showAuthDialog = true
                    }
                }
            )
            if (!initialJoinCode.isNullOrBlank()) {
                client.joinRoom(initialJoinCode)
            }
        }
    }

    LaunchedEffect(activeScreen, rankingGame) {
        if (activeScreen == AppScreen.RANKING) {
            refreshLeaderboard()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            client.disconnect()
            toneGen?.release()
        }
    }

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

    val canInteract = activeStatus == "active" && activeTurn == myColor && !botThinking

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
                if (localShashka.chainSquare == null) {
                    shashkaUndoStack = (shashkaUndoStack + localShashka).takeLast(20)
                }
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
                chessUndoStack = (chessUndoStack + localChess).takeLast(20)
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
            background = p.bgBase,
            surface = p.surface,
            primary = p.emeraldTop,
            onBackground = p.text,
            onSurface = p.text
        ) else lightColorScheme(
            background = p.bgBase,
            surface = p.surface,
            primary = p.emerald,
            onBackground = p.text,
            onSurface = p.text
        )
    ) {
        Box(modifier = Modifier.fillMaxSize().background(p.bgBase)) {
            // Softened Chess & Checkers Background with Vignette
            ChessCheckersBackdrop(p = p, isNight = isNight)

            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    if (activeScreen == AppScreen.HOME || activeScreen == AppScreen.RANKING || activeScreen == AppScreen.PROFILE) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(14.dp, RoundedCornerShape(20.dp))
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(p.dockBg)
                                    .border(1.2.dp, p.border, RoundedCornerShape(20.dp))
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    Triple(AppScreen.HOME, t("tabHome"), Icons.Default.Home),
                                    Triple(AppScreen.RANKING, t("tabRanking"), Icons.Default.Leaderboard),
                                    Triple(AppScreen.PROFILE, t("tabProfile"), Icons.Default.Person)
                                ).forEach { (scr, label, icon) ->
                                    val selected = activeScreen == scr
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) p.emeraldTop else Color.Transparent)
                                            .clickable { activeScreen = scr }
                                            .padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = if (selected) Color.White else p.muted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = label,
                                            color = if (selected) Color.White else p.muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                AnimatedContent(
                    targetState = activeScreen,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 28 })
                            .togetherWith(fadeOut(tween(140)))
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .statusBarsPadding(),
                    label = "screenTransition"
                ) { screen ->
                    when (screen) {
                        AppScreen.HOME -> HomeScreenV3(
                            p = p,
                            t = ::t,
                            isNight = isNight,
                            onToggleTheme = {
                                isNight = !isNight
                                prefs.edit().putBoolean("is_night", isNight).apply()
                            },
                            user = user,
                            selectedGame = selectedGame,
                            onSelectGame = { selectedGame = it },
                            selectedTc = selectedTc,
                            onSelectTc = { selectedTc = it },
                            onPlayOnline = {
                                client.joinQueue(selectedGame, selectedTc, user?.isGuest == false)
                            },
                            onCreateFriend = { client.createFriendRoom(selectedGame, selectedTc) },
                            joinCodeInput = joinCodeInput,
                            onJoinCodeChange = { joinCodeInput = it.uppercase() },
                            onJoinCode = { if (joinCodeInput.isNotBlank()) client.joinRoom(joinCodeInput) },
                            botDifficulty = botDifficulty,
                            onBotDifficultyChange = { botDifficulty = it },
                            onStartBot = ::startLocalBotMatch
                        )

                        AppScreen.MATCHMAKING -> MatchmakingScreenV3(
                            p = p,
                            t = ::t,
                            selectedGame = selectedGame,
                            user = user,
                            elapsedSec = searchElapsedSec,
                            onCancel = {
                                client.leaveQueue()
                                searching = false
                                activeScreen = AppScreen.HOME
                            }
                        )

                        AppScreen.ARENA -> ArenaScreenV3(
                            p = p,
                            t = ::t,
                            isNight = isNight,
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
                            nowMs = nowMs,
                            activeEmote = activeEmote,
                            formatEmote = ::formatEmoteLabel,
                            canUndo = playMode == "bot" && !botThinking &&
                                ((activeGameType == "shashka" && shashkaUndoStack.isNotEmpty()) ||
                                    (activeGameType == "chess" && chessUndoStack.isNotEmpty())),
                            currentShashkaBoard = currentShashkaBoard,
                            currentChessBoard = currentChessBoard,
                            currentChessInCheck = currentChessInCheck,
                            effectiveSelected = effectiveSelected,
                            legalTargets = legalTargets,
                            mandatorySources = mandatorySources,
                            onSquareTap = ::onSquareTap,
                            onOpenMoves = { showMovesDialog = true },
                            onUndo = ::undoBotMove,
                            onFlip = { flipped = !flipped },
                            onOpenChat = { showEmotesDialog = true },
                            onOfferDraw = { onlineRoom?.let { client.offerDraw(it.roomId) } },
                            onRespondDraw = { accept -> onlineRoom?.let { client.respondDraw(it.roomId, accept) } },
                            onRequestResign = { showResignConfirm = true },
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
                            onGoHome = { activeScreen = AppScreen.HOME }
                        )

                        AppScreen.RANKING -> RankingScreenV3(
                            p = p,
                            t = ::t,
                            currentUserId = user?.id,
                            rankingGame = rankingGame,
                            onSelectGame = { rankingGame = it },
                            leaderboard = leaderboard,
                            loading = loadingLeaderboard,
                            error = leaderboardError,
                            onRetry = ::refreshLeaderboard,
                            onPlayOnline = {
                                selectedGame = rankingGame
                                client.joinQueue(rankingGame, selectedTc, user?.isGuest == false)
                            }
                        )

                        AppScreen.PROFILE -> ProfileScreenV3(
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
                            breakReminders = breakReminders,
                            onToggleBreakReminders = {
                                breakReminders = !breakReminders
                                prefs.edit().putBoolean("break_reminders", breakReminders).apply()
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
    }

    if (showMovesDialog) {
        AlertDialog(
            onDismissRequest = { showMovesDialog = false },
            containerColor = p.surface,
            title = { Text(t("moves"), color = p.text, fontWeight = FontWeight.ExtraBold) },
            text = {
                if (activeMoves.isEmpty()) {
                    Text(t("noMoves"), color = p.muted, fontSize = 13.sp)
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
                    Text("OK", color = p.emeraldText, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showEmotesDialog) {
        AlertDialog(
            onDismissRequest = { showEmotesDialog = false },
            containerColor = p.surface,
            title = { Text(t("chat"), color = p.text, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        listOf("😎", "👏", "🤝", "😮", "🤔").forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 26.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onlineRoom?.let { client.sendEmote(it.roomId, emoji) }
                                        activeEmote = EmoteEvent(myColor, emoji)
                                        showEmotesDialog = false
                                    }
                                    .padding(6.dp)
                            )
                        }
                    }
                    listOf("nice_move", "good_luck", "well_played", "thanks").chunked(2).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(p.surfaceAlt)
                                        .border(1.dp, p.border, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onlineRoom?.let { client.sendEmote(it.roomId, key) }
                                            activeEmote = EmoteEvent(myColor, key)
                                            showEmotesDialog = false
                                        }
                                        .padding(vertical = 9.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(formatEmoteLabel(key), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("muteEmotes"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = emotesMuted,
                            onCheckedChange = {
                                emotesMuted = it
                                prefs.edit().putBoolean("emotes_muted", it).apply()
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.emeraldTop)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEmotesDialog = false }) { Text("OK", color = p.emeraldText, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showResignConfirm) {
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            containerColor = p.surface,
            title = { Text(t("resignConfirmTitle"), color = p.text, fontWeight = FontWeight.ExtraBold) },
            text = { Text(t("resignConfirmBody"), color = p.muted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showResignConfirm = false
                        if (playMode == "online" && onlineRoom != null) {
                            client.resign(onlineRoom!!.roomId)
                        } else {
                            if (activeGameType == "shashka") localShashka = localShashka.copy(status = "black_wins")
                            else localChess = localChess.copy(status = "black_wins")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White)
                ) { Text(t("yesResign"), fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = {
                Button(
                    onClick = { showResignConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White)
                ) { Text(t("keepPlaying"), fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showBreakDialog) {
        AlertDialog(
            onDismissRequest = { showBreakDialog = false },
            containerColor = p.surface,
            title = { Text(t("breakDialogTitle"), color = p.text, fontWeight = FontWeight.ExtraBold) },
            text = { Text(t("breakDialogBody"), color = p.muted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = { showBreakDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White)
                ) { Text("OK", fontWeight = FontWeight.Bold) }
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
            title = { Text(if (isRegister) t("register") else t("logIn"), color = p.text, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surfaceAlt).padding(4.dp)
                    ) {
                        listOf(true to t("register"), false to t("logIn")).forEach { (reg, lbl) ->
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
                                Text(lbl, color = if (on) p.emeraldText else p.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                    if (authErr != null) Text(authErr!!, color = Color(0xFFEF4444), fontSize = 12.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White)
                ) { Text(if (isRegister) t("register") else t("logIn"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAuthDialog = false }) { Text(t("decline"), color = p.muted) }
            }
        )
    }
}

@Composable
private fun ChessCheckersBackdrop(p: ClubPalette, isNight: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cell = size.width / 8f
        val rows = (size.height / cell).toInt() + 1
        for (r in 0..rows) {
            for (c in 0..7) {
                val isDark = (r + c) % 2 == 1
                drawRect(
                    color = if (isDark) p.checkDark else p.checkLight,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
        // Subtle radial spotlight & vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(p.bgGlow, Color.Transparent, if (isNight) Color(0x880B0E0C) else Color(0x33B8A992)),
                center = Offset(size.width * 0.5f, size.height * 0.22f),
                radius = size.maxDimension * 0.78f
            )
        )
        // Faint Chess King watermark (top right)
        val kx = size.width * 0.76f
        val ky = size.height * 0.14f
        drawRect(color = p.watermark, topLeft = Offset(kx + 18f, ky), size = Size(12f, 36f))
        drawRect(color = p.watermark, topLeft = Offset(kx + 6f, ky + 12f), size = Size(36f, 12f))
        val kingBody = Path().apply {
            moveTo(kx - 14f, ky + 48f)
            cubicTo(kx - 14f, ky + 24f, kx + 10f, ky + 20f, kx + 24f, ky + 34f)
            cubicTo(kx + 38f, ky + 20f, kx + 62f, ky + 24f, kx + 62f, ky + 48f)
            lineTo(kx + 54f, ky + 112f)
            lineTo(kx - 6f, ky + 112f)
            close()
        }
        drawPath(kingBody, color = p.watermark)

        // Faint stacked Checkers discs watermark (bottom left)
        drawCircle(color = p.watermark, radius = 92f, center = Offset(size.width * 0.14f, size.height * 0.74f))
        drawCircle(color = p.watermark, radius = 78f, center = Offset(size.width * 0.24f, size.height * 0.68f))
    }
}

@Composable
private fun HomeScreenV3(
    p: ClubPalette,
    t: (String) -> String,
    isNight: Boolean,
    onToggleTheme: () -> Unit,
    user: UserProfile?,
    selectedGame: String,
    onSelectGame: (String) -> Unit,
    selectedTc: String,
    onSelectTc: (String) -> Unit,
    onPlayOnline: () -> Unit,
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Banner ONLY on Home (No Guest greeting, clean non-wrapping title!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(p.emeraldTop, p.emerald))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("♞", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t("appName"),
                        color = p.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = t("arenaSubtitle"),
                        color = p.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(p.amberSoft)
                        .border(1.dp, p.amber, RoundedCornerShape(11.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "♛ ${if (selectedGame == "chess") user?.eloChess ?: 1200 else user?.eloShashka ?: 1200}",
                        color = if (isNight) p.amberTop else p.amber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(p.surfaceAlt)
                        .border(1.dp, p.border, RoundedCornerShape(11.dp))
                        .clickable(onClick = onToggleTheme),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = t("appearance"),
                        tint = p.emeraldTop,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Equal-height Game Switcher Cards with Active Pill & Emerald Border
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GameHeroCardV3(
                p = p,
                title = t("shashka"),
                subtitle = t("shashkaSub"),
                badge = "8×8",
                activeLabel = t("activeBadge"),
                isShashka = true,
                selected = selectedGame == "shashka",
                onClick = { onSelectGame("shashka") },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            GameHeroCardV3(
                p = p,
                title = t("chess"),
                subtitle = t("chessSub"),
                badge = "FIDE",
                activeLabel = t("activeBadge"),
                isShashka = false,
                selected = selectedGame == "chess",
                onClick = { onSelectGame("chess") },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Primary Emerald Tactile Play Online Card + Optional Time Control
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(15.dp))
                    .clip(RoundedCornerShape(15.dp))
                    .background(p.emeraldLip)
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.verticalGradient(listOf(p.emeraldTop, p.emerald)))
                    .clickable(onClick = onPlayOnline)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(t("playOnline"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        Text(t("livePvpDesc"), color = Color(0xE6FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0x33FFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                    }
                }
            }

            // Optional compact Time Control chips for online play
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("3+2" to "3+2", "5+0" to "5 min", "10+0" to "10 min").forEach { (tcId, lbl) ->
                    val on = selectedTc == tcId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) p.emeraldSoft else p.surfaceAlt)
                            .border(1.dp, if (on) p.emeraldTop else p.border, RoundedCornerShape(10.dp))
                            .clickable { onSelectTc(tcId) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (on) p.emeraldText else p.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Play With Friend & Vs Bot AI Side-by-Side
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // With Friend (Indigo Tactile Card)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.indigoLip)
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(p.indigoTop, p.indigo)))
                    .clickable(onClick = onCreateFriend)
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("withFriend"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text(t("withFriendDesc"), color = Color(0xE0FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Vs Bot AI ("Offline • 3 Levels")
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.surface)
                    .border(1.2.dp, p.border, RoundedCornerShape(16.dp))
                    .clickable(onClick = onStartBot)
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(t("vsBotAi"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text(t("offline3Levels"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        BotDifficulty.EASY to t("easy"),
                        BotDifficulty.MEDIUM to t("medium"),
                        BotDifficulty.HARD to t("hard")
                    ).forEach { (diff, lbl) ->
                        val on = botDifficulty == diff
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (on) p.emeraldSoft else p.surfaceAlt)
                                .border(1.dp, if (on) p.emeraldTop else p.border, RoundedCornerShape(7.dp))
                                .clickable { onBotDifficultyChange(diff) }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (on) p.emeraldText else p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Interactive Room Code Input + Amber Join Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = joinCodeInput,
                onValueChange = onJoinCodeChange,
                placeholder = { Text("${t("enterRoomCode")}: A7K9P2", color = p.muted, fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(p.amberTop, p.amber)))
                    .clickable(onClick = onJoinCode)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(t("join"), color = p.amberText, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun MatchmakingScreenV3(
    p: ClubPalette,
    t: (String) -> String,
    selectedGame: String,
    user: UserProfile?,
    elapsedSec: Int,
    onCancel: () -> Unit
) {
    val inf = rememberInfiniteTransition(label = "mm")
    val pulseAlpha by inf.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulse"
    )
    val shimmerAlpha by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "shimmer"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(p.emeraldSoft)
                .border(1.dp, p.emeraldTop, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (selectedGame == "shashka") t("shashka").uppercase() else t("chess").uppercase(),
                color = p.emeraldText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(p.emeraldTop)
            )
            Text(
                text = "${t("matchingOpponent")}  0:%02d".format(elapsedSec),
                color = p.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.surface)
                .border(1.5.dp, p.border, RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(p.emeraldTop, p.emerald))),
                    contentAlignment = Alignment.Center
                ) {
                    Text((user?.username ?: "Y").take(1).uppercase(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                }
                Text(user?.username ?: "You", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${if (selectedGame == "chess") user?.eloChess ?: 1200 else user?.eloShashka ?: 1200} ELO",
                    color = p.emeraldText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(p.amberSoft)
                    .border(1.2.dp, p.amber, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("VS", color = p.amberTop, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }

            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .alpha(shimmerAlpha)
                        .clip(RoundedCornerShape(18.dp))
                        .background(p.surfaceAlt)
                        .border(2.dp, p.border, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("?", color = p.muted, fontSize = 24.sp, fontWeight = FontWeight.Black)
                }
                Text(t("searching"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("~1200", color = p.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(16.dp))
                .clickable(onClick = onCancel)
                .padding(horizontal = 28.dp, vertical = 13.dp)
        ) {
            Text(t("cancelSearch"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun ArenaScreenV3(
    p: ClubPalette,
    t: (String) -> String,
    isNight: Boolean,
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
    nowMs: Long,
    activeEmote: EmoteEvent?,
    formatEmote: (String) -> String,
    canUndo: Boolean,
    currentShashkaBoard: Array<Array<Char?>>?,
    currentChessBoard: Array<Array<Char?>>,
    currentChessInCheck: Boolean,
    effectiveSelected: String?,
    legalTargets: Map<String, Boolean>,
    mandatorySources: Set<String>,
    onSquareTap: (String) -> Unit,
    onOpenMoves: () -> Unit,
    onUndo: () -> Unit,
    onFlip: () -> Unit,
    onOpenChat: () -> Unit,
    onOfferDraw: () -> Unit,
    onRespondDraw: (Boolean) -> Unit,
    onRequestResign: () -> Unit,
    onRematch: () -> Unit,
    onCopyInvite: () -> Unit,
    onGoHome: () -> Unit
) {
    val topSeat = if (orientation == PlayerColor.W) onlineRoom?.black else onlineRoom?.white
    val bottomSeat = if (orientation == PlayerColor.W) onlineRoom?.white else onlineRoom?.black

    val topName = when {
        playMode == "online" && onlineRoom != null -> topSeat?.username ?: t("waitingFriend")
        else -> "${if (activeGameType == "chess") "GrandBot" else "DamkaBot"} (${botDifficulty.name.lowercase()})"
    }
    val topRating = when {
        playMode == "online" && onlineRoom != null -> topSeat?.rating ?: 1200
        else -> when (botDifficulty) {
            BotDifficulty.EASY -> 950
            BotDifficulty.MEDIUM -> 1400
            BotDifficulty.HARD -> 1850
        }
    }
    val bottomName = user?.username ?: "You"
    val bottomRating = if (activeGameType == "chess") user?.eloChess ?: 1200 else user?.eloShashka ?: 1200

    val topReconnectSec = topSeat?.reconnectDeadlineAt?.let { ((it - nowMs) / 1000).toInt().coerceAtLeast(0) }
    val myEloDelta = if (myColor == PlayerColor.W) onlineRoom?.eloDeltaWhite else onlineRoom?.eloDeltaBlack

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Opponent Bar (NO Top App Banner!)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            PlayerBarV3(
                p = p,
                name = topName,
                subtitle = if (topReconnectSec != null) "${t("reconnecting")} (${topReconnectSec}s)" else "$topRating ELO",
                clockText = if (playMode == "online" && onlineRoom != null) {
                    formatClock(if (orientation == PlayerColor.W) onlineRoom.blackTimeMs else onlineRoom.whiteTimeMs)
                } else "05:00",
                isActive = activeStatus == "active" && activeTurn != orientation,
                isWarning = topReconnectSec != null
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hint = when {
                    botThinking -> t("botThinking")
                    activeGameType == "shashka" && mandatorySources.isNotEmpty() -> {
                        if (playMode == "online" && onlineRoom?.shashkaChain != null) t("multiJump") else t("mustCapture")
                    }
                    statusMessage != null -> statusMessage
                    activeStatus == "active" -> if (activeTurn == myColor) t("yourTurn") else t("oppTurn")
                    else -> t("matchEnded")
                }
                Text(hint, color = p.emeraldText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)

                if (activeEmote != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.surface)
                            .border(1.dp, p.emeraldTop, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(formatEmote(activeEmote.emote), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Expanded ~full-width 1:1 Board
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

        // Bottom Self Card + Banners + In-Game Dock
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlayerBarV3(
                p = p,
                name = bottomName,
                subtitle = "$bottomRating ELO",
                clockText = if (playMode == "online" && onlineRoom != null) {
                    formatClock(if (orientation == PlayerColor.W) onlineRoom.whiteTimeMs else onlineRoom.blackTimeMs)
                } else "05:00",
                isActive = activeStatus == "active" && activeTurn == orientation,
                isWarning = false
            )

            if (playMode == "online" && onlineRoom?.mode == "friend" && onlineRoom.status == "waiting") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.emeraldSoft)
                        .border(1.dp, p.emeraldTop, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${t("shareCode")}: ${onlineRoom.code}", color = p.emeraldText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    TextButton(onClick = onCopyInvite) {
                        Text(t("inviteFriend"), color = p.emeraldText, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }

            if (playMode == "online" && onlineRoom?.drawOfferBy != null && onlineRoom.drawOfferBy != myColor && activeStatus == "active") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRespondDraw(true) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White)
                    ) { Text(t("accept"), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    OutlinedButton(onClick = { onRespondDraw(false) }, modifier = Modifier.weight(1f)) {
                        Text(t("decline"), color = p.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (activeStatus != "active" && activeStatus != "waiting") {
                val won = (activeStatus == "white_wins" && myColor == PlayerColor.W) ||
                    (activeStatus == "black_wins" && myColor == PlayerColor.B)
                val headline = when {
                    activeStatus == "draw" -> t("draw")
                    won -> t("victory")
                    else -> t("matchEnded")
                }
                val deltaText = myEloDelta?.let { if (it >= 0) "  +$it ELO" else "  $it ELO" }.orEmpty()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.surface)
                        .border(1.5.dp, if (won) p.emeraldTop else p.border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("$headline$deltaText", color = if (won) p.emeraldText else p.text, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onRematch,
                            colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text(t("rematch"), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = onGoHome,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(t("home"), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // Bottom In-Game Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.dockBg)
                    .border(1.2.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DockActionChip(p, t("moves"), Icons.AutoMirrored.Filled.List, Modifier.weight(1f), onOpenMoves)
                if (playMode == "bot") {
                    DockActionChip(p, t("undo"), Icons.Default.Undo, Modifier.weight(1f), onUndo, enabled = canUndo)
                } else {
                    DockActionChip(p, t("flip"), Icons.Default.Sync, Modifier.weight(1f), onFlip)
                }
                if (playMode == "online" && onlineRoom != null) {
                    DockActionChip(p, t("chat"), Icons.Default.ChatBubbleOutline, Modifier.weight(1f), onOpenChat, highlight = true)
                    if (activeStatus == "active") {
                        DockActionChip(p, t("offerDraw"), Icons.Default.Handshake, Modifier.weight(1f), onOfferDraw)
                    }
                } else {
                    DockActionChip(p, t("flip"), Icons.Default.Sync, Modifier.weight(1f), onFlip)
                }
                if (activeStatus == "active") {
                    DockActionChip(p, t("resign"), Icons.Default.Flag, Modifier.weight(1f), onRequestResign, danger = true)
                } else {
                    DockActionChip(p, t("home"), Icons.Default.Home, Modifier.weight(1f), onGoHome)
                }
            }
        }
    }
}

@Composable
private fun DockActionChip(
    p: ClubPalette,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlight: Boolean = false,
    danger: Boolean = false
) {
    val bg = when {
        highlight -> p.emeraldSoft
        else -> p.surfaceAlt
    }
    val fg = when {
        !enabled -> p.muted.copy(alpha = 0.45f)
        danger -> Color(0xFFEF4444)
        highlight -> p.emeraldText
        else -> p.text
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun RankingScreenV3(
    p: ClubPalette,
    t: (String) -> String,
    currentUserId: String?,
    rankingGame: String,
    onSelectGame: (String) -> Unit,
    leaderboard: List<UserProfile>,
    loading: Boolean,
    error: Boolean,
    onRetry: () -> Unit,
    onPlayOnline: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t("tabRanking"), color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onRetry)
                    .padding(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = t("retry"), tint = p.emeraldTop, modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("shashka" to t("shashka"), "chess" to t("chess")).forEach { (id, lbl) ->
                val on = rankingGame == id
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) p.emeraldTop else Color.Transparent)
                        .clickable { onSelectGame(id) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = if (on) Color.White else p.muted, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = p.emeraldTop)
            }
            error || leaderboard.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.surface)
                    .border(1.2.dp, p.border, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = p.amberTop, modifier = Modifier.size(38.dp))
                Text(t("leaderboardEmpty"), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                Button(
                    onClick = if (error) onRetry else onPlayOnline,
                    colors = ButtonDefaults.buttonColors(containerColor = p.emeraldTop, contentColor = Color.White)
                ) { Text(if (error) t("retry") else t("playOnline"), fontWeight = FontWeight.ExtraBold) }
            }
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(leaderboard) { idx, player ->
                        val isMe = player.id == currentUserId
                        val (medalBg, medalFg) = when (idx) {
                            0 -> Color(0xFFF59E0B) to Color(0xFF2B1702) // Gold
                            1 -> Color(0xFFCBD5E1) to Color(0xFF0F172A) // Silver
                            2 -> Color(0xFFB45309) to Color.White       // Bronze
                            else -> p.surfaceAlt to p.muted
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isMe) p.emeraldSoft else p.surface)
                                .border(
                                    width = if (isMe) 1.6.dp else 1.dp,
                                    color = if (isMe) p.emeraldTop else p.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (isMe) {
                                    Box(modifier = Modifier.width(4.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(p.emeraldTop))
                                }
                                Box(
                                    modifier = Modifier.size(30.dp).clip(CircleShape).background(medalBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("#${idx + 1}", color = medalFg, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                                }
                                Column {
                                    Text(player.username, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    Text("${t("wins")}: ${player.wins} / ${player.gamesPlayed}", color = p.muted, fontSize = 12.sp)
                                }
                            }
                            Text(
                                text = "${if (rankingGame == "chess") player.eloChess else player.eloShashka}",
                                color = p.emeraldText,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreenV3(
    p: ClubPalette,
    t: (String) -> String,
    user: UserProfile?,
    isNight: Boolean,
    onToggleNight: () -> Unit,
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    breakReminders: Boolean,
    onToggleBreakReminders: () -> Unit,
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(t("tabProfile"), color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Black)

        // Identity Card with non-wrapping "Log in" button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(p.emeraldTop, p.emerald))),
                    contentAlignment = Alignment.Center
                ) {
                    Text((user?.username ?: "P").take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
                Column {
                    Text(user?.username ?: "Player", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("arenaSubtitle"), color = p.emeraldText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (user?.isGuest != false) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(p.indigoTop, p.indigo)))
                        .clickable(onClick = onOpenAuth)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(t("logIn"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
            } else {
                TextButton(onClick = onSignOut) {
                    Text(t("signOut"), color = Color(0xFFEF4444), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }

        // 2x2 Stats Grid (min 12sp captions)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCardV3(p, t("shashka"), "${user?.eloShashka ?: 1200}", "ELO", Modifier.weight(1f))
                StatCardV3(p, t("chess"), "${user?.eloChess ?: 1200}", "ELO", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCardV3(p, t("games"), "$games", "${t("wins")}: $wins", Modifier.weight(1f))
                StatCardV3(p, t("winRate"), winPct, "$wins / $games", Modifier.weight(1f))
            }
        }

        // Preferences Card (Theme, Sound, Break/Prayer reminder, Language)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.surface)
                .border(1.2.dp, p.border, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(t("appearance"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.surfaceAlt)
                        .border(1.dp, p.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleNight)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = null,
                        tint = p.emeraldTop,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(if (isNight) t("nightMode") else t("dayMode"), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = p.border)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(t("soundHaptics"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Switch(
                    checked = soundEnabled,
                    onCheckedChange = { onToggleSound() },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.emeraldTop)
                )
            }

            HorizontalDivider(color = p.border)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(t("breakReminder"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(t("breakReminderDesc"), color = p.muted, fontSize = 12.sp)
                }
                Switch(
                    checked = breakReminders,
                    onCheckedChange = { onToggleBreakReminders() },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.emeraldTop)
                )
            }

            HorizontalDivider(color = p.border)

            Text(t("language"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppLocale.entries.forEach { loc ->
                    val on = locale == loc
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) p.emeraldTop else p.surfaceAlt)
                            .border(1.5.dp, if (on) p.emeraldTop else p.border, RoundedCornerShape(10.dp))
                            .clickable { onSelectLocale(loc) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = loc.nativeName,
                            color = if (on) Color.White else p.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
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
private fun StatCardV3(
    p: ClubPalette,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface)
            .border(1.2.dp, p.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(value, color = p.emeraldText, fontSize = 19.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
        Text(subtitle, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GameHeroCardV3(
    p: ClubPalette,
    title: String,
    subtitle: String,
    badge: String,
    activeLabel: String,
    isShashka: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .shadow(if (selected) 8.dp else 2.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(
                width = if (selected) 2.2.dp else 1.2.dp,
                color = if (selected) p.emeraldTop else p.border,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Canvas(modifier = Modifier.size(46.dp)) {
                val w = size.width
                val h = size.height
                if (isShashka) {
                    // Bottom copper disc
                    drawCircle(color = Color(0xFF7D3816), radius = w * 0.29f, center = Offset(w * 0.38f, h * 0.62f))
                    drawCircle(color = Color(0xFFC9642D), radius = w * 0.29f, center = Offset(w * 0.38f, h * 0.56f))
                    // Top ivory Damka with gold crown
                    drawCircle(color = Color(0xFFB09873), radius = w * 0.31f, center = Offset(w * 0.64f, h * 0.44f))
                    drawCircle(color = Color(0xFFFAF0DC), radius = w * 0.31f, center = Offset(w * 0.64f, h * 0.38f))
                    drawCircle(color = Color(0xFFC5AD86), radius = w * 0.21f, center = Offset(w * 0.64f, h * 0.38f), style = Stroke(width = 2f))
                    val crown = Path().apply {
                        val cx = w * 0.64f
                        val cy = h * 0.38f
                        moveTo(cx - w * 0.13f, cy + h * 0.08f)
                        lineTo(cx - w * 0.15f, cy - h * 0.07f)
                        lineTo(cx - w * 0.05f, cy)
                        lineTo(cx, cy - h * 0.13f)
                        lineTo(cx + w * 0.05f, cy)
                        lineTo(cx + w * 0.15f, cy - h * 0.07f)
                        lineTo(cx + w * 0.13f, cy + h * 0.08f)
                        close()
                    }
                    drawPath(crown, color = Color(0xFFE5A93B))
                } else {
                    // Back ebony King + Front ivory Knight
                    drawLine(color = Color(0xFFE5A93B), start = Offset(w * 0.36f, h * 0.12f), end = Offset(w * 0.36f, h * 0.25f), strokeWidth = 3f)
                    drawLine(color = Color(0xFFE5A93B), start = Offset(w * 0.29f, h * 0.18f), end = Offset(w * 0.43f, h * 0.18f), strokeWidth = 3f)
                    val king = Path().apply {
                        moveTo(w * 0.22f, h * 0.84f)
                        lineTo(w * 0.26f, h * 0.42f)
                        cubicTo(w * 0.26f, h * 0.30f, w * 0.46f, h * 0.30f, w * 0.46f, h * 0.42f)
                        lineTo(w * 0.50f, h * 0.84f)
                        close()
                    }
                    drawPath(king, color = Color(0xFF2A2019))
                    val knight = Path().apply {
                        moveTo(w * 0.42f, h * 0.86f)
                        cubicTo(w * 0.44f, h * 0.64f, w * 0.56f, h * 0.58f, w * 0.52f, h * 0.46f)
                        lineTo(w * 0.40f, h * 0.49f)
                        lineTo(w * 0.38f, h * 0.40f)
                        lineTo(w * 0.52f, h * 0.28f)
                        lineTo(w * 0.60f, h * 0.22f)
                        cubicTo(w * 0.76f, h * 0.26f, w * 0.84f, h * 0.46f, w * 0.78f, h * 0.86f)
                        close()
                    }
                    drawPath(knight, color = Color(0xFFFFF8EC))
                    drawPath(knight, color = Color(0xFF6E5233), style = Stroke(width = 2.2f))
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) p.emeraldSoft else p.surfaceAlt)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(badge, color = if (selected) p.emeraldText else p.muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.emeraldTop)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(activeLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Column {
            Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text(subtitle, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PlayerBarV3(
    p: ClubPalette,
    name: String,
    subtitle: String,
    clockText: String,
    isActive: Boolean,
    isWarning: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (isActive) 6.dp else 1.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface)
            .border(
                width = if (isActive) 2.dp else 1.2.dp,
                color = when {
                    isWarning -> p.amberTop
                    isActive -> p.emeraldTop
                    else -> p.border
                },
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isActive) p.emeraldTop else p.surfaceAlt),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    color = if (isActive) Color.White else p.text,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp
                )
            }
            Column {
                Text(name, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = subtitle,
                    color = if (isWarning) p.amberTop else p.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (isActive) p.emeraldTop else p.surfaceAlt)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = clockText,
                color = if (isActive) Color.White else p.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
