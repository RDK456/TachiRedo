@file:OptIn(ExperimentalSerializationApi::class)

package app.tachiredo.erase

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.File

/** One image the reader has rubbed out. Never derived and never expired: only they can remove it. */
@Serializable
class HiddenImage(
    @ProtoNumber(1) val id: Long = 0,
    @ProtoNumber(2) val hashHorizontal: Long = 0,
    @ProtoNumber(3) val hashVertical: Long = 0,
    @ProtoNumber(4) val mean: Int = 0,
    @ProtoNumber(5) val aspect: Float = 0f,
    @ProtoNumber(6) val xStart: Float = 0f,
    @ProtoNumber(7) val xEnd: Float = 0f,
    @ProtoNumber(8) val createdAt: Long = 0,
    @ProtoNumber(9) val mangaTitle: String? = null,
    /** A small JPEG, only so the list can show what would come back. */
    @ProtoNumber(10) val thumbnail: ByteArray? = null,
    @ProtoNumber(11) val signature: ByteArray? = null,
    /** Set when too blank to recognise elsewhere: it then applies to this page only, at [yStart]. */
    @ProtoNumber(12) val pageId: Long? = null,
    @ProtoNumber(13) val yStart: Float? = null,
    @ProtoNumber(14) val padTop: Float? = null,
    @ProtoNumber(15) val padBottom: Float? = null,
    /** Set on the helper rule of an image: it comes and goes with the image it belongs to. */
    @ProtoNumber(16) val parentId: Long? = null,
    @ProtoNumber(17) val removesRows: Boolean? = null,
    @ProtoNumber(18) val colour: ByteArray? = null,
    @ProtoNumber(19) val keypoints: ByteArray? = null,
) {
    fun withId(id: Long) = HiddenImage(
        id, hashHorizontal, hashVertical, mean, aspect, xStart, xEnd, createdAt, mangaTitle, thumbnail,
        signature, pageId, yStart, padTop, padBottom, parentId, removesRows, colour, keypoints,
    )

    fun toRule() = HiddenImageRule(
        id = id,
        fingerprint = ImageFingerprint(hashHorizontal, hashVertical, mean),
        aspect = aspect,
        xStart = xStart,
        xEnd = xEnd,
        signature = signature,
        pageId = pageId,
        yStart = yStart,
        padTop = padTop ?: 0f,
        padBottom = padBottom ?: 0f,
        removesRows = removesRows,
        colour = colour,
        keypoints = keypoints,
    )
}

/** [lastId] is kept apart so that an id is never used twice. */
@Serializable
private class Stored(
    @ProtoNumber(1) val lastId: Long = 0,
    @ProtoNumber(2) val images: List<HiddenImage> = emptyList(),
)

/** The remembered images, all in memory and mirrored to one file. */
class HiddenImages(private val file: File) {

    constructor(context: Context) : this(File(context.filesDir, "hidden_images.pb"))

    private var lastId = 0L
    private val state = MutableStateFlow<List<HiddenImage>>(emptyList())
    val images: StateFlow<List<HiddenImage>> = state.asStateFlow()

    @Volatile
    var rules: List<HiddenImageRule> = emptyList()
        private set

    init {
        if (file.exists()) {
            runCatching { ProtoBuf.decodeFromByteArray(Stored.serializer(), file.readBytes()) }
                .onSuccess {
                    lastId = it.lastId
                    publish(it.images)
                }
                // Kept aside rather than overwritten by the next save: these are the reader's own decisions
                .onFailure { file.renameTo(File(file.path + ".unreadable")) }
        }
    }

    @Synchronized
    fun add(image: HiddenImage): Long {
        val id = ++lastId
        save(state.value + image.withId(id))
        return id
    }

    /** Removes an image and whatever belongs to it. */
    @Synchronized
    fun delete(id: Long) = save(state.value.filterNot { it.id == id || it.parentId == id })

    private fun save(images: List<HiddenImage>) {
        val temp = File(file.path + ".tmp")
        temp.writeBytes(ProtoBuf.encodeToByteArray(Stored.serializer(), Stored(lastId, images)))
        check(temp.renameTo(file) || (file.delete() && temp.renameTo(file))) { "Could not save" }
        publish(images)
    }

    private fun publish(images: List<HiddenImage>) {
        rules = images.map { it.toRule() }
        state.value = images
    }
}
