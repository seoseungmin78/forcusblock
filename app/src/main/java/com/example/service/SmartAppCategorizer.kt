package com.example.service

import com.example.data.local.HomeFolderEntity
import com.example.data.repository.InstalledAppInfo

data class SuggestedHomeFolder(
    val name: String,
    val colorHex: String,
    val apps: List<InstalledAppInfo>
)

/**
 * Offline, zero-permission smart app folder categorizer tailored for Korean & global Android apps.
 * Groups installed apps into clean Android launcher folders (업무·생산성, 금융·결제, 메신저·소통,
 * 교통·지도·생활, 유틸·도구) so users can organize their Focus Home in 1 tap.
 */
object SmartAppCategorizer {

    private data class CategoryRule(
        val name: String,
        val colorHex: String,
        val packageKeywords: List<String>,
        val labelKeywords: List<String>
    )

    private val RULES = listOf(
        CategoryRule(
            name = "금융 · 결제",
            colorHex = "#0D9488",
            packageKeywords = listOf(
                "viva.republica.toss", "kakaobank", "kbank", "kakaopay", "kbstar", "shinhan",
                "wooribank", "hanabank", "nh.smart", "ibk", "spay", "samsung.android.spay",
                "payco", "naverpay", "card", "bank", "banking", "finance", "wallet", "pass",
                "mobileid", "stock", "securities", "kiwoom", "miraeasset", "nhqv", "pay"
            ),
            labelKeywords = listOf(
                "토스", "은행", "뱅크", "카드", "페이", "결제", "증권", "주식", "금융",
                "패스", "pass", "신분증", "지갑", "wallet", "bank", "pay"
            )
        ),
        CategoryRule(
            name = "업무 · 생산성",
            colorHex = "#2558FF",
            packageKeywords = listOf(
                "slack", "notion", "android.gm", "outlook", "teams", "zoom", "docs", "sheets",
                "slides", "drive", "calendar", "keep", "onenote", "evernote", "office",
                "github", "openai", "claude", "trello", "jira", "asana", "todo", "notes",
                "snote", "hancom", "acrobat", "pdf", "mail", "work"
            ),
            labelKeywords = listOf(
                "메일", "gmail", "캘린더", "달력", "메모", "노트", "노션", "슬랙", "드라이브",
                "문서", "오피스", "할일", "일정", "회의", "zoom", "teams", "docs", "notes", "pdf"
            )
        ),
        CategoryRule(
            name = "메신저 · 소통",
            colorHex = "#D97706",
            packageKeywords = listOf(
                "kakao.talk", "naver.line", "telegram", "whatsapp", "discord", "messaging",
                "mms", "dialer", "contacts", "phone", "signal", "viber", "skype", "band", "nateon"
            ),
            labelKeywords = listOf(
                "카카오톡", "카톡", "라인", "텔레그램", "문자", "메시지", "전화", "연락처",
                "디스코드", "밴드", "채팅", "chat", "message", "call"
            )
        ),
        CategoryRule(
            name = "교통 · 지도 · 생활",
            colorHex = "#7C3AED",
            packageKeywords = listOf(
                "nmap", "kakaomap", "tmap", "kakaot", "korail", "srt", "subway", "bus",
                "maps", "uber", "baemin", "yogiyo", "coupang", "karrot", "daangn", "weather",
                "health", "shealth", "delivery", "taxi", "oliveyoung", "musinsa", "trip"
            ),
            labelKeywords = listOf(
                "지도", "맵", "지하철", "버스", "택시", "코레일", "날씨", "배달", "쿠팡",
                "당근", "헬스", "건강", "교통", "내비", "map", "subway", "weather"
            )
        ),
        CategoryRule(
            name = "유틸 · 도구",
            colorHex = "#475569",
            packageKeywords = listOf(
                "chrome", "sbrowser", "browser", "calculator", "deskclock", "clock", "camera",
                "gallery", "photos", "myfiles", "documentsui", "files", "settings", "papago",
                "translate", "dict", "recorder", "voicenote", "scanner", "qr"
            ),
            labelKeywords = listOf(
                "계산기", "시계", "카메라", "갤러리", "사진", "파일", "설정", "번역",
                "파파고", "사전", "녹음", "브라우저", "크롬", "인터넷", "clock", "camera", "files"
            )
        )
    )

    /**
     * Suggests smart folders for [apps], excluding apps already assigned to [existingFolders].
     * Only includes folders that match at least 1 installed app.
     */
    fun suggestFolders(
        apps: List<InstalledAppInfo>,
        existingFolders: List<HomeFolderEntity>
    ): List<SuggestedHomeFolder> {
        val alreadyFolderized = existingFolders.flatMap { it.packageList }.toSet()
        val unassigned = apps.filter { it.packageName !in alreadyFolderized }
        if (unassigned.isEmpty()) return emptyList()

        val buckets = linkedMapOf<String, MutableList<InstalledAppInfo>>()
        val colorByName = mutableMapOf<String, String>()

        for (app in unassigned) {
            val pkg = app.packageName.lowercase()
            val label = app.appName.lowercase()
            val matched = RULES.firstOrNull { rule ->
                rule.packageKeywords.any { kw -> pkg.contains(kw) } ||
                    rule.labelKeywords.any { kw -> label.contains(kw) }
            }
            if (matched != null) {
                buckets.getOrPut(matched.name) { mutableListOf() }.add(app)
                colorByName[matched.name] = matched.colorHex
            }
        }

        return buckets.entries
            .filter { it.value.isNotEmpty() }
            .map { (name, list) ->
                SuggestedHomeFolder(
                    name = name,
                    colorHex = colorByName[name] ?: "#2558FF",
                    apps = list.sortedBy { it.appName.lowercase() }
                )
            }
    }
}
