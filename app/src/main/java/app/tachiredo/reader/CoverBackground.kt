package app.tachiredo.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import eu.kanade.tachiyomi.data.cache.CoverCache
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The cover's average colour, darkened until a page stands out against it. Black when there is no saved cover. */
fun coverBackground(manga: Manga?): Int = runCatching {
    val file = Injekt.get<CoverCache>().getCoverFile(manga?.thumbnailUrl)!!
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 16 })!!
    val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
    Color.rgb(Color.red(pixel) / 4, Color.green(pixel) / 4, Color.blue(pixel) / 4)
}.getOrDefault(Color.BLACK)
