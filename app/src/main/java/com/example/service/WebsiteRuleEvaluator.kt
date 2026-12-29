package com.example.service

import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.WebsiteRuleType
import java.net.URI

data class WebsiteBlockDecision(
    val isBlocked: Boolean,
    val matchedLabel: String = "",
    val matchedPattern: String = "",
    val isDohBypassAttempt: Boolean = false
)

data class WebsitePresetBundle(
    val id: String,
    val title: String,
    val subtitle: String,
    val entries: List<Pair<String, String>> // domain to Korean label
)

/**
 * Pure domain/URL/keyword/anti-bypass matching engine shared by BOTH:
 * - Layer 1: Local DNS VPN Firewall ([FocusDnsVpnService])
 * - Layer 2: Browser URL-bar Accessibility Inspector ([FocusBlockAccessibilityService])
 */
object WebsiteRuleEvaluator {

    /** Known DNS-over-HTTPS (DoH) resolver hosts blocked when anti-bypass is active. */
    val DOH_RESOLVER_DOMAINS: Set<String> = setOf(
        "dns.google",
        "dns.google.com",
        "dns64.dns.google",
        "cloudflare-dns.com",
        "mozilla.cloudflare-dns.com",
        "chrome.cloudflare-dns.com",
        "one.one.one.one",
        "1dot1dot1dot1.cloudflare-dns.com",
        "dns.quad9.net",
        "doh.opendns.com",
        "dns.adguard.com",
        "dns.adguard-dns.com",
        "dns.nextdns.io",
        "doh.cleanbrowsing.org",
        "dns.switch.ch",
        "doh.applied-privacy.net"
    )

    /** Known VPN / Proxy / Tor / bypass browser packages blocked when anti-bypass is active. */
    val BYPASS_VPN_AND_PROXY_PACKAGES: Set<String> = setOf(
        "com.cloudflare.onedotonedotonedotone",
        "ch.protonvpn.android",
        "com.nordvpn.android",
        "com.expressvpn.vpn",
        "com.surfshark.vpnclient.android",
        "com.wireguard.android",
        "net.openvpn.openvpn",
        "de.blinkt.openvpn",
        "org.torproject.torbrowser",
        "org.torproject.android",
        "com.psiphon3",
        "com.psiphon3.subscription",
        "com.opera.mini.native",
        "com.opera.browser",
        "com.cloudmosa.puffinFree",
        "com.cloudmosa.puffin",
        "com.windscribe.vpn",
        "com.ixolit.ipvanish",
        "com.privateinternetaccess.android",
        "com.hotspotshield.aff.android",
        "free.vpn.unblock.proxy.turbovpn",
        "com.fast.free.unblock.secure.vpn",
        "com.cyberghostvpn.android",
        "com.mullvad.mullvadvpn",
        "com.adguard.vpn"
    )

    /** Known browser packages & their Android address-bar view IDs for anti-DoH / Incognito inspection. */
    val BROWSER_URL_BAR_VIEW_IDS: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
        "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
        "com.chrome.dev" to listOf("com.chrome.dev:id/url_bar"),
        "com.sec.android.app.sbrowser" to listOf(
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.sec.android.app.sbrowser:id/url_bar"
        ),
        "com.sec.android.app.sbrowser.beta" to listOf(
            "com.sec.android.app.sbrowser.beta:id/location_bar_edit_text"
        ),
        "com.naver.whale" to listOf("com.naver.whale:id/url_bar"),
        "org.mozilla.firefox" to listOf(
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.firefox:id/url_bar_title"
        ),
        "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
        "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
        "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
        "com.nhn.android.search" to listOf("com.nhn.android.search:id/search_input")
    )

    /** Equivalent alias domains so blocking the primary domain also blocks shortlinks & mobile mirrors. */
    private val DOMAIN_ALIASES: Map<String, Set<String>> = mapOf(
        "youtube.com" to setOf("youtu.be", "youtube-nocookie.com", "ytimg.com"),
        "x.com" to setOf("twitter.com", "t.co", "twimg.com"),
        "twitter.com" to setOf("x.com", "t.co"),
        "instagram.com" to setOf("instagr.am", "cdninstagram.com"),
        "facebook.com" to setOf("fb.com", "fb.me", "fbcdn.net"),
        "tiktok.com" to setOf("tiktokv.com", "tiktokcdn.com", "musical.ly"),
        "reddit.com" to setOf("redd.it"),
        "twitch.tv" to setOf("ttvnw.net"),
        "dcinside.com" to setOf("dcinside.co.kr"),
        "fmkorea.com" to setOf("fmkorea.net")
    )

    val PRESET_BUNDLES: List<WebsitePresetBundle> = listOf(
        WebsitePresetBundle(
            id = "video_shorts",
            title = "유튜브 · 쇼츠 · 스트리밍",
            subtitle = "youtube.com, tiktok.com, twitch.tv, chzzk.naver.com",
            entries = listOf(
                "youtube.com" to "유튜브",
                "tiktok.com" to "틱톡",
                "twitch.tv" to "트위치",
                "chzzk.naver.com" to "치지직"
            )
        ),
        WebsitePresetBundle(
            id = "social_sns",
            title = "SNS 차단 묶음",
            subtitle = "instagram.com, x.com, facebook.com, threads.net",
            entries = listOf(
                "instagram.com" to "인스타그램",
                "x.com" to "X (트위터)",
                "facebook.com" to "페이스북",
                "threads.net" to "스레드"
            )
        ),
        WebsitePresetBundle(
            id = "community_webtoon",
            title = "커뮤니티 · 웹툰",
            subtitle = "dcinside.com, fmkorea.com, reddit.com, comic.naver.com",
            entries = listOf(
                "dcinside.com" to "디시인사이드",
                "fmkorea.com" to "에펨코리아",
                "reddit.com" to "레딧",
                "comic.naver.com" to "네이버 웹툰"
            )
        ),
        WebsitePresetBundle(
            id = "shopping",
            title = "쇼핑 유혹 차단",
            subtitle = "coupang.com, musinsa.com, aliexpress.com, temu.com",
            entries = listOf(
                "coupang.com" to "쿠팡",
                "musinsa.com" to "무신사",
                "aliexpress.com" to "알리익스프레스",
                "temu.com" to "테무"
            )
        )
    )

    /**
     * Normalizes user-typed website input (e.g. "https://m.youtube.com/shorts?foo=1")
     * into a clean lowercase domain ("youtube.com" or "m.youtube.com" without scheme/path/www).
     */
    fun normalizeDomainInput(raw: String): String {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val host = runCatching { URI(withScheme).host }.getOrNull()
            ?: trimmed
                .substringAfter("://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .substringBefore(":")
        return host
            .trim()
            .trimEnd('.')
            .removePrefix("www.")
    }

    fun normalizeKeywordInput(raw: String): String {
        return raw.trim().lowercase()
    }

    fun isBypassVpnOrProxyPackage(packageName: String): Boolean {
        return packageName in BYPASS_VPN_AND_PROXY_PACKAGES
    }

    fun isKnownBrowserPackage(packageName: String): Boolean {
        return packageName in BROWSER_URL_BAR_VIEW_IDS
    }

    /**
     * Evaluates a DNS QNAME (e.g. "m.youtube.com") against enabled website rules + anti-DoH guard.
     */
    fun evaluateDomain(
        rawDomain: String,
        enabledRules: List<BlockedWebsiteEntity>,
        blockDohResolvers: Boolean
    ): WebsiteBlockDecision {
        val domain = rawDomain.trim().lowercase().trimEnd('.')
        if (domain.isEmpty()) return WebsiteBlockDecision(isBlocked = false)

        if (blockDohResolvers && enabledRules.isNotEmpty()) {
            val matchedDoh = DOH_RESOLVER_DOMAINS.firstOrNull { doh ->
                domain == doh || domain.endsWith(".$doh")
            }
            if (matchedDoh != null) {
                return WebsiteBlockDecision(
                    isBlocked = true,
                    matchedLabel = "보안 DNS 우회 차단 ($matchedDoh)",
                    matchedPattern = matchedDoh,
                    isDohBypassAttempt = true
                )
            }
        }

        for (rule in enabledRules) {
            if (!rule.isEnabled) continue
            when (rule.parsedRuleType) {
                WebsiteRuleType.DOMAIN -> {
                    val target = normalizeDomainInput(rule.pattern)
                    if (target.isEmpty()) continue
                    if (matchesDomainOrAlias(domain, target)) {
                        return WebsiteBlockDecision(
                            isBlocked = true,
                            matchedLabel = rule.label.ifBlank { target },
                            matchedPattern = target
                        )
                    }
                }

                WebsiteRuleType.KEYWORD -> {
                    val keyword = normalizeKeywordInput(rule.pattern)
                    if (keyword.length >= 2 && domain.contains(keyword)) {
                        return WebsiteBlockDecision(
                            isBlocked = true,
                            matchedLabel = rule.label.ifBlank { keyword },
                            matchedPattern = keyword
                        )
                    }
                }
            }
        }

        return WebsiteBlockDecision(isBlocked = false)
    }

    /**
     * Evaluates a full URL string extracted from a browser's address bar (handles Incognito,
     * Private DNS, DoH, path keywords like "/shorts", and mobile subdomains).
     */
    fun evaluateBrowserUrl(
        rawUrlText: String,
        enabledRules: List<BlockedWebsiteEntity>
    ): WebsiteBlockDecision {
        val cleaned = rawUrlText.trim().lowercase()
        if (cleaned.isEmpty() || cleaned.contains(" ") || cleaned.startsWith("about:")) {
            return WebsiteBlockDecision(isBlocked = false)
        }

        val extractedHost = normalizeDomainInput(cleaned)

        for (rule in enabledRules) {
            if (!rule.isEnabled) continue
            when (rule.parsedRuleType) {
                WebsiteRuleType.DOMAIN -> {
                    val target = normalizeDomainInput(rule.pattern)
                    if (target.isEmpty()) continue
                    if (extractedHost.isNotEmpty() && matchesDomainOrAlias(extractedHost, target)) {
                        return WebsiteBlockDecision(
                            isBlocked = true,
                            matchedLabel = rule.label.ifBlank { target },
                            matchedPattern = target
                        )
                    }
                }

                WebsiteRuleType.KEYWORD -> {
                    val keyword = normalizeKeywordInput(rule.pattern)
                    if (keyword.length >= 2 && cleaned.contains(keyword)) {
                        return WebsiteBlockDecision(
                            isBlocked = true,
                            matchedLabel = rule.label.ifBlank { keyword },
                            matchedPattern = keyword
                        )
                    }
                }
            }
        }

        return WebsiteBlockDecision(isBlocked = false)
    }

    /**
     * Pre-compiled O(1) suffix hash lookup table so blocking 300+ websites in [FocusDnsVpnService]
     * evaluates every DNS query in microseconds without linear scanning.
     */
    class CompiledWebsiteRuleSet(
        private val domainToLabel: Map<String, String>,
        private val keywordRules: List<Pair<String, String>>
    ) {
        val isEmpty: Boolean
            get() = domainToLabel.isEmpty() && keywordRules.isEmpty()

        fun evaluateDomain(rawDomain: String, blockDohResolvers: Boolean): WebsiteBlockDecision {
            val domain = rawDomain.trim().lowercase().trimEnd('.')
            if (domain.isEmpty()) return WebsiteBlockDecision(isBlocked = false)

            if (blockDohResolvers && !isEmpty) {
                val matchedDoh = findSuffixMatch(domain, DOH_RESOLVER_MAP)
                if (matchedDoh != null) {
                    return WebsiteBlockDecision(
                        isBlocked = true,
                        matchedLabel = "보안 DNS 우회 차단 (${matchedDoh.first})",
                        matchedPattern = matchedDoh.first,
                        isDohBypassAttempt = true
                    )
                }
            }

            val domainMatch = findSuffixMatch(domain, domainToLabel)
            if (domainMatch != null) {
                return WebsiteBlockDecision(
                    isBlocked = true,
                    matchedLabel = domainMatch.second,
                    matchedPattern = domainMatch.first
                )
            }

            for ((keyword, label) in keywordRules) {
                if (domain.contains(keyword)) {
                    return WebsiteBlockDecision(
                        isBlocked = true,
                        matchedLabel = label,
                        matchedPattern = keyword
                    )
                }
            }

            return WebsiteBlockDecision(isBlocked = false)
        }

        private fun findSuffixMatch(domain: String, table: Map<String, String>): Pair<String, String>? {
            var candidate = domain
            while (candidate.isNotEmpty()) {
                val label = table[candidate]
                if (label != null) return candidate to label
                val dot = candidate.indexOf('.')
                if (dot < 0 || dot + 1 >= candidate.length) break
                candidate = candidate.substring(dot + 1)
            }
            return null
        }
    }

    private val DOH_RESOLVER_MAP: Map<String, String> = DOH_RESOLVER_DOMAINS.associateWith { it }

    fun compileRules(enabledRules: List<BlockedWebsiteEntity>): CompiledWebsiteRuleSet {
        val domainMap = HashMap<String, String>(enabledRules.size * 2)
        val keywords = mutableListOf<Pair<String, String>>()
        for (rule in enabledRules) {
            if (!rule.isEnabled) continue
            when (rule.parsedRuleType) {
                WebsiteRuleType.DOMAIN -> {
                    val target = normalizeDomainInput(rule.pattern)
                    if (target.isEmpty()) continue
                    val label = rule.label.ifBlank { target }
                    domainMap[target] = label
                    DOMAIN_ALIASES[target]?.forEach { alias ->
                        domainMap.putIfAbsent(alias, label)
                    }
                }

                WebsiteRuleType.KEYWORD -> {
                    val kw = normalizeKeywordInput(rule.pattern)
                    if (kw.length >= 2) {
                        keywords.add(kw to rule.label.ifBlank { kw })
                    }
                }
            }
        }
        return CompiledWebsiteRuleSet(domainMap, keywords)
    }

    private fun matchesDomainOrAlias(candidateDomain: String, blockedDomain: String): Boolean {
        if (candidateDomain == blockedDomain || candidateDomain.endsWith(".$blockedDomain")) {
            return true
        }
        val aliases = DOMAIN_ALIASES[blockedDomain] ?: return false
        return aliases.any { alias ->
            candidateDomain == alias || candidateDomain.endsWith(".$alias")
        }
    }
}
