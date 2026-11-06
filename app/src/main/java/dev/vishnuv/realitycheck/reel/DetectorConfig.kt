package dev.vishnuv.realitycheck.reel

// What the detectors look for in each reel app. The defaults are what the apps use today (checked against the
// dumps in src/test/resources/dumps). config/detectors in Firestore can replace any field when an app update
// renames a view or a language's label is missing; docs/remote-config.md is its contract.
//
// Every field is a list, because Play rolls an app update out over weeks: the old and the new Instagram are on
// phones at the same time, so a renamed view keeps both names until the old version is gone. Labels are lists
// for languages too ("Reel by " is only English).

/**
 * Names one view may have across versions of a reel app. [find] tries the one that worked last first, so a
 * phone on either version costs one lookup per read once it has found its name; only a screen without the
 * view (not on the reels) tries them all. Read from the service's reader thread only.
 */
data class ViewIds(val names: List<String>) {
    constructor(vararg names: String) : this(names.toList())

    @Volatile private var last = 0

    fun find(root: ReelNode, prefix: String): List<ReelNode> {
        val start = last.coerceIn(0, (names.size - 1).coerceAtLeast(0))
        for (i in names.indices) {
            val k = (start + i) % names.size
            val found = root.findByViewId(prefix + names[k])
            if (found.isNotEmpty()) {
                last = k
                return found
            }
        }
        return emptyList()
    }
}

data class InstagramIds(
    val pager: ViewIds = ViewIds("clips_viewer_view_pager"),
    val video: ViewIds = ViewIds("clips_video_container"),
    val caption: ViewIds = ViewIds("clips_caption_component"),
    val reelBy: List<String> = listOf("Reel by "),
)

data class YouTubeIds(
    val recycler: ViewIds = ViewIds("reel_recycler"),
    val overlay: ViewIds = ViewIds("reel_player_overlay_root"),
    val timeBar: ViewIds = ViewIds("reel_time_bar"),
    val channel: List<String> = listOf("Go to channel "),
    val of: List<String> = listOf(" of "),
)

data class SnapchatIds(
    val container: ViewIds = ViewIds("spotlight_container"),
    val viewer: ViewIds = ViewIds("opera_viewer"),
    val page: List<String> = listOf("opera_content_index"),
    val survey: ViewIds = ViewIds("spotlight_cta_survey"),
)

data class DetectorConfig(
    val instagram: InstagramIds = InstagramIds(),
    val youtube: YouTubeIds = YouTubeIds(),
    val snapchat: SnapchatIds = SnapchatIds(),
) {
    companion object {
        private val VIEW_ID = Regex("[A-Za-z0-9_]{1,100}")
        private const val MAX_LABEL = 60
        private const val MAX_LABELS = 30
        // Old and new names of one view; more would mean many lookups on screens without it
        private const val MAX_IDS = 4

        /**
         * Reads the config/detectors document. The server writes it, but a typo there must never stop counting:
         * every field that is missing or doesn't look like a view id or a label keeps its built-in value.
         */
        fun parse(doc: Map<String, Any?>?): DetectorConfig {
            if (doc == null) return DetectorConfig()
            val ig = doc["instagram"].asMap()
            val yt = doc["youtube"].asMap()
            val sc = doc["snapchat"].asMap()
            val i = InstagramIds()
            val y = YouTubeIds()
            val s = SnapchatIds()
            return DetectorConfig(
                InstagramIds(
                    pager = ig.id("pager") ?: i.pager,
                    video = ig.id("video") ?: i.video,
                    caption = ig.id("caption") ?: i.caption,
                    reelBy = ig.labels("reelBy") ?: i.reelBy,
                ),
                YouTubeIds(
                    recycler = yt.id("recycler") ?: y.recycler,
                    overlay = yt.id("overlay") ?: y.overlay,
                    timeBar = yt.id("timeBar") ?: y.timeBar,
                    channel = yt.labels("channel") ?: y.channel,
                    of = yt.labels("of") ?: y.of,
                ),
                SnapchatIds(
                    container = sc.id("container") ?: s.container,
                    viewer = sc.id("viewer") ?: s.viewer,
                    page = sc.labels("page") ?: s.page,
                    survey = sc.id("survey") ?: s.survey,
                ),
            )
        }

        private fun Any?.asMap(): Map<*, *> = this as? Map<*, *> ?: emptyMap<String, Any>()

        // One name or a list of them (newest first); names that aren't view ids are dropped
        private fun Map<*, *>.id(key: String): ViewIds? {
            val raw = when (val v = this[key]) {
                is String -> listOf(v)
                is List<*> -> v
                else -> return null
            }
            return raw.mapNotNull { (it as? String)?.takeIf { s -> VIEW_ID.matches(s) } }.distinct().take(MAX_IDS).ifEmpty { null }?.let(::ViewIds)
        }

        // A list of labels, each kept only if sane; an empty or broken list keeps the built-in one
        private fun Map<*, *>.labels(key: String): List<String>? =
            (this[key] as? List<*>)?.take(MAX_LABELS)?.mapNotNull { (it as? String)?.takeIf(::goodLabel) }?.distinct()?.ifEmpty { null }

        // Not blank: an empty prefix would match every description
        private fun goodLabel(s: String) = s.isNotBlank() && s.length <= MAX_LABEL && s.none { it.isISOControl() }
    }
}
