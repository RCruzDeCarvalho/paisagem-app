package pt.ricardo.paisagem

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object Io {
    /** Lado maior com que a imagem é aberta, para não esgotar a memória. */
    private const val MAX_IN = 4096

    fun load(ctx: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(ctx.contentResolver, uri)
        // O ImageDecoder já aplica a orientação EXIF
        return ImageDecoder.decodeBitmap(source) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = info.size
            val m = max(s.width, s.height)
            if (m > MAX_IN) {
                val k = MAX_IN.toFloat() / m
                d.setTargetSize((s.width * k).toInt(), (s.height * k).toInt())
            }
        }
    }

    fun rotate(b: Bitmap): Bitmap =
        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true)

    private fun fileName() =
        "Paisagem_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".jpg"

    fun saveToGallery(ctx: Context, bmp: Bitmap): Uri {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName())
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Paisagem")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("não foi possível criar o ficheiro")
        cr.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        cr.update(uri, values, null, null)
        return uri
    }

    fun forSharing(ctx: Context, bmp: Bitmap): Uri {
        val dir = File(ctx.cacheDir, "partilha").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, fileName())
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".ficheiros", f)
    }
}

/** Vê no GitHub se há uma versão nova. */
object Updater {
    private const val REPO = "RCruzDeCarvalho/paisagem-app"
    const val LATEST_APK = "https://github.com/$REPO/releases/latest/download/paisagem.apk"

    data class Update(val versionName: String, val versionCode: Int)

    fun check(): Update? = try {
        val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val body = o.optString("body")
        val code = Regex("versionCode=(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val name = Regex("versionName=([\\w.]+)").find(body)?.groupValues?.get(1) ?: o.optString("name")
        if (code > BuildConfig.VERSION_CODE) Update(name, code) else null
    } catch (_: Exception) {
        null
    }
}
