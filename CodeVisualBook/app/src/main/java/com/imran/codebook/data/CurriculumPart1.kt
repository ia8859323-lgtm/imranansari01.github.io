package com.imran.codebook.data

import com.imran.codebook.model.AnimKind
import com.imran.codebook.model.ChapterPage
import com.imran.codebook.model.ExperimentPreset
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixValueType

object CurriculumPart1 {

    val pages: List<ChapterPage> = listOf(
        // ================= PYTHON (7 Chapters) =================
        ChapterPage(
            id = "py_1", lang = LangId.PYTHON, number = 1,
            titleHi = "वेरिएबल और मेमोरी बॉक्स", titleEn = "Variables & Memory",
            animKind = AnimKind.VARIABLE_BOX,
            summaryHi = "वेरिएबल कंप्यूटर की मेमोरी में नाम वाला डिब्बा है। Python में आपको डेटा टाइप लिखने की ज़रूरत नहीं — डिब्बा वैल्यू के हिसाब से अपना आकार अपने-आप बदल लेता है।",
            codeSnippet = "name = \"Imran\"\nage = 24\nscore = 98.5\nis_pro = True\nprint(name, age, score)",
            visualStepsHi = listOf(
                "मेमोरी में 'name' नाम का बॉक्स बना और \"Imran\" अंदर गया।",
                "'age' बॉक्स में पूर्ण संख्या 24 स्टोर हुई।",
                "'score' बॉक्स में दशमलव संख्या 98.5 रखी गई।",
                "'is_pro' फ्लैग True पर चमक गया।",
                "print() ने सभी बॉक्स की वैल्यू स्क्रीन पर भेज दी।"
            ),
            usedWhereHi = "यूज़र नाम, बैलेंस, गेम स्कोर, तापमान, लॉगिन स्टेटस स्टोर करने में।",
            commonMistakeHi = "वेरिएबल नाम की शुरुआत नंबर से न करें (जैसे 1name गलत है) और स्पेलिंग केस-सेंसिटिव होती है।",
            presets = listOf(
                ExperimentPreset("String + String जोड़ें", "Imran", MixValueType.STRING, MixOperator.PLUS, " AI", MixValueType.STRING),
                ExperimentPreset("String + Int (एरर देखें!)", "Age: ", MixValueType.STRING, MixOperator.PLUS, "24", MixValueType.INT),
                ExperimentPreset("String को 3 बार दोहराएँ", "Hi ", MixValueType.STRING, MixOperator.MULTIPLY, "3", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "py_2", lang = LangId.PYTHON, number = 2,
            titleHi = "डेटा टाइप्स और मिक्स नियम", titleEn = "Data Types (str, int, float, bool)",
            animKind = AnimKind.DATA_TYPES,
            summaryHi = "हर डेटा अलग खाँचे में रहता है: टेक्स्ट (str), पूरा नंबर (int), पॉइंट वाला नंबर (float), और हाँ/ना (bool)। Python सख्त है — गलत टाइप जोड़ने पर तुरंत TypeError दिखाता है।",
            codeSnippet = "a = \"10\"     # str (टेक्स्ट)\nb = 5        # int (नंबर)\nprint(int(a) + b)   # 15\n# print(a + b)      # TypeError!",
            visualStepsHi = listOf(
                "\"10\" स्ट्रिंग स्लॉट (हरा) में लॉक हुआ।",
                "5 इंटीजर स्लॉट (नीला) में गया।",
                "int(\"10\") ने टेक्स्ट को नंबर 10 में बदला।",
                "दोनों नंबर जोड़कर 15 तैयार हुआ!"
            ),
            usedWhereHi = "फ़ॉर्म इनपुट, API JSON डेटा, प्राइस कैलकुलेशन और कन्वर्ज़न में।",
            commonMistakeHi = "input() से हमेशा String मिलता है — जोड़ने से पहले int() या float() लगाएँ।",
            presets = listOf(
                ExperimentPreset("Int + Float", "10", MixValueType.INT, MixOperator.PLUS, "2.5", MixValueType.FLOAT),
                ExperimentPreset("Divide by Zero एरर", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
                ExperimentPreset("Null + Int एरर", "null", MixValueType.NULL, MixOperator.PLUS, "5", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "py_3", lang = LangId.PYTHON, number = 3,
            titleHi = "ऑपरेटर्स की पाइपलाइन", titleEn = "Operators (+ - * / % >)",
            animKind = AnimKind.OPERATOR_PIPE,
            summaryHi = "ऑपरेटर दो वैल्यू को प्रोसेस करके नया रिज़ल्ट बनाते हैं। `/` हमेशा float देता है और `%` भाग के बाद बचा हुआ शेषफल (remainder) निकालता है।",
            codeSnippet = "x = 17\ny = 5\nprint(x / y)   # 3.4\nprint(x % y)   # 2 (शेषफल)\nprint(x > y)   # True",
            visualStepsHi = listOf(
                "इनपुट 17 और 5 ऑपरेटर गेट में पहुँचे।",
                "भाग (/) ने 3.4 आउटपुट निकाला।",
                "मॉड्यूलो (%) ने शेषफल 2 दिया।",
                "तुलना (>) ने Boolean True लौटाया।"
            ),
            usedWhereHi = "Even/Odd जाँचने, गेम डैमेज, डिस्काउंट, बिलिंग और टाइम फ़ॉर्मेटिंग में।",
            commonMistakeHi = "तुलना के लिए `==` इस्तेमाल करें, एक `=` सिर्फ़ वैल्यू रखने के लिए होता है।",
            presets = listOf(
                ExperimentPreset("शेषफल (Modulo)", "17", MixValueType.INT, MixOperator.MODULO, "5", MixValueType.INT),
                ExperimentPreset("बड़ा है? (Comparison)", "50", MixValueType.INT, MixOperator.GT, "25", MixValueType.INT),
                ExperimentPreset("True && False", "true", MixValueType.BOOLEAN, MixOperator.AND, "false", MixValueType.BOOLEAN)
            )
        ),
        ChapterPage(
            id = "py_4", lang = LangId.PYTHON, number = 4,
            titleHi = "If / Else फ़ैसला गेट", titleEn = "Conditional Branching",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "प्रोग्राम को सोचने की ताक़त `if / elif / else` देता है। शर्त सही (True) हो तो हरा रास्ता चलता है, वरना लाल `else` रास्ता चलता है।",
            codeSnippet = "fps = 120\nif fps >= 90:\n    print(\"Ultra Smooth!\")\nelif fps >= 60:\n    print(\"Smooth\")\nelse:\n    print(\"Lagging\")",
            visualStepsHi = listOf(
                "fps = 120 सिग्नल डायमंड गेट पर पहुँचा।",
                "जाँच हुई: क्या 120 >= 90 है? हाँ (TRUE)!",
                "हरा ट्रैक रोशन हुआ और \"Ultra Smooth!\" चला।",
                "elif और else रास्ते छोड़ दिए गए।"
            ),
            usedWhereHi = "लॉगिन पासवर्ड चेक, पेमेंट सफलता, बैटरी अलर्ट, गेम लेवल लॉजिक में।",
            commonMistakeHi = "Python में इंडेंटेशन (4 स्पेस) बहुत ज़रूरी है — स्पेस गलत होने पर IndentationError आता है।",
            presets = listOf(
                ExperimentPreset("FPS चेक (120 > 90)", "120", MixValueType.INT, MixOperator.GT, "90", MixValueType.INT),
                ExperimentPreset("समानता चेक", "10", MixValueType.INT, MixOperator.EQ, "10", MixValueType.STRING),
                ExperimentPreset("OR लॉजिक", "false", MixValueType.BOOLEAN, MixOperator.OR, "true", MixValueType.BOOLEAN)
            )
        ),
        ChapterPage(
            id = "py_5", lang = LangId.PYTHON, number = 5,
            titleHi = "लूप (For / While) पहिया", titleEn = "Loops & Iteration",
            animKind = AnimKind.LOOP_WHEEL,
            summaryHi = "एक ही काम 10 या 10 लाख बार करना हो तो लूप इस्तेमाल होता है। `range(5)` 0 से 4 तक हर चक्कर में `i` को बदलकर कोड चलाता है।",
            codeSnippet = "total = 0\nfor i in range(1, 5):\n    total += i\n    print(i, total)",
            visualStepsHi = listOf(
                "चक्कर 1: i=1, total बना 1।",
                "चक्कर 2: i=2, total बना 3।",
                "चक्कर 3: i=3, total बना 6।",
                "चक्कर 4: i=4, total बना 10 — लूप समाप्त!"
            ),
            usedWhereHi = "हर यूज़र को मैसेज भेजने, फ़ोटो प्रोसेसिंग, गेम फ्रेम लूप, लिस्ट स्कैन में।",
            commonMistakeHi = "`while` लूप में काउंटर बढ़ाना भूलने से अनंत (infinite) लूप लग जाता है।",
            presets = listOf(
                ExperimentPreset("Repeat Pattern", "★", MixValueType.STRING, MixOperator.MULTIPLY, "5", MixValueType.INT),
                ExperimentPreset("List लंबाई", "[10,20,30,40]", MixValueType.LIST, MixOperator.METHOD_LEN, "", MixValueType.INT),
                ExperimentPreset("Index पढ़ें", "[10,20,30,40]", MixValueType.LIST, MixOperator.INDEX, "2", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "py_6", lang = LangId.PYTHON, number = 6,
            titleHi = "लिस्ट और डिक्शनरी (Key→Value)", titleEn = "List & Dictionary",
            animKind = AnimKind.DICT_MAP,
            summaryHi = "लिस्ट `[ ]` क्रम में डेटा रखती है (इंडेक्स 0 से), जबकि डिक्शनरी `{ }` चाबी-वैल्यू (`key: value`) की जोड़ी बनाती है ताकि डेटा तुरंत मिले।",
            codeSnippet = "user = {\"name\": \"Imran\", \"coins\": 500}\nprint(user[\"name\"])   # Imran\nuser[\"coins\"] += 100",
            visualStepsHi = listOf(
                "'name' कुंजी \"Imran\" बॉक्स से जुड़ी।",
                "'coins' कुंजी 500 बॉक्स से जुड़ी।",
                "Lookup बीम ने तुरंत 'name' ढूँढ निकाला।",
                "coins अपडेट होकर 600 हो गया!"
            ),
            usedWhereHi = "Firebase डेटा, JSON API, यूज़र प्रोफ़ाइल, शॉपिंग कार्ट और सेटिंग्स में।",
            commonMistakeHi = "लिस्ट से बाहर का इंडेक्स (जैसे 4 आइटम में `[5]`) लेने पर IndexError आता है।",
            presets = listOf(
                ExperimentPreset("Out-of-Bounds एरर!", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "9", MixValueType.INT),
                ExperimentPreset("Dict Lookup", "{\"name\":\"Imran\"}", MixValueType.MAP, MixOperator.INDEX, "name", MixValueType.STRING),
                ExperimentPreset("List + List जोड़ें", "[1,2]", MixValueType.LIST, MixOperator.PLUS, "[3,4]", MixValueType.LIST)
            )
        ),
        ChapterPage(
            id = "py_7", lang = LangId.PYTHON, number = 7,
            titleHi = "फ़ंक्शन मशीन और Error Shield", titleEn = "Functions & Try/Except",
            animKind = AnimKind.FUNCTION_MACHINE,
            summaryHi = "फ़ंक्शन दोबारा यूज़ होने वाली मशीन है: इनपुट डालो → काम हो → `return` से आउटपुट पाओ। `try/except` ऐप को क्रैश होने से बचाता है।",
            codeSnippet = "def add_gst(price):\n    return price * 1.18\n\ntry:\n    print(add_gst(100))\nexcept Exception as e:\n    print(\"Error:\", e)",
            visualStepsHi = listOf(
                "इनपुट 100 फ़ंक्शन मशीन में दाख़िल हुआ।",
                "अंदर गियर्स ने 100 × 1.18 प्रोसेस किया।",
                "आउटपुट 118.0 बाहर निकला।",
                "यदि ग़लत डेटा आए तो except शील्ड क्रैश रोकती है।"
            ),
            usedWhereHi = "पेमेंट कैलकुलेटर, API कॉल, AI मॉडल पाइपलाइन, साफ़ और सुरक्षित कोड में।",
            commonMistakeHi = "`return` न लिखने पर फ़ंक्शन अपने-आप `None` लौटाता है।",
            presets = listOf(
                ExperimentPreset("GST गुणा", "100", MixValueType.INT, MixOperator.MULTIPLY, "1.18", MixValueType.FLOAT),
                ExperimentPreset("Zero Division सुरक्षा", "100", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
                ExperimentPreset("None.length एरर", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING)
            )
        ),

        // ================= JAVASCRIPT (7 Chapters) =================
        ChapterPage(
            id = "js_1", lang = LangId.JAVASCRIPT, number = 1,
            titleHi = "let, const और var बॉक्स", titleEn = "Variables (let, const, var)",
            animKind = AnimKind.VARIABLE_BOX,
            summaryHi = "आधुनिक JavaScript में बदलने वाली वैल्यू के लिए `let` और न बदलने वाली (लॉक्ड) वैल्यू के लिए `const` यूज़ करें। `var` पुराना और गड़बड़ करने वाला है।",
            codeSnippet = "const appName = \"CodeVisual\";\nlet coins = 100;\ncoins = coins + 50;\nconsole.log(appName, coins);",
            visualStepsHi = listOf(
                "`const appName` बॉक्स लॉक के साथ \"CodeVisual\" स्टोर करता है।",
                "`let coins` खुला बॉक्स 100 रखता है।",
                "`coins` बदलकर 150 हुआ।",
                "`console.log` ने दोनों को आउटपुट में भेजा।"
            ),
            usedWhereHi = "हर वेबसाइट के बटन, कार्ट, थीम, React स्टेट और Node.js API में।",
            commonMistakeHi = "`const` वेरिएबल को दोबारा assign करने पर `TypeError: Assignment to constant variable` आता है।",
            presets = listOf(
                ExperimentPreset("JS जादू: \"5\" + 5", "5", MixValueType.STRING, MixOperator.PLUS, "5", MixValueType.INT),
                ExperimentPreset("JS जादू: \"5\" - 2", "5", MixValueType.STRING, MixOperator.MINUS, "2", MixValueType.INT),
                ExperimentPreset("Loose बनाम Strict", "5", MixValueType.INT, MixOperator.STRICT_EQ, "5", MixValueType.STRING)
            )
        ),
        ChapterPage(
            id = "js_2", lang = LangId.JAVASCRIPT, number = 2,
            titleHi = "Type Coercion (JS की अनोखी आदत)", titleEn = "Dynamic Types & Coercion",
            animKind = AnimKind.DATA_TYPES,
            summaryHi = "JavaScript में `+` टेक्स्ट देखकर नंबर को भी स्ट्रिंग बना देता है (`\"5\" + 5 = \"55\"`), जबकि `-` और `*` स्ट्रिंग को नंबर में बदल देते हैं (`\"5\" - 2 = 3`)!",
            codeSnippet = "console.log(\"5\" + 5);   // \"55\" (String!)\nconsole.log(\"5\" - 2);   // 3    (Number!)\nconsole.log(5 == \"5\");  // true (Loose)\nconsole.log(5 === \"5\"); // false (Strict)",
            visualStepsHi = listOf(
                "स्ट्रिंग \"5\" और नंबर 5 टकराए।",
                "`+` ऑपरेटर ने 5 को \"5\" बनाया → \"55\"!",
                "`-` ऑपरेटर ने उल्टा किया → 5 - 2 = 3!",
                "`===` ने टाइप भी जाँचा और false लौटाया।"
            ),
            usedWhereHi = "फ़ॉर्म वैलिडेशन, API बग ढूँढने और इंटरव्यू सवालों में।",
            commonMistakeHi = "हमेशा `==` की जगह `===` इस्तेमाल करें वरना छुपा हुआ बग आ सकता है।",
            presets = listOf(
                ExperimentPreset("\"5\" + 5 देखें", "5", MixValueType.STRING, MixOperator.PLUS, "5", MixValueType.INT),
                ExperimentPreset("5 == \"5\" (Loose)", "5", MixValueType.INT, MixOperator.EQ, "5", MixValueType.STRING),
                ExperimentPreset("5 === \"5\" (Strict)", "5", MixValueType.INT, MixOperator.STRICT_EQ, "5", MixValueType.STRING)
            )
        ),
        ChapterPage(
            id = "js_3", lang = LangId.JAVASCRIPT, number = 3,
            titleHi = "Array (map, filter, index)", titleEn = "Arrays & Index Slots",
            animKind = AnimKind.COLLECTION_ARRAY,
            summaryHi = "Array में हर आइटम एक इंडेक्स बॉक्स (`0, 1, 2...`) में रहता है। `map` और `filter` से एक लाइन में नई लिस्ट तैयार होती है।",
            codeSnippet = "const nums = [1, 2, 3, 4];\nconst doubled = nums.map(n => n * 2);\nconsole.log(doubled); // [2, 4, 6, 8]",
            visualStepsHi = listOf(
                "मूल ऐरे `[1, 2, 3, 4]` इंडेक्स 0..3 पर सजे।",
                "पॉइंटर हर आइटम पर गया और ×2 किया।",
                "नया ऐरे `[2, 4, 6, 8]` तैयार हुआ।",
                "मूल ऐरे बिना बदले सुरक्षित रहा।"
            ),
            usedWhereHi = "प्रोडक्ट लिस्ट, सर्च फ़िल्टर, चैट मैसेज, YouTube वीडियो फ़ीड में।",
            commonMistakeHi = "JS में बाहर का इंडेक्स लेने पर क्रैश नहीं होता — `undefined` मिल जाता है!",
            presets = listOf(
                ExperimentPreset("इंडेक्स पढ़ें [1]", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "1", MixValueType.INT),
                ExperimentPreset("बाहर का इंडेक्स!", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "7", MixValueType.INT),
                ExperimentPreset("लंबाई (.length)", "CodeVisual", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "js_4", lang = LangId.JAVASCRIPT, number = 4,
            titleHi = "If / Ternary फ़ैसला गेट", titleEn = "Conditions & Ternary",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "`condition ? सही : गलत` छोटा `if/else` है जो UI में एक ही लाइन में बटन, रंग या मैसेज बदलने के काम आता है।",
            codeSnippet = "const loggedIn = true;\nconst msg = loggedIn ? \"स्वागत है!\" : \"लॉगिन करें\";\nconsole.log(msg);",
            visualStepsHi = listOf(
                "`loggedIn` की वैल्यू गेट पर पहुँची।",
                "True मिलने पर बायाँ हरा रास्ता खुला।",
                "\"स्वागत है!\" msg बॉक्स में पहुँचा।"
            ),
            usedWhereHi = "React/HTML UI में डार्क मोड, लोडिंग स्पिनर, और लॉगिन कार्ड दिखाने में।",
            commonMistakeHi = "खाली स्ट्रिंग `\"\"` और `0` JS में falsy माने जाते हैं।",
            presets = listOf(
                ExperimentPreset("AND चेक", "true", MixValueType.BOOLEAN, MixOperator.AND, "false", MixValueType.BOOLEAN),
                ExperimentPreset("OR चेक", "false", MixValueType.BOOLEAN, MixOperator.OR, "true", MixValueType.BOOLEAN),
                ExperimentPreset("10 / 0 JS Infinity!", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "js_5", lang = LangId.JAVASCRIPT, number = 5,
            titleHi = "Arrow Function मशीन", titleEn = "Functions & Arrows",
            animKind = AnimKind.FUNCTION_MACHINE,
            summaryHi = "`const fn = (a, b) => a + b` आधुनिक JavaScript का सबसे लोकप्रिय छोटा फ़ंक्शन है — इनपुट से सीधे आउटपुट।",
            codeSnippet = "const greet = (name) => `नमस्ते, \${name}!`;\nconsole.log(greet(\"Imran\"));",
            visualStepsHi = listOf(
                "\"Imran\" आर्ग्यूमेंट मशीन में गया।",
                "टेम्पलेट स्ट्रिंग ने दोनों को जोड़ा।",
                "\"नमस्ते, Imran!\" तुरंत बाहर निकला।"
            ),
            usedWhereHi = "बटन क्लिक हैंडलर, API कॉल, React कंपोनेंट और कैलकुलेशन में।",
            commonMistakeHi = "`{ }` लगाने के बाद `return` लिखना न भूलें।",
            presets = listOf(
                ExperimentPreset("String + String", "नमस्ते ", MixValueType.STRING, MixOperator.PLUS, "Imran", MixValueType.STRING),
                ExperimentPreset("Float जोड़", "19.99", MixValueType.FLOAT, MixOperator.PLUS, "5.01", MixValueType.FLOAT)
            )
        ),
        ChapterPage(
            id = "js_6", lang = LangId.JAVASCRIPT, number = 6,
            titleHi = "Async / Await इवेंट लेन", titleEn = "Promises & Async/Await",
            animKind = AnimKind.ASYNC_STREAM,
            summaryHi = "इंटरनेट से डेटा आने में समय लगता है। `async/await` स्क्रीन को फ़्रीज़ किए बिना दूसरी लेन में काम जारी रखता है।",
            codeSnippet = "async function loadUser() {\n  const res = await fetch(\"/api/user\");\n  const data = await res.json();\n  console.log(data.name);\n}",
            visualStepsHi = listOf(
                "Main UI लेन चलती रहती है (कोई लैग नहीं!)।",
                "Background लेन ने नेटवर्क रिक्वेस्ट भेजी।",
                "जवाब मिलने पर `await` ने रिज़ल्ट पकड़ा।",
                "data.name UI में तुरंत दिख गया!"
            ),
            usedWhereHi = "API डेटा, Firebase लोडिंग, चैट, पेमेंट स्टेटस और फ़ाइल अपलोड में।",
            commonMistakeHi = "`await` सिर्फ़ `async` फ़ंक्शन के अंदर काम करता है, और `try/catch` ज़रूर लगाएँ।",
            presets = listOf(
                ExperimentPreset("Null Access एरर", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("String लंबाई", "Async Ready", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "js_7", lang = LangId.JAVASCRIPT, number = 7,
            titleHi = "Try / Catch एरर शील्ड", titleEn = "Error Handling",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "गलत JSON या टूटा इंटरनेट ऐप को रोक न पाए — `try/catch/finally` बिजली जैसे एरर को सुरक्षित रूप से पकड़ लेता है।",
            codeSnippet = "try {\n  const obj = JSON.parse(\"bad-json\");\n} catch (err) {\n  console.log(\"सुरक्षित रूप से पकड़ा:\", err.message);\n} finally {\n  console.log(\"क्लीनअप पूरा!\");\n}",
            visualStepsHi = listOf(
                "`try` ब्लॉक के अंदर जोखिम भरा कोड चला।",
                "अचानक एरर बिजली निकली!",
                "`catch` शील्ड ने उसे रोककर संदेश दिखाया।",
                "`finally` ब्लॉक हमेशा अंत में चला।"
            ),
            usedWhereHi = "पेमेंट API, JSON पार्सिंग, लॉगिन और ब्राउज़र स्टोरेज में।",
            commonMistakeHi = "खाली `catch {}` न छोड़ें — कम-से-कम एरर लॉग या यूज़र संदेश दिखाएँ।",
            presets = listOf(
                ExperimentPreset("Null.length क्रैश", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("10 / 0 JS व्यवहार", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
            )
        ),

        // ================= KOTLIN (7 Chapters) =================
        ChapterPage(
            id = "kt_1", lang = LangId.KOTLIN, number = 1,
            titleHi = "val बनाम var और Type Safety", titleEn = "val / var & Null Safety",
            animKind = AnimKind.VARIABLE_BOX,
            summaryHi = "Kotlin में `val` लॉक्ड (Immutable) बॉक्स है और `var` बदलने वाला। Kotlin पहले से ही डेटा टाइप लॉक करके क्रैश रोकता है।",
            codeSnippet = "val creator = \"Imran\"\nvar score = 100\nscore += 50\n// score = \"hello\"  // Compile Error!",
            visualStepsHi = listOf(
                "`val creator` लॉक होकर \"Imran\" स्टोर करता है।",
                "`var score` Int बॉक्स में 100 गया।",
                "50 जोड़कर score 150 हो गया।",
                "String डालने की कोशिश को कंपाइलर ने रोक दिया!"
            ),
            usedWhereHi = "Android ऐप्स (ImranCoinWallet, ImranJarvis, CodeVisual Book) में।",
            commonMistakeHi = "`String?` (nullable) पर सीधे `.length` लगाने पर कंपाइल एरर — `?.length` इस्तेमाल करें।",
            presets = listOf(
                ExperimentPreset("String + Int (Safe)", "Coins: ", MixValueType.STRING, MixOperator.PLUS, "150", MixValueType.INT),
                ExperimentPreset("Null.length (Compile Error)", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("Int + Float", "10", MixValueType.INT, MixOperator.PLUS, "2.5", MixValueType.FLOAT)
            )
        ),
        ChapterPage(
            id = "kt_2", lang = LangId.KOTLIN, number = 2,
            titleHi = "Null Safety शील्ड (? और ?:)", titleEn = "Null Safety",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "NullPointerException दुनिया का सबसे आम बग है। Kotlin की `?` शील्ड क्रैश को ऐप रन होने से पहले ही रोक देती है!",
            codeSnippet = "val name: String? = null\nval len = name?.length ?: 0\nprintln(len)  // 0 (कोई क्रैश नहीं!)",
            visualStepsHi = listOf(
                "`name` बॉक्स में `null` सिग्नल मिला।",
                "`?.` सेफ़-कॉल ने क्रैश को ब्लॉक किया।",
                "Elvis `?:` ने डिफ़ॉल्ट वैल्यू `0` भेजी।"
            ),
            usedWhereHi = "Firebase डेटा रीडिंग, यूज़र इनपुट और सुरक्षित Android कोड में।",
            commonMistakeHi = "`!!` ज़बरदस्ती लगाने से ऐप क्रैश हो सकता है — इसे केवल तब यूज़ करें जब 100% पक्का हो।",
            presets = listOf(
                ExperimentPreset("Null.length एरर", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("Safe String लंबाई", "Kotlin", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "kt_3", lang = LangId.KOTLIN, number = 3,
            titleHi = "when और if फ़ैसला गेट", titleEn = "if / when Expressions",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "Kotlin में `when` एक स्मार्ट स्विचबोर्ड है जो सीधा वैल्यू लौटाता है — लंबा `if-else` साफ़ और पढ़ने लायक बन जाता है।",
            codeSnippet = "val level = 3\nval badge = when (level) {\n    1 -> \"Beginner\"\n    2 -> \"Explorer\"\n    else -> \"Builder\"\n}",
            visualStepsHi = listOf(
                "`level = 3` स्विच गेट में पहुँचा।",
                "केस 1 और 2 छोड़ दिए गए।",
                "`else` ने \"Builder\" आउटपुट दिया।"
            ),
            usedWhereHi = "टैब नेविगेशन, API स्टेटस, एरर कोड और UI आइकन चुनने में।",
            commonMistakeHi = "`when` से वैल्यू लौटाते समय `else` लिखना ज़रूरी होता है।",
            presets = listOf(
                ExperimentPreset("Level > 2?", "3", MixValueType.INT, MixOperator.GT, "2", MixValueType.INT),
                ExperimentPreset("AND लॉजिक", "true", MixValueType.BOOLEAN, MixOperator.AND, "true", MixValueType.BOOLEAN)
            )
        ),
        ChapterPage(
            id = "kt_4", lang = LangId.KOTLIN, number = 4,
            titleHi = "List, MutableList और Ranges", titleEn = "Collections & Loops",
            animKind = AnimKind.COLLECTION_ARRAY,
            summaryHi = "`listOf()` सुरक्षित (read-only) लिस्ट बनाता है और `mutableListOf()` में आप नए आइटम जोड़/हटा सकते हैं।",
            codeSnippet = "val langs = listOf(\"Kotlin\", \"Python\", \"JS\")\nfor (l in langs) {\n    println(\"सीखें: \$l\")\n}",
            visualStepsHi = listOf(
                "3 आइटम इंडेक्स 0, 1, 2 पर रखे गए।",
                "लूप पॉइंटर ने बारी-बारी हर स्लॉट को हाईलाइट किया।",
                "स्ट्रिंग टेम्पलेट `\$l` ने नाम जोड़ा।"
            ),
            usedWhereHi = "RecyclerView / LazyColumn लिस्ट, चैट, ट्रांजैक्शन हिस्ट्री में।",
            commonMistakeHi = "`list[3]` माँगने पर 3 आइटम की लिस्ट में IndexOutOfBoundsException आता है।",
            presets = listOf(
                ExperimentPreset("Index 0 पढ़ें", "[Kotlin,Python,JS]", MixValueType.LIST, MixOperator.INDEX, "0", MixValueType.INT),
                ExperimentPreset("Index 5 (क्रैश!)", "[Kotlin,Python,JS]", MixValueType.LIST, MixOperator.INDEX, "5", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "kt_5", lang = LangId.KOTLIN, number = 5,
            titleHi = "Data Class ब्लूप्रिंट", titleEn = "Classes & Data Classes",
            animKind = AnimKind.CLASS_BLUEPRINT,
            summaryHi = "एक `data class` ब्लूप्रिंट से आप अनगिनत अलग-अलग यूज़र या प्रोडक्ट ऑब्जेक्ट बना सकते हैं — `equals`, `copy`, `toString` मुफ़्त मिलते हैं!",
            codeSnippet = "data class User(val name: String, val coins: Int)\nval u1 = User(\"Imran\", 500)\nval u2 = u1.copy(coins = 800)",
            visualStepsHi = listOf(
                "User ब्लूप्रिंट तैयार हुआ।",
                "ऑब्जेक्ट u1 (Imran, 500) पैदा हुआ।",
                "`.copy()` ने u2 (Imran, 800) बनाया — u1 सुरक्षित रहा!"
            ),
            usedWhereHi = "Jetpack Compose UI स्टेट, Firebase मॉडल और Room डेटाबेस में।",
            commonMistakeHi = "Compose में स्टेट बदलने के लिए हमेशा `.copy()` से नया ऑब्जेक्ट बनाएँ।",
            presets = listOf(
                ExperimentPreset("String + Int", "User: ", MixValueType.STRING, MixOperator.PLUS, "500", MixValueType.INT),
                ExperimentPreset("Int + Int", "500", MixValueType.INT, MixOperator.PLUS, "300", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "kt_6", lang = LangId.KOTLIN, number = 6,
            titleHi = "Extension & Lambda फ़ंक्शन", titleEn = "Functions & Lambdas",
            animKind = AnimKind.FUNCTION_MACHINE,
            summaryHi = "Kotlin में आप किसी भी क्लास में नया फ़ंक्शन जोड़ सकते हैं और `lambda { }` से छोटा, साफ़ और शक्तिशाली कोड लिख सकते हैं।",
            codeSnippet = "fun Int.double() = this * 2\nval result = 21.double()\nprintln(result) // 42",
            visualStepsHi = listOf(
                "नंबर 21 खुद एक्सटेंशन मशीन में गया।",
                "`this * 2` ऑपरेशन चला।",
                "रिज़ल्ट 42 तुरंत वापस मिला!"
            ),
            usedWhereHi = "Android UI हेल्पर, Jetpack Compose ऑन-क्लिक और कलेक्शन फ़िल्टरिंग में।",
            commonMistakeHi = "बड़े फ़ंक्शन को छोटे-छोटे नाम वाले फ़ंक्शन में बाँटें ताकि पढ़ना आसान हो।",
            presets = listOf(
                ExperimentPreset("21 * 2", "21", MixValueType.INT, MixOperator.MULTIPLY, "2", MixValueType.INT),
                ExperimentPreset("10 / 0 एरर", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "kt_7", lang = LangId.KOTLIN, number = 7,
            titleHi = "Coroutines (बिना लैग बैकग्राउंड)", titleEn = "Coroutines & Flow",
            animKind = AnimKind.ASYNC_STREAM,
            summaryHi = "Coroutines की मदद से नेटवर्क, डेटाबेस और भारी कैलकुलेशन बैकग्राउंड लेन में चलते हैं — Android ऐप 120 FPS पर मक्खन जैसा चलता है!",
            codeSnippet = "viewModelScope.launch {\n    val data = withContext(Dispatchers.IO) {\n        fetchFromServer()\n    }\n    updateUI(data)\n}",
            visualStepsHi = listOf(
                "UI थ्रेड (लेन 1) स्मूथली एनिमेट होता रहा।",
                "IO लेन (लेन 2) में सर्वर कॉल चली।",
                "डेटा आने पर रिज़ल्ट सुरक्षित रूप से UI में पहुँचा।"
            ),
            usedWhereHi = "हर प्रोफ़ेशनल Android ऐप में API कॉल, फ़ाइल सेविंग और लाइव अपडेट्स में।",
            commonMistakeHi = "नेटवर्क कॉल कभी मेन UI थ्रेड पर न करें वरना `NetworkOnMainThreadException` आता है।",
            presets = listOf(
                ExperimentPreset("String + String", "Status: ", MixValueType.STRING, MixOperator.PLUS, "OK", MixValueType.STRING),
                ExperimentPreset("Int Modulo", "120", MixValueType.INT, MixOperator.MODULO, "7", MixValueType.INT)
            )
        ),

        // ================= JAVA (7 Chapters) =================
        ChapterPage(
            id = "jv_1", lang = LangId.JAVA, number = 1,
            titleHi = "मज़बूत डेटा टाइप और Class", titleEn = "Primitive Types & Main",
            animKind = AnimKind.DATA_TYPES,
            summaryHi = "Java दुनिया के सबसे बड़े बैंक और सर्वरों में चलती है क्योंकि हर वेरिएबल को पहले से स्पष्ट टाइप (`int`, `double`, `boolean`, `String`) देना पड़ता है।",
            codeSnippet = "public class Main {\n    public static void main(String[] args) {\n        int x = 5, y = 2;\n        System.out.println(x / y); // 2 (Truncated!)\n    }\n}",
            visualStepsHi = listOf(
                "`int x = 5` और `int y = 2` टाइप स्लॉट में लॉक हुए।",
                "दोनों `int` होने पर `5 / 2` से `.5` कट गया!",
                "आउटपुट `2` मिला (2.5 पाने के लिए `double` यूज़ करें)।"
            ),
            usedWhereHi = "बैंकिंग सर्वर, Spring Boot, Android बेस और कॉर्पोरेट सॉफ्टवेयर में।",
            commonMistakeHi = "`int / int` हमेशा पॉइंट काट देता है — दशमलव के लिए `5.0 / 2` लिखें।",
            presets = listOf(
                ExperimentPreset("Integer भाग (5 / 2)", "5", MixValueType.INT, MixOperator.DIVIDE, "2", MixValueType.INT),
                ExperimentPreset("Double भाग (5.0 / 2)", "5.0", MixValueType.FLOAT, MixOperator.DIVIDE, "2", MixValueType.INT),
                ExperimentPreset("String + int", "Score: ", MixValueType.STRING, MixOperator.PLUS, "99", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "jv_2", lang = LangId.JAVA, number = 2,
            titleHi = "If / Switch कंट्रोल गेट", titleEn = "Control Flow",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "Java का `if/else` और `switch` हर निर्णय को तेज़ और स्पष्ट ब्रांच में बाँटता है।",
            codeSnippet = "int balance = 500;\nif (balance >= 100) {\n    System.out.println(\"Payment Allowed\");\n} else {\n    System.out.println(\"Low Balance\");\n}",
            visualStepsHi = listOf(
                "बैलेंस 500 गेट पर आया।",
                "500 >= 100 की जाँच TRUE हुई।",
                "\"Payment Allowed\" रास्ता रोशन हुआ।"
            ),
            usedWhereHi = "पेमेंट चेक, ATM लॉजिक, ऑर्डर प्रोसेसिंग में।",
            commonMistakeHi = "String की तुलना `==` से नहीं बल्कि `.equals()` से करें!",
            presets = listOf(
                ExperimentPreset("Balance > 100?", "500", MixValueType.INT, MixOperator.GT, "100", MixValueType.INT),
                ExperimentPreset("String == Warning", "Hi", MixValueType.STRING, MixOperator.EQ, "Hi", MixValueType.STRING)
            )
        ),
        ChapterPage(
            id = "jv_3", lang = LangId.JAVA, number = 3,
            titleHi = "For और While लूप पहिया", titleEn = "Loops",
            animKind = AnimKind.LOOP_WHEEL,
            summaryHi = "फिक्स्ड गिनती के लिए `for` लूप और शर्त चलने तक `while` लूप इस्तेमाल करें।",
            codeSnippet = "for (int i = 1; i <= 4; i++) {\n    System.out.println(\"Step \" + i);\n}",
            visualStepsHi = listOf(
                "i = 1 से शुरू हुआ।",
                "हर चक्कर में `i++` से 1 बढ़ा।",
                "i = 4 के बाद शर्त झूठी होने पर रुका।"
            ),
            usedWhereHi = "बड़ी रिपोर्ट, बिल जनरेशन, डेटाबेस बैच प्रोसेसिंग में।",
            commonMistakeHi = "ऑफ-बाय-वन बग: `<` और `<=` का अंतर ध्यान से देखें।",
            presets = listOf(
                ExperimentPreset("Step Concat", "Step ", MixValueType.STRING, MixOperator.PLUS, "4", MixValueType.INT),
                ExperimentPreset("Modulo Check", "12", MixValueType.INT, MixOperator.MODULO, "4", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "jv_4", lang = LangId.JAVA, number = 4,
            titleHi = "ArrayList और HashMap", titleEn = "Collections Framework",
            animKind = AnimKind.DICT_MAP,
            summaryHi = "`HashMap<String, Integer>` में की-वैल्यू जोड़ियाँ बिजली की रफ़्तार से O(1) समय में खोजी जाती हैं।",
            codeSnippet = "HashMap<String, Integer> map = new HashMap<>();\nmap.put(\"Apple\", 120);\nSystem.out.println(map.get(\"Apple\"));",
            visualStepsHi = listOf(
                "\"Apple\" की हैश-बकेट में पहुँची।",
                "वैल्यू 120 से लिंक हुई।",
                "`get(\"Apple\")` ने तुरंत 120 लौटाया!"
            ),
            usedWhereHi = "कैशिंग, यूज़र सेशन, सर्च इंडेक्स और इन्वेंटरी सिस्टम में।",
            commonMistakeHi = "पुराना Array फिक्स्ड साइज़ का होता है; बढ़ने वाली लिस्ट के लिए `ArrayList` चुनें।",
            presets = listOf(
                ExperimentPreset("Map Lookup", "{\"Apple\":120}", MixValueType.MAP, MixOperator.INDEX, "Apple", MixValueType.STRING),
                ExperimentPreset("List लंबाई", "[1,2,3,4,5]", MixValueType.LIST, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "jv_5", lang = LangId.JAVA, number = 5,
            titleHi = "OOP: Class & Objects", titleEn = "Object-Oriented Programming",
            animKind = AnimKind.CLASS_BLUEPRINT,
            summaryHi = "OOP कोड को असली दुनिया की चीज़ों (BankAccount, Car, User) की तरह संगठित करता है — Encapsulation, Inheritance और Polymorphism।",
            codeSnippet = "class Account {\n    int balance = 1000;\n    void deposit(int amt) { balance += amt; }\n}",
            visualStepsHi = listOf(
                "Account ब्लूप्रिंट तैयार हुआ।",
                "`new Account()` ने अलग मेमोरी वाला ऑब्जेक्ट बनाया।",
                "`deposit(500)` से balance 1500 हुआ।"
            ),
            usedWhereHi = "बैंकिंग, ई-कॉमर्स, ERP और बड़े टीम प्रोजेक्ट्स में।",
            commonMistakeHi = "बिना `new` बनाए किसी null ऑब्जेक्ट पर मेथड कॉल से `NullPointerException` आता है।",
            presets = listOf(
                ExperimentPreset("Null Crash!", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("Deposit जोड़", "1000", MixValueType.INT, MixOperator.PLUS, "500", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "jv_6", lang = LangId.JAVA, number = 6,
            titleHi = "Exception Handling शील्ड", titleEn = "Try / Catch / Finally",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "Java के `try / catch / finally` से सर्वर किसी एक गड़बड़ी पर कभी पूरा बंद नहीं होता।",
            codeSnippet = "try {\n    int r = 10 / 0;\n} catch (ArithmeticException e) {\n    System.out.println(\"0 से भाग मना है!\");\n}",
            visualStepsHi = listOf(
                "10 / 0 चलते ही ArithmeticException निकला।",
                "शील्ड ने क्रैश रोक लिया।",
                "यूज़र को साफ़ संदेश मिला!"
            ),
            usedWhereHi = "फ़ाइल I/O, नेटवर्क, SQL कनेक्शन और ट्रांजैक्शन रोलबैक में।",
            commonMistakeHi = "`throws` से आगे टालने के बजाय सही जगह पर हैंडल करें।",
            presets = listOf(
                ExperimentPreset("10 / 0 Exception", "10", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
                ExperimentPreset("Normal भाग", "10", MixValueType.INT, MixOperator.DIVIDE, "4", MixValueType.FLOAT)
            )
        ),
        ChapterPage(
            id = "jv_7", lang = LangId.JAVA, number = 7,
            titleHi = "Threads और Concurrency", titleEn = "Multithreading",
            animKind = AnimKind.ASYNC_STREAM,
            summaryHi = "Java के Threads और Executors एक साथ हज़ारों यूज़र रिक्वेस्ट को समानांतर (parallel) लेन में प्रोसेस करते हैं।",
            codeSnippet = "new Thread(() -> {\n    System.out.println(\"Background Work\");\n}).start();",
            visualStepsHi = listOf(
                "Main Thread अपना काम जारी रखता है।",
                "नया Worker Thread दूसरी लेन पर चलता है।",
                "दोनों काम एक साथ पूरे होते हैं।"
            ),
            usedWhereHi = "हाई-ट्रैफ़िक बैंक सर्वर, गेम सर्वर और लाइव चैट में।",
            commonMistakeHi = "दो थ्रेड एक ही वेरिएबल को बदलें तो `synchronized` या `AtomicInteger` ज़रूरी है।",
            presets = listOf(
                ExperimentPreset("Thread Status", "Worker ", MixValueType.STRING, MixOperator.PLUS, "1", MixValueType.INT),
                ExperimentPreset("Boolean AND", "true", MixValueType.BOOLEAN, MixOperator.AND, "true", MixValueType.BOOLEAN)
            )
        )
    )
}
