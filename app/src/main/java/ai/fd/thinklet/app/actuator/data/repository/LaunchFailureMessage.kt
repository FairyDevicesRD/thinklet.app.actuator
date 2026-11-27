package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import android.content.ActivityNotFoundException

/**
 * 起動の失敗を、利用者(MCP のクライアント)に返す文言にする
 *
 * 画面のない端末で設定を直すとき、原因の見当が付くように、よくある 2 つの例外は、理由を添える。
 */
internal fun launchFailureMessage(app: LaunchApp, e: Throwable): String =
    when (e) {
        is ActivityNotFoundException ->
            "起動できる画面が見つかりません(アプリが入っていない、またはクラス名が違います: ${app.className ?: app.packageName})"
        is SecurityException -> "起動を許可されていません(相手の画面が非公開(exported でない)かもしれません)"
        else -> e.message ?: e.javaClass.simpleName
    }
