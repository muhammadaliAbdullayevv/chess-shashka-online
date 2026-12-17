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

// Exact v4 Premium Gaming Color System
private val BgDeep = Color(0xFF080F1E)
private val BgNavy = Color(0xFF0B1426)
private val BgSecondary = Color(0xFF101C30)
private val BgCard = Color(0xFF111E32)
private val BgElevated = Color(0xFF17243A)
private val BorderMain = Color(0xFF263752)
private val BorderMuted = Color(0xFF1C2B43)

private val GoldPrimary = Color(0xFFF5B923)
private val GoldBright = Color(0xFFFFD34D)
private val GoldDark = Color(0xFFC58A13)

private val EmeraldPrimary = Color(0xFF00C878)
private val EmeraldBright = Color(0xFF19E68C)
private val EmeraldDark = Color(0xFF006B4B)

private val TextPrimary = Color(0xFFF7F9FF)
private val TextSecondary = Color(0xFFA9B6CC)
private val TextMuted = Color(0xFF71819B)
private val SuccessGreen = Color(0xFF20D47A)
private val DangerRed = Color(0xFFFF5268)
private val InfoBlue = Color(0xFF4D9CFF)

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

    // Bootstrap auth + socket + home data
    LaunchedEffect(serverUrl) {
        val authRes = client.ensureGuest(serverUrl, token)
        if (authRes != null) {
            token = authRes.first
            profile = authRes.second
            prefs.edit().putString("auth_token", authRes.first).apply()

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
                    overlay = OverlayMode.ARENA
                },
                onEmote = { ev ->
                    if (!emotesMuted) {
                        activeEmoteBanner = Strings.get(locale, ev.emote)
                    }
                },
                onError = { err -> toast(err) }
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
                        localChess = next
                        lastMove = mv.from to mv.to
                    }
                }
            } else {
                val steps = ShashkaEngine.chooseBotTurn(localShashka, setupBotDifficulty)
                if (!steps.isNullOrEmpty()) {
                    var st = localShashka
                    for (s in steps) {
                        st = ShashkaEngine.applyStep(st, s.first, s.second)?.first ?: break
                        lastMove = s.first to s.second
                    }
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
                if (turn == PlayerColor.W) localWhiteTimeMs = (localWhiteTimeMs - 1000L).coerceAtLeast(0L)
                else localBlackTimeMs = (localBlackTimeMs - 1000L).coerceAtLeast(0L)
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
            Brush.verticalGradient(listOf(Color(0xFF132240), BgDeep))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF0A2E23), Color(0xFF061512)))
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
                            if (isLocalBot) {
                                if (isChess) {
                                    val prev = localChess
                                    val next = ChessEngine.applyMove(prev, selectedSquare!!, sq, 'q')
                                    if (next != null) {
                                        chessUndoStack = chessUndoStack + prev
                                        localChess = next
                                        lastMove = selectedSquare!! to sq
                                        selectedSquare = null
                                    }
                                } else {
                                    val prev = localShashka
                                    val next = ShashkaEngine.applyStep(prev, selectedSquare!!, sq)?.first
                                    if (next != null) {
                                        shashkaUndoStack = shashkaUndoStack + prev
                                        localShashka = next
                                        lastMove = selectedSquare!! to sq
                                        selectedSquare = if (next.chainSquare != null) sq else null
                                    }
                                }
                            } else {
                                onlineRoom?.let { r ->
                                    client.sendMove(r.roomId, selectedSquare!!, sq, if (isChess) 'q' else null)
                                    lastMove = selectedSquare!! to sq
                                    selectedSquare = null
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDeep)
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

            Button(
                onClick = { startLocalBotMatch() },
                colors = ButtonDefaults.buttonColors(containerColor = if (setupGame == "chess") GoldPrimary else EmeraldPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Start ${if (setupGame == "chess") "Chess" else "Checkers"} vs Bot",
                    color = BgDeep,
                    fontWeight = FontWeight.ExtraBold,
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
    // MAIN SCAFFOLD WITH 4-TAB BOTTOM NAVIGATION (HOME, RANKINGS, FRIENDS, PROFILE)
    // =========================================================================
    Scaffold(
        containerColor = BgDeep,
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgNavy)
                    .border(0.8.dp, BorderMuted)
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavItem(Icons.Rounded.Home, "Home", activeTab == BottomTab.HOME) { activeTab = BottomTab.HOME }
                BottomNavItem(Icons.Rounded.EmojiEvents, "Rankings", activeTab == BottomTab.RANKINGS) { activeTab = BottomTab.RANKINGS }
                BottomNavItem(Icons.Rounded.Groups, "Friends", activeTab == BottomTab.FRIENDS) { activeTab = BottomTab.FRIENDS }
                BottomNavItem(Icons.Rounded.Person, "Profile", activeTab == BottomTab.PROFILE) { activeTab = BottomTab.PROFILE }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            when (activeTab) {
                BottomTab.HOME -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Home Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(GoldBright, GoldDark))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("♛", color = BgDeep, fontSize = 20.sp, fontWeight = FontWeight.Black)
                                }
                                Column {
                                    Text("Chess &", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp)
                                    Text("Checkers", color = GoldBright, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(BgCard)
                                        .border(1.dp, BorderMain, RoundedCornerShape(12.dp))
                                        .clickable { toast("Daily Challenge ready!") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = TextPrimary, modifier = Modifier.size(20.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(BgCard)
                                        .border(1.dp, BorderMain, RoundedCornerShape(12.dp))
                                        .clickable { showAppSettingsDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }

                        // Cinematic 3D Hero Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(195.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .border(1.dp, BorderMain, RoundedCornerShape(22.dp))
                        ) {
                            Image(
                                painter = painterResource(R.drawable.hero_arena),
                                contentDescription = "Chess & Checkers 3D Arena",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, BgDeep.copy(alpha = 0.55f), BgDeep.copy(alpha = 0.92f))
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = TextPrimary)) { append("Think. Play. ") }
                                        withStyle(SpanStyle(color = GoldBright)) { append("Win.") }
                                    },
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Two classic games. One amazing experience.",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 2x2 Interactive Game Cards
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeModeCard(
                                modifier = Modifier.weight(1f),
                                title = "Play Online",
                                subtitle = "Challenge players worldwide",
                                accent = GoldPrimary,
                                topGradient = Color(0xFF12362C),
                                onClick = {
                                    setupGame = "chess"
                                    overlay = OverlayMode.ONLINE_SETUP
                                },
                                iconContent = {
                                    Text("♔", color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                                }
                            )
                            HomeModeCard(
                                modifier = Modifier.weight(1f),
                                title = "Play with Bot",
                                subtitle = "Improve your skills vs AI",
                                accent = EmeraldPrimary,
                                topGradient = Color(0xFF0E383A),
                                onClick = { overlay = OverlayMode.BOT_SETUP },
                                iconContent = {
                                    Image(
                                        painter = painterResource(R.drawable.ai_robot),
                                        contentDescription = "AI Robot",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeModeCard(
                                modifier = Modifier.weight(1f),
                                title = "Play Checkers",
                                subtitle = "Classic Uzbekistan 8×8",
                                accent = EmeraldPrimary,
                                topGradient = Color(0xFF2E3818),
                                onClick = {
                                    setupGame = "shashka"
                                    overlay = OverlayMode.ONLINE_SETUP
                                },
                                iconContent = {
                                    Text("⛃⛁", color = EmeraldBright, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                                }
                            )
                            HomeModeCard(
                                modifier = Modifier.weight(1f),
                                title = "Tournaments",
                                subtitle = "Join club competitions",
                                accent = GoldPrimary,
                                topGradient = Color(0xFF473110),
                                onClick = { overlay = OverlayMode.TOURNAMENTS },
                                iconContent = {
                                    Image(
                                        painter = painterResource(R.drawable.gold_trophy),
                                        contentDescription = "Tournaments",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                }
                            )
                        }

                        // Daily Challenge Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(BgCard)
                                .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                                .clickable {
                                    dailyChallenge?.let { dc ->
                                        dailyState = ChessEngine.fromFen(dc.fen)
                                        dailySelected = null
                                        dailyFeedback = null
                                        dailyShowHint = false
                                        showDailyDialog = true
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(GoldPrimary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = GoldBright)
                                }
                                Column {
                                    Text("Daily Challenge", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    Text(
                                        text = dailyChallenge?.title ?: "Solve today's tactical puzzle!",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(GoldBright, GoldPrimary)))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (dailyChallenge?.completed == true) "Solved" else "Play ›",
                                    color = BgDeep,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Live Online Players Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(BgCard)
                                .border(1.dp, BorderMain, RoundedCornerShape(18.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(EmeraldPrimary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = EmeraldBright)
                                }
                                Column {
                                    Text("Online Players", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    Text("● $onlineCount online now", color = SuccessGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(
                                text = "${onlinePlayers.size} active ›",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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
                            listOf("overall" to "Overall", "chess" to "Chess", "shashka" to "Checkers").forEach { (id, lbl) ->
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
                            // Top 3 Podium
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                        val accent = when (pos) {
                                            1 -> GoldBright
                                            2 -> Color(0xFFCBD5E1)
                                            else -> Color(0xFFEA9B52)
                                        }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(BgCard)
                                                .border(1.4.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                                .padding(vertical = if (pos == 1) 16.dp else 10.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("#$pos", color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(p.username, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("★ $elo", color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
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
                                            Text("${i + 4}", color = TextSecondary, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                                            Text(p.username, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                                    scope.launch {
                                        searchResults = client.searchPlayers(serverUrl, q).filter { it.id != profile?.id }
                                    }
                                } else searchResults = emptyList()
                            },
                            placeholder = { Text("Search players by username...", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = BorderMain
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        searchResults.forEach { p ->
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
                                    Text(p.username, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text("Chess ${p.eloChess} • Checkers ${p.eloShashka}", color = TextSecondary, fontSize = 11.sp)
                                }
                                Button(
                                    onClick = {
                                        val tok = token ?: return@Button
                                        scope.launch {
                                            if (client.sendFriendRequest(serverUrl, tok, p.id)) toast("Request sent!")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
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
                                    onClick = { client.createFriendRoom("chess", setupTimeControl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Chess Room", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                Button(
                                    onClick = { client.createFriendRoom("shashka", setupTimeControl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Checkers Room", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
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
                                    onClick = { if (joinCodeInput.isNotBlank()) client.joinRoom(joinCodeInput) },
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
                                    Button(
                                        onClick = { client.createFriendRoom("chess", setupTimeControl) },
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                                    ) { Text("Challenge", color = BgDeep, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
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
                                Text("Rating Progress", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text("● Chess  ● Checkers", color = GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            val pts = me?.ratingHistory?.takeIf { it.isNotEmpty() }
                                ?: listOf(RatingPoint("Now", me?.eloChess ?: 1200, me?.eloShashka ?: 1200))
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
                        }

                        // Achievements Grid
                        if (!me?.achievements.isNullOrEmpty()) {
                            Text("Achievements", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                me!!.achievements.take(4).forEach { ach ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(BgCard)
                                            .border(
                                                1.dp,
                                                if (ach.unlocked) GoldPrimary else BorderMuted,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = if (ach.unlocked) "🏆" else "🔒",
                                            fontSize = 20.sp
                                        )
                                        Text(
                                            text = ach.title,
                                            color = if (ach.unlocked) TextPrimary else TextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text("Edit Profile", color = GoldBright, fontWeight = FontWeight.Bold) }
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
                            client.joinQueue(setupGame, setupTimeControl, profile?.isGuest == false)
                            searchElapsed = 0
                            overlay = OverlayMode.MATCHMAKING
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (setupGame == "chess") GoldPrimary else EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Find Online Match", color = BgDeep, fontWeight = FontWeight.ExtraBold) }
                    OutlinedButton(
                        onClick = {
                            client.createFriendRoom(setupGame, setupTimeControl)
                            overlay = OverlayMode.NONE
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
                            if (dailySelected != null && dailyLegals.containsKey(sq)) {
                                if (dailySelected == dc.solutionFrom && sq == dc.solutionTo) {
                                    dailyState = ChessEngine.applyMove(st, dailySelected!!, sq, 'q') ?: st
                                    dailySelected = null
                                    dailyFeedback = "Checkmate! Daily Challenge Solved!"
                                    val tok = token
                                    if (tok != null) {
                                        scope.launch {
                                            client.completeDailyChallenge(serverUrl, tok)?.let { profile = it }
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
                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true)
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(if (isRegister) "Email" else "Email or Username") }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true)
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
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = BgCard,
            title = { Text("Edit Profile", color = TextPrimary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = newBio, onValueChange = { newBio = it }, label = { Text("Bio") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tok = token ?: return@Button
                        scope.launch {
                            client.updateProfile(serverUrl, tok, newName, newBio, profile?.avatarId ?: "crown")?.let {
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
                    Text("Language", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLocale.entries.forEach { loc ->
                            val sel = locale == loc
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) GoldPrimary else BgNavy)
                                    .clickable {
                                        locale = loc
                                        prefs.edit().putString("locale", loc.code).apply()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(loc.nativeName.take(4), color = if (sel) BgDeep else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppSettingsDialog = false }) { Text("Done", color = GoldBright) } }
        )
    }
}

@Composable
private fun HomeModeCard(
    modifier: Modifier,
    title: String,
    subtitle: String,
    accent: Color,
    topGradient: Color,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .height(166.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(topGradient, BgCard)))
            .border(1.2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.height(62.dp), contentAlignment = Alignment.Center) {
                iconContent()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, textAlign = TextAlign.Center)
                Text(subtitle, color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp, maxLines = 2)
            }
        }
    }
}

@Composable
private fun BottomNavItem(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (active) GoldBright else TextMuted, modifier = Modifier.size(22.dp))
        Text(label, color = if (active) GoldBright else TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
