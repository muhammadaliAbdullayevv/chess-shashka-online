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

data class UserProfile(
    val id: String,
    val username: String,
    val isGuest: Boolean,
    val eloChess: Int,
    val eloShashka: Int,
    val gamesPlayed: Int = 0,
    val wins: Int = 0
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

    suspend fun fetchLeaderboard(baseUrl: String, gameType: String): List<UserProfile> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/leaderboard?game=$gameType")
                .build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("players") ?: JSONArray()
                    List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) }
                }
            }.getOrDefault(emptyList())
        }

    fun connectSocket(
        baseUrl: String,
        token: String,
        onQueue: (Boolean) -> Unit,
        onRoom: (OnlineRoomSnapshot) -> Unit,
        onEmote: (EmoteEvent) -> Unit,
        onError: (String) -> Unit
    ) {
        disconnect()
        val opts = IO.Options().apply {
            auth = mapOf("token" to token)
        }
        val sock = IO.socket(baseUrl, opts)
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
        sock.on("app:error") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            onError(obj.optString("code", "ERROR"))
        }
        sock.connect()
        socket = sock
    }

    fun joinQueue(gameType: String, timeControlId: String, ranked: Boolean) {
        socket?.emit("queue:join", JSONObject().apply {
            put("gameType", gameType)
            put("timeControlId", timeControlId)
            put("ranked", ranked)
        })
    }

    fun leaveQueue() {
        socket?.emit("queue:leave")
    }

    fun createFriendRoom(gameType: String, timeControlId: String) {
        socket?.emit("room:create_friend", JSONObject().apply {
            put("gameType", gameType)
            put("timeControlId", timeControlId)
        })
    }

    fun joinRoom(code: String) {
        socket?.emit("room:join", JSONObject().apply {
            put("code", code.trim().uppercase())
        })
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

    private fun parseUser(obj: JSONObject) = UserProfile(
        id = obj.getString("id"),
        username = obj.getString("username"),
        isGuest = obj.optBoolean("isGuest", true),
        eloChess = obj.optInt("eloChess", 1200),
        eloShashka = obj.optInt("eloShashka", 1200),
        gamesPlayed = obj.optInt("gamesPlayed", 0),
        wins = obj.optInt("wins", 0)
    )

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
