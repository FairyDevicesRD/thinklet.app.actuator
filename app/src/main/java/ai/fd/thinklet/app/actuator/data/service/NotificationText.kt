package ai.fd.thinklet.app.actuator.data.service

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus

/**
 * 通知に出す文言
 *
 * サーバーの状態に合わせる。起動に失敗したときに「実行中です」と出さないため。
 */
internal fun notificationText(status: ServerStatus, port: Int): String =
    when (status) {
        ServerStatus.Starting -> "サーバーを起動しています…"
        is ServerStatus.Running -> "ポート${port}で実行中です(認証: ${if (status.authEnabled) "あり" else "なし"})"
        is ServerStatus.Failed -> "起動できませんでした: ${status.reason}"
        ServerStatus.Stopped -> "サーバーは停止しています"
    }
