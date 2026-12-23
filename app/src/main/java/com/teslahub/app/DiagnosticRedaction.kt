package com.teslahub.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Protect credentials if a controller includes them in a future diagnostic snapshot or error. */
internal object DiagnosticRedaction {
    private val secretFields = setOf("accesstoken", "refreshtoken", "idtoken", "token", "sessiontoken", "oauthtoken", "clientsecret", "secret",
        "authorization", "authorizationcode", "codeverifier", "password", "passphrase", "apikey", "privatekey", "vin", "vehiclevin", "caraddress",
        "bluetoothaddress", "driveaccount", "accountemail", "cookie", "setcookie", "credential", "credentials")
    private const val hidden = "[redacted]"
    private val bearer = Regex("(?i)\\bBearer\\s+[^\\s,;\"']+")
    private val jwt = Regex("\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\b")
    private val assignment = Regex("""(?i)\b((?:access|refresh|id|session|oauth)[_-]?token|client[_-]?secret|code[_-]?verifier|password|passphrase|api[_-]?key|authorization[_-]?code)\b(["']?\s*[=:]\s*)(?:"[^"]*"|'[^']*'|[^\s,;&"'{}]+)""")

    fun sensitiveField(key: String) = key.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit) in secretFields

    fun text(value: String): String = assignment.replace(jwt.replace(bearer.replace(value, "Bearer $hidden"), hidden)) {
        "${it.groupValues[1]}${it.groupValues[2]}$hidden"
    }

    fun report(value: JSONObject): String = (clean(value) as JSONObject).toString(2)

    private fun clean(value: Any?): Any? = when (value) {
        is JSONObject -> JSONObject().apply {
            value.keys().forEach { key -> put(key, if (sensitiveField(key)) hidden else clean(value.opt(key))) }
        }
        is JSONArray -> JSONArray().apply { for (index in 0 until value.length()) put(clean(value.opt(index))) }
        is String -> text(value)
        else -> value
    }
}
