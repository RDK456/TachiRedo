package app.tachiredo.reader

/** A 64-bit fingerprint of how a picture looks. The same page re-compressed or resized gives nearly the same one. */
object PageHash {
    /** [gray] is the brightness of the picture scaled to 9 by 8, row by row. Null for a picture too plain to tell apart. */
    fun of(gray: IntArray): Long? {
        require(gray.size == 72)
        if (gray.max() - gray.min() < 24) return null
        var hash = 0L
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                if (gray[y * 9 + x] > gray[y * 9 + x + 1] + 2) hash = hash or (1L shl (y * 8 + x))
            }
        }
        return hash
    }

    /** The fingerprint of a picture file, or null when it is too plain or cannot be read. */
    fun ofBytes(bytes: ByteArray): Long? = runCatching {
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 },
        ) ?: return null
        val small = android.graphics.Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        of(
            IntArray(72) {
                val c = small.getPixel(it % 9, it / 9)
                (android.graphics.Color.red(c) * 3 + android.graphics.Color.green(c) * 6 + android.graphics.Color.blue(c)) / 10
            },
        )
    }.getOrNull()

    fun distance(a: Long, b: Long) = java.lang.Long.bitCount(a xor b)

    fun matches(hash: Long, known: Collection<Long>) = known.any { distance(hash, it) <= 6 }
}
