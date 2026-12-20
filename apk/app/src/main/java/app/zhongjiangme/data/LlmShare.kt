package app.zhongjiangme.data

import org.json.JSONObject

data class LlmSharePack(val text: String, val code: String)

object LlmShare {
    const val HINT = "复制链接，打开中了么 app，在大模型设置中使用"

    fun pack(plainJson: String): LlmSharePack {
        val code = VaultCrypto.randomShareCode()
        val cipher = VaultCrypto.encryptShare(plainJson, code)
        val text = "$HINT $cipher 随机码 $code"
        return LlmSharePack(text, code)
    }

    fun unpack(text: String, typedCode: String): JSONObject {
        val raw = text.trim()
        val code = typedCode.trim().ifBlank { codeFrom(raw) }
        if (code.isBlank()) throw ApiException("请填写随机码")
        val token = cipherFrom(raw)
        val plain = try {
            VaultCrypto.decryptShare(token, code)
        } catch (_: Exception) {
            throw ApiException("随机码或链接无效")
        }
        val obj = JSONObject(plain)
        if (obj.optString("base_url").isBlank() || obj.optString("model").isBlank()) {
            throw ApiException("分享内容无效")
        }
        return obj
    }

    private fun cipherFrom(text: String): String {
        val afterHint = if (text.contains(HINT)) text.substringAfter(HINT).trim() else text
        val beforeCode = afterHint.substringBefore("随机码").trim()
        return beforeCode.substringAfterLast(" ").ifBlank { beforeCode }.ifBlank { text.substringAfterLast(" ") }
    }

    private fun codeFrom(text: String): String {
        if (!text.contains("随机码")) return ""
        return text.substringAfter("随机码").trim().substringBefore(" ").trim()
    }
}
