package app.zhongjiangme.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LotteryApi(rawBase: String) {
    val base: String = rawBase.trim().trimEnd('/')

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun meta(): Meta {
        val o = call("GET", "/api/meta")
        val games = o.getJSONObject("games")
        val fb = Meta.fallback()
        val gameList = games.keys().asSequence().map { key ->
            val g = games.getJSONObject(key)
            val fallback = fb.games.firstOrNull { it.id == key }?.balance ?: fb.games.first().balance
            GameInfo(
                id = key,
                name = g.str("name"),
                mainLabel = g.str("main_label"),
                specialLabel = g.str("special_label"),
                mainMax = g.optInt("main_max"),
                specialMax = g.optInt("special_max"),
                mainCount = g.optInt("main_count"),
                specialCount = g.optInt("special_count"),
                drawLabel = g.str("draw_weekday_labels"),
                drawDaysJs = g.optJSONArray("draw_weekdays_js").ints().toSet(),
                balance = g.optJSONObject("balance").toBalance(fallback),
            )
        }.sortedBy { if (it.id == "ssq") 0 else 1 }.toList()
        val modules = o.optJSONArray("modules").objects().map {
            ModuleInfo(it.str("id"), it.str("title"), it.str("summary"))
        }
        val windows = o.optJSONArray("windows").objects().map {
            WindowInfo(it.str("id"), it.str("label"))
        }
        return Meta(
            games = gameList.ifEmpty { fb.games },
            modules = modules.ifEmpty { fb.modules },
            windows = windows.ifEmpty { fb.windows },
        )
    }

    fun latest(game: String) = parseQuery(call("GET", "/api/query/$game"))

    fun query(game: String, issue: String, date: String): QueryResult {
        val body = JSONObject()
        if (issue.isNotBlank()) body.put("issue", issue.trim())
        if (date.isNotBlank()) body.put("draw_date", date.trim())
        return parseQuery(call("POST", "/api/query/$game", body))
    }

    fun prize(game: String, main: List<Int>, special: List<Int>, issue: String, date: String): PrizeResult {
        val body = JSONObject()
            .put("main", JSONArray(main))
            .put("special", JSONArray(special))
            .put("issue", issue)
            .put("draw_date", date)
        val o = call("POST", "/api/prize/$game", body)
        if (!o.optBoolean("ok")) throw ApiException(o.str("error").ifBlank { "核奖失败" })
        val bet = o.optJSONObject("bet") ?: JSONObject()
        return PrizeResult(
            name = o.str("name"),
            match = o.str("match"),
            prizeHint = o.str("prize_hint"),
            band = o.str("band"),
            tip = o.str("tip"),
            draw = parseDraw(o.optJSONObject("draw")),
            betMain = bet.optJSONArray("main").strings(),
            betSpecial = bet.optJSONArray("special").strings(),
        )
    }

    fun pick(game: String, llm: Boolean, payload: JSONObject): PickResult {
        val path = if (llm) "/api/pick/$game/llm" else "/api/pick/$game"
        val o = call("POST", path, payload)
        val tickets = o.optJSONArray("tickets").objects().map { t ->
            Ticket(
                main = t.optJSONArray("main").strings(),
                special = t.optJSONArray("special").strings(),
                sum = t.optInt("sum"),
                odd = t.optInt("odd"),
                big = t.optInt("big"),
                confidence = if (t.has("confidence") && !t.isNull("confidence")) t.optDouble("confidence") else null,
                algoName = t.str("algo_name"),
                reason = t.str("reason"),
            )
        }
        return PickResult(
            tickets = tickets,
            generated = o.optInt("generated"),
            requested = o.optInt("requested"),
            warnings = o.optJSONArray("warnings").strings(),
            summary = o.str("summary"),
            loops = if (o.has("loops") && !o.isNull("loops")) o.optInt("loops") else null,
        )
    }

    fun analysis(game: String, module: String, window: String): AnalysisResult {
        val o = call("GET", "/api/analysis/$game?module=$module&window=$window")
        val explain = o.optJSONObject("explain") ?: JSONObject()
        val how = listOf(explain.str("how"), explain.str("read")).filter { it.isNotBlank() }.joinToString("\n")
        return AnalysisResult(
            title = o.str("module_title"),
            windowLabel = o.str("window_label"),
            drawsUsed = o.optInt("draws_used"),
            insights = o.optJSONArray("insights").strings(),
            summary = explain.str("summary"),
            caveat = explain.str("caveat"),
            how = how,
            tables = o.optJSONArray("tables").objects().map { tb ->
                TableBlock(
                    title = tb.str("title"),
                    columns = tb.optJSONArray("columns").strings(),
                    rows = tb.optJSONArray("rows").rows(),
                )
            },
            charts = o.optJSONArray("charts").objects().map { ch ->
                val chart = ch.optJSONObject("chart") ?: JSONObject()
                ChartBlock(
                    title = ch.str("title"),
                    type = chart.str("type"),
                    labels = chart.optJSONArray("labels").strings(),
                    series = chart.optJSONArray("datasets").objects().map { ds ->
                        Series(ds.str("label"), ds.optJSONArray("data").doubles())
                    },
                )
            },
            trend = parseTrend(o.optJSONObject("trend")),
        )
    }

    fun rows(game: String, q: String, page: Int): OpsPage {
        val o = call("GET", "/api/ops/$game/rows?q=${java.net.URLEncoder.encode(q, "UTF-8")}&page=$page&size=20")
        return OpsPage(
            total = o.optInt("total"),
            page = o.optInt("page"),
            size = o.optInt("size"),
            items = o.optJSONArray("items").objects().map { it ->
                OpsItem(it.str("issue"), it.str("date"), it.optJSONArray("main").strings(), it.optJSONArray("special").strings())
            },
        )
    }

    fun upsert(game: String, issue: String, date: String, main: String, special: String) {
        val body = JSONObject()
            .put("issue", issue)
            .put("date", date)
            .put("main", main)
            .put("special", special)
        val o = call("POST", "/api/ops/$game/upsert", body)
        if (o.has("error") && !o.optBoolean("ok", true)) throw ApiException(o.str("error"))
    }

    fun delete(game: String, issue: String) {
        call("DELETE", "/api/ops/$game/row/$issue")
    }

    fun sync(game: String): String {
        val o = call("POST", "/api/ops/$game/sync", JSONObject())
        return o.str("message").ifBlank { "同步完成" }
    }

    fun llm(): LlmConfig {
        val o = call("GET", "/api/ops/llm")
        return parseLlm(o)
    }

    fun saveLlm(provider: String, baseUrl: String, model: String, temperature: String, apiKey: String): LlmConfig {
        val body = JSONObject()
            .put("provider", provider)
            .put("base_url", baseUrl)
            .put("model", model)
            .put("temperature", temperature)
        if (apiKey.isNotBlank()) body.put("api_key", apiKey)
        return parseLlm(call("POST", "/api/ops/llm", body))
    }

    fun testLlm(): String {
        val o = call("POST", "/api/ops/llm/test", JSONObject())
        if (o.has("ok") && !o.optBoolean("ok")) throw ApiException(o.str("error").ifBlank { "连接失败" })
        return o.str("message").ifBlank { "连接成功" } + " · " + o.str("model")
    }

    private fun parseTrend(o: JSONObject?): TrendBlock? {
        if (o == null) return null
        val groups = o.optJSONArray("groups").objects().map { g ->
            TrendGroup(g.str("title"), g.str("kind"), g.optJSONArray("columns").strings())
        }
        val rows = o.optJSONArray("rows").objects().map { r ->
            TrendRow(
                r.str("issue"),
                r.optJSONArray("cells").objects().map { c -> TrendCell(c.optInt("h") == 1, c.str("t")) },
            )
        }
        if (rows.isEmpty() || groups.isEmpty()) return null
        return TrendBlock(o.str("title"), groups, rows)
    }

    private fun parseLlm(o: JSONObject) = LlmConfig(
        provider = o.str("provider"),
        baseUrl = o.str("base_url"),
        model = o.str("model"),
        temperature = o.optDouble("temperature", 0.4),
        apiKeyMasked = o.str("api_key_masked"),
        configured = o.optBoolean("configured"),
        providers = o.optJSONArray("providers").objects().map { p ->
            LlmProvider(
                id = p.str("id"),
                label = p.str("label"),
                baseUrl = p.str("base_url"),
                models = p.optJSONArray("models").strings(),
                defaultModel = p.str("default_model"),
                needKey = p.optBoolean("need_key", true),
                hint = p.str("hint"),
            )
        },
    )

    private fun parseQuery(o: JSONObject) = QueryResult(
        status = o.str("status"),
        message = o.str("message"),
        refreshed = o.optBoolean("refreshed"),
        detail = if (o.has("detail") && !o.isNull("detail")) parseDraw(o.optJSONObject("detail")) else null,
        total = o.optInt("total"),
        latestIssue = o.str("latest_issue"),
        latestDate = o.str("latest_date"),
    )

    private fun parseDraw(o: JSONObject?) = DrawDetail(
        issue = o?.str("issue") ?: "",
        date = o?.str("date") ?: "",
        mainLabel = o?.str("main_label") ?: "",
        specialLabel = o?.str("special_label") ?: "",
        main = o?.optJSONArray("main").strings() ?: emptyList(),
        special = o?.optJSONArray("special").strings() ?: emptyList(),
        latestIssue = o?.str("latest_issue") ?: "",
        latestDate = o?.str("latest_date") ?: "",
    )

    private fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
        if (base.isBlank()) throw ApiException("请先填写服务地址")
        val builder = Request.Builder().url(base + path)
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            else -> builder.method(method, (body ?: JSONObject()).toString().toRequestBody(jsonType))
        }
        val response = try {
            http.newCall(builder.build()).execute()
        } catch (e: Exception) {
            throw ApiException("连不上服务，请检查地址和同一局域网")
        }
        val text = response.body?.string().orEmpty()
        val obj = try {
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (_: Exception) {
            throw ApiException("服务返回异常")
        }
        if (!response.isSuccessful) {
            throw ApiException(obj.str("error").ifBlank { obj.str("message").ifBlank { "请求失败 ${response.code}" } })
        }
        if (obj.has("error") && obj.str("error").isNotBlank() && !obj.optBoolean("ok", true)) {
            throw ApiException(obj.str("error"))
        }
        return obj
    }
}

private fun JSONObject?.toBalance(fallback: Balance): Balance {
    if (this == null) return fallback
    fun pair(key: String, min: Int, max: Int): Pair<Int, Int> {
        val arr = optJSONArray(key)
        if (arr == null || arr.length() < 2) return min to max
        return arr.optInt(0) to arr.optInt(1)
    }
    val odd = pair("odd", fallback.oddMin, fallback.oddMax)
    val big = pair("big", fallback.bigMin, fallback.bigMax)
    val sum = pair("sum", fallback.sumMin, fallback.sumMax)
    val rep = pair("repeat", fallback.repMin, fallback.repMax)
    return Balance(odd.first, odd.second, big.first, big.second, sum.first, sum.second, rep.first, rep.second)
}

private fun JSONObject.str(key: String): String =
    if (!has(key) || isNull(key)) "" else get(key).toString()

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { i ->
        val v = opt(i)
        when (v) {
            null, JSONObject.NULL -> ""
            is Number -> {
                val n = v.toDouble()
                if (n % 1.0 == 0.0) n.toLong().toString() else trimNum(n)
            }
            else -> v.toString()
        }
    }
}

private fun JSONArray?.ints(): List<Int> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { opt(it)?.toString()?.toDoubleOrNull()?.toInt() }
}

private fun JSONArray?.doubles(): List<Double> {
    if (this == null) return emptyList()
    return (0 until length()).map { i -> opt(i)?.toString()?.toDoubleOrNull() ?: 0.0 }
}

private fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

private fun JSONArray?.rows(): List<List<String>> {
    if (this == null) return emptyList()
    return (0 until length()).map { i ->
        when (val v = opt(i)) {
            is JSONArray -> v.strings()
            else -> listOf(v?.toString() ?: "")
        }
    }
}

private fun trimNum(n: Double): String {
    val s = n.toString()
    return if (s.endsWith(".0")) s.dropLast(2) else s
}
