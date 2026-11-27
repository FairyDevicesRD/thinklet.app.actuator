package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.model.LaunchExtra
import ai.fd.thinklet.app.actuator.domain.model.LaunchExtraValue
import ai.fd.thinklet.app.actuator.domain.model.LaunchFlag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** `launchApps` の読み込み結果 */
internal sealed interface LaunchAppsResult {
    data class Parsed(val apps: List<LaunchApp>) : LaunchAppsResult

    data class Invalid(val reason: String) : LaunchAppsResult
}

/**
 * 設定ファイルの `launchApps` を読み、検証する
 *
 * 形は、THINKLET の `key_config` の `action-param` に合わせている。許可リストを黙って取りこぼさないよう、未知のキーは不正にする。
 */
internal object LaunchAppsParser {
    const val KEY = "launchApps"

    private const val MAX_APPS = 32
    private const val MAX_EXTRAS = 16
    private const val MAX_DESCRIPTION = 200
    private const val MAX_IDENTIFIER = 255
    private const val MAX_KEY_NAME = 64
    private const val MAX_STRING_VALUE = 1024

    private val nameRegex = Regex("^[a-z0-9][a-z0-9_-]{0,31}$")
    private val packageSegmentRegex = Regex("^[A-Za-z][A-Za-z0-9_]*$")

    private val entryKeys = setOf("name", "description", "action-param")
    private val paramKeys = setOf("package-name", "class-name", "action-name", "extras", "flags")
    private val extraKeys = setOf("key-name", "key-type", "key-value")

    private const val TYPE_STRING = "String"
    private const val TYPE_INT = "int"

    private val activityFlags = LaunchFlag.entries.associateBy { it.name }

    // key_config の資料に載っている別名のうち、Activity の起動では別の意味になるもの
    private val nonActivityFlags =
        setOf(
            "FLAG_DEBUG_LOG_RESOLUTION",
            "FLAG_EXCLUDE_STOPPED_PACKAGES",
            "FLAG_FROM_BACKGROUND",
            "FLAG_GRANT_PERSISTABLE_URI_PERMISSION",
            "FLAG_GRANT_PREFIX_URI_PERMISSION",
            "FLAG_GRANT_READ_URI_PERMISSION",
            "FLAG_GRANT_WRITE_URI_PERMISSION",
            "FLAG_INCLUDE_STOPPED_PACKAGES",
            "FLAG_RECEIVER_FOREGROUND",
            "FLAG_RECEIVER_NO_ABORT",
            "FLAG_RECEIVER_REGISTERED_ONLY",
            "FLAG_RECEIVER_REPLACE_PENDING",
        )

    private class Failure(message: String) : Exception(message)

    fun parse(element: JsonElement): LaunchAppsResult =
        try {
            LaunchAppsResult.Parsed(parseApps(element))
        } catch (e: Failure) {
            LaunchAppsResult.Invalid(e.message.orEmpty())
        }

    private fun parseApps(element: JsonElement): List<LaunchApp> {
        if (element !is JsonArray) {
            throw Failure("$KEY は、配列で書いてください(例: [{\"name\": ..., \"action-param\": {...}}])")
        }
        if (element.size > MAX_APPS) {
            throw Failure("$KEY は、${MAX_APPS}件までです(${element.size}件あります)")
        }
        val names = mutableSetOf<String>()
        return element.mapIndexed { index, item ->
            val app = parseEntry(index, item)
            if (!names.add(app.name)) {
                throw Failure("$KEY[$index](name=${app.name}): name が重複しています")
            }
            app
        }
    }

    private fun parseEntry(index: Int, item: JsonElement): LaunchApp {
        var label = "$KEY[$index]"
        fun fail(detail: String): Nothing = throw Failure("$label: $detail")

        val entry = item as? JsonObject ?: fail("オブジェクト({ ... })で書いてください")
        checkKeys(entry, entryKeys, label)

        val name = entry["name"]?.stringOrNull() ?: fail("name は、文字列で必ず書いてください")
        if (!nameRegex.matches(name)) {
            fail("name \"$name\" は使えません(小文字の英数字で始まり、英数字・ハイフン・アンダースコアで 32 文字まで)")
        }
        label = "$KEY[$index](name=$name)"

        val description =
            entry["description"]?.let { raw ->
                val text = raw.stringOrNull() ?: fail("description は、文字列で書いてください")
                if (
                    text.isBlank() ||
                        text.length > MAX_DESCRIPTION ||
                        text.any { it.isISOControl() }
                ) {
                    fail("description は、空でない、改行や制御文字を含まない $MAX_DESCRIPTION 文字までの文字列にしてください")
                }
                text
            }

        val param =
            entry["action-param"] as? JsonObject ?: fail("action-param は、オブジェクト({ ... })で必ず書いてください")
        checkKeys(param, paramKeys, "$label: action-param")
        val where = "$label: action-param"

        val packageName =
            param["package-name"]?.stringOrNull()
                ?: throw Failure("$where.package-name は、文字列で必ず書いてください")
        validatePackage(packageName, "$where.package-name")

        val className =
            param["class-name"]?.let { raw ->
                val text = raw.stringOrNull() ?: throw Failure("$where.class-name は、文字列で書いてください")
                expandClassName(packageName, text, "$where.class-name")
            }

        val action =
            param["action-name"]?.let { raw ->
                val text = raw.stringOrNull() ?: throw Failure("$where.action-name は、文字列で書いてください")
                if (
                    text.isBlank() ||
                        text.length > MAX_IDENTIFIER ||
                        text.any { it.isWhitespace() || it.isISOControl() }
                ) {
                    throw Failure("$where.action-name は、空白や制御文字を含まない文字列にしてください")
                }
                if (className == null) {
                    throw Failure("$where.action-name を書くときは、class-name も必要です")
                }
                text
            }

        val extras = param["extras"]?.let { parseExtras(it, "$where.extras") } ?: emptyList()
        val flags = param["flags"]?.let { parseFlags(it, "$where.flags") } ?: emptySet()

        return LaunchApp(
            name = name,
            packageName = packageName,
            description = description,
            className = className,
            action = action,
            extras = extras,
            flags = flags,
        )
    }

    private fun checkKeys(obj: JsonObject, known: Set<String>, where: String) {
        val unknown = obj.keys - known
        if (unknown.isNotEmpty()) {
            throw Failure(
                "$where: 未知のキーがあります: ${unknown.joinToString()}。" +
                    "使えるキーは ${known.joinToString()} です(大文字小文字も区別します)"
            )
        }
    }

    private fun validatePackage(value: String, where: String) {
        val segments = value.split('.')
        if (
            value.length > MAX_IDENTIFIER ||
                segments.size < 2 ||
                !segments.all { packageSegmentRegex.matches(it) }
        ) {
            throw Failure("$where \"$value\" は使えません(ドットを含む、英字で始まる英数字と _ の名前にしてください)")
        }
    }

    /** 先頭が `.` の相対名は、パッケージ名を前に付けて、完全修飾名にする */
    private fun expandClassName(packageName: String, raw: String, where: String): String {
        val full = if (raw.startsWith('.')) packageName + raw else raw
        if (!full.contains('.') || raw.isEmpty()) {
            throw Failure("$where \"$raw\" は使えません(\".MainActivity\" か、完全修飾名で書いてください)")
        }
        val segments = full.split('.')
        val valid =
            full.length <= MAX_IDENTIFIER &&
                segments.all { segment ->
                    segment.isNotEmpty() &&
                        Character.isJavaIdentifierStart(segment.first()) &&
                        segment.all { Character.isJavaIdentifierPart(it) } &&
                        segment.none { it.isISOControl() }
                }
        if (!valid) {
            throw Failure("$where \"$raw\" は使えません(Java のクラス名として使える文字だけで、空の部分なしに書いてください)")
        }
        return full
    }

    private fun parseExtras(element: JsonElement, where: String): List<LaunchExtra> {
        val array = element as? JsonArray ?: throw Failure("$where は、配列で書いてください")
        if (array.size > MAX_EXTRAS) {
            throw Failure("$where は、${MAX_EXTRAS}件までです(${array.size}件あります)")
        }
        val keys = mutableSetOf<String>()
        return array.mapIndexed { index, item ->
            val at = "$where[$index]"
            val obj = item as? JsonObject ?: throw Failure("$at は、オブジェクトで書いてください")
            checkKeys(obj, extraKeys, at)

            val key = obj["key-name"]?.stringOrNull()
            if (key == null || key.isBlank() || key.length > MAX_KEY_NAME) {
                throw Failure("$at.key-name は、空でない文字列($MAX_KEY_NAME 文字まで)で必ず書いてください")
            }
            if (!keys.add(key)) {
                throw Failure("$at.key-name \"$key\" が重複しています")
            }

            val type =
                when (val raw = obj["key-type"]) {
                    null -> TYPE_STRING
                    else -> raw.stringOrNull()
                }
            val value = obj["key-value"] ?: throw Failure("$at.key-value が必要です")
            when (type) {
                TYPE_STRING -> {
                    val text =
                        value.stringOrNull()
                            ?: throw Failure("$at.key-value は、key-type が String なので、文字列で書いてください")
                    if (text.length > MAX_STRING_VALUE) {
                        throw Failure("$at.key-value は、${MAX_STRING_VALUE}文字までです")
                    }
                    LaunchExtra(key, LaunchExtraValue.Text(text))
                }
                TYPE_INT -> {
                    val number =
                        (value as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()
                            ?: throw Failure(
                                "$at.key-value は、key-type が int なので、Int の範囲の整数(数値)で書いてください"
                            )
                    LaunchExtra(key, LaunchExtraValue.Number(number))
                }
                else ->
                    throw Failure("$at.key-type は、$TYPE_STRING か $TYPE_INT で書いてください(大文字小文字も区別します)")
            }
        }
    }

    private fun parseFlags(element: JsonElement, where: String): Set<LaunchFlag> {
        val array = element as? JsonArray ?: throw Failure("$where は、文字列の配列で書いてください")
        return array
            .mapIndexed { index, item ->
                val at = "$where[$index]"
                val text = item.stringOrNull() ?: throw Failure("$at は、文字列で書いてください")
                activityFlags[text]
                    ?: if (text in nonActivityFlags) {
                        throw Failure(
                            "$at \"$text\" は、Activity の起動では使えません(FLAG_ACTIVITY_* だけが使えます)"
                        )
                    } else {
                        throw Failure(
                            "$at \"$text\" は未知の別名です(使えるのは ${activityFlags.keys.joinToString()} です)"
                        )
                    }
            }
            .toSet()
    }

    /** 文字列の JSON 値だけを返す(数値、真偽値、null は null) */
    private fun JsonElement.stringOrNull(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
}
