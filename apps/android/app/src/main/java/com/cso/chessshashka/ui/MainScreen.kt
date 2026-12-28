package com.cso.chessshashka.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cso.chessshashka.BuildConfig
import com.cso.chessshashka.R
import com.cso.chessshashka.engine.*
import com.cso.chessshashka.i18n.AppLocale
import com.cso.chessshashka.i18n.Strings
import com.cso.chessshashka.net.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// Royal Emerald Tabletop & Carved Walnut Game Palette (zero fintech blue)
private val BgDeep = AppColors.BgPrimary
private val BgNavy = AppColors.BgNav
private val BgSecondary = AppColors.BgSecondary
private val BgCard = AppColors.BgCard
private val BgElevated = AppColors.BgElevated
private val BorderMain = AppColors.Border
private val BorderMuted = AppColors.BorderSubtle

private val GoldPrimary = AppColors.GoldPrimary
private val GoldBright = AppColors.GoldBright
private val GoldDark = AppColors.GoldDeep

private val EmeraldPrimary = AppColors.EmeraldPrimary
private val EmeraldBright = AppColors.EmeraldBright
private val EmeraldDark = AppColors.EmeraldDeep

private val TextPrimary = AppColors.TextPrimary
private val TextSecondary = AppColors.TextSecondary
private val TextMuted = AppColors.TextMuted
private val SuccessGreen = AppColors.Success
private val DangerRed = AppColors.Danger
private val InfoBlue = AppColors.Info

private enum class BottomTab { HOME, RANKINGS, FRIENDS, PROFILE }
private enum class OverlayMode { NONE, BOT_SETUP, TOURNAMENTS, ONLINE_SETUP, MATCHMAKING, ARENA }

private fun formatClockMs(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(sec / 60, sec % 60)
}

@Composable
fun MainScreen(initialJoinCode: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("cso_prefs", Context.MODE_PRIVATE) }
    val client = remember { OnlineClient() }
    val serverUrl = remember {
        prefs.edit().remove("server_url").apply()
        BuildConfig.DEFAULT_SERVER_URL
    }

    var locale by remember {
        val code = prefs.getString("locale", "en") ?: "en"
        mutableStateOf(AppLocale.entries.firstOrNull { it.code == code } ?: AppLocale.EN)
    }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var breakReminder by remember { mutableStateOf(prefs.getBoolean("break_reminder", false)) }
    var reducedMotion by remember { mutableStateOf(prefs.getBoolean("reduced_motion", false)) }
    var profileSubTab by remember { mutableStateOf(0) } // 0=Overview, 1=Achievements, 2=History

    var activeTab by remember { mutableStateOf(BottomTab.HOME) }
    var overlay by remember { mutableStateOf(OverlayMode.NONE) }

    var token by remember { mutableStateOf(prefs.getString("auth_token", null)) }
    var profile by remember { mutableStateOf<UserProfile?>(null) }

    // Home / Rankings / Friends / Tournaments / Daily Challenge state
    var onlineCount by remember { mutableStateOf(0) }
    var onlinePlayers by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var dailyChallenge by remember { mutableStateOf<DailyChallengeInfo?>(null) }
    var tournaments by remember { mutableStateOf<List<TournamentInfo>>(emptyList()) }

    var rankScope by remember { mutableStateOf("overall") }
    var leaderboard by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var myRank by remember { mutableStateOf<Int?>(null) }
    var rankLoading by remember { mutableStateOf(false) }

    var friends by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var friendRequests by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var friendSearch by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var joinCodeInput by remember { mutableStateOf(initialJoinCode ?: "") }

    // Setup state
    var setupGame by remember { mutableStateOf("chess") }
    var setupTimeControl by remember { mutableStateOf("5+0") }
    var setupBotDifficulty by remember { mutableStateOf(BotDifficulty.MEDIUM) }
    var setupBotColor by remember { mutableStateOf("w") } // w, b, random

    // Live Match state (online or local bot)
    var onlineRoom by remember { mutableStateOf<OnlineRoomSnapshot?>(null) }
    var isLocalBot by remember { mutableStateOf(false) }
    var localGameType by remember { mutableStateOf("chess") }
    var localPlayerColor by remember { mutableStateOf(PlayerColor.W) }
    var localChess by remember { mutableStateOf(ChessEngine.initialState()) }
    var localShashka by remember { mutableStateOf(ShashkaEngine.initialState()) }
    var chessUndoStack by remember { mutableStateOf<List<ChessState>>(emptyList()) }
    var shashkaUndoStack by remember { mutableStateOf<List<ShashkaState>>(emptyList()) }
    var localWhiteTimeMs by remember { mutableStateOf(300_000L) }
    var localBlackTimeMs by remember { mutableStateOf(300_000L) }

    var selectedSquare by remember { mutableStateOf<String?>(null) }
    var lastMove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var hintMove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var boardFlipped by remember { mutableStateOf(false) }
    var showAnalysis by remember { mutableStateOf(false) }
    var showKingInfo by remember { mutableStateOf(false) }
    var showGameSettings by remember { mutableStateOf(false) }
    var showResignDialog by remember { mutableStateOf(false) }
    var showEmoteDialog by remember { mutableStateOf(false) }
    var emotesMuted by remember { mutableStateOf(false) }
    var activeEmoteBanner by remember { mutableStateOf<String?>(null) }

    // Modals
    var showAuthDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showAppSettingsDialog by remember { mutableStateOf(false) }
    var showDailyDialog by remember { mutableStateOf(false) }
    var dailyState by remember { mutableStateOf<ChessState?>(null) }
    var dailySelected by remember { mutableStateOf<String?>(null) }
    var dailyFeedback by remember { mutableStateOf<String?>(null) }
    var dailyShowHint by remember { mutableStateOf(false) }
    var searchElapsed by remember { mutableStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var incomingChallenge by remember { mutableStateOf<FriendChallengeEvent?>(null) }
    var friendSearching by remember { mutableStateOf(false) }
    var recentMatches by remember { mutableStateOf<List<MatchHistoryItem>>(emptyList()) }
    var pendingPromotion by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showBreakDialog by remember { mutableStateOf(false) }
    var showOnlineSheet by remember { mutableStateOf(false) }
    var showHomeFriendDialog by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }

    // Instant-Play Live Home Board State (zero taps or scroll required to start playing)
    var homeChess by remember { mutableStateOf(ChessEngine.initialState()) }
    var homeShashka by remember { mutableStateOf(ShashkaEngine.initialState()) }
    var homeSelectedSq by remember { mutableStateOf<String?>(null) }
    var homeLastMove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var homePendingPromo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        statusBanner = msg
        scope.launch {
            delay(2800)
            if (statusBanner == msg) statusBanner = null
        }
    }

    fun startLocalBotMatch() {
        val initMs = when (setupTimeControl) {
            "1+0" -> 60_000L
            "3+2" -> 180_000L
            "10+0" -> 600_000L
            else -> 300_000L
        }
        val color = when (setupBotColor) {
            "b" -> PlayerColor.B
            "random" -> if (Math.random() < 0.5) PlayerColor.W else PlayerColor.B
            else -> PlayerColor.W
        }
        onlineRoom = null
        isLocalBot = true
        localGameType = setupGame
        localPlayerColor = color
        localChess = ChessEngine.initialState()
        localShashka = ShashkaEngine.initialState()
        chessUndoStack = emptyList()
        shashkaUndoStack = emptyList()
        localWhiteTimeMs = initMs
        localBlackTimeMs = initMs
        selectedSquare = null
        lastMove = null
        hintMove = null
        boardFlipped = false
        showAnalysis = false
        showKingInfo = false
        overlay = OverlayMode.ARENA
    }

    fun expandHomeBoardToArena() {
        val initMs = when (setupTimeControl) {
            "1+0" -> 60_000L
            "3+2" -> 180_000L
            "10+0" -> 600_000L
            else -> 300_000L
        }
        onlineRoom = null
        isLocalBot = true
        localGameType = setupGame
        localPlayerColor = PlayerColor.W
        localChess = homeChess
        localShashka = homeShashka
        chessUndoStack = emptyList()
        shashkaUndoStack = emptyList()
        localWhiteTimeMs = initMs
        localBlackTimeMs = initMs
        selectedSquare = homeSelectedSq
        lastMove = homeLastMove
        hintMove = null
        boardFlipped = false
        showAnalysis = false
        showKingInfo = false
        overlay = OverlayMode.ARENA
    }

    // Bootstrap auth + socket + home data
    LaunchedEffect(serverUrl) {
        val authRes = client.ensureGuest(serverUrl, token)
        if (authRes != null) {
            token = authRes.first
            profile = authRes.second
            prefs.edit().putString("auth_token", authRes.first).apply()
            client.fetchProfileAndMatches(serverUrl, authRes.first)?.let { (u, m) ->
                profile = u
                recentMatches = m
            }

            client.connectSocket(
                baseUrl = serverUrl,
                token = authRes.first,
                onQueue = { searching ->
                    if (searching) {
                        searchElapsed = 0
                        overlay = OverlayMode.MATCHMAKING
                    }
                },
                onRoom = { snap ->
                    onlineRoom = snap
                    isLocalBot = false
                    selectedSquare = null
                    hintMove = null
                    pendingPromotion = null
                    SoundPlayer.playMove(soundEnabled)
                    overlay = OverlayMode.ARENA
                    if (snap.status != "active" && snap.status != "waiting") {
                        val tok = token
                        if (tok != null) {
                            scope.launch {
                                client.fetchProfileAndMatches(serverUrl, tok)?.let { (u, m) ->
                                    profile = u
                                    recentMatches = m
                                }
                            }
                        }
                    }
                },
                onEmote = { ev ->
                    if (!emotesMuted) {
                        activeEmoteBanner = Strings.get(locale, ev.emote)
                        SoundPlayer.playNotify(soundEnabled)
                    }
                },
                onChallenge = { ch ->
                    incomingChallenge = ch
                    SoundPlayer.playNotify(soundEnabled)
                },
                onError = { err ->
                    if (overlay == OverlayMode.MATCHMAKING) overlay = OverlayMode.NONE
                    toast(err)
                }
            )
            if (!initialJoinCode.isNullOrBlank()) {
                client.joinRoom(initialJoinCode)
            }
        }
        val (cnt, list) = client.fetchOnlinePlayers(serverUrl)
        onlineCount = cnt
        onlinePlayers = list
        dailyChallenge = client.fetchDailyChallenge(serverUrl, token)
        tournaments = client.fetchTournaments(serverUrl, token)
        availableUpdate = AppUpdater.checkForUpdate(serverUrl)
    }

    // Clear emote banner after 2.5s
    LaunchedEffect(activeEmoteBanner) {
        if (activeEmoteBanner != null) {
            delay(2500)
            activeEmoteBanner = null
        }
    }

    // Search elapsed timer
    LaunchedEffect(overlay) {
        if (overlay == OverlayMode.MATCHMAKING) {
            while (overlay == OverlayMode.MATCHMAKING) {
                delay(1000)
                searchElapsed += 1
            }
        }
    }

    // Load leaderboard on tab/scope change
    LaunchedEffect(activeTab, rankScope) {
        if (activeTab == BottomTab.RANKINGS) {
            rankLoading = true
            val (players, rank) = client.fetchLeaderboard(serverUrl, rankScope, token)
            leaderboard = players
            myRank = rank
            rankLoading = false
        }
    }

    // Load friends on tab change
    LaunchedEffect(activeTab, token) {
        val tok = token
        if (activeTab == BottomTab.FRIENDS && tok != null) {
            val (fList, rList) = client.fetchFriends(serverUrl, tok)
            friends = fList
            friendRequests = rList
        }
    }

    // Break / Prayer 30-min optional reminder timer
    LaunchedEffect(breakReminder) {
        if (!breakReminder) return@LaunchedEffect
        while (breakReminder) {
            delay(30 * 60_000L)
            showBreakDialog = true
            SoundPlayer.playNotify(soundEnabled)
        }
    }

    // Instant-Play Home Board Bot AI auto-response (zero-tap / zero-scroll play right on Home)
    LaunchedEffect(activeTab, overlay, setupGame, homeChess, homeShashka, setupBotDifficulty) {
        if (activeTab != BottomTab.HOME || overlay != OverlayMode.NONE) return@LaunchedEffect
        if (setupGame == "chess" && homeChess.status == "active" && homeChess.turn == PlayerColor.B) {
            delay(260)
            val mv = ChessEngine.chooseBotMove(homeChess, setupBotDifficulty)
            if (mv != null) {
                ChessEngine.applyMove(homeChess, mv.from, mv.to, mv.promotion)?.let { next ->
                    if (mv.isCapture) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                    homeChess = next
                    homeLastMove = mv.from to mv.to
                }
            }
        } else if (setupGame == "shashka" && homeShashka.status == "active" && homeShashka.turn == PlayerColor.B) {
            delay(260)
            val steps = ShashkaEngine.chooseBotTurn(homeShashka, setupBotDifficulty)
            if (!steps.isNullOrEmpty()) {
                var st = homeShashka
                var captured = false
                for (s in steps) {
                    val res = ShashkaEngine.applyStep(st, s.first, s.second) ?: break
                    st = res.first
                    homeLastMove = s.first to s.second
                    if (s.first[0] != s.second[0] && kotlin.math.abs(s.first[1] - s.second[1]) > 1) captured = true
                }
                if (captured) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                homeShashka = st
            }
        }
    }

    // Local Bot AI turn + clock
    LaunchedEffect(isLocalBot, overlay, localGameType, localChess, localShashka) {
        if (!isLocalBot || overlay != OverlayMode.ARENA) return@LaunchedEffect
        val status = if (localGameType == "chess") localChess.status else localShashka.status
        val turn = if (localGameType == "chess") localChess.turn else localShashka.turn
        if (status == "active" && turn != localPlayerColor) {
            delay(380)
            if (localGameType == "chess") {
                val mv = ChessEngine.chooseBotMove(localChess, setupBotDifficulty)
                if (mv != null) {
                    val next = ChessEngine.applyMove(localChess, mv.from, mv.to, mv.promotion)
                    if (next != null) {
                        if (mv.isCapture) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                        localChess = next
                        lastMove = mv.from to mv.to
                    }
                }
            } else {
                val steps = ShashkaEngine.chooseBotTurn(localShashka, setupBotDifficulty)
                if (!steps.isNullOrEmpty()) {
                    var st = localShashka
                    var captured = false
                    for (s in steps) {
                        val res = ShashkaEngine.applyStep(st, s.first, s.second) ?: break
                        st = res.first
                        lastMove = s.first to s.second
                        if (s.first[0] != s.second[0] && kotlin.math.abs(s.first[1] - s.second[1]) > 1) captured = true
                    }
                    if (captured) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                    localShashka = st
                }
            }
        }
    }

    LaunchedEffect(isLocalBot, overlay) {
        if (!isLocalBot || overlay != OverlayMode.ARENA) return@LaunchedEffect
        while (isLocalBot && overlay == OverlayMode.ARENA) {
            delay(1000)
            val status = if (localGameType == "chess") localChess.status else localShashka.status
            if (status == "active") {
                val turn = if (localGameType == "chess") localChess.turn else localShashka.turn
                if (turn == PlayerColor.W) {
                    localWhiteTimeMs = (localWhiteTimeMs - 1000L).coerceAtLeast(0L)
                    if (localWhiteTimeMs == 0L) {
                        if (localGameType == "chess") localChess = localChess.copy(status = "black_wins")
                        else localShashka = localShashka.copy(status = "black_wins")
                    }
                } else {
                    localBlackTimeMs = (localBlackTimeMs - 1000L).coerceAtLeast(0L)
                    if (localBlackTimeMs == 0L) {
                        if (localGameType == "chess") localChess = localChess.copy(status = "white_wins")
                        else localShashka = localShashka.copy(status = "white_wins")
                    }
                }
            }
        }
    }

    // =========================================================================
    // FULL-SCREEN OVERLAYS: ARENA, MATCHMAKING, BOT SETUP, TOURNAMENTS
    // =========================================================================
    if (overlay == OverlayMode.ARENA) {
        val gameType = if (isLocalBot) localGameType else (onlineRoom?.gameType ?: "chess")
        val isChess = gameType == "chess"
        val myColor = if (isLocalBot) {
            localPlayerColor
        } else {
            if (onlineRoom?.black?.id == profile?.id) PlayerColor.B else PlayerColor.W
        }
        val orientation = if (boardFlipped) myColor.opposite() else myColor
        val roomChessState = remember(onlineRoom?.chessFen) {
            onlineRoom?.chessFen?.let { ChessEngine.fromFen(it) }
        }
        val turn = if (isLocalBot) {
            if (isChess) localChess.turn else localShashka.turn
        } else {
            onlineRoom?.turn ?: PlayerColor.W
        }
        val status = if (isLocalBot) {
            if (isChess) localChess.status else localShashka.status
        } else {
            onlineRoom?.status ?: "active"
        }
        val isMyTurn = status == "active" && turn == myColor
        val myTimeMs = if (isLocalBot) {
            if (myColor == PlayerColor.W) localWhiteTimeMs else localBlackTimeMs
        } else {
            if (myColor == PlayerColor.W) onlineRoom?.whiteTimeMs ?: 300_000L else onlineRoom?.blackTimeMs ?: 300_000L
        }
        val oppTimeMs = if (isLocalBot) {
            if (myColor == PlayerColor.W) localBlackTimeMs else localWhiteTimeMs
        } else {
            if (myColor == PlayerColor.W) onlineRoom?.blackTimeMs ?: 300_000L else onlineRoom?.whiteTimeMs ?: 300_000L
        }
        val activeClockMs = if (turn == myColor) myTimeMs else oppTimeMs

        val oppName = if (isLocalBot) {
            if (isChess) "ChessPro Bot" else "Checkers Bot"
        } else {
            if (myColor == PlayerColor.W) onlineRoom?.black?.username ?: "Waiting..." else onlineRoom?.white?.username ?: "Opponent"
        }
        val oppSub = if (isLocalBot) {
            setupBotDifficulty.label
        } else {
            "${if (myColor == PlayerColor.W) onlineRoom?.black?.rating ?: 1200 else onlineRoom?.white?.rating ?: 1200} ELO"
        }

        // Legal targets & mandatory sources
        val legalTargets: Map<String, Boolean> = remember(selectedSquare, isMyTurn, isChess, localChess, localShashka, onlineRoom) {
            if (!isMyTurn || selectedSquare == null) emptyMap()
            else if (isChess) {
                val st = if (isLocalBot) localChess else roomChessState
                if (st == null) emptyMap()
                else ChessEngine.getLegalMoves(st).filter { it.from == selectedSquare }.associate { it.to to it.isCapture }
            } else {
                val st = if (isLocalBot) localShashka else onlineRoom?.shashkaBoard?.let {
                    ShashkaState(board = it, turn = turn, chainSquare = onlineRoom?.shashkaChain?.let { p -> Coord(p.first, p.second) })
                }
                if (st == null) emptyMap()
                else ShashkaEngine.getLegalSteps(st).filter { it.from == selectedSquare }.associate { it.to to it.isCapture }
            }
        }

        val mandatorySources: Set<String> = remember(isMyTurn, isChess, localShashka, onlineRoom) {
            if (!isMyTurn || isChess) emptySet()
            else {
                val st = if (isLocalBot) localShashka else onlineRoom?.shashkaBoard?.let {
                    ShashkaState(board = it, turn = turn, chainSquare = onlineRoom?.shashkaChain?.let { p -> Coord(p.first, p.second) })
                }
                if (st == null) emptySet()
                else ShashkaEngine.getLegalSteps(st).filter { it.isCapture }.map { it.from }.toSet()
            }
        }

        val evalCp = remember(isChess, localChess, localShashka, roomChessState) {
            if (isChess) {
                val st = if (isLocalBot) localChess else roomChessState
                if (st != null) ChessEngine.evaluateWhite(st) else 0
            } else {
                if (isLocalBot) ShashkaEngine.evaluateWhite(localShashka) else 0
            }
        }

        val bgBrush = if (isChess) {
            Brush.verticalGradient(listOf(Color(0xFF0E2F23), AppColors.BgPrimary))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF23160D), Color(0xFF091D15)))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Battle HUD
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Back + Player
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BgCard)
                                    .border(1.dp, BorderMain, RoundedCornerShape(10.dp))
                                    .clickable {
                                        overlay = OverlayMode.NONE
                                        isLocalBot = false
                                        onlineRoom = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = profile?.username ?: "Player",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "★ ${if (isChess) profile?.eloChess ?: 1200 else profile?.eloShashka ?: 1200}",
                                    color = GoldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Center: Clock + Turn Pill
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgNavy.copy(alpha = 0.92f))
                                .border(
                                    1.2.dp,
                                    if (isChess) GoldPrimary.copy(alpha = 0.5f) else EmeraldPrimary.copy(alpha = 0.55f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = formatClockMs(activeClockMs),
                                color = TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = when {
                                    status == "waiting" -> "Waiting..."
                                    status != "active" -> "Finished"
                                    isMyTurn -> "• Your Turn"
                                    else -> "• Opponent"
                                },
                                color = if (isMyTurn) (if (isChess) GoldBright else EmeraldBright) else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Right: Opponent
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
                                Text(
                                    text = oppName,
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(text = oppSub, color = TextSecondary, fontSize = 11.sp)
                            }
                            if (isLocalBot) {
                                Image(
                                    painter = painterResource(R.drawable.ai_robot),
                                    contentDescription = "Bot",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, InfoBlue, CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(BgElevated)
                                        .border(1.dp, BorderMain, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(oppName.take(1).uppercase(), color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Waiting friend code strip
                    if (onlineRoom?.status == "waiting") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgCard)
                                .border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Code: ${onlineRoom?.code}",
                                color = GoldBright,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Copy Link",
                                color = EmeraldBright,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Invite", "$serverUrl/play/${onlineRoom?.code}"))
                                    toast("Invite link copied!")
                                }
                            )
                        }
                    }

                    // Analysis bar
                    if (showAnalysis) {
                        val evalText = if (abs(evalCp) >= 50_000) {
                            if (evalCp > 0) "+M" else "-M"
                        } else {
                            "%+.1f".format(evalCp / 100f)
                        }
                        val pct = (0.5f + evalCp / 2400f).coerceIn(0.08f, 0.92f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgCard)
                                .border(1.dp, BorderMain, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(evalText, color = GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(BorderMuted)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(pct)
                                        .fillMaxHeight()
                                        .background(if (isChess) GoldPrimary else EmeraldPrimary)
                                )
                            }
                            Text("Eval", color = TextSecondary, fontSize = 11.sp)
                        }
                    }

                    if (showKingInfo && !isChess) {
                        Text(
                            text = "Uzbekistan Shashka: mandatory captures (including backward), multi-jumps, and flying Damka across diagonals.",
                            color = EmeraldBright,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgCard)
                                .border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        )
                    }

                    if (activeEmoteBanner != null) {
                        Text(
                            text = activeEmoteBanner!!,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgCard)
                                .border(1.dp, GoldPrimary, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // 8x8 Interactive Board
                MarbleBoard(
                    gameType = gameType,
                    orientation = orientation,
                    turn = turn,
                    canInteract = isMyTurn,
                    shashkaBoard = if (isLocalBot) localShashka.board else onlineRoom?.shashkaBoard,
                    chessBoard = if (isLocalBot) localChess.board else roomChessState?.board,
                    chessInCheck = if (isLocalBot) localChess.inCheck else (onlineRoom?.chessInCheck ?: false),
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    mandatorySources = mandatorySources,
                    lastMove = lastMove,
                    hintMove = hintMove,
                    isNight = true,
                    onSquareTap = { sq ->
                        if (!isMyTurn) return@MarbleBoard
                        hintMove = null
                        if (selectedSquare != null && legalTargets.containsKey(sq)) {
                            val fromSq = selectedSquare!!
                            if (isChess) {
                                val st = if (isLocalBot) localChess else roomChessState
                                val isPromo = st != null && ChessEngine.getLegalMoves(st, fromSq).any { it.to == sq && it.promotion != null }
                                if (isPromo) {
                                    pendingPromotion = fromSq to sq
                                    return@MarbleBoard
                                }
                            }
                            val isCap = legalTargets[sq] == true
                            if (isLocalBot) {
                                if (isChess) {
                                    val prev = localChess
                                    val next = ChessEngine.applyMove(prev, fromSq, sq, null)
                                    if (next != null) {
                                        chessUndoStack = chessUndoStack + prev
                                        localChess = next
                                        lastMove = fromSq to sq
                                        selectedSquare = null
                                        if (isCap) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                                    }
                                } else {
                                    val prev = localShashka
                                    val next = ShashkaEngine.applyStep(prev, fromSq, sq)?.first
                                    if (next != null) {
                                        shashkaUndoStack = shashkaUndoStack + prev
                                        localShashka = next
                                        lastMove = fromSq to sq
                                        selectedSquare = if (next.chainSquare != null) sq else null
                                        if (isCap) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                                    }
                                }
                            } else {
                                onlineRoom?.let { r ->
                                    client.sendMove(r.roomId, fromSq, sq, null)
                                    lastMove = fromSq to sq
                                    selectedSquare = null
                                    if (isCap) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                                }
                            }
                        } else {
                            if (isChess) {
                                val st = if (isLocalBot) localChess else roomChessState
                                val hasMoves = st != null && ChessEngine.getLegalMoves(st).any { it.from == sq }
                                selectedSquare = if (hasMoves) sq else null
                            } else {
                                val st = if (isLocalBot) localShashka else onlineRoom?.shashkaBoard?.let {
                                    ShashkaState(board = it, turn = turn, chainSquare = onlineRoom?.shashkaChain?.let { p -> Coord(p.first, p.second) })
                                }
                                val hasSteps = st != null && ShashkaEngine.getLegalSteps(st).any { it.from == sq }
                                selectedSquare = if (hasSteps) sq else null
                            }
                        }
                    }
                )

                // Bottom 4-Action Battle Dock + Stats Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(BgCard)
                            .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        ArenaActionButton(
                            icon = Icons.Rounded.Undo,
                            label = "Undo",
                            tint = if (isLocalBot) TextPrimary else TextMuted,
                            onClick = {
                                if (!isLocalBot) {
                                    toast("Undo is available vs Bot")
                                } else if (isChess && chessUndoStack.isNotEmpty()) {
                                    localChess = chessUndoStack.last()
                                    chessUndoStack = chessUndoStack.dropLast(1)
                                    selectedSquare = null
                                } else if (!isChess && shashkaUndoStack.isNotEmpty()) {
                                    localShashka = shashkaUndoStack.last()
                                    shashkaUndoStack = shashkaUndoStack.dropLast(1)
                                    selectedSquare = null
                                }
                            }
                        )
                        ArenaActionButton(
                            icon = Icons.Rounded.Lightbulb,
                            label = "Hint",
                            tint = if (isChess) GoldBright else EmeraldBright,
                            onClick = {
                                if (!isMyTurn) return@ArenaActionButton
                                if (isChess) {
                                    val st = if (isLocalBot) localChess else roomChessState
                                    val mv = st?.let { ChessEngine.chooseBotMove(it, BotDifficulty.MEDIUM) }
                                    if (mv != null) {
                                        hintMove = mv.from to mv.to
                                        selectedSquare = mv.from
                                    }
                                } else {
                                    val st = if (isLocalBot) localShashka else onlineRoom?.shashkaBoard?.let {
                                        ShashkaState(board = it, turn = turn, chainSquare = onlineRoom?.shashkaChain?.let { p -> Coord(p.first, p.second) })
                                    }
                                    val steps = st?.let { ShashkaEngine.chooseBotTurn(it, BotDifficulty.MEDIUM) }
                                    if (!steps.isNullOrEmpty()) {
                                        hintMove = steps.first().first to steps.first().second
                                        selectedSquare = steps.first().first
                                    }
                                }
                            }
                        )
                        if (isChess) {
                            ArenaActionButton(
                                icon = Icons.Rounded.BarChart,
                                label = "Analysis",
                                tint = if (showAnalysis) GoldBright else TextPrimary,
                                onClick = { showAnalysis = !showAnalysis }
                            )
                        } else {
                            ArenaActionButton(
                                icon = Icons.Rounded.WorkspacePremium,
                                label = "King",
                                tint = if (showKingInfo) EmeraldBright else GoldBright,
                                onClick = { showKingInfo = !showKingInfo }
                            )
                        }
                        ArenaActionButton(
                            icon = Icons.Rounded.Settings,
                            label = "Settings",
                            tint = TextPrimary,
                            onClick = { showGameSettings = true }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgNavy.copy(alpha = 0.92f))
                            .border(1.dp, BorderMuted, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("🏆 Streak: ${profile?.winStreak ?: 0}", color = GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "★ ${if (isChess) profile?.eloChess ?: 1200 else profile?.eloShashka ?: 1200} ELO",
                            color = SuccessGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Games: ${profile?.gamesPlayed ?: 0}", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Game Settings Dialog
            if (showGameSettings) {
                AlertDialog(
                    onDismissRequest = { showGameSettings = false },
                    containerColor = BgCard,
                    title = { Text("Match Controls", color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { boardFlipped = !boardFlipped; showGameSettings = false },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Flip Board", color = TextPrimary) }
                            if (onlineRoom != null) {
                                OutlinedButton(
                                    onClick = { showGameSettings = false; showEmoteDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Quick Emotes", color = GoldBright) }
                                OutlinedButton(
                                    onClick = {
                                        onlineRoom?.let { client.offerDraw(it.roomId) }
                                        showGameSettings = false
                                        toast("Draw offer sent")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Offer Draw", color = TextPrimary) }
                            }
                            if (status == "active") {
                                Button(
                                    onClick = { showGameSettings = false; showResignDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Resign Match", color = Color.White, fontWeight = FontWeight.Bold) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showGameSettings = false }) { Text("Close", color = TextSecondary) }
                    }
                )
            }

            if (showEmoteDialog && onlineRoom != null) {
                val emotes = listOf("emote_nice_move", "emote_well_played", "emote_good_luck", "emote_thanks")
                AlertDialog(
                    onDismissRequest = { showEmoteDialog = false },
                    containerColor = BgCard,
                    title = { Text("Quick Emotes", color = TextPrimary, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            emotes.forEach { ek ->
                                OutlinedButton(
                                    onClick = {
                                        client.sendEmote(onlineRoom!!.roomId, ek)
                                        showEmoteDialog = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(Strings.get(locale, ek), color = GoldBright) }
                            }
                            TextButton(onClick = { emotesMuted = !emotesMuted }) {
                                Text(if (emotesMuted) "Unmute Emotes" else "Mute Emotes", color = TextSecondary)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showEmoteDialog = false }) { Text("Close", color = TextSecondary) }
                    }
                )
            }

            if (showResignDialog) {
                AlertDialog(
                    onDismissRequest = { showResignDialog = false },
                    containerColor = BgCard,
                    title = { Text("Resign this match?", color = TextPrimary, fontWeight = FontWeight.Bold) },
                    text = { Text("Your opponent will win immediately.", color = TextSecondary) },
                    confirmButton = {
                        Button(
                            onClick = {
                                showResignDialog = false
                                if (isLocalBot) {
                                    val winStatus = if (myColor == PlayerColor.W) "black_wins" else "white_wins"
                                    if (isChess) localChess = localChess.copy(status = winStatus)
                                    else localShashka = localShashka.copy(status = winStatus)
                                } else {
                                    onlineRoom?.let { client.resign(it.roomId) }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                        ) { Text("Yes, Resign", color = Color.White) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResignDialog = false }) { Text("Keep Playing", color = TextSecondary) }
                    }
                )
            }

            // Chess Pawn Promotion Picker Dialog
            pendingPromotion?.let { (pFrom, pTo) ->
                AlertDialog(
                    onDismissRequest = { pendingPromotion = null },
                    containerColor = BgCard,
                    title = { Text("Promote Pawn", color = GoldBright, fontWeight = FontWeight.ExtraBold) },
                    text = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf('q' to "♕", 'r' to "♖", 'b' to "♗", 'n' to "♘").forEach { (code, glyph) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(BgElevated)
                                        .border(1.2.dp, GoldPrimary, RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (isLocalBot) {
                                                val prev = localChess
                                                ChessEngine.applyMove(prev, pFrom, pTo, code)?.let { next ->
                                                    chessUndoStack = chessUndoStack + prev
                                                    localChess = next
                                                    lastMove = pFrom to pTo
                                                }
                                            } else {
                                                onlineRoom?.let { r ->
                                                    client.sendMove(r.roomId, pFrom, pTo, code)
                                                    lastMove = pFrom to pTo
                                                }
                                            }
                                            SoundPlayer.playCapture(soundEnabled)
                                            selectedSquare = null
                                            pendingPromotion = null
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(glyph, color = TextPrimary, fontSize = 26.sp)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { pendingPromotion = null }) { Text("Cancel", color = TextSecondary) }
                    }
                )
            }

            // Incoming Draw Offer Dialog
            val incomingDraw = onlineRoom?.drawOfferBy != null && onlineRoom?.drawOfferBy != myColor && status == "active"
            if (incomingDraw) {
                AlertDialog(
                    onDismissRequest = {},
                    containerColor = BgCard,
                    title = { Text("Draw Offer", color = GoldBright, fontWeight = FontWeight.ExtraBold) },
                    text = { Text("$oppName offered a draw. Do you accept?", color = TextSecondary) },
                    confirmButton = {
                        Button(
                            onClick = { onlineRoom?.let { client.respondDraw(it.roomId, true) } },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) { Text("Accept Draw", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
                    },
                    dismissButton = {
                        TextButton(onClick = { onlineRoom?.let { client.respondDraw(it.roomId, false) } }) {
                            Text("Decline", color = DangerRed, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            // Post-Match Result Dialog
            if (status != "active" && status != "waiting") {
                val iWon = (status == "white_wins" && myColor == PlayerColor.W) ||
                    (status == "black_wins" && myColor == PlayerColor.B)
                AlertDialog(
                    onDismissRequest = {},
                    containerColor = BgCard,
                    title = {
                        Text(
                            text = if (status == "draw") "Draw!" else if (iWon) "Victory!" else "Defeat",
                            color = GoldBright,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp
                        )
                    },
                    text = {
                        Text(
                            text = onlineRoom?.endReason ?: "Match completed",
                            color = TextSecondary
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (isLocalBot) startLocalBotMatch()
                                else onlineRoom?.let { client.rematch(it.roomId) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                        ) { Text("Rematch", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            if (isLocalBot) overlay = OverlayMode.BOT_SETUP
                            else {
                                onlineRoom = null
                                overlay = OverlayMode.NONE
                            }
                        }) { Text(if (isLocalBot) "Change Level" else "Home", color = TextSecondary) }
                    }
                )
            }
        }
        return
    }

    if (overlay == OverlayMode.MATCHMAKING) {
        GameTableBackground {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(BgCard)
                    .border(1.2.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = "Matching Opponent • %d:%02d".format(searchElapsed / 60, searchElapsed % 60),
                    color = EmeraldBright,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.2f))
                                .border(2.dp, GoldBright, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text((profile?.username ?: "Y").take(1).uppercase(), color = GoldBright, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(profile?.username ?: "You", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("VS", color = GoldBright, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(BgElevated)
                                .border(1.5.dp, BorderMain, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("?", color = TextMuted, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Searching...", color = TextSecondary, fontSize = 13.sp)
                    }
                }
                OutlinedButton(
                    onClick = {
                        client.leaveQueue()
                        overlay = OverlayMode.NONE
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel Search", color = TextPrimary, fontWeight = FontWeight.Bold) }
            }
            }
        }
        return
    }

    if (overlay == OverlayMode.BOT_SETUP) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDeep)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgCard)
                        .border(1.dp, BorderMain, RoundedCornerShape(12.dp))
                        .clickable { overlay = OverlayMode.NONE },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Column {
                    Text("Play with Bot", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("5 AI difficulty levels • Offline", color = TextSecondary, fontSize = 12.sp)
                }
            }

            // Game choice
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("chess" to "Chess", "shashka" to "Checkers").forEach { (id, title) ->
                    val selected = setupGame == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(BgCard)
                            .border(
                                1.5.dp,
                                if (selected) (if (id == "chess") GoldPrimary else EmeraldPrimary) else BorderMain,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { setupGame = id }
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(title, color = if (selected) TextPrimary else TextSecondary, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Text("AI Difficulty", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            BotDifficulty.entries.forEach { lvl ->
                val active = setupBotDifficulty == lvl
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgCard)
                        .border(
                            1.5.dp,
                            if (active) (if (setupGame == "chess") GoldPrimary else EmeraldPrimary) else BorderMain,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { setupBotDifficulty = lvl }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(lvl.label, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Text("~${lvl.elo} ELO", color = GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(lvl.desc, color = TextSecondary, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                        for (b in 1..5) {
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height((6 + b * 3).dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (b <= lvl.bars) (if (setupGame == "chess") GoldPrimary else EmeraldPrimary) else BorderMain
                                    )
                            )
                        }
                    }
                }
            }

            // Color selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("w" to "White", "random" to "Random", "b" to "Black").forEach { (id, label) ->
                    val active = setupBotColor == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) GoldPrimary.copy(alpha = 0.18f) else BgCard)
                            .border(1.dp, if (active) GoldPrimary else BorderMain, RoundedCornerShape(12.dp))
                            .clickable { setupBotColor = id }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) GoldBright else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Time control selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1+0", "3+2", "5+0", "10+0").forEach { tc ->
                    val active = setupTimeControl == tc
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) EmeraldPrimary.copy(alpha = 0.18f) else BgCard)
                            .border(1.dp, if (active) EmeraldPrimary else BorderMain, RoundedCornerShape(12.dp))
                            .clickable { setupTimeControl = tc }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tc, color = if (active) EmeraldBright else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            TactileGameButton(
                modifier = Modifier.fillMaxWidth(),
                style = if (setupGame == "chess") TactileStyle.GOLD else TactileStyle.EMERALD,
                lipDepth = 4.dp,
                onClick = { startLocalBotMatch() }
            ) {
                Text(
                    text = "⚔  Start ${if (setupGame == "chess") "Chess" else "Checkers"} vs Bot",
                    color = AppColors.WoodDark,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
            }
        }
        return
    }

    if (overlay == OverlayMode.TOURNAMENTS) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDeep)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgCard)
                        .border(1.dp, BorderMain, RoundedCornerShape(12.dp))
                        .clickable { overlay = OverlayMode.NONE },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text("Tournaments", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }

            tournaments.forEach { tr ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(BgCard)
                        .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (tr.gameType == "chess") "Chess" else "Checkers"} • ${tr.timeControlId}",
                            color = if (tr.gameType == "chess") GoldBright else EmeraldBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(tr.title, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text("${tr.participantCount}/${tr.maxPlayers} players • Min ${tr.minElo} ELO", color = TextSecondary, fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            val tok = token ?: return@Button
                            scope.launch {
                                if (client.joinTournament(serverUrl, tok, tr.id)) {
                                    toast("Registered!")
                                    tournaments = client.fetchTournaments(serverUrl, tok)
                                }
                            }
                        },
                        enabled = !tr.joined,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (tr.joined) "Joined" else "Join", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        return
    }

    // =========================================================================
    // MAIN SCAFFOLD WITH 4-TAB CARVED GAME DOCK (HOME, RANKINGS, FRIENDS, PROFILE)
    // =========================================================================
    Scaffold(
        containerColor = AppColors.BgPrimary,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(AppColors.WoodMid, AppColors.WoodDark)))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(AppColors.WoodBorder.copy(alpha = 0.7f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    BottomNavItem(Icons.Rounded.Casino, Strings.get(locale, "tabHome"), activeTab == BottomTab.HOME) { activeTab = BottomTab.HOME }
                    BottomNavItem(Icons.Rounded.EmojiEvents, Strings.get(locale, "tabRanking"), activeTab == BottomTab.RANKINGS) { activeTab = BottomTab.RANKINGS }
                    BottomNavItem(Icons.Rounded.Groups, Strings.get(locale, "navFriends"), activeTab == BottomTab.FRIENDS) { activeTab = BottomTab.FRIENDS }
                    BottomNavItem(Icons.Rounded.Person, Strings.get(locale, "tabProfile"), activeTab == BottomTab.PROFILE) { activeTab = BottomTab.PROFILE }
                }
            }
        }
    ) { innerPadding ->
        GameTableBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            when (activeTab) {
                BottomTab.HOME -> {
                    val isChessHome = setupGame == "chess"
                    val myEloHome = if (isChessHome) (profile?.eloChess ?: 1200) else (profile?.eloShashka ?: 1200)
                    val homeLegalTargets: Map<String, Boolean> = remember(homeSelectedSq, isChessHome, homeChess, homeShashka) {
                        val sel = homeSelectedSq ?: return@remember emptyMap()
                        if (isChessHome) {
                            if (homeChess.status != "active" || homeChess.turn != PlayerColor.W) emptyMap()
                            else ChessEngine.getLegalMoves(homeChess).filter { it.from == sel }.associate { it.to to it.isCapture }
                        } else {
                            if (homeShashka.status != "active" || homeShashka.turn != PlayerColor.W) emptyMap()
                            else ShashkaEngine.getLegalSteps(homeShashka).filter { it.from == sel }.associate { it.to to it.isCapture }
                        }
                    }
                    val homeMandatory: Set<String> = remember(isChessHome, homeShashka) {
                        if (isChessHome || homeShashka.status != "active" || homeShashka.turn != PlayerColor.W) emptySet()
                        else ShashkaEngine.getLegalSteps(homeShashka).filter { it.isCapture }.map { it.from }.toSet()
                    }

                    // ZERO-SCROLL SINGLE-SCREEN TABLETOP ARENA HOME
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Compact Player Game HUD (No banking cards)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.verticalGradient(listOf(AppColors.WoodMid, AppColors.WoodDark)))
                                    .border(1.4.dp, GoldPrimary.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                                    .clickable { activeTab = BottomTab.PROFILE }
                                    .padding(start = 4.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerAvatar(
                                    username = profile?.username ?: "Player",
                                    avatarId = profile?.avatarId ?: "crown",
                                    size = 30.dp,
                                    ringColor = GoldBright
                                )
                                Column {
                                    Text(
                                        text = profile?.username ?: "Guest",
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "★ $myEloHome ELO",
                                        color = GoldBright,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.verticalGradient(listOf(AppColors.WoodMid, AppColors.WoodDark)))
                                        .border(1.2.dp, AppColors.WoodBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            dailyChallenge?.let { dc ->
                                                dailyState = ChessEngine.fromFen(dc.fen)
                                                dailySelected = null
                                                dailyFeedback = null
                                                dailyShowHint = false
                                                showDailyDialog = true
                                            } ?: toast("Daily challenge loading...")
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Extension, contentDescription = "Daily Puzzle", tint = GoldBright, modifier = Modifier.size(18.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.verticalGradient(listOf(AppColors.WoodMid, AppColors.WoodDark)))
                                        .border(1.2.dp, AppColors.WoodBorder, RoundedCornerShape(10.dp))
                                        .clickable { overlay = OverlayMode.TOURNAMENTS },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.EmojiEvents, contentDescription = "Tournaments", tint = GoldBright, modifier = Modifier.size(18.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.verticalGradient(listOf(AppColors.WoodMid, AppColors.WoodDark)))
                                        .border(1.2.dp, AppColors.WoodBorder, RoundedCornerShape(10.dp))
                                        .clickable { showAppSettingsDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // 2. Carved Wooden Chess / Shashka Selector Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppColors.WoodDark)
                                .border(1.2.dp, AppColors.WoodBorder.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("chess" to "♛  ${Strings.get(locale, "filterChess").uppercase()}", "shashka" to "◎  SHASHKA 8×8").forEach { (id, title) ->
                                val selected = setupGame == id
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                selected && id == "chess" -> AppColors.GoldGradient
                                                selected && id == "shashka" -> AppColors.EmeraldGradient
                                                else -> Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                            }
                                        )
                                        .clickable {
                                            setupGame = id
                                            homeSelectedSq = null
                                            homeLastMove = null
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        color = if (selected) AppColors.WoodDark else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // 3. Instant Playable 8x8 Board Centerpiece (Fits cleanly with ZERO scrolling!)
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val frameWidth = minOf(maxWidth, (maxHeight - 28.dp).coerceAtLeast(180.dp))
                            Column(
                                modifier = Modifier.width(frameWidth),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val homeStatus = if (isChessHome) homeChess.status else homeShashka.status
                                val homeTurn = if (isChessHome) homeChess.turn else homeShashka.turn
                                val statusText = when {
                                    homeStatus == "white_wins" -> "Victory! You Won"
                                    homeStatus == "black_wins" -> "Bot Wins • Reset"
                                    homeStatus == "draw" -> "Draw • Reset"
                                    homeTurn == PlayerColor.W -> "Instant Play • Your Move"
                                    else -> "Bot Thinking..."
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = statusText,
                                        color = if (homeStatus == "white_wins") EmeraldBright else GoldBright,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "↺ Reset",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable {
                                                if (isChessHome) homeChess = ChessEngine.initialState()
                                                else homeShashka = ShashkaEngine.initialState()
                                                homeSelectedSq = null
                                                homeLastMove = null
                                            }
                                        )
                                        Text(
                                            text = "⤢ Fullscreen",
                                            color = EmeraldBright,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { expandHomeBoardToArena() }
                                        )
                                    }
                                }

                                MarbleBoard(
                                    gameType = setupGame,
                                    orientation = PlayerColor.W,
                                    turn = homeTurn,
                                    canInteract = homeStatus == "active" && homeTurn == PlayerColor.W,
                                    shashkaBoard = homeShashka.board,
                                    chessBoard = homeChess.board,
                                    chessInCheck = isChessHome && homeChess.inCheck,
                                    selectedSquare = homeSelectedSq,
                                    legalTargets = homeLegalTargets,
                                    mandatorySources = homeMandatory,
                                    lastMove = homeLastMove,
                                    isNight = true,
                                    onSquareTap = { sq ->
                                        if (isChessHome) {
                                            if (homeSelectedSq != null && homeLegalTargets.containsKey(sq)) {
                                                val from = homeSelectedSq!!
                                                val legals = ChessEngine.getLegalMoves(homeChess).filter { it.from == from && it.to == sq }
                                                if (legals.any { it.promotion != null }) {
                                                    homePendingPromo = from to sq
                                                } else {
                                                    val mv = legals.firstOrNull()
                                                    ChessEngine.applyMove(homeChess, from, sq, mv?.promotion)?.let { next ->
                                                        if (mv?.isCapture == true) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                                                        homeChess = next
                                                        homeLastMove = from to sq
                                                    }
                                                }
                                                homeSelectedSq = null
                                            } else {
                                                val hasMoves = ChessEngine.getLegalMoves(homeChess).any { it.from == sq }
                                                homeSelectedSq = if (hasMoves && homeSelectedSq != sq) sq else null
                                            }
                                        } else {
                                            if (homeSelectedSq != null && homeLegalTargets.containsKey(sq)) {
                                                val from = homeSelectedSq!!
                                                val wasCapture = homeLegalTargets[sq] == true
                                                val res = ShashkaEngine.applyStep(homeShashka, from, sq)
                                                if (res != null) {
                                                    if (wasCapture) SoundPlayer.playCapture(soundEnabled) else SoundPlayer.playMove(soundEnabled)
                                                    homeShashka = res.first
                                                    homeLastMove = from to sq
                                                    homeSelectedSq = if (res.second) sq else null
                                                }
                                            } else if (homeShashka.chainSquare == null) {
                                                val hasSteps = ShashkaEngine.getLegalSteps(homeShashka).any { it.from == sq }
                                                homeSelectedSq = if (hasSteps && homeSelectedSq != sq) sq else null
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // 4. Quick Carved Time-Control & Bot Difficulty Pills
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("3+2", "5+0", "10+0").forEach { tc ->
                                val active = setupTimeControl == tc
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) GoldPrimary.copy(alpha = 0.22f) else AppColors.WoodDark.copy(alpha = 0.85f))
                                        .border(1.2.dp, if (active) GoldPrimary else AppColors.WoodBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .clickable { setupTimeControl = tc }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(tc, color = if (active) GoldBright else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1.25f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppColors.BgElevated)
                                    .border(1.2.dp, EmeraldPrimary.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .clickable { overlay = OverlayMode.BOT_SETUP }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "AI: ${setupBotDifficulty.label}",
                                    color = EmeraldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 5. Tactile 3D Beveled Game Action Buttons (Always visible at bottom!)
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            TactileGameButton(
                                modifier = Modifier.fillMaxWidth(),
                                style = if (isChessHome) TactileStyle.GOLD else TactileStyle.EMERALD,
                                lipDepth = 4.dp,
                                onClick = {
                                    if (client.joinQueue(setupGame, setupTimeControl, profile?.isGuest == false)) {
                                        searchElapsed = 0
                                        overlay = OverlayMode.MATCHMAKING
                                    } else {
                                        toast("Connecting to server... please try again")
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "⚔  PLAY ONLINE (${setupTimeControl})",
                                        color = AppColors.WoodDark,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x28000000))
                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "$onlineCount online ›",
                                            color = AppColors.WoodDark,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                TactileGameButton(
                                    modifier = Modifier.weight(1f),
                                    style = if (isChessHome) TactileStyle.EMERALD else TactileStyle.GOLD,
                                    lipDepth = 4.dp,
                                    onClick = { startLocalBotMatch() }
                                ) {
                                    Text(
                                        text = "🤖  VS BOT",
                                        color = AppColors.WoodDark,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                TactileGameButton(
                                    modifier = Modifier.weight(1f),
                                    style = TactileStyle.WOOD,
                                    lipDepth = 4.dp,
                                    onClick = { showHomeFriendDialog = true }
                                ) {
                                    Text(
                                        text = "🤝  FRIEND",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }

                BottomTab.RANKINGS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = GoldBright)
                                Text("Rankings", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text(
                                text = "Refresh",
                                color = GoldBright,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    scope.launch {
                                        rankLoading = true
                                        val (p, r) = client.fetchLeaderboard(serverUrl, rankScope, token)
                                        leaderboard = p
                                        myRank = r
                                        rankLoading = false
                                    }
                                }
                            )
                        }

                        // Filter Tabs: Overall / Chess / Checkers
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "overall" to Strings.get(locale, "filterOverall"),
                                "chess" to Strings.get(locale, "filterChess"),
                                "shashka" to Strings.get(locale, "filterCheckers")
                            ).forEach { (id, lbl) ->
                                val active = rankScope == id
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (active) GoldPrimary else BgCard)
                                        .border(1.dp, if (active) GoldBright else BorderMain, RoundedCornerShape(20.dp))
                                        .clickable { rankScope = id }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = if (active) BgDeep else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        if (rankLoading) {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = GoldPrimary)
                            }
                        } else if (leaderboard.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(BgCard)
                                    .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("No ranked players yet", color = TextPrimary, fontWeight = FontWeight.Bold)
                                Text("Sign in and play online to claim #1!", color = TextSecondary, fontSize = 12.sp)
                                Button(
                                    onClick = { showAuthDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                                ) { Text("Create Account", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
                            }
                        } else {
                            // Top 3 Metallic Podium with Avatars & Crown
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                listOf(1 to 2, 0 to 1, 2 to 3).forEach { (idx, pos) ->
                                    val p = leaderboard.getOrNull(idx)
                                    if (p != null) {
                                        val elo = when (rankScope) {
                                            "chess" -> p.eloChess
                                            "shashka" -> p.eloShashka
                                            else -> p.overallElo
                                        }
                                        val medalColor = when (pos) {
                                            1 -> AppColors.MedalGold
                                            2 -> AppColors.MedalSilver
                                            else -> AppColors.MedalBronze
                                        }
                                        val topTint = when (pos) {
                                            1 -> Color(0xFF4D390D)
                                            2 -> Color(0xFF28354A)
                                            else -> Color(0xFF3E2616)
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            if (pos == 1) {
                                                Icon(
                                                    imageVector = Icons.Rounded.WorkspacePremium,
                                                    contentDescription = "Crown",
                                                    tint = AppColors.MedalGold,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            PlayerAvatar(
                                                username = p.username,
                                                avatarId = p.avatarId,
                                                size = if (pos == 1) 52.dp else 42.dp,
                                                ringColor = medalColor
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Brush.verticalGradient(listOf(topTint, BgCard)))
                                                    .border(1.4.dp, medalColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                                                    .padding(vertical = if (pos == 1) 14.dp else 9.dp, horizontal = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text("$pos", color = medalColor, fontSize = if (pos == 1) 22.sp else 18.sp, fontWeight = FontWeight.ExtraBold)
                                                Text(p.username, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("★ $elo", color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(leaderboard.drop(3)) { i, p ->
                                    val elo = when (rankScope) {
                                        "chess" -> p.eloChess
                                        "shashka" -> p.eloShashka
                                        else -> p.overallElo
                                    }
                                    val delta = if (rankScope == "shashka") p.lastEloDeltaShashka else p.lastEloDeltaChess
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(BgCard)
                                            .border(
                                                1.dp,
                                                if (p.id == profile?.id) GoldPrimary else BorderMuted,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("${i + 4}", color = TextSecondary, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                                            PlayerAvatar(username = p.username, avatarId = p.avatarId, size = 30.dp)
                                            Text(p.username, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("★ $elo", color = GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                            Text(
                                                text = if (delta > 0) "↑+$delta" else if (delta < 0) "↓$delta" else "—",
                                                color = if (delta > 0) SuccessGreen else if (delta < 0) DangerRed else TextMuted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Pinned current user row
                        profile?.let { me ->
                            val myElo = when (rankScope) {
                                "chess" -> me.eloChess
                                "shashka" -> me.eloShashka
                                else -> me.overallElo
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(BgElevated)
                                    .border(1.4.dp, GoldPrimary, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${myRank?.let { "#$it" } ?: "—"}  ${me.username}", color = TextPrimary, fontWeight = FontWeight.ExtraBold)
                                Text("★ $myElo", color = GoldBright, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                BottomTab.FRIENDS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Friends", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

                        OutlinedTextField(
                            value = friendSearch,
                            onValueChange = { q ->
                                friendSearch = q
                                if (q.trim().length >= 2) {
                                    friendSearching = true
                                    scope.launch {
                                        searchResults = client.searchPlayers(serverUrl, q).filter { it.id != profile?.id }
                                        friendSearching = false
                                    }
                                } else {
                                    friendSearching = false
                                    searchResults = emptyList()
                                }
                            },
                            placeholder = { Text(Strings.get(locale, "searchPlayersHint"), color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = BorderMain
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (friendSearching) {
                            Text("Searching players...", color = TextSecondary, fontSize = 12.sp)
                        } else if (friendSearch.trim().length >= 2 && searchResults.isEmpty()) {
                            Text("No players found matching \"$friendSearch\". Try their username or ID.", color = TextMuted, fontSize = 12.sp)
                        }

                        searchResults.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BgCard)
                                    .border(1.dp, BorderMuted, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                    PlayerAvatar(username = p.username, avatarId = p.avatarId, size = 36.dp, online = p.online)
                                    Column {
                                        Text("${p.username} (${p.shortId})", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Chess ${p.eloChess} • Checkers ${p.eloShashka}", color = TextSecondary, fontSize = 11.sp)
                                    }
                                }
                                Button(
                                    onClick = {
                                        val tok = token ?: return@Button
                                        scope.launch {
                                            if (client.sendFriendRequest(serverUrl, tok, p.id)) toast("Friend request sent!")
                                            else toast("Could not send request — check connection")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) { Text("Add", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }
                        }

                        if (friendRequests.isNotEmpty()) {
                            Text("Friend Requests", color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            friendRequests.forEach { r ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(BgCard)
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(r.username, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val tok = token ?: return@Button
                                                scope.launch {
                                                    client.respondFriend(serverUrl, tok, r.id, true)
                                                    val (fl, rl) = client.fetchFriends(serverUrl, tok)
                                                    friends = fl; friendRequests = rl
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                        ) { Text("Accept", color = BgDeep, fontSize = 11.sp) }
                                    }
                                }
                            }
                        }

                        // Private Room Invite Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(BgCard)
                                .border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Play a Friend via Room Code", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (!client.createFriendRoom("chess", setupTimeControl)) toast("Connecting to server... please try again")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                    modifier = Modifier.weight(1f)
                                ) { Text(Strings.get(locale, "createChessRoom"), color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                Button(
                                    onClick = {
                                        if (!client.createFriendRoom("shashka", setupTimeControl)) toast("Connecting to server... please try again")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f)
                                ) { Text(Strings.get(locale, "createCheckersRoom"), color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = joinCodeInput,
                                    onValueChange = { joinCodeInput = it.uppercase() },
                                    placeholder = { Text("Code: A7K9P2", color = TextMuted) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedBorderColor = GoldPrimary,
                                        unfocusedBorderColor = BorderMain
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (joinCodeInput.isBlank()) toast("Enter a room code first")
                                        else if (!client.joinRoom(joinCodeInput)) toast("Connecting to server... please try again")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BgElevated)
                                ) { Text("Join", color = GoldBright, fontWeight = FontWeight.Bold) }
                            }
                        }

                        Text("Your Friends (${friends.size})", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (friends.isEmpty()) {
                            Text("No friends added yet.", color = TextMuted, fontSize = 12.sp)
                        } else {
                            friends.forEach { f ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(BgCard)
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(f.username, color = TextPrimary, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (f.online) "● Online" else "Offline",
                                            color = if (f.online) SuccessGreen else TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                if (!client.challengeFriend(f.id, "chess", setupTimeControl)) toast("Connecting to server...")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Chess", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                                        Button(
                                            onClick = {
                                                if (!client.challengeFriend(f.id, "shashka", setupTimeControl)) toast("Connecting to server...")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Checkers", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                BottomTab.PROFILE -> {
                    val me = profile
                    val winRate = if (me != null && me.gamesPlayed > 0) (me.wins * 100 / me.gamesPlayed) else 0
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Profile", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            IconButton(onClick = { showAppSettingsDialog = true }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary)
                            }
                        }

                        // Profile Hero
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(GoldPrimary, GoldDark)))
                                    .border(2.5.dp, GoldBright, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text((me?.username ?: "P").take(1).uppercase(), color = BgDeep, fontSize = 28.sp, fontWeight = FontWeight.Black)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${me?.username ?: "Guest"} ♛", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Text("ID: ${me?.shortId ?: "#10001"}", color = TextMuted, fontSize = 12.sp)
                                Text(me?.bio ?: "Always improving...", color = TextSecondary, fontSize = 12.sp)
                                if (me?.isGuest != false) {
                                    Spacer(Modifier.height(6.dp))
                                    Button(
                                        onClick = { showAuthDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) { Text("Sign In / Save", color = BgDeep, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
                                }
                            }
                        }

                        // 4 Stat Cards
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatCard(Modifier.weight(1f), "${me?.eloChess ?: 1200}", "Chess")
                            StatCard(Modifier.weight(1f), "${me?.eloShashka ?: 1200}", "Checkers")
                            StatCard(Modifier.weight(1f), "${me?.wins ?: 0}", "Wins")
                            StatCard(Modifier.weight(1f), "$winRate%", "Win Rate")
                        }

                        // Profile Sub-tabs: Overview / Achievements / History
                        Row(
                            modifier = Modifier.fillMaxWidth().border(0.6.dp, BorderMuted, RoundedCornerShape(14.dp)).background(BgCard, RoundedCornerShape(14.dp)).padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0 to Strings.get(locale, "tabOverview"),
                                1 to Strings.get(locale, "tabAchievements"),
                                2 to Strings.get(locale, "tabHistory")
                            ).forEach { (idx, label) ->
                                val active = profileSubTab == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) GoldPrimary else Color.Transparent)
                                        .clickable { profileSubTab = idx }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = if (active) BgDeep else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        if (profileSubTab == 0) {
                            // Rating Progress Dual-Line Canvas Chart
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(BgCard)
                                    .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(Strings.get(locale, "ratingProgress"), color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    Text("● Chess  ● Checkers", color = GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                val pts = me?.ratingHistory ?: emptyList()
                                if (pts.isEmpty()) {
                                    Text(
                                        text = Strings.get(locale, "emptyRatingHistory"),
                                        color = TextMuted,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(vertical = 18.dp)
                                    )
                                } else {
                                    val safePts = if (pts.size == 1) listOf(pts[0], pts[0]) else pts
                                    Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                                        val minV = (safePts.minOf { minOf(it.chess, it.shashka) } - 100).coerceAtLeast(400)
                                        val maxV = (safePts.maxOf { maxOf(it.chess, it.shashka) } + 100).coerceAtLeast(minV + 200)
                                        fun yOf(v: Int) = size.height - ((v - minV).toFloat() / (maxV - minV)) * size.height
                                        fun xOf(i: Int) = (i.toFloat() / (safePts.size - 1)) * size.width

                                        val chessPath = Path()
                                        val shashkaPath = Path()
                                        safePts.forEachIndexed { i, p ->
                                            val x = xOf(i)
                                            val yc = yOf(p.chess)
                                            val ys = yOf(p.shashka)
                                            if (i == 0) {
                                                chessPath.moveTo(x, yc)
                                                shashkaPath.moveTo(x, ys)
                                            } else {
                                                chessPath.lineTo(x, yc)
                                                shashkaPath.lineTo(x, ys)
                                            }
                                        }
                                        drawPath(shashkaPath, EmeraldPrimary, style = Stroke(width = 5f, cap = StrokeCap.Round))
                                        drawPath(chessPath, GoldPrimary, style = Stroke(width = 5f, cap = StrokeCap.Round))
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(safePts.first().date.takeLast(5), color = TextMuted, fontSize = 10.sp)
                                        Text(safePts.last().date.takeLast(5), color = TextMuted, fontSize = 10.sp)
                                    }
                                }
                            }

                            // Game Breakdown (Wins / Losses / Draws)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(BgCard)
                                    .border(1.dp, BorderMain, RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${me?.wins ?: 0}", color = SuccessGreen, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                    Text(Strings.get(locale, "totalWins"), color = TextSecondary, fontSize = 10.sp)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${me?.losses ?: 0}", color = DangerRed, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                    Text(Strings.get(locale, "lossesLabel"), color = TextSecondary, fontSize = 10.sp)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${me?.draws ?: 0}", color = TextSecondary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                    Text(Strings.get(locale, "drawsLabel"), color = TextSecondary, fontSize = 10.sp)
                                }
                            }

                            // Top 4 Hexagonal 3D Achievements Preview
                            if (!me?.achievements.isNullOrEmpty()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(Strings.get(locale, "tabAchievements"), color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Text(
                                        text = "${Strings.get(locale, "seeAll")} →",
                                        color = GoldBright,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { profileSubTab = 1 }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    me!!.achievements.take(4).forEach { ach ->
                                        HexAchievementBadge(
                                            id = ach.id,
                                            tier = ach.tier,
                                            unlocked = ach.unlocked,
                                            title = ach.title,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else if (profileSubTab == 1) {
                            // Full Achievements Grid
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (me?.achievements ?: emptyList()).chunked(2).forEach { rowAchs ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rowAchs.forEach { ach ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(BgCard)
                                                    .border(1.dp, if (ach.unlocked) GoldPrimary else BorderMuted, RoundedCornerShape(16.dp))
                                                    .padding(12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                HexAchievementBadge(id = ach.id, tier = ach.tier, unlocked = ach.unlocked, title = ach.title)
                                                Text(ach.description, color = TextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center)
                                                Text("${ach.progress}/${ach.target}", color = GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (rowAchs.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            // History Rows + Summary
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (recentMatches.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(BgCard)
                                            .border(1.dp, BorderMain, RoundedCornerShape(16.dp))
                                            .padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("${Strings.get(locale, "gamesLabel")}: ${me?.gamesPlayed ?: 0}", color = TextPrimary, fontWeight = FontWeight.ExtraBold)
                                        Text(
                                            text = if ((me?.gamesPlayed ?: 0) == 0) Strings.get(locale, "emptyHistory")
                                            else "Wins: ${me?.wins ?: 0} • Losses: ${me?.losses ?: 0} • Draws: ${me?.draws ?: 0}",
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    recentMatches.forEach { m ->
                                        val isW = m.whiteId == me?.id
                                        val opp = if (isW) m.blackName else m.whiteName
                                        val won = (m.status == "white_wins" && isW) || (m.status == "black_wins" && !isW)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(BgCard)
                                                .border(1.dp, BorderMuted, RoundedCornerShape(14.dp))
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("vs $opp", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("${if (m.gameType == "chess") "Chess" else "Checkers"} • ${m.createdAt.take(10)}", color = TextSecondary, fontSize = 11.sp)
                                            }
                                            Text(
                                                text = if (m.status == "draw") "Draw" else if (won) "Victory" else "Defeat",
                                                color = if (m.status == "draw") TextSecondary else if (won) SuccessGreen else DangerRed,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text(Strings.get(locale, "editProfile"), color = GoldBright, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            if (statusBanner != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgElevated)
                        .border(1.dp, GoldPrimary, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(statusBanner!!, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Home Board Pawn Promotion Picker Dialog
    homePendingPromo?.let { (pFrom, pTo) ->
        AlertDialog(
            onDismissRequest = { homePendingPromo = null },
            containerColor = BgCard,
            title = { Text("Promote Pawn", color = GoldBright, fontWeight = FontWeight.ExtraBold) },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf('q' to "♕", 'r' to "♖", 'b' to "♗", 'n' to "♘").forEach { (code, glyph) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgElevated)
                                .border(1.2.dp, GoldPrimary, RoundedCornerShape(14.dp))
                                .clickable {
                                    ChessEngine.applyMove(homeChess, pFrom, pTo, code)?.let { next ->
                                        SoundPlayer.playCapture(soundEnabled)
                                        homeChess = next
                                        homeLastMove = pFrom to pTo
                                    }
                                    homeSelectedSq = null
                                    homePendingPromo = null
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(glyph, color = TextPrimary, fontSize = 26.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { homePendingPromo = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Quick Friend Room Modal from Home
    if (showHomeFriendDialog) {
        AlertDialog(
            onDismissRequest = { showHomeFriendDialog = false },
            containerColor = BgCard,
            title = {
                Text(
                    text = "Play With a Friend (${if (setupGame == "chess") "Chess" else "Shashka"})",
                    color = GoldBright,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TactileGameButton(
                        modifier = Modifier.fillMaxWidth(),
                        style = if (setupGame == "chess") TactileStyle.GOLD else TactileStyle.EMERALD,
                        lipDepth = 3.dp,
                        onClick = {
                            if (client.createFriendRoom(setupGame, setupTimeControl)) {
                                showHomeFriendDialog = false
                            } else {
                                toast("Connecting to server... please try again")
                            }
                        }
                    ) {
                        Text(
                            text = "Create Private Room ($setupTimeControl)",
                            color = AppColors.WoodDark,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase() },
                            placeholder = { Text("Code: A7K9P2", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = BorderMain
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TactileGameButton(
                            modifier = Modifier.width(80.dp),
                            style = TactileStyle.WOOD,
                            lipDepth = 3.dp,
                            onClick = {
                                if (joinCodeInput.isBlank()) toast("Enter a room code")
                                else if (client.joinRoom(joinCodeInput)) showHomeFriendDialog = false
                                else toast("Connecting to server... please try again")
                            }
                        ) {
                            Text("Join", color = GoldBright, fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                    }
                    TextButton(
                        onClick = {
                            showHomeFriendDialog = false
                            activeTab = BottomTab.FRIENDS
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Open Friends List ›", color = EmeraldBright, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHomeFriendDialog = false }) { Text("Close", color = TextSecondary) }
            }
        )
    }

    // Online / Checkers Quick Play Dialog
    if (overlay == OverlayMode.ONLINE_SETUP) {
        AlertDialog(
            onDismissRequest = { overlay = OverlayMode.NONE },
            containerColor = BgCard,
            title = {
                Text(
                    text = if (setupGame == "chess") "Play Chess" else "Play Checkers",
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1+0", "3+2", "5+0", "10+0").forEach { tc ->
                            val active = setupTimeControl == tc
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) GoldPrimary.copy(alpha = 0.2f) else BgNavy)
                                    .border(1.dp, if (active) GoldPrimary else BorderMain, RoundedCornerShape(10.dp))
                                    .clickable { setupTimeControl = tc }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(tc, color = if (active) GoldBright else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (client.joinQueue(setupGame, setupTimeControl, profile?.isGuest == false)) {
                                searchElapsed = 0
                                overlay = OverlayMode.MATCHMAKING
                            } else {
                                toast("Connecting to server... please try again")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (setupGame == "chess") GoldPrimary else EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Find Online Match", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
                    OutlinedButton(
                        onClick = {
                            if (client.createFriendRoom(setupGame, setupTimeControl)) overlay = OverlayMode.NONE
                            else toast("Connecting to server... please try again")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Invite a Friend", color = TextPrimary) }
                    OutlinedButton(
                        onClick = { overlay = OverlayMode.BOT_SETUP },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Play vs Bot", color = EmeraldBright) }
                }
            },
            confirmButton = {
                TextButton(onClick = { overlay = OverlayMode.NONE }) { Text("Close", color = TextSecondary) }
            }
        )
    }

    // Daily Challenge Interactive Puzzle Dialog
    if (showDailyDialog && dailyChallenge != null && dailyState != null) {
        val dc = dailyChallenge!!
        val st = dailyState!!
        val dailyLegals = remember(dailySelected, st) {
            if (dailySelected == null) emptyMap()
            else ChessEngine.getLegalMoves(st).filter { it.from == dailySelected }.associate { it.to to it.isCapture }
        }
        AlertDialog(
            onDismissRequest = { showDailyDialog = false },
            containerColor = BgCard,
            title = { Text(dc.title, color = GoldBright, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dc.subtitle, color = TextSecondary, fontSize = 12.sp)
                    MarbleBoard(
                        gameType = "chess",
                        orientation = PlayerColor.W,
                        turn = PlayerColor.W,
                        canInteract = true,
                        shashkaBoard = null,
                        chessBoard = st.board,
                        chessInCheck = st.inCheck,
                        selectedSquare = dailySelected,
                        legalTargets = dailyLegals,
                        mandatorySources = emptySet(),
                        lastMove = null,
                        hintMove = if (dailyShowHint) dc.solutionFrom to dc.solutionTo else null,
                        isNight = true,
                        onSquareTap = { sq ->
                            if (dc.completed) return@MarbleBoard
                            if (dailySelected != null && dailyLegals.containsKey(sq)) {
                                if (dailySelected == dc.solutionFrom && sq == dc.solutionTo) {
                                    val fromSol = dailySelected!!
                                    dailyState = ChessEngine.applyMove(st, fromSol, sq, 'q') ?: st
                                    dailySelected = null
                                    dailyFeedback = "Checkmate! Daily Challenge Solved!"
                                    SoundPlayer.playCapture(soundEnabled)
                                    val tok = token
                                    if (tok != null) {
                                        scope.launch {
                                            client.completeDailyChallenge(serverUrl, tok, fromSol, sq)?.let { profile = it }
                                            dailyChallenge = dc.copy(completed = true)
                                        }
                                    }
                                } else {
                                    dailyFeedback = "Try finding the forcing checkmate move!"
                                    dailySelected = null
                                }
                            } else {
                                dailySelected = if (ChessEngine.getLegalMoves(st).any { it.from == sq }) sq else null
                            }
                        }
                    )
                    if (dailyFeedback != null) {
                        Text(dailyFeedback!!, color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dailyShowHint = true }) { Text("Hint", color = GoldBright) }
            },
            dismissButton = {
                TextButton(onClick = { showDailyDialog = false }) { Text("Close", color = TextSecondary) }
            }
        )
    }

    // Auth Dialog
    if (showAuthDialog) {
        var isRegister by remember { mutableStateOf(true) }
        var username by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val tfColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = GoldPrimary,
            unfocusedBorderColor = BorderMain,
            focusedLabelColor = GoldBright,
            unfocusedLabelColor = TextSecondary
        )

        AlertDialog(
            onDismissRequest = { showAuthDialog = false },
            containerColor = BgCard,
            title = { Text(if (isRegister) "Create Account" else "Sign In", color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { isRegister = true }) { Text("Register", color = if (isRegister) GoldBright else TextSecondary) }
                        TextButton(onClick = { isRegister = false }) { Text("Sign In", color = if (!isRegister) GoldBright else TextSecondary) }
                    }
                    if (isRegister) {
                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, colors = tfColors)
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(if (isRegister) "Email" else "Email or Username") }, singleLine = true, colors = tfColors)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, colors = tfColors)
                    if (error != null) Text(error!!, color = DangerRed, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = client.auth(serverUrl, isRegister, username, email, password, token)
                            res.onSuccess { (tok, user) ->
                                token = tok; profile = user
                                prefs.edit().putString("auth_token", tok).apply()
                                showAuthDialog = false
                                toast("Welcome, ${user.username}!")
                            }.onFailure { error = it.message }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                ) { Text("Continue", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = { TextButton(onClick = { showAuthDialog = false }) { Text("Cancel", color = TextSecondary) } }
        )
    }

    // Edit Profile Dialog
    if (showEditProfileDialog) {
        var newName by remember { mutableStateOf(profile?.username ?: "") }
        var newBio by remember { mutableStateOf(profile?.bio ?: "Always improving...") }
        var newAvatar by remember { mutableStateOf(profile?.avatarId ?: "crown") }
        val tfColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = GoldPrimary,
            unfocusedBorderColor = BorderMain,
            focusedLabelColor = GoldBright,
            unfocusedLabelColor = TextSecondary
        )
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = BgCard,
            title = { Text(Strings.get(locale, "editProfile"), color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("crown", "knight", "emerald", "crimson", "violet", "cyan").forEach { av ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .border(
                                        if (newAvatar == av) 2.dp else 0.dp,
                                        if (newAvatar == av) GoldBright else Color.Transparent,
                                        CircleShape
                                    )
                                    .clickable { newAvatar = av }
                                    .padding(2.dp)
                            ) {
                                PlayerAvatar(username = newName.ifBlank { "P" }, avatarId = av, size = 34.dp)
                            }
                        }
                    }
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Username") }, singleLine = true, colors = tfColors)
                    OutlinedTextField(value = newBio, onValueChange = { newBio = it }, label = { Text("Bio") }, singleLine = true, colors = tfColors)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tok = token ?: return@Button
                        scope.launch {
                            client.updateProfile(serverUrl, tok, newName, newBio, newAvatar)?.let {
                                profile = it
                                showEditProfileDialog = false
                                toast("Profile saved!")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                ) { Text("Save", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = { TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel", color = TextSecondary) } }
        )
    }

    // Online Players Modal Sheet
    if (showOnlineSheet) {
        AlertDialog(
            onDismissRequest = { showOnlineSheet = false },
            containerColor = BgCard,
            title = { Text("${Strings.get(locale, "onlinePlayers")} ($onlineCount)", color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (onlinePlayers.isEmpty()) {
                        Text("No other players connected right now.", color = TextMuted, fontSize = 12.sp)
                    } else {
                        onlinePlayers.forEach { op ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PlayerAvatar(username = op.username, avatarId = op.avatarId, size = 32.dp, online = true)
                                    Text(op.username, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Text("★ ${op.eloChess}", color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showOnlineSheet = false }) { Text("Close", color = GoldBright) } }
        )
    }

    // Break / Prayer 30-min Reminder Dialog
    if (showBreakDialog) {
        AlertDialog(
            onDismissRequest = { showBreakDialog = false },
            containerColor = BgCard,
            title = { Text(Strings.get(locale, "breakDialogTitle"), color = GoldBright, fontWeight = FontWeight.ExtraBold) },
            text = { Text(Strings.get(locale, "breakDialogBody"), color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = { showBreakDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) { Text("OK", color = BgDeep, fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Incoming Live Friend Challenge Dialog
    incomingChallenge?.let { ch ->
        AlertDialog(
            onDismissRequest = { incomingChallenge = null },
            containerColor = BgCard,
            title = {
                Text(
                    text = "${ch.fromUsername} challenges you!",
                    color = GoldBright,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "${if (ch.gameType == "chess") "Chess" else "Checkers"} • ${ch.timeControlId} • Room ${ch.code}",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        client.joinRoom(ch.code)
                        incomingChallenge = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (ch.gameType == "chess") GoldPrimary else EmeraldPrimary
                    )
                ) { Text("Accept & Play", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = {
                TextButton(onClick = { incomingChallenge = null }) {
                    Text("Decline", color = TextSecondary)
                }
            }
        )
    }

    // App Settings Dialog
    if (showAppSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showAppSettingsDialog = false },
            containerColor = BgCard,
            title = { Text("Settings", color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Sound & Haptics", color = TextPrimary)
                        Switch(checked = soundEnabled, onCheckedChange = {
                            soundEnabled = it
                            prefs.edit().putBoolean("sound", it).apply()
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Break / Prayer Reminder", color = TextPrimary)
                        Switch(checked = breakReminder, onCheckedChange = {
                            breakReminder = it
                            prefs.edit().putBoolean("break_reminder", it).apply()
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(Strings.get(locale, "reducedMotion"), color = TextPrimary)
                        Switch(checked = reducedMotion, onCheckedChange = {
                            reducedMotion = it
                            prefs.edit().putBoolean("reduced_motion", it).apply()
                        })
                    }
                    Text(Strings.get(locale, "language"), color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLocale.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { loc ->
                                    val sel = locale == loc
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) GoldPrimary else BgNavy)
                                            .border(1.dp, if (sel) GoldBright else BorderMain, RoundedCornerShape(10.dp))
                                            .clickable {
                                                locale = loc
                                                prefs.edit().putString("locale", loc.code).apply()
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(loc.nativeName, color = if (sel) BgDeep else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = BorderMuted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Version v${BuildConfig.VERSION_NAME}", color = TextSecondary, fontSize = 12.sp)
                        TextButton(onClick = {
                            scope.launch {
                                val rel = AppUpdater.checkForUpdate(serverUrl)
                                if (rel != null) {
                                    showAppSettingsDialog = false
                                    availableUpdate = rel
                                } else {
                                    toast("App is up to date (v${BuildConfig.VERSION_NAME})")
                                }
                            }
                        }) {
                            Text("Check for Updates", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppSettingsDialog = false }) { Text("Done", color = GoldBright) } }
        )
    }

    // In-App Self-Update Dialog
    availableUpdate?.let { rel ->
        AlertDialog(
            onDismissRequest = {
                if (!rel.forceUpdate && !isDownloadingUpdate) availableUpdate = null
            },
            containerColor = BgCard,
            title = {
                Text(
                    text = "Update Available • v${rel.versionName}",
                    color = GoldBright,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (rel.releaseNotes.isNotBlank()) {
                        Text(rel.releaseNotes, color = TextSecondary, fontSize = 12.sp)
                    }
                    if (rel.sizeBytes > 0L) {
                        val mb = "%.1f MB".format(rel.sizeBytes / (1024f * 1024f))
                        Text("Download size: $mb", color = TextMuted, fontSize = 11.sp)
                    }
                    if (needsInstallPermission) {
                        Text(
                            "Allow \"Install unknown apps\" in Android Settings, then tap Update Now again.",
                            color = GoldBright,
                            fontSize = 12.sp
                        )
                    }
                    if (isDownloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            color = EmeraldBright,
                            trackColor = BorderMuted,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text("${(updateProgress * 100).toInt()}%", color = EmeraldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (updateError != null) {
                        Text(updateError!!, color = DangerRed, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        if (!AppUpdater.canInstallPackages(context)) {
                            needsInstallPermission = true
                            AppUpdater.openInstallPermissionSettings(context)
                            return@Button
                        }
                        needsInstallPermission = false
                        updateError = null
                        updateProgress = 0f
                        isDownloadingUpdate = true
                        scope.launch {
                            val res = AppUpdater.downloadAndVerifyApk(context, rel) { p ->
                                updateProgress = p
                            }
                            isDownloadingUpdate = false
                            res.onSuccess { file ->
                                AppUpdater.launchInstaller(context, file)
                            }.onFailure { err ->
                                updateError = err.message ?: "Update failed"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text(
                        text = if (isDownloadingUpdate) "Downloading..." else "Update Now",
                        color = BgDeep,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            },
            dismissButton = {
                if (!rel.forceUpdate && !isDownloadingUpdate) {
                    TextButton(onClick = { availableUpdate = null }) {
                        Text("Later", color = TextSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun BottomNavItem(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (active) GoldPrimary.copy(alpha = 0.22f) else Color.Transparent)
                .border(
                    1.dp,
                    if (active) GoldPrimary.copy(alpha = 0.65f) else Color.Transparent,
                    RoundedCornerShape(999.dp)
                )
                .padding(horizontal = 12.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (active) GoldBright else TextMuted, modifier = Modifier.size(20.dp))
        }
        Text(label, color = if (active) GoldBright else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ArenaActionButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatCard(modifier: Modifier, value: String, label: String) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(BgCard)
            .border(1.dp, BorderMain, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}
