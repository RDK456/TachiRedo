package app.tachiredo.source

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import android.graphics.Bitmap as AndroidBitmap

/** Novel chapters are drawn as pages, so the normal reader, downloads and progress all work for them. */
internal object NovelPages {

    const val HOST = "https://text.tachiredo.invalid/"

    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val MARGIN = 64

    private val paint by lazy {
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = 44f
            color = Color.rgb(0x2A, 0x25, 0x22)
            typeface = Typeface.SERIF
        }
    }

    private fun layout(text: CharSequence) = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, WIDTH - 2 * MARGIN)
        .setLineSpacing(0f, 1.35f)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .build()

    fun paginate(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val full = layout(text)
        val pages = mutableListOf<String>()
        var first = 0
        while (first < full.lineCount) {
            val bottom = full.getLineTop(first) + HEIGHT - 2 * MARGIN
            var last = first
            while (last + 1 < full.lineCount && full.getLineBottom(last + 1) <= bottom) last++
            pages += text.substring(full.getLineStart(first), full.getLineEnd(last))
            first = last + 1
        }
        return pages
    }

    fun render(request: Request, text: String): Response {
        val bitmap = AndroidBitmap.createBitmap(WIDTH, HEIGHT, AndroidBitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(0xF6, 0xEF, 0xE2))
        canvas.translate(MARGIN.toFloat(), MARGIN.toFloat())
        layout(text).draw(canvas)
        val out = ByteArrayOutputStream()
        bitmap.compress(AndroidBitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(out.toByteArray().toResponseBody("image/png".toMediaType()))
            .build()
    }
}
