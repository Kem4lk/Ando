package com.ando.launcher.notifications

import android.app.Notification

/**
 * Ando's own sorting of notifications into kinds, for apps that put everything on one channel
 * (or name their channels unhelpfully): read from what a notification says and how it was
 * posted, right on the phone. Each kind can then be left out of the feed from the card's menu,
 * like the app's own channels.
 */
object NotificationKinds {
    data class Kind(val id: String, val name: String)

    private val MESSAGE = Kind("message", "Mesajlar")
    private val SECURITY = Kind("security", "Güvenlik ve giriş kodları")
    private val MENTION = Kind("mention", "Yorumlar, yanıtlar ve bahsetmeler")
    private val LIKE = Kind("like", "Beğeniler ve tepkiler")
    private val FOLLOW = Kind("follow", "Takip ve arkadaşlık istekleri")
    private val LIVE = Kind("live", "Canlı yayınlar")
    private val POST = Kind("post", "Yeni paylaşımlar ve hikâyeler")
    private val SUGGESTION = Kind("suggestion", "Öneriler ve keşfet")
    private val ORDER = Kind("order", "Sipariş ve kargo")
    private val MONEY = Kind("money", "Para hareketleri")
    private val PROMO = Kind("promo", "Kampanya ve indirimler")
    private val REMINDER = Kind("reminder", "Hatırlatmalar ve etkinlikler")
    private val NEWS = Kind("news", "Haberler")
    private val NEWSLETTER = Kind("newsletter", "Bültenler")
    private val UPDATE = Kind("update", "Güncelleme ve sistem")
    private val OTHER = Kind("other", "Diğer")

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    // Checked in this order: a login code that says "kampanya" is still a login code.
    private val rules: List<Pair<Kind, Regex>> = listOf(
        SECURITY to rx("doğrulama|dogrulama|giriş kodu|tek kullanımlık|şifre|sifre|parola|oturum açıl|yeni giriş|cihazdan giriş|güvenlik|verification|verify|security|sign[- ]?in|log(?:ged)? ?in|one[- ]time|otp|passcode|2fa"),
        MONEY to rx("₺|\\bTL\\b|\\bTRY\\b|harcama|ödeme|odeme|havale|\\beft\\b|fast ile|hesabınıza|hesabiniza|kartınız|kartiniz|bakiye|tahsil|fatura|payment|paid|transaction|transfer|balance|charged|refund|iade"),
        ORDER to rx("sipariş|siparis|kargo|kurye|teslim|yola çıktı|yolda|paketiniz|order|deliver|shipped|shipping|package|courier|on (?:the|its) way|out for delivery"),
        MENTION to rx("yorum|yanıtladı|yanitladi|cevap verdi|bahsetti|etiketledi|commented|replied|mentioned|tagged|@\\w+ (?:sana|you)"),
        LIKE to rx("beğendi|begendi|beğeni|tepki|reacted|liked|likes your|loved|❤|👍"),
        FOLLOW to rx("takip etmeye|takip etti|takip isteği|seni takip|arkadaşlık isteği|arkadaş ekle|bağlantı isteği|followed you|following you|follow request|friend request|connection request|wants to connect|invitation to connect"),
        LIVE to rx("canlı yayın|canlı yayında|canlıda|is live|went live|live now|started a live|live video|yayın başladı"),
        POST to rx("yeni gönderi|gönderi paylaştı|paylaştı|hikâye|hikaye|\\bstory\\b|\\bstories\\b|posted|shared a|new post|new video|yeni video|reel|uploaded|yükledi"),
        SUGGESTION to rx("tanıyor olabilir|tanıyor olabileceğin|öneri|önerilen|senin için|sana özel|keşfet|popüler|trend|may know|suggested|recommended|for you|you might like|trending|popular|don't miss|kaçırma|bunlara göz at|check out"),
        PROMO to rx("indirim|kampanya|fırsat|firsat|kupon|kod ile|koduyla|%\\s?\\d|\\d\\s?%|ücretsiz|bedava|hediye|kazan|puan|son gün|sınırlı|\\bsale\\b|discount|\\boffer|\\bdeals?\\b|coupon|promo|free shipping|limited time|save \\d"),
        REMINDER to rx("hatırlatma|hatirlatma|yaklaşıyor|randevu|toplantı|etkinlik|bugün saat|yarın saat|reminder|upcoming|starts in|meeting|event|appointment|due (?:today|tomorrow)"),
        NEWS to rx("son dakika|haber|gündem|breaking|news|headline"),
        UPDATE to rx("güncelleme|guncelleme|güncellendi|yeni sürüm|sürüm|yedekle|senkroniz|indiriliyor|yükleniyor|update|updated|new version|backup|sync|download|install"),
    )

    /** Every kind Ando can tell apart, by id: names for the menu and Ayarlar. */
    val all: Map<String, Kind> = (listOf(MESSAGE, SECURITY, MENTION, LIKE, FOLLOW, LIVE, POST, SUGGESTION, ORDER, MONEY, PROMO, REMINDER, NEWS, NEWSLETTER, UPDATE, OTHER)).associateBy { it.id }

    /** What only mail is sorted into: the kinds a mail can be, checked in this order. */
    private val mailRules: List<Pair<Kind, Regex>> = rules.filter { (k, _) -> k in listOf(SECURITY, MONEY, ORDER, PROMO, REMINDER, NEWS, SUGGESTION) } +
        listOf(NEWSLETTER to rx("bülten|bulten|newsletter|digest|haftalık|haftalik|aylık|weekly|monthly|daily|günlük özet|özetin|blog|webinar|podcast|no-?reply|noreply|abonelik|subscription"))

    /** Whether this is an e-mail: the mail app says so, or it is one of the mail apps. */
    private fun isMail(n: CapturedNotification) = n.category == Notification.CATEGORY_EMAIL

    fun classify(n: CapturedNotification): Kind {
        // A mail is sorted by what it says (a campaign, a bill, a newsletter...); a mail that is
        // none of these is a person writing: Mesajlar.
        if (isMail(n)) {
            val text = "${n.title}\n${n.text}"
            return mailRules.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }?.first ?: MESSAGE
        }
        if (n.isMessage || n.replyAction != null && n.category == Notification.CATEGORY_MESSAGE) return MESSAGE
        when (n.category) {
            Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL -> return MESSAGE
            Notification.CATEGORY_PROMO -> return PROMO
            Notification.CATEGORY_RECOMMENDATION -> return SUGGESTION
            Notification.CATEGORY_REMINDER, Notification.CATEGORY_EVENT, Notification.CATEGORY_ALARM -> return REMINDER
        }
        val text = "${n.title}\n${n.text}"
        rules.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }?.let { return it.first }
        return when (n.category) {
            Notification.CATEGORY_SOCIAL -> POST
            Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM, Notification.CATEGORY_STATUS -> UPDATE
            else -> OTHER
        }
    }
}
