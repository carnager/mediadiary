package dev.mediadiary.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ApiException(val code: Int, message: String) : IOException(message)

/** The connection to one server and what the app knows about the account. */
object Api {
    private lateinit var prefs: android.content.SharedPreferences

    /** The address without a trailing slash, or empty before the first login. */
    var server by mutableStateOf("")
        private set

    /** Null until the server has answered. */
    var me by mutableStateOf<Me?>(null)
        private set

    /** The language of the account, or empty before the first login. */
    var language by mutableStateOf("")
        private set

    private fun signedIn(account: Me) {
        if (account.authenticated && account.language != language) {
            language = account.language
            prefs.edit().putString("language", language).apply()
        }
        me = account
    }

    /** Grows with each change, so that open pages load again. */
    var changes by mutableIntStateOf(0)
        private set

    fun changed() { changes++ }

    // The session cookie. It only goes to the server that set it.
    private val cookies = object : CookieJar {
        private var session: Cookie? = null

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            listOfNotNull((session ?: restore())?.takeIf { it.expiresAt > System.currentTimeMillis() && it.matches(url) })

        private fun restore(): Cookie? {
            val url = prefs.getString("server", null)?.plus("/")?.toHttpUrlOrNull() ?: return null
            return prefs.getString("session", null)?.let { Cookie.parse(url, it) }.also { session = it }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val cookie = cookies.find { it.name == "md_session" } ?: return
            session = cookie
            prefs.edit().putString("session", cookie.toString()).apply()
        }

        fun clear() {
            session = null
            prefs.edit().remove("session").apply()
        }
    }

    // Looking up a series on TMDB can take a while.
    val http = OkHttpClient.Builder().cookieJar(cookies).readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept-Language", Locale.getDefault().toLanguageTag()).build())
        }.build()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("mediadiary", Context.MODE_PRIVATE)
        server = prefs.getString("server", "")!!
        language = prefs.getString("language", "")!!
    }

    fun image(path: String) = if (path.startsWith("/")) server + path else path

    // ---- requests ----

    suspend fun call(method: String, path: String, body: JsonElement? = null, server: String = this.server): String {
        val request = Request.Builder().url(server + path)
            .method(method, body?.toString()?.toRequestBody("application/json".toMediaType())
                ?: if (method == "GET") null else ByteArray(0).toRequestBody())
            .build()
        val text = withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw ApiException(response.code, errorText(text) ?: "HTTP ${response.code}")
                text
            }
        }
        return text
    }

    private fun errorText(body: String) = runCatching {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    suspend inline fun <reified T> get(path: String): T = decode(call("GET", path))

    inline fun <reified T> decode(text: String): T = try {
        json.decodeFromString(serializer<T>(), text)
    } catch (e: IllegalArgumentException) {
        throw NotMediadiary(e)
    }

    /** Sends a change and lets open pages load again. */
    suspend fun edit(method: String, path: String, body: JsonElement? = null): String {
        val result = try {
            call(method, path, body)
        } catch (e: ApiException) {
            if (e.code == 401) signedOut()
            throw e
        }
        changed()
        return result
    }

    // ---- account ----

    suspend fun refreshMe() {
        signedIn(get<Me>("/api/me"))
    }

    /** Servers without a password accept everyone, so the password is only sent when needed. */
    suspend fun login(address: String, username: String, password: String): Boolean {
        val url = serverAddress(address) ?: throw NotMediadiary(IOException(address))
        if (url != server) cookies.clear()
        // The app only moves to the server once it has let the user in.
        suspend fun account() = decode<Me>(call("GET", "/api/me", server = url))
        var account = account()
        if (!account.authenticated) {
            if (username.isBlank()) return false
            call("POST", "/api/login", obj("username" to username.trim(), "password" to password), url)
            account = account()
        }
        if (!account.authenticated) return false
        prefs.edit().putString("server", url).apply()
        details.clear()
        server = url
        signedIn(account)
        return true
    }

    suspend fun logout() {
        runCatching { call("POST", "/api/logout") }.onFailure { if (it is CancellationException) throw it }
        signedOut()
    }

    fun signedOut() {
        cookies.clear()
        details.clear()
        me = Me()
    }

    // ---- movies and TV ----

    private val details = ConcurrentHashMap<String, Details>()
    private val lookups = Semaphore(3)
    private val guides = Semaphore(2)

    fun knownDetails(ref: String, series: Boolean) = details["$ref $series"]

    /** Poster and names of a title. Null when TMDB is off or can't be reached. */
    suspend fun details(ref: String, series: Boolean = false): Details? {
        if (me?.tmdb != true) return null
        val key = "$ref $series"
        details[key]?.let { return it }
        return lookups.withPermit {
            details[key] ?: runCatching { get<Details>("/api/video/tmdb/$ref" + if (series) "?series=1" else "") }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()?.also { details[key] = it }
        }
    }

    suspend fun showProgress(ref: String): ShowProgress = guides.withPermit { get("/api/video/guide/$ref?progress=1") }

    /** Looks up release dates again. */
    suspend fun syncGuide(ref: String) = guides.withPermit { call("GET", "/api/video/guide/$ref?sync=1") }

    /** Logs episodes and movies. Null means now. */
    suspend fun log(media: List<JsonObject>, at: Long?, onlyUnwatched: Boolean = false): Added {
        val time = Instant.ofEpochSecond(at ?: (System.currentTimeMillis() / 1000)).toString()
        val body = buildJsonArray { media.forEach { add(JsonObject(it + ("watched_at" to JsonPrimitive(time)))) } }
        return decode(edit("POST", "/api/video/history" + if (onlyUnwatched) "?unwatched=1" else "", body))
    }

    suspend fun logNext(show: ShowProgress, at: Long?) {
        val next = show.next ?: return
        val media = get<TitleInfo>("/api/video/title/" + show.ref).series?.media?.get("show") ?: return
        log(listOf(buildJsonObject {
            put("show", media)
            put("episode", obj("season" to next.season, "number" to next.number, "title" to next.name))
        }), at, onlyUnwatched = true)
    }

    suspend fun setList(list: String, media: JsonObject, on: Boolean, rating: Int = 0) =
        edit(if (on) "PUT" else "DELETE", "/api/video/library/$list", JsonObject(media + ("rating" to JsonPrimitive(rating))))
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) =
            if (continuation.isActive) continuation.resume(response) else response.close()
    })
}

private val local = Regex("""(localhost|[^.]+|.+\.(local|lan|home|internal)|10\..*|127\..*|192\.168\..*|172\.(1[6-9]|2\d|3[01])\..*)""")

/** Accepts "diary.example.org" as well as a full address. Only names in the home network default to HTTP. */
fun serverAddress(text: String): String? {
    val trimmed = text.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null
    val scheme = if (local.matches(trimmed.substringBefore('/').substringBefore(':'))) "http" else "https"
    val url = (if ("://" in trimmed) trimmed else "$scheme://$trimmed").toHttpUrlOrNull() ?: return null
    return url.newBuilder().query(null).fragment(null).build().toString().trimEnd('/')
}

fun obj(vararg fields: Pair<String, Any?>): JsonObject = buildJsonObject {
    for ((key, value) in fields) when (value) {
        null -> {}
        is String -> put(key, value)
        is Number -> put(key, value)
        is Boolean -> put(key, value)
        is JsonElement -> put(key, value)
        else -> error("unsupported value for $key")
    }
}

fun query(vararg fields: Pair<String, String?>): String = fields.filter { !it.second.isNullOrEmpty() }
    .joinToString("&") { (key, value) -> key + "=" + java.net.URLEncoder.encode(value, "UTF-8") }
