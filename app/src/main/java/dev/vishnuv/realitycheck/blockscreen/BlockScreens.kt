package dev.vishnuv.realitycheck.blockscreen

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Whose design: one limited app's own, or the one shared by all limited apps. */
sealed interface Owner {
    data class App(val packageName: String) : Owner
    data object Shared : Owner
}

/** Which design the block screen shows for an app. */
enum class Shown { OWN, SHARED, PET }

/** [photo] is set only for a photo background whose file exists; a missing photo is already a colour in [design]. */
data class Loaded(val design: BlockDesign, val photo: File?)

/**
 * Saved designs, one directory each under root (the app keeps root outside backup): the app's package
 * name or "shared", holding design.json and, for a photo background, photo.jpg. Everything read here is
 * untrusted: a bad file reads as "no design", and the photo is always PHOTO_FILE inside the owner's own
 * directory, whatever the JSON names.
 *
 * Disk I/O: call off the main thread. Every call except [changes] reads or writes files under a lock.
 * A save with a photo background and no photo file keeps no photo (it reads back as a colour); pass the
 * current design's [Loaded.photo] to keep it.
 */
class BlockScreens(private val root: File) {
    private val bumps = MutableStateFlow(0)

    /** Bumps on every save and remove, for the sheet and any reader of the designs to watch. */
    val changes: StateFlow<Int> = bumps.asStateFlow()

    @Synchronized
    fun load(owner: Owner): Loaded? = read(name(owner))

    @Synchronized
    fun shown(packageName: String): Shown = when {
        read(name(Owner.App(packageName))) != null -> Shown.OWN
        read(SHARED) != null -> Shown.SHARED
        else -> Shown.PET
    }

    /** What the block screen shows for an app: its own design, else the shared one; null means the pet. */
    @Synchronized
    fun resolve(packageName: String): Loaded? = read(name(Owner.App(packageName))) ?: read(SHARED)

    // Written under a -tmp name and renamed when complete: a crash mid-save leaves the old design.
    // [photo] is a JPEG to copy in; it may be this owner's current one, which stays until the swap.
    @Synchronized
    fun save(owner: Owner, design: BlockDesign, photo: File?) {
        write(name(owner), design, photo)
        bump()
    }

    @Synchronized
    fun remove(owner: Owner) {
        delete(name(owner))
        bump()
    }

    // The "use for all limited apps" switch: the shared design is saved first, so a failure keeps the app's own
    @Synchronized
    fun saveShared(fromApp: String, design: BlockDesign, photo: File?) {
        val own = name(Owner.App(fromApp))
        write(SHARED, design, photo)
        delete(own)
        bump()
    }

    private fun bump() = bumps.update { it + 1 }

    private fun name(owner: Owner): String = when (owner) {
        Owner.Shared -> SHARED
        is Owner.App -> owner.packageName.also {
            require(PACKAGE_NAME.matches(it)) { "Not a package name" }
        }
    }

    private fun read(name: String): Loaded? {
        val dir = File(root, name)
        // A crash between the two renames of a save leaves only the old design: put it back
        val old = File(root, "$name$OLD")
        if (!dir.exists() && old.isDirectory) old.renameTo(dir)
        val file = File(dir, DESIGN_FILE).takeIf { it.isFile } ?: return null
        val design = runCatching { parseDesign(file.readText()) }.getOrNull() ?: return null
        if (design.background !is Background.Photo) return Loaded(design, null)
        val photo = File(dir, PHOTO_FILE).takeIf { it.isFile }
            ?: return Loaded(design.copy(background = Background.Colour(PALETTE[0])), null)
        return Loaded(design.copy(background = Background.Photo(PHOTO_FILE)), photo)
    }

    private fun write(name: String, design: BlockDesign, photo: File?) {
        val live = File(root, name)
        val tmp = File(root, "$name$TMP").apply { deleteRecursively(); mkdirs() }
        val usesPhoto = design.background is Background.Photo
        val saved = if (usesPhoto) design.copy(background = Background.Photo(PHOTO_FILE)) else design
        File(tmp, DESIGN_FILE).writeText(saved.toJson())
        if (usesPhoto && photo != null) photo.copyTo(File(tmp, PHOTO_FILE))
        val old = File(root, "$name$OLD").apply { deleteRecursively() }
        if (live.exists()) check(live.renameTo(old)) { "Design save failed" }
        if (!tmp.renameTo(live)) {
            old.renameTo(live)
            error("Design save failed")
        }
        old.deleteRecursively()
    }

    private fun delete(name: String) {
        File(root, name).deleteRecursively()
        File(root, "$name$TMP").deleteRecursively()
        File(root, "$name$OLD").deleteRecursively()
    }

    private companion object {
        // Not ".tmp" and ".old": a package named com.x.tmp would collide with the tmp of com.x. A hyphen can't
        // be in a package name, nor can a name end in "shared" without a dot.
        const val TMP = "-tmp"
        const val OLD = "-old"
        const val SHARED = "shared"
        const val DESIGN_FILE = "design.json"
        val PACKAGE_NAME = Regex("""[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+""")
    }
}
