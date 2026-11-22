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
    // The comments sheet (any bottom sheet); while it's up the reel is covered
    val sheet: ViewIds = ViewIds("bottom_sheet_container"),
    // How an ad's video describes itself ("Sponsored Reel by name. ..."): on the viewer, but not counted
    val sponsored: List<String> = listOf("Sponsored "),
)

data class YouTubeIds(
    val recycler: ViewIds = ViewIds("reel_recycler"),
    // YouTube 21.45 (Nov 2026) dropped the overlay root; its channel button sits straight in the page
    val overlay: ViewIds = ViewIds("reel_player_overlay_root", "reel_player_page_container"),
    // Retained for config wire compatibility with older clients; new clients identify by caption.
    val timeBar: ViewIds = ViewIds("reel_time_bar"),
    val channel: List<String> = listOf("Go to channel "),
    val of: List<String> = listOf(" of "),
    // The comments and description panel; while it's up the short is covered
    val panel: ViewIds = ViewIds("app_engagement_panel"),
)

data class SnapchatIds(
    val container: ViewIds = ViewIds("spotlight_container"),
    val viewer: ViewIds = ViewIds("opera_viewer"),
    val page: List<String> = listOf("opera_content_index"),
    val survey: ViewIds = ViewIds("spotlight_cta_survey"),
)

// Facebook strips its view ids, so everything here is a label, in Facebook's own language (an in-app setting, apart from
// the phone's). One line per language, read from Facebook 586 on a Pixel 8 on 2026-11-08 and 09 (73 languages; a line
// is left out where a language shares an earlier one's words, and Catalan shows English). viewer: the full-screen reel's
// description on the Reels tab, then for a reel opened from the feed or a profile. author: the author's button, %s
// standing for the name (which comes first in many languages). config/detectors can add more.
data class FacebookLabels(
    val viewer: List<String> = listOf(
        "Reels tab details", "Reel details", // English
        "Reels टैब की जानकारी", "रील के बारे में जानकारी", // Hindi
        "റീൽസ് ടാബ് വിശദാംശങ്ങൾ", "റീൽ വിശദാംശങ്ങൾ", // Malayalam
        "ரீல்ஸ் பிரிவின் விவரங்கள்", "ரீல் விவரங்கள்", // Tamil
        "Reels ٹیب کی تفصیلات", "رِیل کی تفصیلات", // Urdu
        "Reels ট্যাবের বিশদ বিবরণ", "রিলের বিশদ বিবরণ", // Bengali
        "రీల్స్ ట్యాబ్\u200C వివరాలు", "రీల్ వివరాలు", // Telugu
        "Reels टॅब तपशील", "रीलचा तपशील", // Marathi
        "Reels ટેબની વિગતો", "રીલની વિગતો", // Gujarati
        "Reels ਟੈਬ ਦੇ ਵੇਰਵੇ", "ਰੀਲ ਦੇ ਵੇਰਵੇ", // Punjabi
        "ৰীলসমূহৰ টেবৰ সবিশেষ", "ৰীলসমূহৰ সবিশেষ", // Assamese
        "Detalles de la pestaña \"Reels\"", "Detalles del reel", // Spanish
        "Detalhes da aba Reels", "Detalhes do reel", // Portuguese
        "تفاصيل علامة التبويب ريلز", "تفاصيل مقطع ريلز", // Arabic
        "Détails de l’onglet Reels", "Détails du reel", // French
        "Chi tiết về tab Reels", "Chi tiết về thước phim", // Vietnamese
        "รายละเอียดแท็บ Reels", "รายละเอียดคลิป Reels", // Thai
        "रिल ट्याबसम्बन्धी विवरण", "रिलसम्बन्धी विवरण", // Nepali
        "Detalles de la pestaña Reels", // Spanish (Spain)
        "Detalhes do separador Reels", // Portuguese (Portugal)
        "Reels sekmesi detayları", "Reels videosu detayları", // Turkish
        "Mga detalye ng tab ng reels", "Mga detalye ng reel", // Filipino
        "Butiran tab Reels", "Butiran reel", // Malay
        "Details zum Reels-Tab", "Details zum Reel", // German
        "Dettagli della tab Reels", "Dettagli del reel", // Italian
        "Сведения о вкладке Reels", "Сведения о видео Reels", // Russian
        "Szczegóły karty Rolki", "Szczegóły rolki", // Polish
        "جزئیات برگه حلقه\u200Cهای فیلم", "جزئیات حلقه فیلم", // Persian
        "Відомості про вкладку з відео Reels", "Відомості про відео Reels", // Ukrainian
        "リールタブの詳細", "リール動画の詳細", // Japanese
        "릴스 탭 상세 정보", "릴스 상세 정보", // Korean
        "Reels 选项卡详情", "Reels 详情", // Chinese (Simplified)
        "Detail tab reel", "Detail reel", // Indonesian
        "Reels တက်ဘ် အသေးစိတ်", "Reels ဗီဒီယို အသေးစိတ်", // Burmese
        "Details tabblad Reels", "Reeldetails", // Dutch
        "Maelezo ya kichupo cha Vibiringo", "Maelezo ya Kibiringo", // Swahili
        "ព័ត៌មានលម្អិតអំពីផ្ទាំង Reels", "ព័ត៌មានលម្អិត\u200Bអំពីវីដេអូខ្លី", // Khmer
        "פרטי לשונית Reels", "פרטי סרטון ה-Reels", // Hebrew
        "Reels 分頁詳情", "Reel 詳情", // Chinese (Hong Kong)
        "Information om fliken Reels", "Reelinfo", // Swedish
        "Podrobnosti z karty Reels", "Podrobnosti o reelu", // Czech
        "Λεπτομέρειες καρτέλας Reels", "Λεπτομέρειες reel", // Greek
        "Detalii despre fila Reels", "Detalii reel", // Romanian
        "Reels lap adatai", "Reels-videó adatai", // Hungarian
        "Kelojen välilehden tiedot", "Kelan tiedot", // Finnish
        "Detaljer om Reels-fanen", "Informasjon om reel", // Norwegian
        "Pojedinosti o kartici Reels", "Pojedinosti o videouratku", // Croatian
        "Подробности за раздел „Ленти“", "Подробности за лентата", // Bulgarian
        "Детаљи картице Reels", "Детаљи Reels снимка", // Serbian
        "Podrobnosti zavihka Reels", "Podrobnosti interaktivnega videa", // Slovenian
        "„Reels“ vaizdo įrašaų skirtuko informacija", "„Reels“ vaizdo įrašo informacija", // Lithuanian
        "Vahekaardi Reels üksikasjad", "Meediumiklipi üksikasjad", // Estonian
        "Detajet e skedës së skenës", "Detajet e skenës", // Albanian
        "Reels tab-vərəqəsi təfərrüatları", "Reels videosu təfərrüatları", // Azerbaijani
        "Reels қойындысының мәліметтері", "Reels видеосы туралы мәлімет", // Kazakh
        "Reels sahifasi tafsilotlari", "Reel tafsilotlari", // Uzbek
        "Звесткі пра ўкладку Reels", "Звесткі пра відэа Reels", // Belarusian
        "Detalji kartice Reels", "Detalji videokolaža", // Bosnian
        "Детали за картичката Reels", "Детали за видеоролна", // Macedonian
        "Besonderhede van Reels-oortjie", "Besonderhede van Reels-video", // Afrikaans
        "Dhetail tab Reels", "Dhetail reel", // Javanese
        "د ریلز ټب توضیحات", "د ریل معلومات", // Pashto
        "\"Reels\" өтмөгү тууралуу толук маалыматтар", "Reels видеосу тууралуу толук маалыматтар", // Kyrgyz
        "Тафсилоти варақаи Reels", "Тафсилоти видеои кӯтоҳ", // Tajik
        "Faahfaahinada taabka muuqaalada gaagaaban", "Faahfaahinada muuqaalka gaaban", // Somali
        "Podrobnosti karty s reelmi", "Podrobnosti o reele", // Slovak
        "Reels-ის ჩანართის დეტალური ინფორმაცია", "ფირის დეტალური ინფორმაცია", // Georgian
        "ລາຍລະອຽດແຖບຄລິບ Reel", "ລາຍລະອຽດຄລິບ Reel", // Lao
        "Hûrgilîyên hilpekîna reelan", "Hûrgilîyên reelê", // Kurdish (Kurmanji)
        "خشتەبەندی وردەکارییەکانی ڕیڵ", "وردەکارییەکانی ڕیڵ", // Central Kurdish
        "Reels 頁籤詳情", // Chinese (Taiwan)
        "Reels ಟ್ಯಾಬ್ ವಿವರಗಳು", "ರೀಲ್ ವಿವರಗಳು", // Kannada
    ),
    val author: List<String> = listOf(
        "View %s's reels", // English
        "%s की रील्स देखें", // Hindi
        "%s എന്നയാളുടെ റീലുകൾ കാണുക", // Malayalam
        "%s அவர்களின் ரீல்ஸைப் பார்க்கலாம்", // Tamil
        "%s کی ریلز دیکھیں", // Urdu
        "%s-এর রিল দেখুন", // Bengali
        "%sకు చెందిన రీల్\u200Cలను చూడండి", // Telugu
        "%s यांच्या रील पहा", // Marathi
        "%sની રીલ જુઓ", // Gujarati
        "%s ਦੀਆਂ ਰੀਲਾਂ ਦੇਖੋ", // Punjabi
        "%sৰ ৰীল চাওক", // Assamese
        "Ver reels de %s", // Spanish
        "Ver os reels de %s", // Portuguese
        "عرض مقاطع ريلز من %s", // Arabic
        "Voir les reels de %s", // French
        "Xem thước phim của %s", // Vietnamese
        "ดูคลิป Reels ของ %s", // Thai
        "%s का रिलहरू हेर्नुहोस्", // Nepali
        "%s'in Reels videolarını gör", // Turkish
        "Tingnan ang mga reel ni %s", // Filipino
        "Lihat reel %s", // Malay
        "%ss Reels ansehen", // German
        "Visualizza i reel di %s", // Italian
        "Посмотреть видео Reels %s", // Russian
        "Wyświetl rolki %s", // Polish
        "مشاهده حلقه\u200Cهای فیلم %s", // Persian
        "Переглянути відео Reels від профілю %s", // Ukrainian
        "%sさんのリール動画を見る", // Japanese
        "%s님의 릴스 보기", // Korean
        "查看%s的 Reels", // Chinese (Simplified)
        "%s ရဲ့ Reels ဗီဒီယိုတွေကို ကြည့်ရန်", // Burmese
        "Reels van %s bekijken", // Dutch
        "Tazama vibiringo vya %s", // Swahili
        "មើល\u200Bរីលរបស់ %s", // Khmer
        "צפייה בסרטוני ה-Reels של %s", // Hebrew
        "查看%s的 Reel", // Chinese (Hong Kong)
        "Visa reels från %s", // Swedish
        "Zobrazit reely od %s", // Czech
        "Δείτε τα reel του χρήστη %s", // Greek
        "Vezi reel-urile postate de %s", // Romanian
        "%s Reels-videóinak megtekintése", // Hungarian
        "Näytä käyttäjän %s kelat", // Finnish
        "Se %s sine reeler", // Norwegian
        "Prikaži videouratke %s", // Croatian
        "Вижте лентите на %s", // Bulgarian
        "Погледајте Reels снимке корисника %s", // Serbian
        "Prikaži interaktivne videe osebe %s", // Slovenian
        "Žr. %s „Reels“ vaizdo įrašus", // Lithuanian
        "Vaata kasutaja %s meediumiklippe", // Estonian
        "Shiko skenat e %s", // Albanian
        "%s Reels videolarına bax", // Azerbaijani
        "%s Reels видеоларын көру", // Kazakh
        "%sning Reels videolarini koʻrish", // Uzbek
        "Паглядзець відэа Reels %s", // Belarusian
        "Prikaži videokolaže  osobe %s", // Bosnian
        "Прикажи ги видеоролните на %s", // Macedonian
        "Bekyk %s se Reels-video’s", // Afrikaans
        "Deleng reele %s", // Javanese
        "د %s ریلونه وګورئ", // Pashto
        "%s Reels видеолорун көрүү", // Kyrgyz
        "Дидани видеоҳои кӯтоҳи %s", // Tajik
        "Eeg muuqaallada gaagaaban ee %s", // Somali
        "Zobraziť reely používateľa %s", // Slovak
        "%s ფირების ნახვა", // Georgian
        "ເບິ່ງຄລິບ Reel ຂອງ %s", // Lao
        "Reelên %s bibîne", // Kurdish (Kurmanji)
        "بینینی ڕیڵەکانی %s", // Central Kurdish
        "%s ಅವರ ರೀಲ್\u200Cಗಳನ್ನು ವೀಕ್ಷಿಸಿ", // Kannada
    ),
)

/**
 * An app whose reel viewer is known by its video player's view id alone (PlayerReels). player: the player, one per
 * page. top: only for an app whose reel list starts at the top of a view (PlayerViewer.LIST_AT_TOP, Instagram Lite),
 * that view. The ids come from another open-source reel blocker (Scrolless, 2026-11-11), not from our own dumps.
 */
data class PlayerIds(
    val player: ViewIds,
    val top: ViewIds? = null,
)

data class DetectorConfig(
    val instagram: InstagramIds = InstagramIds(),
    val youtube: YouTubeIds = YouTubeIds(),
    val snapchat: SnapchatIds = SnapchatIds(),
    val facebook: FacebookLabels = FacebookLabels(),
    val tiktok: PlayerIds = PlayerIds(ViewIds("player_view")),
    val tiktokLite: PlayerIds = PlayerIds(ViewIds("simplayer_api_player_view")),
    val instagramLite: PlayerIds = PlayerIds(ViewIds("video_view"), top = ViewIds("main_layout")),
    val facebookLite: PlayerIds = PlayerIds(ViewIds("video_view")),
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
            val fb = doc["facebook"].asMap()
            val i = InstagramIds()
            val y = YouTubeIds()
            val s = SnapchatIds()
            val f = FacebookLabels()
            val d = DetectorConfig()
            return DetectorConfig(
                InstagramIds(
                    pager = ig.id("pager") ?: i.pager,
                    video = ig.id("video") ?: i.video,
                    caption = ig.id("caption") ?: i.caption,
                    reelBy = ig.labels("reelBy") ?: i.reelBy,
                    sheet = ig.id("sheet") ?: i.sheet,
                    sponsored = ig.labels("sponsored") ?: i.sponsored,
                ),
                YouTubeIds(
                    recycler = yt.id("recycler") ?: y.recycler,
                    overlay = yt.id("overlay") ?: y.overlay,
                    timeBar = yt.id("timeBar") ?: y.timeBar,
                    channel = yt.labels("channel") ?: y.channel,
                    of = yt.labels("of") ?: y.of,
                    panel = yt.id("panel") ?: y.panel,
                ),
                SnapchatIds(
                    container = sc.id("container") ?: s.container,
                    viewer = sc.id("viewer") ?: s.viewer,
                    page = sc.labels("page") ?: s.page,
                    survey = sc.id("survey") ?: s.survey,
                ),
                // Added to the built-in labels, not instead of them: they cover dozens of languages
                FacebookLabels(
                    viewer = (f.viewer + fb.labels("viewer").orEmpty()).distinct(),
                    author = (f.author + fb.labels("author").orEmpty().filter(::goodTemplate)).distinct(),
                ),
                tiktok = doc["tiktok"].asMap().player(d.tiktok),
                tiktokLite = doc["tiktokLite"].asMap().player(d.tiktokLite),
                instagramLite = doc["instagramLite"].asMap().player(d.instagramLite),
                facebookLite = doc["facebookLite"].asMap().player(d.facebookLite),
            )
        }

        // top is read only where the built-in one has it: it decides how the viewer is found, not only a name
        private fun Map<*, *>.player(built: PlayerIds) = PlayerIds(
            player = id("player") ?: built.player,
            top = built.top?.let { id("top") ?: it },
        )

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

        // One %s, with words around it: a bare "%s" would make any description an author
        private fun goodTemplate(s: String) = s.split("%s").size == 2 && s.replace("%s", "").isNotBlank()
    }
}
