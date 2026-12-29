package com.imran.codebook.model

enum class LangId(
    val title: String,
    val badge: String,
    val accentHex: Long,
    val taglineHi: String,
    val usedForHi: String
) {
    PYTHON(
        title = "Python",
        badge = "PY",
        accentHex = 0xFF38BDF8,
        taglineHi = "AI, Data Science, Automation और शुरुआत के लिए सबसे आसान भाषा",
        usedForHi = "ChatGPT/AI, Machine Learning, Backend, Scripts, Bots"
    ),
    JAVASCRIPT(
        title = "JavaScript",
        badge = "JS",
        accentHex = 0xFFFBBF24,
        taglineHi = "वेबसाइट, वेब ऐप, सर्वर और इंटरएक्टिव UI की जान",
        usedForHi = "Websites, React, Node.js, Chrome Extensions, Games"
    ),
    KOTLIN(
        title = "Kotlin",
        badge = "KT",
        accentHex = 0xFFA78BFA,
        taglineHi = "आधुनिक Android ऐप्स की आधिकारिक और सुरक्षित भाषा",
        usedForHi = "Android Apps, Jetpack Compose, Backend (Ktor)"
    ),
    JAVA(
        title = "Java",
        badge = "JV",
        accentHex = 0xFFFB923C,
        taglineHi = "मज़बूत एंटरप्राइज़ सिस्टम, बैंक और Android की नींव",
        usedForHi = "Banking Systems, Spring Boot, Android, Large Servers"
    ),
    CPP(
        title = "C / C++",
        badge = "C++",
        accentHex = 0xFF22D3EE,
        taglineHi = "सुपर-फ़ास्ट सिस्टम, गेम इंजन, मेमोरी और हार्डवेयर कंट्रोल",
        usedForHi = "Game Engines (Unreal/PUBG), OS, Embedded, Robotics"
    ),
    WEB(
        title = "HTML & CSS",
        badge = "WEB",
        accentHex = 0xFFF472B6,
        taglineHi = "हर वेबसाइट का ढाँचा (HTML) और सुंदर डिज़ाइन (CSS)",
        usedForHi = "Web Pages, Responsive Layouts, Animations, Portfolios"
    ),
    SQL(
        title = "SQL",
        badge = "SQL",
        accentHex = 0xFF34D399,
        taglineHi = "करोड़ों यूज़र्स के डेटा को खोजने, जोड़ने और सुरक्षित रखने की भाषा",
        usedForHi = "Databases, Banking Records, Analytics, User Auth"
    ),
    DART(
        title = "Dart / Flutter",
        badge = "DRT",
        accentHex = 0xFF60A5FA,
        taglineHi = "एक ही कोड से Android, iOS, Web और Desktop ऐप",
        usedForHi = "Cross-Platform Mobile Apps, Flutter UI, Start-ups"
    )
}

enum class AnimKind(val labelHi: String) {
    VARIABLE_BOX("मेमोरी बॉक्स एनिमेशन"),
    DATA_TYPES("डेटा टाइप स्लॉट"),
    OPERATOR_PIPE("ऑपरेटर पाइपलाइन"),
    IF_ELSE_GATE("कंडीशन गेट (True/False)"),
    LOOP_WHEEL("लूप काउंटर व्हील"),
    COLLECTION_ARRAY("लिस्ट / ऐरे इंडेक्स"),
    DICT_MAP("Key → Value मैप"),
    FUNCTION_MACHINE("फ़ंक्शन मशीन"),
    CLASS_BLUEPRINT("क्लास & ऑब्जेक्ट ब्लूप्रिंट"),
    ASYNC_STREAM("Async / Coroutine लेन"),
    MEMORY_POINTER("मेमोरी & पॉइंटर"),
    SQL_TABLE("लाइव SQL टेबल फ़िल्टर"),
    WEB_LAYOUT("लाइव HTML/CSS बॉक्स"),
    ERROR_SHIELD("Try/Catch एरर शील्ड")
}

enum class MixValueType(val shortName: String, val badgeHex: Long) {
    STRING("String", 0xFF34D399),
    INT("Int", 0xFF38BDF8),
    FLOAT("Float", 0xFF22D3EE),
    BOOLEAN("Boolean", 0xFFA78BFA),
    NULL("Null", 0xFFF43F5E),
    LIST("List/Array", 0xFFFBBF24),
    MAP("Map/Dict", 0xFFFB923C),
    CHAR("Char", 0xFF60A5FA)
}

enum class MixOperator(val symbol: String, val labelHi: String) {
    PLUS("+", "जोड़ / Concat"),
    MINUS("-", "घटाव"),
    MULTIPLY("*", "गुणा / Repeat"),
    DIVIDE("/", "भाग"),
    MODULO("%", "शेषफल"),
    EQ("==", "बराबर? (Loose)"),
    STRICT_EQ("===", "बिल्कुल बराबर? (Strict)"),
    GT(">", "बड़ा है?"),
    AND("&&", "दोनों सही? (AND)"),
    OR("||", "कोई एक सही? (OR)"),
    INDEX("[i]", "इंडेक्स पढ़ें"),
    METHOD_LEN(".length", "लंबाई निकालें")
}

enum class MixVerdict(val labelHi: String, val hex: Long) {
    SUCCESS("✅ सही (Works!)", 0xFF10B981),
    WARNING("⚠️ सावधानी (Auto-Convert / Edge Case)", 0xFFF59E0B),
    ERROR("❌ एरर (Crash / Compile Error)", 0xFFF43F5E)
}

data class ExperimentPreset(
    val title: String,
    val leftValue: String,
    val leftType: MixValueType,
    val operator: MixOperator,
    val rightValue: String,
    val rightType: MixValueType
)

data class MixResult(
    val codePreview: String,
    val outputValue: String,
    val outputType: String,
    val verdict: MixVerdict,
    val reasonHi: String,
    val usedWhereHi: String,
    val tipHi: String
)

data class ChapterPage(
    val id: String,
    val lang: LangId,
    val number: Int,
    val titleHi: String,
    val titleEn: String,
    val animKind: AnimKind,
    val summaryHi: String,
    val codeSnippet: String,
    val visualStepsHi: List<String>,
    val usedWhereHi: String,
    val commonMistakeHi: String,
    val presets: List<ExperimentPreset>
)

data class ProgressState(
    val readPageIds: Set<String> = emptySet(),
    val bookmarkedIds: Set<String> = emptySet(),
    val experimentsRun: Int = 0,
    val errorsDiscovered: Int = 0,
    val successDiscovered: Int = 0,
    val uniqueCombos: Set<String> = emptySet()
) {
    val xp: Int
        get() = readPageIds.size * 25 + experimentsRun * 10 + errorsDiscovered * 15 + uniqueCombos.size * 5

    val level: Int
        get() = (xp / 150) + 1

    val levelTitleHi: String
        get() = when {
            level >= 10 -> "Code Master 🏆"
            level >= 7 -> "Architect 🚀"
            level >= 4 -> "Builder 🛠️"
            level >= 2 -> "Explorer 🧭"
            else -> "Beginner 🌱"
        }
}
