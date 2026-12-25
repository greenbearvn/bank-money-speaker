package vn.bankmoneyspeaker.qr

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/** Lưu ảnh QR vào thư viện ảnh và chia sẻ qua Android Sharesheet. Không cần quyền toàn bộ bộ nhớ. */
object QrFiles {
    private const val ALBUM = "BankMoneySpeaker"

    /** Android 8–9 cần WRITE_EXTERNAL_STORAGE (manifest giới hạn maxSdkVersion=28); 10+ không cần. */
    val needsLegacyWritePermission: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun saveToGallery(context: Context, bitmap: Bitmap, fileName: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveMediaStore(context, bitmap, fileName)
        else saveLegacy(context, bitmap, fileName)

    private fun saveMediaStore(context: Context, bitmap: Bitmap, fileName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                ?: error("Không mở được tệp")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(context: Context, bitmap: Bitmap, fileName: String): Uri? = runCatching {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "$fileName.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        Uri.fromFile(file)
    }.getOrNull()

    /** Ghi ảnh vào cache riêng của app rồi mở Sharesheet (Zalo, Messenger, Gmail...). */
    fun share(context: Context, bitmap: Bitmap, text: String) {
        context.startActivity(shareIntent(context, bitmap, text))
    }

    /** Writes the image (call off the main thread) and returns the Sharesheet intent to start on the main thread. */
    fun shareIntent(context: Context, bitmap: Bitmap, text: String): Intent {
        val dir = File(context.cacheDir, "qr").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // chỉ giữ ảnh mới nhất
        val file = File(dir, "vietqr_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri("VietQR", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Chia sẻ mã QR").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
