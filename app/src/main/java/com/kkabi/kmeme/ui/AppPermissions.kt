package com.kkabi.kmeme.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import com.kkabi.kmeme.service.KMemeInputMethodService

/**
 * 설정 화면에서 보여 줄 권한 상태와, 그 설정으로 데려다주는 동작.
 *
 * 접근성 서비스는 쓰지 않는다(다른 앱의 입력창을 읽지 않는다). 대신 사용자가 직접 켜는
 * **밈 키보드**([KMemeInputMethodService])와 **플로팅 패널**(다른 앱 위에 표시) 두 가지를 쓴다.
 */

fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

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

// ─────────────────────────────────────────────────────── 밈 키보드(IME)

/** 우리 밈 키보드의 입력 방법 id(`패키지/서비스클래스`). */
fun memeKeyboardId(context: Context): String =
    ComponentName(context, KMemeInputMethodService::class.java).flattenToShortString()

/** 시스템 입력 방법 목록에서 우리 키보드를 찾는다(켜져 있는지 확인). */
private fun memeKeyboardInfo(context: Context): InputMethodInfo? {
    val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return null
    return runCatching {
        manager.inputMethodList.firstOrNull { it.packageName == context.packageName }
    }.getOrNull()
}

/** 사용자가 설정에서 우리 키보드를 켰는지. */
fun isMemeKeyboardEnabled(context: Context): Boolean = memeKeyboardInfo(context) != null

/** 지금 실제로 쓰고 있는 키보드가 우리 키보드인지. */
fun isMemeKeyboardSelected(context: Context): Boolean {
    val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    val ours = memeKeyboardId(context)
    return current != null && (current == ours || current.startsWith(ComponentName(context, KMemeInputMethodService::class.java).flattenToString()))
}

/** 키보드 목록에서 켜는 화면(입력 방법 설정)을 연다. */
fun openKeyboardSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 키보드 고르기 창을 띄운다(다른 앱에서도 지금 키보드를 바꿀 수 있다). */
fun showKeyboardPicker(context: Context) {
    val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
    runCatching { manager.showInputMethodPicker() }
}
