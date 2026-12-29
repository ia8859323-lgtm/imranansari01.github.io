package com.imran.codebook.engine

import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixResult
import com.imran.codebook.model.MixValueType
import com.imran.codebook.model.MixVerdict
import java.util.Locale

/**
 * Pure Kotlin multi-language Code Experiment Simulator.
 * Accurately mimics real runtime & compile-time behavior when mixing ANY data type + operator
 * across Python, JavaScript, Kotlin, Java, C/C++, HTML/CSS, SQL, and Dart.
 */
object CodeExperimentEngine {

    fun evaluate(
        lang: LangId,
        leftRaw: String,
        leftType: MixValueType,
        op: MixOperator,
        rightRaw: String,
        rightType: MixValueType
    ): MixResult {
        val code = formatCode(lang, leftRaw, leftType, op, rightRaw, rightType)

        // 1. Unary .length
        if (op == MixOperator.METHOD_LEN) {
            return evalLength(lang, code, leftRaw, leftType)
        }

        // 2. Index lookup [i]
        if (op == MixOperator.INDEX) {
            return evalIndex(lang, code, leftRaw, leftType, rightRaw)
        }

        // 3. Strict / Loose equality
        if (op == MixOperator.EQ || op == MixOperator.STRICT_EQ) {
            return evalEquality(lang, code, leftRaw, leftType, op, rightRaw, rightType)
        }

        // 4. Boolean Logic (&&, ||)
        if (op == MixOperator.AND || op == MixOperator.OR) {
            return evalBooleanLogic(lang, code, leftRaw, leftType, op, rightRaw, rightType)
        }

        // 5. Greater-than comparison
        if (op == MixOperator.GT) {
            return evalComparison(lang, code, leftRaw, leftType, rightRaw, rightType)
        }

        // 6. Null safety checks for arithmetic
        if (leftType == MixValueType.NULL || rightType == MixValueType.NULL) {
            return when (lang) {
                LangId.JAVASCRIPT -> {
                    if (op == MixOperator.PLUS && (leftType == MixValueType.STRING || rightType == MixValueType.STRING)) {
                        val out = "${leftRaw.ifBlank { "null" }}${rightRaw.ifBlank { "null" }}"
                        MixResult(
                            code, "\"$out\"", "String", MixVerdict.WARNING,
                            "JavaScript ने null को टेक्स्ट \"null\" में बदलकर जोड़ दिया!",
                            "फ़ॉर्म डेटा जोड़ते समय अनचाहा \"null\" शब्द दिखने का आम कारण।",
                            "पहले `value ?? \"\"` या `if (value)` से जाँच करें।"
                        )
                    } else {
                        MixResult(
                            code, "0 / NaN (Coerced!)", "Number", MixVerdict.WARNING,
                            "JS में null गणित में कभी `0` बन जाता है — यह बड़ा छुपा हुआ बग बनाता है।",
                            "डिबगिंग और डेटा वैलिडेशन में।",
                            "हमेशा पहले null चेक करें।"
                        )
                    }
                }
                LangId.SQL -> MixResult(
                    code, "NULL", "NULL", MixVerdict.WARNING,
                    "SQL में किसी भी गणित के साथ `NULL` मिलाने पर रिज़ल्ट `NULL` ही आता है।",
                    "बैलेंस/डिस्काउंट क्वेरी जहाँ कोई कॉलम खाली हो सकता है।",
                    "`COALESCE(col, 0)` यूज़ करें।"
                )
                LangId.KOTLIN, LangId.DART -> MixResult(
                    code, "Compile Error: Null Safety!", "Error", MixVerdict.ERROR,
                    "${lang.title} में `null` के साथ सीधे `${op.symbol}` करने पर कंपाइलर क्रैश रोक देता है!",
                    "सुरक्षित मोबाइल ऐप्स (Zero NullPointerException!)।",
                    "सेफ़ कॉल `?.` या डिफ़ॉल्ट `?: 0` / `?? 0` लगाएँ।"
                )
                else -> MixResult(
                    code, "Runtime Error (Null/None)!", "Error", MixVerdict.ERROR,
                    "${lang.title} में `null`/`None` के साथ `${op.symbol}` नहीं किया जा सकता।",
                    "API डेटा या खाली यूज़र प्रोफ़ाइल हैंडलिंग में।",
                    "ऑपरेशन से पहले null की जाँच या try/catch लगाएँ।"
                )
            }
        }

        // 7. C/C++ Char ASCII Magic ('A' + 1 -> 'B')
        if (leftType == MixValueType.CHAR && (rightType == MixValueType.INT || rightType == MixValueType.CHAR) &&
            (op == MixOperator.PLUS || op == MixOperator.MINUS)
        ) {
            val ch = leftRaw.firstOrNull() ?: 'A'
            val delta = parseInt(rightRaw) ?: (rightRaw.firstOrNull()?.code ?: 1)
            val newCode = if (op == MixOperator.PLUS) ch.code + delta else ch.code - delta
            val newChar = if (newCode in 32..126) newCode.toChar().toString() else "?"
            return if (lang == LangId.CPP || lang == LangId.JAVA) {
                MixResult(
                    code, "'$newChar' (ASCII $newCode)", "char / int", MixVerdict.SUCCESS,
                    "${lang.title} में `char` अंदर से नंबर (ASCII) होता है: '${ch}' = ${ch.code}, इसलिए रिज़ल्ट '${newChar}' ($newCode) बना!",
                    "एन्क्रिप्शन (Caesar Cipher), कीबोर्ड प्रोसेसिंग, लोअरकेस↔अपरकेस बदलने में।",
                    "सीधे कैरेक्टर गणित बहुत तेज़ होता है!"
                )
            } else {
                MixResult(
                    code, "TypeError / Conversion Error", "Error", MixVerdict.ERROR,
                    "${lang.title} में सीधे `'${ch}' ${op.symbol} $delta` करने पर टाइप एरर आता है।",
                    "टेक्स्ट/कैरेक्टर कन्वर्ज़न में।",
                    "Python में `chr(ord('$ch') ${op.symbol} $delta)` इस्तेमाल करें।"
                )
            }
        }

        // 8. List + List concatenation
        if (leftType == MixValueType.LIST && rightType == MixValueType.LIST && op == MixOperator.PLUS) {
            val lItems = parseListItems(leftRaw)
            val rItems = parseListItems(rightRaw)
            return when (lang) {
                LangId.PYTHON, LangId.KOTLIN, LangId.DART -> MixResult(
                    code, "[${(lItems + rItems).joinToString(", ")}]", "List", MixVerdict.SUCCESS,
                    "${lang.title} में `+` से दोनों लिस्ट एक क्रम में जुड़कर नई लिस्ट बन गई!",
                    "सर्च रिज़ल्ट जोड़ने, फ़ीड पेजिनेशन और कार्ट आइटम मर्ज करने में।",
                    "मूल लिस्ट बिना बदले सुरक्षित रहती है।"
                )
                LangId.JAVASCRIPT -> MixResult(
                    code, "\"${lItems.joinToString(",")}${rItems.joinToString(",")}\"", "String (Coerced!)", MixVerdict.WARNING,
                    "JS में `[1,2] + [3,4]` लिस्ट नहीं जोड़ता — बल्कि दोनों को String बनाकर चिपका देता है!",
                    "मशहूर JavaScript बग! हमेशा ध्यान रखें।",
                    "सही तरीका: `[...a, ...b]` (Spread operator)!"
                )
                else -> MixResult(
                    code, "Compile Error: cannot add arrays", "Error", MixVerdict.ERROR,
                    "${lang.title} में दो ऐरे सीधे `+` से नहीं जुड़ते।",
                    "कलेक्शन मर्जिंग में।",
                    "Java में `addAll()` और C++ में `vector.insert()` इस्तेमाल करें।"
                )
            }
        }

        // 9. String Operations
        if (leftType == MixValueType.STRING || rightType == MixValueType.STRING) {
            return evalStringMix(lang, code, leftRaw, leftType, op, rightRaw, rightType)
        }

        // 10. Numeric Arithmetic (+, -, *, /, %)
        val a = parseDouble(leftRaw, leftType)
        val b = parseDouble(rightRaw, rightType)
        if (a != null && b != null) {
            return evalNumeric(lang, code, a, leftType, op, b, rightType)
        }

        return MixResult(
            code, "Incompatible Types", "Error", MixVerdict.ERROR,
            "`${leftType.shortName}` और `${rightType.shortName}` को `${op.symbol}` से सीधे मिक्स नहीं किया जा सकता।",
            "टाइप सेफ़्टी समझने में।",
            "पहले दोनों वैल्यू को एक ही टाइप में बदलें (Type Casting)।"
        )
    }

    private fun evalStringMix(
        lang: LangId,
        code: String,
        lRaw: String,
        lType: MixValueType,
        op: MixOperator,
        rRaw: String,
        rType: MixValueType
    ): MixResult {
        if (op == MixOperator.PLUS) {
            if (lType == MixValueType.STRING && rType == MixValueType.STRING) {
                val out = "$lRaw$rRaw"
                return MixResult(
                    code, "\"$out\"", "String", MixVerdict.SUCCESS,
                    "दोनों String जुड़कर एक नया टेक्स्ट बन गए (Concatenation)!",
                    "पूरा नाम बनाने, HTML टैग जोड़ने, मैसेज और लॉग बनाने में।",
                    "बेहतर पढ़ाई के लिए Template String (जैसे `\"\$a \$b\"`) भी यूज़ करें।"
                )
            }
            return when (lang) {
                LangId.PYTHON -> MixResult(
                    code, "TypeError: can only concatenate str", "Error", MixVerdict.ERROR,
                    "Python में String और ${if (lType == MixValueType.STRING) rType.shortName else lType.shortName} को सीधे `+` से नहीं जोड़ सकते!",
                    "input() से आए नंबर या स्कोर प्रिंट करते समय सबसे आम एरर।",
                    "सही तरीका: `str(number)` या f-string `f\"$lRaw{$rRaw}\"`!"
                )
                LangId.JAVASCRIPT -> MixResult(
                    code, "\"$lRaw$rRaw\"", "String (Auto-Converted!)", MixVerdict.WARNING,
                    "JavaScript ने नंबर को अपने-आप String बना दिया — इसलिए गणित होने के बजाय दोनों चिपक गए (\"$lRaw$rRaw\")!",
                    "यूज़र फ़ॉर्म से `\"5\" + 5 = \"55\"` वाला मशहूर बग।",
                    "जोड़ने के लिए `Number(\"$lRaw\") + $rRaw` लिखें।"
                )
                LangId.CPP -> MixResult(
                    code, "Error / Pointer Shift!", "Error", MixVerdict.ERROR,
                    "C/C++ में raw `\"$lRaw\" + $rRaw` गणित नहीं करता — वह स्ट्रिंग पॉइंटर को आगे खिसका सकता है (या Compile Error)।",
                    "लो-लेवल C स्ट्रिंग हैंडलिंग में।",
                    "`std::string` और `std::to_string()` यूज़ करें।"
                )
                else -> MixResult(
                    code, "\"$lRaw$rRaw\"", "String", MixVerdict.SUCCESS,
                    "${lang.title} में String के साथ `+` सुरक्षित रूप से दूसरे मान को टेक्स्ट बनाकर जोड़ देता है।",
                    "लॉग, UI लेबल, SMS/WhatsApp ड्राफ़्ट संदेश बनाने में।",
                    "बड़े टेक्स्ट के लिए `StringBuilder` या String Template बेहतर है।"
                )
            }
        }

        if (op == MixOperator.MULTIPLY && lType == MixValueType.STRING && rType == MixValueType.INT) {
            val count = (parseInt(rRaw) ?: 1).coerceIn(0, 12)
            return when (lang) {
                LangId.PYTHON -> MixResult(
                    code, "\"${lRaw.repeat(count)}\"", "String", MixVerdict.SUCCESS,
                    "Python का शानदार शॉर्टकट! स्ट्रिंग को `$count` बार दोहराकर एक टेक्स्ट बना दिया।",
                    "डिवाइडर लाइन `\"-\" * 20`, स्टार पैटर्न, और टेस्ट डेटा बनाने में।",
                    "नेगेटिव नंबर देने पर खाली स्ट्रिंग `\"\"` मिलती है।"
                )
                LangId.DART -> MixResult(
                    code, "\"${lRaw.repeat(count)}\"", "String", MixVerdict.SUCCESS,
                    "Dart भी Python की तरह `'text' * n` सपोर्ट करता है!",
                    "टेक्स्ट पैटर्न और UI स्पेसर बनाने में।",
                    "सीधा और तेज़।"
                )
                LangId.JAVASCRIPT -> {
                    val num = lRaw.toDoubleOrNull()
                    if (num != null) {
                        val out = formatNum(num * count)
                        MixResult(
                            code, out, "Number (Coerced!)", MixVerdict.WARNING,
                            "JS ने स्ट्रिंग `\"$lRaw\"` को नंबर में बदलकर गुणा कर दिया → `$out`!",
                            "डायनामिक वेब कैलकुलेशन में।",
                            "टेक्स्ट दोहराने के लिए `\"$lRaw\".repeat($count)` लिखें।"
                        )
                    } else {
                        MixResult(
                            code, "NaN", "Number (Not a Number!)", MixVerdict.WARNING,
                            "JS में गैर-नंबर स्ट्रिंग को गुणा करने पर `NaN` मिलता है।",
                            "गलत फ़ॉर्म इनपुट पकड़ने में।",
                            "हमेशा `Number.isNaN()` से जाँचें।"
                        )
                    }
                }
                else -> MixResult(
                    code, "Compile Error: cannot multiply String", "Error", MixVerdict.ERROR,
                    "${lang.title} में String को नंबर से `*` (गुणा) नहीं कर सकते।",
                    "स्ट्रिंग पैटर्न बनाने में।",
                    "Kotlin/Java में `.repeat($count)` फ़ंक्शन यूज़ करें।"
                )
            }
        }

        if (op == MixOperator.MINUS && lang == LangId.JAVASCRIPT) {
            val a = lRaw.toDoubleOrNull()
            val b = rRaw.toDoubleOrNull()
            return if (a != null && b != null) {
                MixResult(
                    code, formatNum(a - b), "Number (Coerced!)", MixVerdict.WARNING,
                    "JavaScript में `-` ऑपरेटर स्ट्रिंग को भी नंबर में बदल देता है: इसलिए `${formatNum(a - b)}` आया!",
                    "वेब इनपुट डिबगिंग में सबसे चौंकाने वाला व्यवहार।",
                    "साफ़ कोड के लिए पहले `Number()` लगाएँ।"
                )
            } else {
                MixResult(
                    code, "NaN", "Number", MixVerdict.WARNING,
                    "\"$lRaw\" को नंबर में बदला नहीं जा सका, इसलिए `NaN` (Not a Number) आया।",
                    "इनपुट वैलिडेशन में।",
                    "पहले चेक करें कि स्ट्रिंग सिर्फ़ अंक हों।"
                )
            }
        }

        return MixResult(
            code, "TypeError / Unsupported Operation", "Error", MixVerdict.ERROR,
            "${lang.title} में String के साथ `${op.symbol}` ऑपरेटर काम नहीं करता।",
            "डेटा टाइप नियम सीखने में।",
            "टेक्स्ट पर `+` या स्ट्रिंग मेथड्स (जैसे `.length`, `.uppercase()`) इस्तेमाल करें।"
        )
    }

    private fun evalNumeric(
        lang: LangId,
        code: String,
        a: Double,
        aType: MixValueType,
        op: MixOperator,
        b: Double,
        bType: MixValueType
    ): MixResult {
        val bothInt = aType == MixValueType.INT && bType == MixValueType.INT
        return when (op) {
            MixOperator.PLUS -> MixResult(
                code, formatNum(a + b), if (bothInt) "Int" else "Float/Double", MixVerdict.SUCCESS,
                "दोनों संख्याएँ जुड़ गईं → ${formatNum(a + b)}।",
                "बिल टोटल, गेम स्कोर, वॉलेट बैलेंस जोड़ने में।",
                "Int + Float करने पर हमेशा दशमलव (Float/Double) मिलता है।"
            )
            MixOperator.MINUS -> MixResult(
                code, formatNum(a - b), if (bothInt) "Int" else "Float/Double", MixVerdict.SUCCESS,
                "घटाव सफल → ${formatNum(a - b)}।",
                "डिस्काउंट, HP डैमेज, पेमेंट डेबिट निकालने में।",
                "बैलेंस कभी नेगेटिव न हो, इसके लिए `if (bal >= amt)` जाँचें।"
            )
            MixOperator.MULTIPLY -> MixResult(
                code, formatNum(a * b), if (bothInt) "Int" else "Float/Double", MixVerdict.SUCCESS,
                "गुणा सफल → ${formatNum(a * b)}।",
                "GST, क्वांटिटी × प्राइस, 3D स्केलिंग में।",
                "बहुत बड़े नंबर के लिए `Long` या `BigInteger` यूज़ करें।"
            )
            MixOperator.DIVIDE -> {
                if (b == 0.0) {
                    return when (lang) {
                        LangId.JAVASCRIPT, LangId.DART -> MixResult(
                            code, "Infinity", "Number/double", MixVerdict.WARNING,
                            "${lang.title} में 0 से भाग देने पर क्रैश नहीं होता — `Infinity` मिलता है!",
                            "परफ़ॉर्मेंस ग्राफ़/एनालिटिक्स बग पकड़ने में।",
                            "भाग से पहले हमेशा `if (b != 0)` चेक करें।"
                        )
                        else -> MixResult(
                            code, "ZeroDivisionError / ArithmeticException!", "Error", MixVerdict.ERROR,
                            "गणित में 0 से भाग असंभव है — ${lang.title} तुरंत क्रैश/एरर फेंकता है!",
                            "औसत (average), प्रतिशत या रेशियो निकालने में।",
                            "हमेशा `if (divisor != 0)` या `try/catch` लगाएँ।"
                        )
                    }
                }
                val exact = a / b
                if (bothInt && (lang == LangId.JAVA || lang == LangId.KOTLIN || lang == LangId.CPP || lang == LangId.SQL)) {
                    val truncated = (a.toLong() / b.toLong())
                    val lost = exact != truncated.toDouble()
                    MixResult(
                        code, "$truncated", "Int", if (lost) MixVerdict.WARNING else MixVerdict.SUCCESS,
                        if (lost) "${lang.title} में `Int / Int` दशमलव काट देता है! असली मान `${formatNum(exact)}` था, पर `$truncated` मिला।"
                        else "पूरा भाग गया → `$truncated`।",
                        "रेटिंग औसत, पेज गिनती, प्रतिशत निकालते समय।",
                        "दशमलव चाहिए तो `${formatNum(a)}.0 / ${formatNum(b)}` लिखें!"
                    )
                } else {
                    MixResult(
                        code, formatNum(exact), "Float/Double", MixVerdict.SUCCESS,
                        "${lang.title} ने सटीक दशमलव भाग दिया → ${formatNum(exact)}।",
                        "EMI, प्रतिशत, FPS फ्रेम-टाइम (`1000 / 120 = 8.33ms`) में।",
                        "साफ़ दिखाने के लिए `.toFixed(2)` / `%.2f` यूज़ करें।"
                    )
                }
            }
            MixOperator.MODULO -> {
                if (b == 0.0) {
                    MixResult(
                        code, "Modulo by Zero Error!", "Error", MixVerdict.ERROR,
                        "0 से शेषफल (`%`) निकालना अवैध है।",
                        "सर्कुलर इंडेक्स और टाइमर गणना में।",
                        "पहले चेक करें `b != 0`।"
                    )
                } else {
                    MixResult(
                        code, formatNum(a % b), if (bothInt) "Int" else "Float", MixVerdict.SUCCESS,
                        "भाग के बाद बचा हुआ शेषफल (Remainder) = ${formatNum(a % b)}।",
                        "Even/Odd (`n % 2 == 0`), घड़ी के मिनट और लूप रैपिंग में।",
                        "यह प्रोग्रामिंग का सबसे उपयोगी ट्रिक ऑपरेटर है!"
                    )
                }
            }
            else -> MixResult(code, "Unsupported", "Error", MixVerdict.ERROR, "असमर्थित संयोजन।", "-", "दूसरा ऑपरेटर चुनें।")
        }
    }

    private fun evalEquality(
        lang: LangId,
        code: String,
        lRaw: String,
        lType: MixValueType,
        op: MixOperator,
        rRaw: String,
        rType: MixValueType
    ): MixResult {
        if (lang == LangId.SQL && (lType == MixValueType.NULL || rType == MixValueType.NULL)) {
            return MixResult(
                code, "UNKNOWN (Not TRUE!)", "SQL 3-Value Logic", MixVerdict.WARNING,
                "SQL में `NULL = NULL` कभी TRUE नहीं होता — यह UNKNOWN देता है!",
                "डेटाबेस में खाली फ़ील्ड ढूँढते समय सबसे आम गलती।",
                "हमेशा `IS NULL` या `IS NOT NULL` लिखें!"
            )
        }
        val sameType = lType == rType
        val sameText = lRaw.trim().equals(rRaw.trim(), ignoreCase = false)
        if (op == MixOperator.STRICT_EQ) {
            val res = sameType && sameText
            return MixResult(
                code, "$res", "Boolean", MixVerdict.SUCCESS,
                if (res) "वैल्यू और डेटा टाइप दोनों बिल्कुल समान हैं!" else "टाइप (${lType.shortName} vs ${rType.shortName}) या वैल्यू अलग है → `false`!",
                "सुरक्षित JavaScript व TypeScript तुलना में (`===`)।",
                "हमेशा `==` की जगह `===` यूज़ करना बेस्ट प्रैक्टिस है।"
            )
        }
        if (lang == LangId.JAVASCRIPT && !sameType && sameText) {
            return MixResult(
                code, "true (Loose Coercion!)", "Boolean", MixVerdict.WARNING,
                "JS `==` ने टाइप बदलकर तुलना कर दी — `${lType.shortName}` और `${rType.shortName}` को बराबर मान लिया!",
                "लॉगिन/फ़िल्टर बग्स का मुख्य कारण।",
                "सुरक्षित जाँच के लिए `===` लगाएँ।"
            )
        }
        if (lang == LangId.JAVA && lType == MixValueType.STRING && rType == MixValueType.STRING) {
            return MixResult(
                code, "Warning: compares memory address!", "Boolean", MixVerdict.WARNING,
                "Java में String पर `==` वैल्यू नहीं, मेमोरी एड्रेस जाँचता है!",
                "पासवर्ड या ईमेल तुलना में बड़ा बग।",
                "हमेशा `a.equals(b)` इस्तेमाल करें!"
            )
        }
        val res = sameType && sameText
        return MixResult(
            code, "$res", "Boolean", MixVerdict.SUCCESS,
            if (res) "दोनों बराबर हैं → `true`।" else "दोनों अलग हैं → `false`।",
            "`if` शर्तों, सर्च मैच और OTP/लॉगिन वेरिफ़िकेशन में।",
            "Boolean रिज़ल्ट सीधे `if (...)` के अंदर जाता है।"
        )
    }

    private fun evalBooleanLogic(
        lang: LangId,
        code: String,
        lRaw: String,
        lType: MixValueType,
        op: MixOperator,
        rRaw: String,
        rType: MixValueType
    ): MixResult {
        val a = lRaw.equals("true", ignoreCase = true) || (lType == MixValueType.INT && (parseInt(lRaw) ?: 0) != 0)
        val b = rRaw.equals("true", ignoreCase = true) || (rType == MixValueType.INT && (parseInt(rRaw) ?: 0) != 0)
        if ((lang == LangId.JAVA || lang == LangId.KOTLIN || lang == LangId.DART) &&
            (lType != MixValueType.BOOLEAN || rType != MixValueType.BOOLEAN)
        ) {
            return MixResult(
                code, "Compile Error: Boolean required", "Error", MixVerdict.ERROR,
                "${lang.title} में `${op.symbol}` के दोनों ओर सिर्फ़ `true`/`false` (Boolean) होना चाहिए।",
                "शर्तों की टाइप सुरक्षा में।",
                "पहले तुलना करें जैसे `(x > 0 && y > 0)`।"
            )
        }
        val res = if (op == MixOperator.AND) a && b else a || b
        return MixResult(
            code, "$res", "Boolean", MixVerdict.SUCCESS,
            if (op == MixOperator.AND) "`&&` (AND): दोनों शर्तें true हों तभी `true` → `$res`।"
            else "`||` (OR): कोई एक भी शर्त true हो तो `true` → `$res`।",
            "लॉगिन (`emailValid && passValid`), फ़ीचर फ़्लैग, और फ़िल्टर में।",
            "Python में `and` / `or` शब्दों की तरह लिखा जाता है।"
        )
    }

    private fun evalComparison(
        lang: LangId,
        code: String,
        lRaw: String,
        lType: MixValueType,
        rRaw: String,
        rType: MixValueType
    ): MixResult {
        val a = parseDouble(lRaw, lType)
        val b = parseDouble(rRaw, rType)
        if (a != null && b != null) {
            return MixResult(
                code, "${a > b}", "Boolean", MixVerdict.SUCCESS,
                "`${formatNum(a)} > ${formatNum(b)}` की जाँच हुई → `${a > b}`।",
                "बैलेंस चेक, हाई-स्कोर, उम्र सीमा (`age >= 18`), FPS मॉनिटर में।",
                "यह `if / else` गेट का सिग्नल बनाता है।"
            )
        }
        return MixResult(
            code, "TypeError: cannot compare ${lType.shortName} > ${rType.shortName}", "Error", MixVerdict.ERROR,
            "${lang.title} में `${lType.shortName}` और `${rType.shortName}` की `>` तुलना नहीं हो सकती।",
            "सॉर्टिंग और फ़िल्टर में।",
            "पहले दोनों को संख्या में बदलें।"
        )
    }

    private fun evalIndex(lang: LangId, code: String, lRaw: String, lType: MixValueType, rRaw: String): MixResult {
        if (lType == MixValueType.MAP) {
            val cleanKey = rRaw.trim().trim('"')
            val pairs = lRaw.trim().removePrefix("{").removeSuffix("}")
                .split(",").mapNotNull { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 2) parts[0].trim().trim('"') to parts[1].trim() else null
                }.toMap()
            val found = pairs[cleanKey]
            return if (found != null) {
                MixResult(
                    code, found, "Value", MixVerdict.SUCCESS,
                    "Key `\"$cleanKey\"` मिल गई! वैल्यू → `$found`।",
                    "Firebase/JSON यूज़र प्रोफ़ाइल और डिक्शनरी लुकअप में।",
                    "HashMap/Dict में खोज हमेशा सुपर-फ़ास्ट O(1) होती है।"
                )
            } else {
                MixResult(
                    code, if (lang == LangId.JAVASCRIPT) "undefined" else "KeyError / null",
                    if (lang == LangId.JAVASCRIPT) "undefined" else "Error/Null",
                    if (lang == LangId.PYTHON) MixVerdict.ERROR else MixVerdict.WARNING,
                    "`\"$cleanKey\"` चाबी मैप में मौजूद नहीं है।",
                    "मिसिंग API फ़ील्ड हैंडल करने में।",
                    "Python में `.get(\"$cleanKey\", default)` यूज़ करें।"
                )
            }
        }
        val items = if (lType == MixValueType.STRING) lRaw.map { it.toString() } else parseListItems(lRaw)
        val idx = parseInt(rRaw) ?: 0
        if (idx in items.indices) {
            return MixResult(
                code, items[idx], if (lType == MixValueType.STRING) "Char" else "Element", MixVerdict.SUCCESS,
                "इंडेक्स `[$idx]` पर मौजूद वैल्यू मिल गई: `${items[idx]}` (गिनती 0 से शुरू होती है!)।",
                "लिस्ट, कार्ड, स्ट्रिंग के पहले अक्षर निकालने में।",
                "पहला आइटम हमेशा `[0]` और आख़िरी `[length - 1]` होता है।"
            )
        }
        return when (lang) {
            LangId.JAVASCRIPT -> MixResult(
                code, "undefined", "undefined", MixVerdict.WARNING,
                "इंडेक्स `[$idx]` लिस्ट (साइज़ ${items.size}) से बाहर है — JS क्रैश की जगह `undefined` देता है!",
                "अनपेक्षित खाली स्क्रीन/बग का आम कारण।",
                "पहले `index < arr.length` चेक करें।"
            )
            LangId.CPP -> MixResult(
                code, "BUFFER OVERFLOW / Garbage!", "CRITICAL ERROR", MixVerdict.ERROR,
                "ख़तरनाक! C/C++ सीमा से बाहर इंडेक्स `[$idx]` नहीं जाँचता — यह मेमोरी करप्शन या क्रैश करता है।",
                "सुरक्षा बग्स (security exploits) की सबसे बड़ी वजह।",
                "`std::vector.at($idx)` इस्तेमाल करें जो सीमा जाँचता है!"
            )
            else -> MixResult(
                code, "IndexOutOfBounds / IndexError!", "Error", MixVerdict.ERROR,
                "लिस्ट में सिर्फ़ ${items.size} आइटम हैं (इंडेक्स 0..${(items.size - 1).coerceAtLeast(0)}), इसलिए `[$idx]` पर क्रैश!",
                "लूप और UI लिस्ट का सबसे आम रनटाइम बग।",
                "Kotlin में `.getOrNull($idx)` इस्तेमाल करें।"
            )
        }
    }

    private fun evalLength(lang: LangId, code: String, lRaw: String, lType: MixValueType): MixResult {
        return when (lType) {
            MixValueType.NULL -> MixResult(
                code,
                if (lang == LangId.KOTLIN || lang == LangId.DART) "Compile Error (Null Safety)" else "NullPointerException / TypeError!",
                "Error", MixVerdict.ERROR,
                "`null` का कोई साइज़ या लंबाई नहीं होती — सीधा `.length` कॉल करने पर एरर!",
                "खाली API रिज़ल्ट पर सबसे ज़्यादा आने वाला क्रैश।",
                "Kotlin/Dart में `value?.length ?: 0` लिखें।"
            )
            MixValueType.STRING -> MixResult(
                code, "${lRaw.length}", "Int", MixVerdict.SUCCESS,
                "\"$lRaw\" में कुल `${lRaw.length}` अक्षर (स्पेस सहित) हैं।",
                "पासवर्ड कम-से-कम 8 अक्षर चेक करने और कैरेक्टर लिमिट में।",
                if (lang == LangId.PYTHON) "Python में `len(text)` लिखते हैं।" else "ज़्यादातर भाषाओं में `.length` / `.size` होता है।"
            )
            MixValueType.LIST -> {
                val count = parseListItems(lRaw).size
                MixResult(
                    code, "$count", "Int", MixVerdict.SUCCESS,
                    "इस लिस्ट में कुल `$count` आइटम हैं।",
                    "कार्ट आइटम गिनती, लूप की सीमा तय करने में।",
                    "खाली लिस्ट होने पर लंबाई `0` आती है।"
                )
            }
            else -> MixResult(
                code, "Error: no .length on ${lType.shortName}", "Error", MixVerdict.ERROR,
                "`${lType.shortName}` वैल्यू की सीधी `.length` प्रॉपर्टी नहीं होती।",
                "डेटा टाइप के सही मेथड सीखने में।",
                "पहले String में बदलें (`toString().length`)।"
            )
        }
    }

    private fun formatCode(
        lang: LangId,
        lRaw: String,
        lType: MixValueType,
        op: MixOperator,
        rRaw: String,
        rType: MixValueType
    ): String {
        val l = formatLiteral(lang, lRaw, lType)
        val r = formatLiteral(lang, rRaw, rType)
        return when (op) {
            MixOperator.METHOD_LEN -> if (lang == LangId.PYTHON) "len($l)" else if (lang == LangId.KOTLIN && lType == MixValueType.LIST) "$l.size" else "$l.length"
            MixOperator.INDEX -> "$l[$r]"
            else -> {
                val sym = when {
                    lang == LangId.PYTHON && op == MixOperator.AND -> "and"
                    lang == LangId.PYTHON && op == MixOperator.OR -> "or"
                    lang == LangId.SQL && op == MixOperator.EQ -> "="
                    else -> op.symbol
                }
                "$l $sym $r"
            }
        }
    }

    private fun formatLiteral(lang: LangId, raw: String, type: MixValueType): String = when (type) {
        MixValueType.STRING -> "\"$raw\""
        MixValueType.CHAR -> "'${raw.firstOrNull() ?: 'A'}'"
        MixValueType.NULL -> if (lang == LangId.PYTHON) "None" else if (lang == LangId.SQL) "NULL" else "null"
        MixValueType.BOOLEAN -> if (lang == LangId.PYTHON) raw.replaceFirstChar { it.uppercase() } else raw.lowercase(Locale.US)
        else -> raw.ifBlank { "0" }
    }

    private fun parseInt(raw: String): Int? = raw.trim().toIntOrNull()
    private fun parseDouble(raw: String, type: MixValueType): Double? = when (type) {
        MixValueType.INT, MixValueType.FLOAT -> raw.trim().toDoubleOrNull()
        else -> null
    }

    private fun parseListItems(raw: String): List<String> {
        val inner = raw.trim().removePrefix("[").removeSuffix("]").trim()
        if (inner.isEmpty()) return emptyList()
        return inner.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun formatNum(value: Double): String {
        return if (value % 1.0 == 0.0 && value < 1e12 && value > -1e12) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }
}
