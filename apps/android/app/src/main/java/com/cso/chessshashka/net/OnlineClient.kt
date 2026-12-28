package com.cso.chessshashka.net

import com.cso.chessshashka.engine.PlayerColor
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RatingPoint(
    val date: String,
    val chess: Int,
    val shashka: Int
)

data class AchievementInfo(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val progress: Int,
    val target: Int,
    val tier: String
)

data class UserProfile(
    val id: String,
    val shortId: String = "#10001",
    val username: String,
    val isGuest: Boolean,
    val eloChess: Int,
    val eloShashka: Int,
    val overallElo: Int = (eloChess + eloShashka) / 2,
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val winStreak: Int = 0,
    val lastEloDeltaChess: Int = 0,
    val lastEloDeltaShashka: Int = 0,
    val bio: String = "Always improving...",
    val avatarId: String = "crown",
    val online: Boolean = false,
    val ratingHistory: List<RatingPoint> = emptyList(),
    val achievements: List<AchievementInfo> = emptyList()
)

data class TournamentInfo(
    val id: String,
    val title: String,
    val gameType: String,
    val timeControlId: String,
    val minElo: Int,
    val maxPlayers: Int,
    val participantCount: Int,
    val joined: Boolean
)

data class DailyChallengeInfo(
    val date: String,
    val id: String,
    val title: String,
    val subtitle: String,
    val fen: String,
    val solutionFrom: String,
    val solutionTo: String,
    val hint: String,
    val completed: Boolean
)

data class MatchHistoryItem(
    val id: String,
    val gameType: String,
    val whiteId: String,
    val blackId: String,
    val whiteName: String,
    val blackName: String,
    val eloDeltaWhite: Int?,
    val eloDeltaBlack: Int?,
    val status: String,
    val createdAt: String
)

data class OnlineSeat(
    val id: String,
    val username: String,
    val rating: Int,
    val isBot: Boolean,
    val connected: Boolean = true,
    val reconnectDeadlineAt: Long? = null
)

data class OnlineRoomSnapshot(
    val roomId: String,
    val code: String,
    val gameType: String,
    val mode: String,
    val white: OnlineSeat?,
    val black: OnlineSeat?,
    val whiteTimeMs: Long,
    val blackTimeMs: Long,
    val status: String,
    val endReason: String?,
    val eloDeltaWhite: Int?,
    val eloDeltaBlack: Int?,
    val turn: PlayerColor,
    val chessFen: String?,
    val chessInCheck: Boolean,
    val shashkaBoard: Array<Array<Char?>>?,
    val shashkaChain: Pair<Int, Int>?,
    val moves: List<String>,
    val drawOfferBy: PlayerColor?
)

data class EmoteEvent(
    val fromColor: PlayerColor,
    val emote: String
)

data class FriendChallengeEvent(
    val roomId: String,
    val code: String,
    val gameType: String,
    val timeControlId: String,
    val fromUserId: String,
    val fromUsername: String
)

class OnlineClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private var socket: Socket? = null

    suspend fun ensureGuest(baseUrl: String, existingToken: String?): Pair<String, UserProfile>? =
        withContext(Dispatchers.IO) {
            if (!existingToken.isNullOrBlank()) {
                val req = Request.Builder()
                    .url("$baseUrl/api/auth/me")
                    .addHeader("Authorization", "Bearer $existingToken")
                    .build()
                runCatching { http.newCall(req).execute() }.getOrNull()?.use { resp ->
                    if (resp.isSuccessful) {
                        val obj = JSONObject(resp.body?.string().orEmpty()).getJSONObject("user")
                        return@withContext existingToken to parseUser(obj)
                    }
                }
            }
            val req = Request.Builder()
                .url("$baseUrl/api/auth/guest")
                .post("{}".toRequestBody(jsonType))
                .build()
            runCatching { http.newCall(req).execute() }.getOrNull()?.use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val root = JSONObject(resp.body?.string().orEmpty())
                return@withContext root.getString("token") to parseUser(root.getJSONObject("user"))
            }
            null
        }

    suspend fun auth(
        baseUrl: String,
        register: Boolean,
        username: String,
        emailOrId: String,
        password: String,
        currentToken: String?
    ): Result<Pair<String, UserProfile>> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            if (register) {
                put("username", username)
                put("email", emailOrId)
            } else {
                put("identifier", emailOrId)
            }
            put("password", password)
        }
        val endpoint = if (register) "/api/auth/register" else "/api/auth/login"
        val reqBuilder = Request.Builder()
            .url("$baseUrl$endpoint")
            .post(body.toString().toRequestBody(jsonType))
        if (!currentToken.isNullOrBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $currentToken")
        }
        runCatching {
            http.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = JSONObject(raw)
                if (!resp.isSuccessful) {
                    throw IllegalStateException(obj.optString("error", "Auth failed"))
                }
                obj.getString("token") to parseUser(obj.getJSONObject("user"))
            }
        }
    }

    suspend fun fetchLeaderboard(baseUrl: String, gameType: String, token: String? = null): Pair<List<UserProfile>, Int?> =
        withContext(Dispatchers.IO) {
            val reqBuilder = Request.Builder().url("$baseUrl/api/leaderboard?game=$gameType")
            if (!token.isNullOrBlank()) reqBuilder.addHeader("Authorization", "Bearer $token")
            runCatching {
                http.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList<UserProfile>() to null
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val arr = root.optJSONArray("players") ?: JSONArray()
                    val myRankObj = root.optJSONObject("myRank")
                    val myRank = myRankObj?.optInt("rank")?.takeIf { it > 0 }
                    List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) } to myRank
                }
            }.getOrDefault(emptyList<UserProfile>() to null)
        }

    suspend fun fetchOnlinePlayers(baseUrl: String): Pair<Int, List<UserProfile>> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$baseUrl/api/online-players").build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext 0 to emptyList()
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val arr = root.optJSONArray("players") ?: JSONArray()
                    root.optInt("count", 0) to List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) }
                }
            }.getOrDefault(0 to emptyList())
        }

    suspend fun fetchTournaments(baseUrl: String, token: String?): List<TournamentInfo> =
        withContext(Dispatchers.IO) {
            val rb = Request.Builder().url("$baseUrl/api/tournaments")
            if (!token.isNullOrBlank()) rb.addHeader("Authorization", "Bearer $token")
            runCatching {
                http.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("tournaments") ?: JSONArray()
                    List(arr.length()) { i ->
                        val o = arr.getJSONObject(i)
                        TournamentInfo(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            gameType = o.optString("gameType", "chess"),
                            timeControlId = o.optString("timeControlId", "5+0"),
                            minElo = o.optInt("minElo", 1000),
                            maxPlayers = o.optInt("maxPlayers", 64),
                            participantCount = o.optInt("participantCount", 0),
                            joined = o.optBoolean("joined", false)
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

    suspend fun joinTournament(baseUrl: String, token: String, id: String): Boolean =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/tournaments/$id/join")
                .addHeader("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonType))
                .build()
            runCatching { http.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
        }

    suspend fun fetchDailyChallenge(baseUrl: String, token: String?): DailyChallengeInfo? =
        withContext(Dispatchers.IO) {
            val rb = Request.Builder().url("$baseUrl/api/daily-challenge")
            if (!token.isNullOrBlank()) rb.addHeader("Authorization", "Bearer $token")
            runCatching {
                http.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val c = root.getJSONObject("challenge")
                    DailyChallengeInfo(
                        date = c.optString("date", ""),
                        id = c.getString("id"),
                        title = c.getString("title"),
                        subtitle = c.optString("subtitle", ""),
                        fen = c.getString("fen"),
                        solutionFrom = c.getString("solutionFrom"),
                        solutionTo = c.getString("solutionTo"),
                        hint = c.optString("hint", ""),
                        completed = root.optBoolean("completed", false)
                    )
                }
            }.getOrNull()
        }

    suspend fun fetchProfileAndMatches(baseUrl: String, token: String): Pair<UserProfile, List<MatchHistoryItem>>? =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/profile")
                .addHeader("Authorization", "Bearer $token")
                .build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val user = parseUser(root.getJSONObject("user"))
                    val mArr = root.optJSONArray("matches") ?: JSONArray()
                    val matches = List(mArr.length()) { i ->
                        val m = mArr.getJSONObject(i)
                        MatchHistoryItem(
                            id = m.getString("id"),
                            gameType = m.optString("gameType", "chess"),
                            whiteId = m.optString("whiteId", ""),
                            blackId = m.optString("blackId", ""),
                            whiteName = m.optString("whiteName", "Player"),
                            blackName = m.optString("blackName", "Opponent"),
                            eloDeltaWhite = if (m.has("eloDeltaWhite") && !m.isNull("eloDeltaWhite")) m.optInt("eloDeltaWhite") else null,
                            eloDeltaBlack = if (m.has("eloDeltaBlack") && !m.isNull("eloDeltaBlack")) m.optInt("eloDeltaBlack") else null,
                            status = m.optString("status", "draw"),
                            createdAt = m.optString("createdAt", "")
                        )
                    }
                    user to matches
                }
            }.getOrNull()
        }

    suspend fun completeDailyChallenge(baseUrl: String, token: String, from: String, to: String): UserProfile? =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("from", from).put("to", to)
            val req = Request.Builder()
                .url("$baseUrl/api/daily-challenge/complete")
                .addHeader("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    parseUser(JSONObject(resp.body?.string().orEmpty()).getJSONObject("user"))
                }
            }.getOrNull()
        }

    suspend fun fetchFriends(baseUrl: String, token: String): Pair<List<UserProfile>, List<UserProfile>> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/friends")
                .addHeader("Authorization", "Bearer $token")
                .build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList<UserProfile>() to emptyList()
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val fArr = root.optJSONArray("friends") ?: JSONArray()
                    val rArr = root.optJSONArray("requests") ?: JSONArray()
                    List(fArr.length()) { i -> parseUser(fArr.getJSONObject(i)) } to
                        List(rArr.length()) { i -> parseUser(rArr.getJSONObject(i)) }
                }
            }.getOrDefault(emptyList<UserProfile>() to emptyList())
        }

    suspend fun searchPlayers(baseUrl: String, query: String): List<UserProfile> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$baseUrl/api/players/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}").build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("players") ?: JSONArray()
                    List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) }
                }
            }.getOrDefault(emptyList())
        }

    suspend fun sendFriendRequest(baseUrl: String, token: String, targetId: String): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("targetId", targetId)
            val req = Request.Builder()
                .url("$baseUrl/api/friends/request")
                .addHeader("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            runCatching { http.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
        }

    suspend fun respondFriend(baseUrl: String, token: String, requesterId: String, accept: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("requesterId", requesterId).put("accept", accept)
            val req = Request.Builder()
                .url("$baseUrl/api/friends/respond")
                .addHeader("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            runCatching { http.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
        }

    suspend fun updateProfile(baseUrl: String, token: String, username: String, bio: String, avatarId: String): UserProfile? =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("username", username)
                .put("bio", bio)
                .put("avatarId", avatarId)
            val req = Request.Builder()
                .url("$baseUrl/api/profile")
                .addHeader("Authorization", "Bearer $token")
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    parseUser(JSONObject(resp.body?.string().orEmpty()).getJSONObject("user"))
                }
            }.getOrNull()
        }

    fun isConnected(): Boolean = socket?.connected() == true

    fun connectSocket(
        baseUrl: String,
        token: String,
        onQueue: (Boolean) -> Unit,
        onRoom: (OnlineRoomSnapshot) -> Unit,
        onEmote: (EmoteEvent) -> Unit,
        onChallenge: (FriendChallengeEvent) -> Unit = {},
        onError: (String) -> Unit
    ) {
        disconnect()
        val opts = IO.Options().apply {
            auth = mapOf("token" to token)
            reconnection = true
            reconnectionAttempts = 10
            timeout = 10_000L
            transports = arrayOf("websocket", "polling")
        }
        val sock = IO.socket(baseUrl, opts)
        sock.on(Socket.EVENT_CONNECT_ERROR) { args ->
            val detail = args.firstOrNull()?.toString() ?: "Connection error"
            onError("Server connection issue: $detail")
        }
        sock.on("queue:status") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            onQueue(obj.optBoolean("searching", false))
        }
        sock.on("room:state") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            onRoom(parseRoom(obj))
        }
        sock.on("game:emote") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val col = if (obj.optString("fromColor") == "b") PlayerColor.B else PlayerColor.W
            onEmote(EmoteEvent(col, obj.optString("emote")))
        }
        sock.on("friend:challenged") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            onChallenge(
                FriendChallengeEvent(
                    roomId = obj.optString("roomId"),
                    code = obj.optString("code"),
                    gameType = obj.optString("gameType", "chess"),
                    timeControlId = obj.optString("timeControlId", "5+0"),
                    fromUserId = obj.optString("fromUserId"),
                    fromUsername = obj.optString("fromUsername", "Friend")
                )
            )
        }
        sock.on("app:error") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val code = obj.optString("code", "ERROR")
            val msg = when (code) {
                "ROOM_NOT_FOUND" -> "Room code not found. Check the code and try again."
                "RANKED_REQUIRES_LOGIN" -> "Please sign in to play ranked matches."
                else -> code
            }
            onError(msg)
        }
        sock.connect()
        socket = sock
    }

    fun joinQueue(gameType: String, timeControlId: String, ranked: Boolean): Boolean {
        val sock = socket ?: return false
        if (!sock.connected()) sock.connect()
        sock.emit("queue:join", JSONObject().apply {
            put("gameType", gameType)
            put("timeControlId", timeControlId)
            put("ranked", ranked)
        })
        return true
    }

    fun leaveQueue() {
        socket?.emit("queue:leave")
    }

    fun createFriendRoom(gameType: String, timeControlId: String): Boolean {
        val sock = socket ?: return false
        if (!sock.connected()) sock.connect()
        sock.emit("room:create_friend", JSONObject().apply {
            put("gameType", gameType)
            put("timeControlId", timeControlId)
        })
        return true
    }

    fun challengeFriend(targetUserId: String, gameType: String, timeControlId: String): Boolean {
        val sock = socket ?: return false
        if (!sock.connected()) sock.connect()
        sock.emit("friend:challenge", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("gameType", gameType)
            put("timeControlId", timeControlId)
        })
        return true
    }

    fun joinRoom(code: String): Boolean {
        val sock = socket ?: return false
        if (!sock.connected()) sock.connect()
        sock.emit("room:join", JSONObject().apply {
            put("code", code.trim().uppercase())
        })
        return true
    }

    fun sendMove(roomId: String, from: String, to: String, promotion: Char? = null) {
        socket?.emit("game:move", JSONObject().apply {
            put("roomId", roomId)
            put("from", from)
            put("to", to)
            if (promotion != null) put("promotion", promotion.toString())
        })
    }

    fun resign(roomId: String) {
        socket?.emit("game:resign", JSONObject().put("roomId", roomId))
    }

    fun offerDraw(roomId: String) {
        socket?.emit("game:draw_offer", JSONObject().put("roomId", roomId))
    }

    fun respondDraw(roomId: String, accept: Boolean) {
        socket?.emit("game:draw_respond", JSONObject().apply {
            put("roomId", roomId)
            put("accept", accept)
        })
    }

    fun rematch(roomId: String) {
        socket?.emit("game:rematch", JSONObject().put("roomId", roomId))
    }

    fun sendEmote(roomId: String, emote: String) {
        socket?.emit("game:emote", JSONObject().apply {
            put("roomId", roomId)
            put("emote", emote)
        })
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
    }

    private fun parseUser(obj: JSONObject): UserProfile {
        val histArr = obj.optJSONArray("ratingHistory") ?: JSONArray()
        val hist = List(histArr.length()) { i ->
            val h = histArr.getJSONObject(i)
            RatingPoint(
                date = h.optString("date", ""),
                chess = h.optInt("chess", 1200),
                shashka = h.optInt("shashka", 1200)
            )
        }
        val achArr = obj.optJSONArray("achievements") ?: JSONArray()
        val achs = List(achArr.length()) { i ->
            val a = achArr.getJSONObject(i)
            AchievementInfo(
                id = a.optString("id", ""),
                title = a.optString("title", ""),
                description = a.optString("description", ""),
                unlocked = a.optBoolean("unlocked", false),
                progress = a.optInt("progress", 0),
                target = a.optInt("target", 1),
                tier = a.optString("tier", "gold")
            )
        }
        val eloC = obj.optInt("eloChess", 1200)
        val eloS = obj.optInt("eloShashka", 1200)
        return UserProfile(
            id = obj.getString("id"),
            shortId = obj.optString("shortId", "#10001"),
            username = obj.getString("username"),
            isGuest = obj.optBoolean("isGuest", true),
            eloChess = eloC,
            eloShashka = eloS,
            overallElo = obj.optInt("overallElo", (eloC + eloS) / 2),
            gamesPlayed = obj.optInt("gamesPlayed", 0),
            wins = obj.optInt("wins", 0),
            losses = obj.optInt("losses", 0),
            draws = obj.optInt("draws", 0),
            winStreak = obj.optInt("winStreak", 0),
            lastEloDeltaChess = obj.optInt("lastEloDeltaChess", 0),
            lastEloDeltaShashka = obj.optInt("lastEloDeltaShashka", 0),
            bio = obj.optString("bio", "Always improving..."),
            avatarId = obj.optString("avatarId", "crown"),
            online = obj.optBoolean("online", false),
            ratingHistory = hist,
            achievements = achs
        )
    }

    private fun parseSeat(obj: JSONObject?): OnlineSeat? {
        if (obj == null) return null
        return OnlineSeat(
            id = obj.getString("id"),
            username = obj.getString("username"),
            rating = obj.optInt("rating", 1200),
            isBot = obj.optBoolean("isBot", false),
            connected = obj.optBoolean("connected", true),
            reconnectDeadlineAt = if (obj.isNull("reconnectDeadlineAt")) null else obj.optLong("reconnectDeadlineAt")
        )
    }

    private fun parseRoom(obj: JSONObject): OnlineRoomSnapshot {
        val chessObj = obj.optJSONObject("chess")
        val shashkaObj = obj.optJSONObject("shashka")
        var board: Array<Array<Char?>>? = null
        var chain: Pair<Int, Int>? = null
        if (shashkaObj != null) {
            val rows = shashkaObj.getJSONArray("board")
            board = Array(8) { r ->
                val row = rows.getJSONArray(r)
                Array(8) { c ->
                    if (row.isNull(c)) null else row.getString(c).firstOrNull()
                }
            }
            val ch = shashkaObj.optJSONObject("chainSquare")
            if (ch != null) chain = ch.getInt("r") to ch.getInt("c")
        }
        val movesArr = obj.optJSONArray("moves") ?: JSONArray()
        val moves = List(movesArr.length()) { i ->
            movesArr.getJSONObject(i).getString("notation")
        }
        val drawBy = obj.optString("drawOfferBy", "").let {
            when (it) {
                "w" -> PlayerColor.W
                "b" -> PlayerColor.B
                else -> null
            }
        }
        return OnlineRoomSnapshot(
            roomId = obj.getString("roomId"),
            code = obj.getString("code"),
            gameType = obj.getString("gameType"),
            mode = obj.getString("mode"),
            white = parseSeat(obj.optJSONObject("white")),
            black = parseSeat(obj.optJSONObject("black")),
            whiteTimeMs = obj.optLong("whiteTimeMs", 180_000L),
            blackTimeMs = obj.optLong("blackTimeMs", 180_000L),
            status = obj.getString("status"),
            endReason = obj.optString("endReason").takeIf { it.isNotEmpty() },
            eloDeltaWhite = if (obj.has("eloDeltaWhite") && !obj.isNull("eloDeltaWhite")) obj.optInt("eloDeltaWhite") else null,
            eloDeltaBlack = if (obj.has("eloDeltaBlack") && !obj.isNull("eloDeltaBlack")) obj.optInt("eloDeltaBlack") else null,
            turn = if (obj.optString("turn") == "b") PlayerColor.B else PlayerColor.W,
            chessFen = chessObj?.optString("fen"),
            chessInCheck = chessObj?.optBoolean("inCheck", false) ?: false,
            shashkaBoard = board,
            shashkaChain = chain,
            moves = moves,
            drawOfferBy = drawBy
        )
    }
}
