package com.kkabi.kmeme.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import com.kkabi.kmeme.service.KMemeAccessibilityService

/** 설정 화면에서 보여 줄 권한 상태와, 그 설정으로 데려다주는 동작. */

fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

/** 접근성 서비스가 사용자에 의해 켜져 있는지(시스템 설정 목록을 직접 확인한다). */
fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = ComponentName(context, KMemeAccessibilityService::class.java)
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false

    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        val name = splitter.next()
        val component = ComponentName.unflattenFromString(name) ?: continue
        if (component == expected) return true
    }
    return false
}

fun openOverlayPermissionSettings(context: Context) {
    val withPackage = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    val opened = runCatching {
        context.startActivity(withPackage.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

fun openAccessibilitySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
