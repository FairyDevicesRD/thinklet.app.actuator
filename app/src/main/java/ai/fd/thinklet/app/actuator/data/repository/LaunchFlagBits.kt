package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchFlag
import android.content.Intent

/**
 * [LaunchFlag] に対応する `Intent.FLAG_ACTIVITY_*` の値
 *
 * `Intent.FLAG_ACTIVITY_*` はコンパイル時の定数なので、JVM のテストでも使える。
 */
internal fun LaunchFlag.toBit(): Int =
    when (this) {
        LaunchFlag.FLAG_ACTIVITY_CLEAR_TASK -> Intent.FLAG_ACTIVITY_CLEAR_TASK
        LaunchFlag.FLAG_ACTIVITY_SINGLE_TOP -> Intent.FLAG_ACTIVITY_SINGLE_TOP
        LaunchFlag.FLAG_ACTIVITY_BROUGHT_TO_FRONT -> Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT
        LaunchFlag.FLAG_ACTIVITY_CLEAR_TOP -> Intent.FLAG_ACTIVITY_CLEAR_TOP
        LaunchFlag.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS -> Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        LaunchFlag.FLAG_ACTIVITY_FORWARD_RESULT -> Intent.FLAG_ACTIVITY_FORWARD_RESULT
        LaunchFlag.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY -> Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY
        LaunchFlag.FLAG_ACTIVITY_MULTIPLE_TASK -> Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        LaunchFlag.FLAG_ACTIVITY_NEW_DOCUMENT -> Intent.FLAG_ACTIVITY_NEW_DOCUMENT
        LaunchFlag.FLAG_ACTIVITY_NEW_TASK -> Intent.FLAG_ACTIVITY_NEW_TASK
        LaunchFlag.FLAG_ACTIVITY_NO_ANIMATION -> Intent.FLAG_ACTIVITY_NO_ANIMATION
        LaunchFlag.FLAG_ACTIVITY_NO_HISTORY -> Intent.FLAG_ACTIVITY_NO_HISTORY
        LaunchFlag.FLAG_ACTIVITY_NO_USER_ACTION -> Intent.FLAG_ACTIVITY_NO_USER_ACTION
        LaunchFlag.FLAG_ACTIVITY_PREVIOUS_IS_TOP -> Intent.FLAG_ACTIVITY_PREVIOUS_IS_TOP
        LaunchFlag.FLAG_ACTIVITY_REORDER_TO_FRONT -> Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        LaunchFlag.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED -> Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        LaunchFlag.FLAG_ACTIVITY_RETAIN_IN_RECENTS -> Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS
        LaunchFlag.FLAG_ACTIVITY_TASK_ON_HOME -> Intent.FLAG_ACTIVITY_TASK_ON_HOME
    }

/**
 * Intent に付ける flags の値
 *
 * サービスから Activity を起動するには `FLAG_ACTIVITY_NEW_TASK` が必須なので、指定がなくても、常に足す。
 */
internal fun Set<LaunchFlag>.toFlagBits(): Int =
    fold(Intent.FLAG_ACTIVITY_NEW_TASK) { bits, flag -> bits or flag.toBit() }
