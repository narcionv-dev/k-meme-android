package com.kkabi.kmeme.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.kkabi.kmeme.core.Meme
import java.io.File
import java.io.FileOutputStream

/**
 * 밈짤 PNG 를 기기 갤러리에 저장한다.
 *
 * Android 10(API 29)부터는 MediaStore 의 `Pictures/까비밈짤` 폴더에 바로 넣고 권한이 필요 없다.
 * 그 아래 버전에서는 저장소 쓰기 권한이 있어야 해서, 없으면 앱 전용 사진 폴더에 저장하고 그 경로를 알려 준다.
 */
object MemeGallery {

    /** 갤러리에 보여 줄 폴더 이름. */
    const val ALBUM = "까비밈짤"

    /**
     * [meme] 을 갤러리에 저장한다.
     *
     * 인터넷 짤이면 그림을 먼저 받은 뒤 저장한다.
     *
     * @return 저장된 이미지의 Uri. 실패하면 null.
     */
    suspend fun saveToGallerySuspending(
        context: Context,
        meme: Meme,
        size: Int = MemeImageRenderer.DEFAULT_SIZE,
    ): Uri? {
        if (meme.isOnline) {
            RemoteMemeImageLoader.load(context, meme, size) ?: return null
        }
        return saveToGallery(context, meme, size)
    }

    /** @return 저장된 이미지의 Uri. 실패하면 null. */
    fun saveToGallery(context: Context, meme: Meme, size: Int = MemeImageRenderer.DEFAULT_SIZE): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, meme, size)
        } else {
            saveToPicturesLegacy(context, meme, size)
        }

    /** 파일 이름으로 쓸 안전한 제목. */
    private fun fileNameOf(meme: Meme, size: Int): String {
        val safe = meme.title.replace(Regex("[^가-힣a-zA-Z0-9]+"), "-").trim('-').ifBlank { meme.id }
        return "까비밈짤_${safe}_${size}.png"
    }

    private fun saveWithMediaStore(context: Context, meme: Meme, size: Int): Uri? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileNameOf(meme, size))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmapOf(meme, size).compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: error("openOutputStream 실패")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }.getOrNull()

    /** Android 9 이하: 공용 Pictures 폴더에 파일로 쓴다(권한 없으면 앱 전용 폴더). */
    private fun saveToPicturesLegacy(context: Context, meme: Meme, size: Int): Uri? = runCatching {
        val public = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        val dir = if (public.exists() || public.mkdirs()) public else appPicturesDir(context)
        if (!dir.exists() && !dir.mkdirs()) error("폴더를 만들지 못했다")
        val file = File(dir, fileNameOf(meme, size))
        FileOutputStream(file).use { out ->
            bitmapOf(meme, size).compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        // 갤러리에 알려 준다.
        MediaStore.Images.Media.insertImage(
            context.contentResolver,
            file.absolutePath,
            meme.title,
            "까비 밈짤 · ${meme.caption}",
        )?.let { Uri.parse(it) }
    }.getOrNull()

    /** 앱 전용 사진 폴더(권한이 없을 때 쓰는 대비책). */
    fun appPicturesDir(context: Context): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), ALBUM)

    private fun bitmapOf(meme: Meme, size: Int): Bitmap =
        MemeImageRenderer.bitmap(meme, size)
}
