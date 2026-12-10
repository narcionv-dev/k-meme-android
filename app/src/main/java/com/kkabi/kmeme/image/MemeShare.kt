package com.kkabi.kmeme.image

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.data.MemePrefs
/**
 * 짤을 클립보드에 복사하거나 다른 앱으로 공유한다.
 *
 * 클립보드에는 PNG 파일의 `content://` URI([FileProvider])를 넣는다. 카카오톡 같은 입력창에서
 * 길게 눌러 "붙여넣기"를 하면 이미지가 그대로 들어가고, 공유는 `ACTION_SEND`(image/png)로 보낸다.
 */
object MemeShare {

    /** PNG 파일의 공유용 URI. 캐시에 없으면 그 자리에서 그려 만든다. */
    fun uriFor(context: Context, meme: Meme, size: Int = MemeImageRenderer.DEFAULT_SIZE): Uri {
        val file = MemeImageRenderer.pngFile(context, meme, size)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * 인터넷 짤이면 그림을 먼저 받아 둔다(이미 받았으면 바로 true).
     * 앱 안에서 그린 짤은 받을 것이 없으므로 항상 true.
     */
    suspend fun ensureImage(context: Context, meme: Meme): Boolean =
        RemoteMemeImageLoader.ensure(context, meme)

    /**
     * 인터넷 짤을 받은 뒤 클립보드에 복사한다(복사·공유 버튼의 실제 처리).
     * 받지 못하면 안내만 하고 false 를 준다.
     */
    suspend fun copyToClipboardSuspending(context: Context, meme: Meme, showToast: Boolean = true): Boolean {
        if (!ensureImage(context, meme)) {
            if (showToast) {
                Toast.makeText(context, "인터넷에서 짤을 받지 못했어요. 연결을 확인해 주세요", Toast.LENGTH_SHORT).show()
            }
            return false
        }
        return copyToClipboard(context, meme, showToast)
    }

    /** 인터넷 짤을 받은 뒤 공유 시트를 연다. */
    suspend fun shareSuspending(context: Context, meme: Meme): Boolean {
        if (!ensureImage(context, meme)) {
            Toast.makeText(context, "인터넷에서 짤을 받지 못했어요. 연결을 확인해 주세요", Toast.LENGTH_SHORT).show()
            return false
        }
        return share(context, meme)
    }

    /**
     * 짤 이미지를 클립보드에 복사한다.
     * @return 복사에 성공하면 true.
     */
    fun copyToClipboard(context: Context, meme: Meme, showToast: Boolean = true): Boolean {
        return try {
            val uri = uriFor(context, meme)
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newUri(context.contentResolver, "까비 밈짤 · ${meme.title}", uri),
            )
            MemePrefs.of(context).markUsed(meme.id)
            if (showToast) {
                Toast.makeText(context, "짤 복사됨! 입력창 길게 눌러 붙여넣기", Toast.LENGTH_SHORT).show()
            }
            true
        } catch (t: Throwable) {
            if (showToast) {
                Toast.makeText(context, "짤을 복사하지 못했어요", Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    /** 공유 시트를 연다. 서비스에서 불러도 되도록 NEW_TASK 를 붙인다. */
    fun share(context: Context, meme: Meme): Boolean {
        return try {
            val uri = uriFor(context, meme)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "까비 밈짤 · ${meme.caption}")
                clipData = ClipData.newUri(context.contentResolver, "까비 밈짤", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "밈짤 공유").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            MemePrefs.of(context).markUsed(meme.id)
            true
        } catch (t: Throwable) {
            false
        }
    }
}
