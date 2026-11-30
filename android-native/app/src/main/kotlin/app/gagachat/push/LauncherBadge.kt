package app.gagachat.push

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Best-effort unread badge on the launcher icon.
 *
 * Android has no single public "set the badge" API. The portable mechanism is
 * the notification's own `setNumber` combined with `setShowBadge(true)` on the
 * channel, which every launcher that supports badges (Pixel, Samsung, Xiaomi,
 * Huawei, OnePlus…) reads. Several OEM launchers additionally expose a
 * documented broadcast; we send those too, so the count is correct even on
 * launchers that ignore `setNumber`.
 *
 * All calls are wrapped in `runCatching` by the caller because a missing OEM
 * provider must never crash the app.
 */
object LauncherBadge {

    /** Mirrors the unread count onto the launcher icon. [count] 0 clears it. */
    fun apply(context: Context, count: Int) {
        val safe = count.coerceAtLeast(0)
        runCatching { samsung(context, safe) }
        runCatching { huawei(context, safe) }
        runCatching { xiaomi(context, safe) }
        runCatching { sony(context, safe) }
        runCatching { htc(context, safe) }
        runCatching { lg(context, safe) }
        runCatching { oppo(context, safe) }
        runCatching { vivo(context, safe) }
        runCatching { asus(context, safe) }
    }

    private fun component(context: Context): ComponentName =
        ComponentName(context, "app.gagachat.MainActivity")

    private fun samsung(context: Context, count: Int) = context.sendBroadcast(
        Intent("android.intent.action.BADGE_COUNT_UPDATE").apply {
            putExtra("badge_count", count)
            putExtra("badge_count_package_name", context.packageName)
            putExtra("badge_count_class_name", component(context).className)
        },
    )

    private fun huawei(context: Context, count: Int) = context.sendBroadcast(
        Intent("com.huawei.launcher.badge").apply {
            putExtra("package", context.packageName)
            putExtra("class", component(context).className)
            putExtra("badge_count", count)
        },
    )

    private fun xiaomi(context: Context, count: Int) = context.sendBroadcast(
        Intent("android.intent.action.APPLICATION_MESSAGE_UPDATE").apply {
            putExtra("android.intent.extra.update_application_component_name", "${context.packageName}/${component(context).className}")
            putExtra("android.intent.extra.update_application_message_text", if (count > 0) count.toString() else "")
        },
    )

    private fun sony(context: Context, count: Int) = context.sendBroadcast(
        Intent("com.sonyericsson.home.action.UPDATE_BADGE").apply {
            putExtra("com.sonyericsson.home.intent.extra.badge.PACKAGE_NAME", context.packageName)
            putExtra("com.sonyericsson.home.intent.extra.badge.ACTIVITY_NAME", component(context).className)
            putExtra("com.sonyericsson.home.intent.extra.badge.SHOW_MESSAGE", count > 0)
            putExtra("com.sonyericsson.home.intent.extra.badge.MESSAGE", count.toString())
        },
    )

    private fun htc(context: Context, count: Int) = context.sendBroadcast(
        Intent("com.htc.launcher.action.UPDATE_SHORTCUT").apply {
            putExtra("packagename", context.packageName)
            putExtra("count", count)
        },
    )

    private fun lg(context: Context, count: Int) = context.sendBroadcast(
        Intent("com.lge.launcher2.action.UPDATE_BADGE").apply {
            putExtra("com.lge.launcher2.extra.badge.PACKAGE_NAME", context.packageName)
            putExtra("com.lge.launcher2.extra.badge.ACTIVITY_NAME", component(context).className)
            putExtra("com.lge.launcher2.extra.badge.SHOW_MESSAGE", count > 0)
            putExtra("com.lge.launcher2.extra.badge.MESSAGE", count.toString())
        },
    )

    private fun oppo(context: Context, count: Int) = context.sendBroadcast(
        Intent("com.oppo.unsettledevent").apply {
            putExtra("pakeageName", context.packageName)
            putExtra("number", count)
            putExtra("upgradeNumber", count)
        },
    )

    private fun vivo(context: Context, count: Int) = context.sendBroadcast(
        Intent("launcher.action.CHANGE_APPLICATION_NOTIFICATION_NUM").apply {
            putExtra("packageName", context.packageName)
            putExtra("className", component(context).className)
            putExtra("notificationNum", count)
        },
    )

    private fun asus(context: Context, count: Int) = context.sendBroadcast(
        Intent("android.intent.action.BADGE_COUNT_UPDATE").apply {
            putExtra("badge_count", count)
            putExtra("badge_count_package_name", context.packageName)
            putExtra("badge_count_class_name", component(context).className)
        },
    )
}
