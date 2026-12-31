package com.example.service

import com.example.data.local.HomeFolderEntity
import com.example.data.repository.InstalledAppInfo

data class SuggestedHomeFolder(
    val name: String,
    val colorHex: String,
    val apps: List<InstalledAppInfo>
)

/**
 * Offline, zero-permission 100%-coverage smart app folder categorizer for Android.
 *
 * Uses a 3-layer classification pipeline so EVERY Play Store downloaded app AND EVERY
 * preinstalled/system app is placed into an intuitive category folder with zero leftovers:
 *   1. High-precision Korean & global app/package rules (plus Android's official Game flag)
 *   2. Official Android Play Store metadata (`ApplicationInfo.category`, API 26+)
 *   3. Guaranteed fallback separating preinstalled OEM/system apps (`기본 · 시스템 앱`)
 *      from remaining downloaded apps (`생활 · 기타 앱`)
 */
object SmartAppCategorizer {

    const val CATEGORY_GAME = "게임"
    const val CATEGORY_FINANCE = "금융 · 결제"
    const val CATEGORY_SCHOOL = "학교 앱"
    const val CATEGORY_MESSENGER = "메신저 · 소통"
    const val CATEGORY_SNS = "SNS · 커뮤니티"
    const val CATEGORY_MEDIA = "영상 · 음악 · 미디어"
    const val CATEGORY_SHOPPING = "쇼핑 · 배달"
    const val CATEGORY_TRANSPORT = "교통 · 지도 · 여행"
    const val CATEGORY_PRODUCTIVITY = "업무 · 생산성 · AI"
    const val CATEGORY_PHOTO = "사진 · 카메라"
    const val CATEGORY_HEALTH = "건강 · 운동"
    const val CATEGORY_EDUCATION = "교육 · 도서 · 뉴스"
    const val CATEGORY_UTILITY = "도구 · 유틸리티"
    const val CATEGORY_SYSTEM = "기본 · 시스템 앱"
    const val CATEGORY_OTHER = "생활 · 기타 앱"

    // Exact AOSP ApplicationInfo.CATEGORY_* integer values (API 26+) for API-24 & JVM test compatibility
    private const val APP_CAT_GAME = 0
    private const val APP_CAT_AUDIO = 1
    private const val APP_CAT_VIDEO = 2
    private const val APP_CAT_IMAGE = 3
    private const val APP_CAT_SOCIAL = 4
    private const val APP_CAT_NEWS = 5
    private const val APP_CAT_MAPS = 6
    private const val APP_CAT_PRODUCTIVITY = 7
    private const val APP_CAT_ACCESSIBILITY = 8

    private data class CategorySpec(
        val name: String,
        val colorHex: String,
        val packageSubstrings: List<String> = emptyList(),
        val packageSegments: List<String> = emptyList(),
        val labelSubstrings: List<String> = emptyList(),
        val labelWholeWords: List<String> = emptyList()
    )

    private val CATEGORY_COLORS = linkedMapOf(
        CATEGORY_FINANCE to "#0D9488",
        CATEGORY_SCHOOL to "#0891B2",
        CATEGORY_MESSENGER to "#D97706",
        CATEGORY_SNS to "#EC4899",
        CATEGORY_MEDIA to "#9333EA",
        CATEGORY_GAME to "#E11D48",
        CATEGORY_SHOPPING to "#F97316",
        CATEGORY_TRANSPORT to "#0284C7",
        CATEGORY_PRODUCTIVITY to "#2558FF",
        CATEGORY_PHOTO to "#0EA5E9",
        CATEGORY_HEALTH to "#16A34A",
        CATEGORY_EDUCATION to "#4F46E5",
        CATEGORY_UTILITY to "#475569",
        CATEGORY_SYSTEM to "#64748B",
        CATEGORY_OTHER to "#7C3AED"
    )

    private val DISPLAY_ORDER = CATEGORY_COLORS.keys.toList()

    private val SYSTEM_OEM_PREFIXES = listOf(
        "com.android.",
        "com.samsung.android.",
        "com.sec.android.",
        "com.google.android.gms",
        "com.google.android.apps.wellbeing",
        "com.google.android.setupwizard",
        "com.lge.",
        "com.sktelecom.",
        "com.skt.",
        "com.kt.",
        "com.ktshow.",
        "com.lguplus.",
        "com.uplus.",
        "com.qualcomm."
    )

    private val RULES = listOf(
        // 1. Games (checked first along with official Android isGameFlag / CATEGORY_GAME)
        CategorySpec(
            name = CATEGORY_GAME,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_GAME),
            packageSubstrings = listOf(
                "nexon", "netmarble", "ncsoft", "krafton", "pubg", "supercell",
                "riotgames", "mihoyo", "hoyoverse", "cognosphere", "devsisters",
                "kakaogames", "com2us", "pearlabyss", "smilegate", "shiftup",
                "neowiz", "wemade", "roblox", "mojang", "minecraft", "epicgames",
                "gameloft", "nianticlabs", "playrix", "zynga", "habby", "lilithgame",
                "yostar", "bandainamco", "konami", "square_enix", "capcom", "nintendo",
                "blizzard", "activision", "ubisoft", "samsung.android.game",
                "gamehome", "play.games", "valvesoftware.android.steam", "battlenet",
                "xbox", "playstation", "chess", "sudoku", "solitaire", "mahjong",
                "gostop", "matgo", "baduk", "janggi"
            ),
            packageSegments = listOf(
                "game", "games", "gaming", "rpg", "poker", "puzzle", "arcade", "clash"
            ),
            labelSubstrings = listOf(
                "게임", "배틀그라운드", "브롤스타즈", "로블록스", "마인크래프트", "원신",
                "스타레일", "쿠키런", "메이플", "리니지", "던파", "카트라이더",
                "블루아카이브", "스도쿠", "체스", "장기", "바둑", "맞고", "고스톱",
                "포커", "솔리테어", "퍼즐", "타이쿤", "디펜스", "게이밍", "게임런처"
            ),
            labelWholeWords = listOf("game", "games", "rpg", "steam", "pubg", "roblox")
        ),

        // 2. Finance & Payments
        CategorySpec(
            name = CATEGORY_FINANCE,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_FINANCE),
            packageSubstrings = listOf(
                "viva.republica.toss", "kakaobank", "kbank", "kakaopay", "kbstar",
                "kbcard", "liiv", "shinhan", "wooribank", "wooricard", "hanabank",
                "hanacard", "hanamembers", "nh.smart", "nh.allone", "nonghyup",
                "ibk", "scbank", "citibank", "dgb", "bnk", "kjbank", "jbbank",
                "suhyup", "kfcc", "samsung.android.spay", "samsungcard", "hyundaicard",
                "lottecard", "bccard", "paybooc", "payco", "naverpay", "zeropay",
                "tmoney", "cashbee", "mobileid", "tauth", "ktauth", "smartotp",
                "kiwoom", "miraeasset", "nhqv", "samsungpop", "truefriend", "kbsec",
                "hanaw", "meritz", "daishin", "yuanta", "dunamu", "upbit", "bithumb",
                "coinone", "korbit", "gopax", "binance", "coinbase", "metamask",
                "banksalad", "finda", "hometax", "nts.android", "samsunglife",
                "samsungfire", "dbins", "kbinsure", "hanwhalife", "kyobo.life",
                "paypal", "revolut", "venmo", "monimo"
            ),
            packageSegments = listOf(
                "bank", "banking", "card", "pay", "wallet", "finance", "stock",
                "securities", "crypto", "invest", "insurance", "otp", "pass"
            ),
            labelSubstrings = listOf(
                "토스", "은행", "뱅크", "카드", "페이", "결제", "증권", "주식",
                "금융", "자산", "가계부", "보험", "홈택스", "손택스", "신분증",
                "지갑", "월렛", "티머니", "업비트", "빗썸", "코인원", "코인",
                "공동인증", "금융인증", "뱅크샐러드", "페이북", "페이코", "모니모",
                "신한sol", "kb스타", "우리won", "하나원큐", "올원", "핀다"
            ),
            labelWholeWords = listOf("pass", "pay", "bank", "wallet", "finance", "stock")
        ),

        // 2B. School, University & Campus Apps (LMS, attendance, portals, school notices)
        CategorySpec(
            name = CATEGORY_SCHOOL,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_SCHOOL),
            packageSubstrings = listOf(
                "everytime", "campuspick", "iamschool", "iamchool", "classting",
                "hiclass", "ealimi", "e_alimi", "schoolbell", "schoolbox", "kidscall",
                "kidsnote", "ebsoc", "ebsonline", "neis", "edu.go.kr", "kr.go.edunet", "keris",
                "coursemos", "cosmos.lms", "ubion", "xinics", "learningx", "learnus",
                "klms", "blackboard", "instructure.candroid", "instructure.parent",
                "google.android.apps.classroom", "classdojo", "seesaw", "schoology",
                "powerschool", "classcard", "classtool", "smartattend", "mattend",
                "idcheck", "mobileid.univ", "libseat", "clicker", "mysnu",
                "kr.ac.", "kr.hs.", "kr.ms.", "kr.es.", ".ac.kr", "ac.kr.", ".edu.",
                "snu.ac", "ac.snu", "yonsei", "korea.ac", "ac.korea", "skku",
                "hanyang", "cau.ac", "ac.cau", "khu.ac", "ac.khu", "kaist", "postech",
                "pusan.ac", "knu.ac", "cnu.ac", "jnu.ac", "inha.ac", "ajou.ac", "konkuk",
                "dongguk", "hongik", "ssu.ac", "dankook", "kookmin", "sejong.ac",
                "mju.ac", "gachon", "hufs", "ewha", "sookmyung", "kyungpook",
                "cbnu", "jbnu", "kangwon", "chosun", "ynu.ac", "donga.ac",
                "pknu", "kmou", "kmu.ac", "uos.ac", "seoultech", "kw.ac",
                "catholic.ac", "hansung", "sungshin", "duksung", "dongduk",
                "syu.ac", "smu.ac", "karts", "knou", "cju.ac", "sch.ac",
                "hoseo", "hannam", "woosong", "kunsan", "mokpo", "sunchon",
                "changwon", "gyeongsang", "jejunu", "unist", "gist", "dgist", "kentech"
            ),
            packageSegments = listOf(
                "school", "univ", "university", "campus", "college", "classroom",
                "lms", "attend", "attendance", "haksa", "cybercampus", "everytime"
            ),
            labelSubstrings = listOf(
                "학교", "대학교", "대학", "캠퍼스", "에브리타임", "캠퍼스픽",
                "아이엠스쿨", "하이클래스", "클래스팅", "e알리미", "학교종이",
                "키즈노트", "클래스룸", "블랙보드", "코스모스", "전자출결",
                "출석", "모바일학생증", "학생증", "학사", "수강신청", "시간표",
                "사이버캠퍼스", "열람실", "학식", "스쿨버스", "기숙사", "클래스카드",
                "온라인클래스", "이학습터", "나이스", "교육청", "런어스", "포털",
                "마이스누", "서울대", "연세대", "고려대", "한양대", "성균관", "서강대",
                "중앙대", "경희대", "카이스트", "포스텍", "이화여대", "한국외대",
                "건국대", "동국대", "홍익대", "국민대", "숭실대", "세종대", "단국대",
                "아주대", "인하대", "부산대", "경북대", "전남대", "충남대", "전북대",
                "충북대", "강원대", "제주대",
                "learnus", "klms", "blackboard", "canvas", "classroom"
            ),
            labelWholeWords = listOf(
                "school", "campus", "university", "college", "lms", "everytime",
                "canvas", "blackboard", "classroom", "etl", "portal"
            )
        ),

        // 3. Messengers & Communication
        CategorySpec(
            name = CATEGORY_MESSENGER,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_MESSENGER),
            packageSubstrings = listOf(
                "kakao.talk", "naver.line", "telegram", "whatsapp", "discord",
                "signal", "viber", "skype", "tencent.mm", "wechat", "facebook.orca",
                "naver.band", "nhn.android.band", "nateon", "tphone", "skt.prod.dialer",
                "samsung.android.messaging", "samsung.android.dialer",
                "samsung.android.app.contacts", "google.android.apps.messaging",
                "google.android.dialer", "google.android.contacts", "android.mms",
                "android.contacts", "android.dialer", "truecaller", "whowho", "thecall"
            ),
            packageSegments = listOf("messaging", "messenger", "dialer", "contacts", "sms"),
            labelSubstrings = listOf(
                "카카오톡", "카톡", "텔레그램", "왓츠앱", "디스코드", "시그널",
                "위챗", "메신저", "문자", "메시지", "전화", "연락처", "통화",
                "t전화", "후후", "더콜", "밴드", "네이트온", "채팅"
            ),
            labelWholeWords = listOf("line", "chat", "messenger", "telegram", "whatsapp", "discord", "phone", "contacts", "messages")
        ),

        // 4. SNS & Community
        CategorySpec(
            name = CATEGORY_SNS,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_SNS),
            packageSubstrings = listOf(
                "instagram", "facebook.katana", "facebook.lite", "instagram.barcelona",
                "twitter", "tiktok", "zhiliaoapp.musically", "reddit", "naver.cafe",
                "daum.android.cafe", "dcinside", "teamblind", "pinterest",
                "linkedin", "snapchat", "tumblr", "bluesky", "mastodon", "kakao.story",
                "fmkorea", "clien", "ruliweb", "ppomppu", "theqoo", "instiz",
                "bobaedream", "tistory", "brunch", "naver.blog", "medium.reader"
            ),
            packageSegments = listOf("threads", "blind", "social", "community", "blog", "forum"),
            labelSubstrings = listOf(
                "인스타그램", "인스타", "페이스북", "스레드", "트위터", "틱톡",
                "레딧", "네이버 카페", "다음 카페", "디시인사이드",
                "블라인드", "핀터레스트", "링크드인", "스냅챗", "블로그", "브런치",
                "티스토리", "커뮤니티", "카카오스토리"
            ),
            labelWholeWords = listOf("instagram", "facebook", "threads", "tiktok", "reddit", "twitter", "x", "pinterest", "linkedin", "snapchat")
        ),

        // 5. Video, Music & Media
        CategorySpec(
            name = CATEGORY_MEDIA,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_MEDIA),
            packageSubstrings = listOf(
                "youtube", "netflix", "disney", "tving", "wavve", "coupang.mobile.play",
                "watcha", "laftel", "chzzk", "afreeca", "sooplive", "twitch",
                "primevideo", "apple.android.music", "spotify", "melon", "ktmusic",
                "genie", "music.flo", "sktelecom.musicmate", "bugs", "naver.vibe",
                "soundcloud", "shazam", "podcast", "audible", "naver.webtoon",
                "kakao.page", "kakaowebtoon", "lezhin", "bomtoon", "mxtech.videoplayer",
                "videolan.vlc", "plex", "kodi", "samsung.android.app.music",
                "samsung.android.video", "kbs.android", "mbc.android", "sbs.android"
            ),
            packageSegments = listOf("music", "video", "player", "podcast", "radio", "webtoon", "tv", "ott"),
            labelSubstrings = listOf(
                "유튜브", "넷플릭스", "디즈니", "티빙", "웨이브", "쿠팡플레이",
                "왓챠", "라프텔", "치지직", "아프리카tv", "트위치", "스포티파이",
                "멜론", "지니뮤직", "플로", "벅스", "바이브", "음악", "뮤직",
                "동영상", "비디오", "플레이어", "웹툰", "웹소설", "카카오페이지",
                "팟캐스트", "라디오"
            ),
            labelWholeWords = listOf("youtube", "netflix", "spotify", "music", "video", "webtoon", "twitch", "podcast", "tv", "soop", "flo", "vibe")
        ),

        // 6. Shopping & Delivery
        CategorySpec(
            name = CATEGORY_SHOPPING,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_SHOPPING),
            packageSubstrings = listOf(
                "coupang", "baemin", "yogiyo", "ddangyo", "karrot", "daangn",
                "bunjang", "joongna", "elevenst", "gmarket", "auction", "ssg",
                "emart", "lottemart", "lotteon", "kurly", "oasis", "oliveyoung",
                "musinsa", "ably", "zigzag", "brandi", "29cm", "kream", "wconcept",
                "hmall", "cjmall", "gsshop", "interpark", "tmon", "wemakeprice",
                "aliexpress", "temu", "amazon.mShop", "shein", "ikea", "daiso",
                "bucketplace", "starbucks", "megacoffee", "composecoffee", "ediya",
                "twosome", "mcdonalds", "burgerking", "lotteria", "dominos",
                "pocketcu", "gsretail", "seveneleven", "happypoint", "okcashbag",
                "lpoint", "cjone", "shinsegaepoint"
            ),
            packageSegments = listOf("shop", "shopping", "mall", "market", "delivery", "commerce", "mart"),
            labelSubstrings = listOf(
                "쿠팡", "배달", "배민", "요기요", "땡겨요", "당근", "번개장터",
                "중고나라", "11번가", "지마켓", "옥션", "이마트", "롯데온", "컬리",
                "올리브영", "무신사", "에이블리", "지그재그", "크림", "오늘의집",
                "다이소", "알리익스프레스", "테무", "아마존", "스타벅스", "메가커피",
                "컴포즈", "이디야", "편의점", "마트", "쇼핑", "멤버십", "포인트",
                "기프티콘", "오더"
            ),
            labelWholeWords = listOf("shop", "mall", "market", "delivery", "ssg", "cu", "gs25", "kream", "temu", "amazon")
        ),

        // 7. Transport, Maps & Travel
        CategorySpec(
            name = CATEGORY_TRANSPORT,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_TRANSPORT),
            packageSubstrings = listOf(
                "nhn.android.nmap", "kakaomap", "net.daum.android.map", "skt.tmap",
                "tmap", "google.android.apps.maps", "waze", "kakao.taxi", "kakaot",
                "ubercab", "vcnc.android.tada", "socar", "greencar", "kickgoing",
                "korail", "letskorail", "srail", "srt", "tmoney.go", "bustago",
                "kakaometro", "kakaobus", "smarter.subway", "bluelink", "kiaconnect",
                "tesla", "modu", "hipass", "yanolja", "withinnovation", "yeogi",
                "airbnb", "agoda", "booking", "expedia", "hotels", "trip.com",
                "myrealtrip", "skyscanner", "koreanair", "asiana", "jejuair",
                "jinair", "tway", "airbusan", "weather", "accuweather", "windy",
                "misae", "airvisual"
            ),
            packageSegments = listOf("maps", "map", "navi", "navigation", "subway", "bus", "taxi", "travel", "trip", "flight", "hotel", "parking"),
            labelSubstrings = listOf(
                "지도", "내비", "티맵", "지하철", "버스", "택시", "카카오t",
                "코레일", "기차", "고속버스", "시외버스", "쏘카", "주차", "하이패스",
                "교통", "야놀자", "여기어때", "에어비앤비", "아고다", "부킹",
                "여행", "항공", "호텔", "숙소", "날씨", "미세먼지", "기상"
            ),
            labelWholeWords = listOf("maps", "map", "tmap", "srt", "uber", "taxi", "subway", "weather", "travel", "hotel")
        ),

        // 8. Work, Productivity & AI
        CategorySpec(
            name = CATEGORY_PRODUCTIVITY,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_PRODUCTIVITY),
            packageSubstrings = listOf(
                "openai.chatgpt", "anthropic.claude", "google.android.apps.bard",
                "perplexity", "wrtn", "microsoft.copilot", "slack", "notion",
                "google.android.gm", "microsoft.office.outlook", "naver.mail",
                "daum.mail", "microsoft.teams", "zoom.videomeetings", "webex",
                "google.android.apps.docs", "google.android.apps.meetings",
                "google.android.calendar", "google.android.keep", "onenote",
                "evernote", "obsidian", "todoist", "ticktick", "microsoft.office",
                "hancom", "polaris.office", "adobe.reader", "acrobat", "camscanner",
                "vflat", "github", "gitlab", "trello", "jira", "asana", "figma",
                "dropbox", "skydrive", "onedrive", "naver.mybox", "ndrive",
                "samsung.android.app.notes", "samsung.android.calendar",
                "samsung.android.email", "naver.works", "kakao.work", "dooray",
                "jandi", "hiworks", "remember", "saramin", "jobkorea", "wanted",
                "albamon", "albaheaven", "naver.labs.translator", "papago",
                "google.android.apps.translate", "deepl"
            ),
            packageSegments = listOf(
                "mail", "email", "calendar", "notes", "note", "docs", "sheets",
                "slides", "drive", "office", "pdf", "todo", "work", "translate",
                "gemini", "chatgpt", "claude"
            ),
            labelSubstrings = listOf(
                "chatgpt", "claude", "gemini", "제미나이", "퍼플렉시티", "뤼튼",
                "코파일럿", "메일", "이메일", "지메일", "캘린더", "달력", "메모",
                "노트", "노션", "슬랙", "드라이브", "클라우드", "문서", "오피스",
                "한컴", "엑셀", "워드", "파워포인트", "스캔", "할일", "일정",
                "플래너", "회의", "업무", "명함", "리멤버", "사람인", "잡코리아",
                "원티드", "알바", "번역", "파파고", "딥엘"
            ),
            labelWholeWords = listOf("gmail", "slack", "notion", "teams", "zoom", "docs", "sheets", "drive", "calendar", "notes", "office", "pdf", "ai")
        ),

        // 9. Photo & Camera
        CategorySpec(
            name = CATEGORY_PHOTO,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_PHOTO),
            packageSubstrings = listOf(
                "google.android.apps.photos", "samsung.android.gallery3d",
                "sec.android.gallery3d", "samsung.android.app.camera",
                "sec.android.app.camera", "google.android.GoogleCamera",
                "snowcorp", "soda", "ulike", "foodie", "b612", "meitu", "beautyplus",
                "adobe.lrmobile", "lightroom", "snapseed", "vsco", "picsart",
                "canva", "capcut", "lemon.lvoverseas", "vllo", "kinemaster",
                "inshot", "gopro", "dji", "photoshop", "samsung.android.studio"
            ),
            packageSegments = listOf("camera", "gallery", "photos", "photo", "collage"),
            labelSubstrings = listOf(
                "카메라", "갤러리", "앨범", "포토", "사진", "보정", "필터",
                "스노우", "푸디", "캡컷", "블로", "캔바", "라이트룸", "영상편집"
            ),
            labelWholeWords = listOf("camera", "gallery", "photos", "photo", "canva", "capcut", "soda", "b612", "vsco")
        ),

        // 10. Health & Fitness
        CategorySpec(
            name = CATEGORY_HEALTH,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_HEALTH),
            packageSubstrings = listOf(
                "shealth", "samsung.android.app.health", "google.android.apps.fitness",
                "strava", "nike.plusgps", "garmin", "fitbit", "zepp", "mi.health",
                "huawei.health", "inbody", "cashwalk", "yazio", "myfitnesspal",
                "fatsecret", "noom", "calm.android", "headspace", "ddocdoc",
                "goodoc", "doctornow", "nhis", "hira", "medisafe", "tranggle",
                "ramblr", "smartscore", "golfzon"
            ),
            packageSegments = listOf("health", "fitness", "workout", "running", "sleep", "diet", "golf", "meditation"),
            labelSubstrings = listOf(
                "헬스", "건강", "운동", "피트니스", "러닝", "달리기", "만보기",
                "캐시워크", "다이어트", "식단", "수면", "명상", "병원", "약국",
                "진료", "똑닥", "굿닥", "닥터나우", "인바디", "골프", "등산"
            ),
            labelWholeWords = listOf("health", "fitness", "workout", "strava", "sleep", "fit", "golf")
        ),

        // 11. Education, Books & News
        CategorySpec(
            name = CATEGORY_EDUCATION,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_EDUCATION),
            packageSubstrings = listOf(
                "duolingo", "malhaeboca", "usespeak", "mycake", "riiid.santa",
                "hackers", "ybm", "siwonschool", "yanadoo", "megastudy", "etoos",
                "ebs", "khanacademy", "coursera", "udemy", "inflearn", "fastcampus",
                "class101", "quizlet", "anki", "photomath", "qanda", "wolfram",
                "millie", "welaaa", "kyobobook", "yes24", "aladin", "ridi",
                "amazon.kindle", "google.android.apps.books", "naver.dict",
                "daum.dict", "google.android.apps.magazines", "bbc.news", "cnn",
                "nytimes", "chosun", "joongang", "donga", "hani", "hankyung",
                "yonhap", "newneek", "longblack", "wikipedia"
            ),
            packageSegments = listOf("news", "book", "books", "ebook", "dict", "dictionary", "study", "learn", "education", "edu", "wiki"),
            labelSubstrings = listOf(
                "듀오링고", "말해보카", "스픽", "영어", "단어", "공부", "학습",
                "강의", "인강", "메가스터디", "해커스", "토익", "수능", "콴다",
                "사전", "밀리의서재", "리디", "교보문고", "예스24", "알라딘",
                "도서", "독서", "전자책", "뉴스", "신문", "매거진", "위키"
            ),
            labelWholeWords = listOf("duolingo", "quizlet", "anki", "book", "books", "ebook", "news", "study", "learn", "dict", "wiki")
        ),

        // 12. Tools & Utilities
        CategorySpec(
            name = CATEGORY_UTILITY,
            colorHex = CATEGORY_COLORS.getValue(CATEGORY_UTILITY),
            packageSubstrings = listOf(
                "android.chrome", "samsung.android.app.sbrowser", "sbrowser",
                "naver.whale", "mozilla.firefox", "microsoft.emmx", "opera.browser",
                "brave.browser", "duckduckgo", "nhn.android.search", "daum.android.daum",
                "googlequicksearchbox", "calculator", "deskclock", "samsung.android.app.clockpackage",
                "myfiles", "documentsui", "google.android.apps.nbu.files", "solidexplorer",
                "zarchiver", "voicenote", "recorder", "samsung.android.oneconnect",
                "smartthings", "samsung.android.app.watchmanager", "galaxy.wearable",
                "samsung.android.goodlock", "smartswitch", "cloudflare", "wireguard",
                "openvpn", "nordvpn", "expressvpn", "1password", "bitwarden",
                "lastpass", "keepass", "authenticator", "authy", "speedtest",
                "anydesk", "teamviewer", "sendanywhere", "termux", "shizuku",
                "ahnlab.v3", "estsoft.alyac", "avast", "kaspersky", "android.vending",
                "samsung.android.app.galaxyapps", "onestore"
            ),
            packageSegments = listOf(
                "chrome", "browser", "clock", "timer", "files", "filemanager",
                "vpn", "qr", "barcode", "flashlight", "compass", "scanner",
                "antivirus", "security", "tools", "utility"
            ),
            labelSubstrings = listOf(
                "크롬", "브라우저", "인터넷", "웨일", "네이버", "다음", "구글",
                "검색", "계산기", "시계", "알람", "타이머", "내 파일", "파일",
                "녹음", "스마트싱스", "웨어러블", "버즈", "워치", "굿락",
                "스마트스위치", "원격", "백신", "알약", "인증기", "비밀번호",
                "바코드", "나침반", "손전등", "속도측정", "플레이 스토어",
                "원스토어", "갤럭시 스토어", "유틸"
            ),
            labelWholeWords = listOf("chrome", "browser", "calculator", "clock", "files", "recorder", "vpn", "qr", "authenticator", "tools")
        )
    )

    /**
     * Classifies a single installed app into one of the 14 folders.
     * Guaranteed to always return a category name (100% coverage, zero uncategorized apps).
     */
    fun classifyApp(app: InstalledAppInfo): String {
        val pkg = app.packageName.lowercase()
        val pkgSegments = pkg.split('.', '_', '-').filter { it.isNotEmpty() }.toSet()
        val label = app.appName.lowercase().trim()
        val labelWords = label
            .split(' ', '-', '_', '.', '/', '(', ')', '[', ']', '·', ':', '|')
            .filter { it.isNotEmpty() }
            .toSet()

        // Layer 1A: Android's official game flag / Play Store game category takes top priority
        if (app.isGameFlag || app.appCategory == APP_CAT_GAME) {
            return CATEGORY_GAME
        }

        // Layer 1B: High-precision Korean & global package/label rules
        val matchedRule = RULES.firstOrNull { rule ->
            rule.packageSubstrings.any { kw -> pkg.contains(kw) } ||
                rule.packageSegments.any { seg -> seg in pkgSegments } ||
                rule.labelSubstrings.any { kw -> label.contains(kw) } ||
                rule.labelWholeWords.any { word -> word in labelWords }
        }
        if (matchedRule != null) {
            return matchedRule.name
        }

        // Layer 2: Official Android Play Store ApplicationInfo.category (populated on API 26+)
        when (app.appCategory) {
            APP_CAT_GAME -> return CATEGORY_GAME
            APP_CAT_AUDIO,
            APP_CAT_VIDEO -> return CATEGORY_MEDIA
            APP_CAT_IMAGE -> return CATEGORY_PHOTO
            APP_CAT_SOCIAL -> return CATEGORY_SNS
            APP_CAT_NEWS -> return CATEGORY_EDUCATION
            APP_CAT_MAPS -> return CATEGORY_TRANSPORT
            APP_CAT_PRODUCTIVITY -> return CATEGORY_PRODUCTIVITY
            APP_CAT_ACCESSIBILITY -> return CATEGORY_UTILITY
        }

        // Layer 3: Guaranteed 100% fallback — separate preinstalled/OEM default apps vs downloaded apps
        val looksLikeSystemDefault = app.isPreinstalled ||
            app.isSystemApp ||
            SYSTEM_OEM_PREFIXES.any { prefix -> pkg.startsWith(prefix) }

        return if (looksLikeSystemDefault) CATEGORY_SYSTEM else CATEGORY_OTHER
    }

    /**
     * Returns installed finance/banking/payment apps recommended for pre-registering
     * into the Emergency Temporary Unlock Pass eligible list.
     */
    fun findRecommendedFinanceApps(apps: List<InstalledAppInfo>): List<InstalledAppInfo> {
        return apps
            .filter { classifyApp(it) == CATEGORY_FINANCE }
            .sortedBy { it.appName.lowercase() }
    }

    /**
     * Suggests smart folders for [apps].
     *
     * @param apps All launchable apps installed on the device.
     * @param existingFolders Existing user folders on Focus Home.
     * @param includeAllApps When true, classifies EVERY app in [apps] (for full fresh auto-sort);
     *   when false, classifies only apps not yet assigned to any folder in [existingFolders].
     */
    fun suggestFolders(
        apps: List<InstalledAppInfo>,
        existingFolders: List<HomeFolderEntity>,
        includeAllApps: Boolean = false
    ): List<SuggestedHomeFolder> {
        val targetApps = if (includeAllApps) {
            apps
        } else {
            val alreadyFolderized = existingFolders.flatMap { it.packageList }.toSet()
            apps.filter { it.packageName !in alreadyFolderized }
        }
        if (targetApps.isEmpty()) return emptyList()

        val buckets = linkedMapOf<String, MutableList<InstalledAppInfo>>()
        for (app in targetApps) {
            val category = classifyApp(app)
            buckets.getOrPut(category) { mutableListOf() }.add(app)
        }

        return DISPLAY_ORDER.mapNotNull { categoryName ->
            val list = buckets[categoryName]
            if (list.isNullOrEmpty()) {
                null
            } else {
                SuggestedHomeFolder(
                    name = categoryName,
                    colorHex = CATEGORY_COLORS[categoryName] ?: "#2558FF",
                    apps = list.sortedBy { it.appName.lowercase() }
                )
            }
        }
    }
}
