package dev.vishnuv.realitycheck.feedback

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The chat as one JSON file, written through a temp file and a rename. A bad or missing file reads as empty. */
class FeedbackStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): FeedbackChat = try {
        if (file.isFile) json.decodeFromString<FeedbackChat>(file.readText()) else FeedbackChat()
    } catch (e: CancellationException) {
        throw e
    } catch (_: SerializationException) {
        FeedbackChat()
    } catch (_: IllegalArgumentException) {
        FeedbackChat()
    } catch (_: IOException) {
        FeedbackChat()
    }

    fun save(chat: FeedbackChat) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(chat))
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) tmp.delete()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            // The chat stays in memory; the next save tries again.
        }
    }

    fun clear() {
        file.delete()
        File(file.parentFile, file.name + ".tmp").delete()
    }
}
