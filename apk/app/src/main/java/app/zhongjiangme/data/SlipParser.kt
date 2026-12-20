package app.zhongjiangme.data

data class ScannedSlip(
    val game: String,
    val issue: String,
    val main: List<Int>,
    val special: List<Int>,
)

fun parseSlips(raw: String): List<ScannedSlip> {
    val text = raw
        .replace('＋', '+')
        .replace('－', '-')
        .replace('—', '-')
        .replace('–', '-')
        .replace('，', ' ')
        .replace(',', ' ')
        .replace('。', ' ')
        .replace('｜', ' ')
        .replace('|', ' ')
        .replace('：', ' ')
    val hint = when {
        text.contains("大乐透") || text.contains("前区") -> "dlt"
        text.contains("双色球") || text.contains("红球") || text.contains("蓝球") -> "ssq"
        else -> ""
    }
    val issue = findIssue(text)
    val out = mutableListOf<ScannedSlip>()
    text.lines().forEach { out += parseChunk(it, hint, issue) }
    if (out.isEmpty()) out += parseChunk(text.replace('\n', ' '), hint, issue)
    return out.distinctBy { "${it.game}|${it.issue}|${it.main}|${it.special}" }
}

private fun findIssue(text: String): String {
    val labeled = Regex("""第?\s*((?:20)?\d{5})\s*期""").find(text)
    if (labeled != null) return labeled.groupValues[1]
    return Regex("""(?<!\d)(20\d{5})(?!\d)""").find(text)?.groupValues?.get(1).orEmpty()
}

private fun parseChunk(source: String, hint: String, issue: String): List<ScannedSlip> {
    val body = source.replace(Regex("""第?\s*(?:20)?\d{5}\s*期?"""), " ")
    val plus = Regex("""[+]""").find(body)
    if (plus != null) {
        val left = ints(body.substring(0, plus.range.first))
        val right = ints(body.substring(plus.range.last + 1))
        val slip = accept(left, right) ?: return emptyList()
        return listOf(slip.copy(issue = issue))
    }
    val nums = ints(body)
    if (nums.size < 7) return emptyList()
    val slips = mutableListOf<ScannedSlip>()
    var index = 0
    val order = if (hint == "dlt") listOf("dlt", "ssq") else listOf("ssq", "dlt")
    while (index + 7 <= nums.size) {
        val chunk = nums.subList(index, index + 7)
        val slip = order.firstNotNullOfOrNull { game ->
            if (game == "dlt") accept(chunk.take(5), chunk.drop(5))
            else accept(chunk.take(6), chunk.drop(6))
        }
        if (slip != null) slips += slip.copy(issue = issue)
        index += 7
    }
    return slips
}

private fun ints(source: String): List<Int> {
    return Regex("""(?<!\d)(\d{1,2})(?!\d)""")
        .findAll(source)
        .map { it.groupValues[1].toInt() }
        .filter { it in 1..35 }
        .toList()
}

private fun accept(main: List<Int>, special: List<Int>): ScannedSlip? {
    val game = when {
        main.size == 6 && special.size == 1 &&
            main.distinct().size == 6 && main.all { it in 1..33 } && special[0] in 1..16 -> "ssq"
        main.size == 5 && special.size == 2 &&
            main.distinct().size == 5 && special.distinct().size == 2 &&
            main.all { it in 1..35 } && special.all { it in 1..12 } -> "dlt"
        else -> return null
    }
    return ScannedSlip(game, "", main.sorted(), special.sorted())
}
