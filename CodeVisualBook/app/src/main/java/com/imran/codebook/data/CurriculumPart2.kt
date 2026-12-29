package com.imran.codebook.data

import com.imran.codebook.model.AnimKind
import com.imran.codebook.model.ChapterPage
import com.imran.codebook.model.ExperimentPreset
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixOperator
import com.imran.codebook.model.MixValueType

object CurriculumPart2 {

    val pages: List<ChapterPage> = listOf(
        // ================= C / C++ (7 Chapters) =================
        ChapterPage(
            id = "cpp_1", lang = LangId.CPP, number = 1,
            titleHi = "तेज़ वेरिएबल और ASCII Char", titleEn = "Types & ASCII Characters",
            animKind = AnimKind.DATA_TYPES,
            summaryHi = "C/C++ सीधे हार्डवेयर के पास चलता है। एक `char 'A'` असल में मेमोरी में नंबर `65` (ASCII) होता है — इसलिए `'A' + 1 = 'B'` बन जाता है!",
            codeSnippet = "int fps = 120;\nchar grade = 'A';\nchar next = grade + 1;  // 'B' (66)\nprintf(\"%c (%d)\", next, next);",
            visualStepsHi = listOf(
                "`char 'A'` असल में बाइनरी नंबर 65 की तरह रखा गया।",
                "`+ 1` जुड़ने पर वैल्यू 66 हो गई।",
                "ASCII टेबल में 66 अक्षर `'B'` दर्शाता है!"
            ),
            usedWhereHi = "गेम इंजन (Unreal), माइक्रोकंट्रोलर, ऑपरेटिंग सिस्टम और हाई-स्पीड AI में।",
            commonMistakeHi = "बिना वैल्यू दिए लोकल वेरिएबल पढ़ने पर कचरा (garbage) वैल्यू मिलती है!",
            presets = listOf(
                ExperimentPreset("ASCII जादू: 'A' + 1", "A", MixValueType.CHAR, MixOperator.PLUS, "1", MixValueType.INT),
                ExperimentPreset("Int भाग (5 / 2)", "5", MixValueType.INT, MixOperator.DIVIDE, "2", MixValueType.INT),
                ExperimentPreset("String + Int सावधानी", "Hi", MixValueType.STRING, MixOperator.PLUS, "2", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "cpp_2", lang = LangId.CPP, number = 2,
            titleHi = "Pointers और Memory Address", titleEn = "Pointers (* &)",
            animKind = AnimKind.MEMORY_POINTER,
            summaryHi = "पॉइंटर किसी वैल्यू की जगह उसका **घर का पता (RAM Address)** रखता है। इससे बड़ी फ़ाइल/टेक्चर कॉपी किए बिना तुरंत एक्सेस हो जाते हैं!",
            codeSnippet = "int hp = 100;\nint* ptr = &hp;   // hp का पता\n*ptr = 80;        // सीधे hp बदल गया!\n// hp अब 80 है!",
            visualStepsHi = listOf(
                "`hp = 100` एड्रेस `0x7FA4` पर बैठा।",
                "`ptr` ने तीर की तरह `0x7FA4` की तरफ़ इशारा किया।",
                "`*ptr = 80` ने सीधे वही बॉक्स 80 कर दिया!"
            ),
            usedWhereHi = "3D गेम ग्राफ़िक्स, वीडियो फ्रेम इंटरपोलेशन, ड्राइवर और सिस्टम प्रोग्रामिंग में।",
            commonMistakeHi = "`nullptr` को डी-रेफ़रेंस (`*ptr`) करने पर Segmentation Fault क्रैश होता है।",
            presets = listOf(
                ExperimentPreset("Null Pointer क्रैश!", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("Pointer Offset", "100", MixValueType.INT, MixOperator.PLUS, "4", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "cpp_3", lang = LangId.CPP, number = 3,
            titleHi = "Array और Buffer Overflow", titleEn = "Fixed Arrays & Bounds",
            animKind = AnimKind.COLLECTION_ARRAY,
            summaryHi = "C/C++ ऐरे को लगातार मेमोरी ब्लॉक में रखता है (बेहद तेज़!) — लेकिन वह सीमा नहीं जाँचता, बाहर लिखना बड़ा सुरक्षा ख़तरा है।",
            codeSnippet = "int arr[3] = {10, 20, 30};\nprintf(\"%d\", arr[1]); // 20 (OK)\n// arr[5] -> Buffer Overflow!",
            visualStepsHi = listOf(
                "लगातार 3 बॉक्स 10, 20, 30 आवंटित हुए।",
                "`arr[1]` ने ठीक 20 निकाला।",
                "`arr[5]` सीमा से बाहर ख़तरनाक मेमोरी में घुस गया!"
            ),
            usedWhereHi = "तेज़ इमेज बफ़र, ऑडियो DSP, गेम फ़िज़िक्स में।",
            commonMistakeHi = "सुरक्षित ऐरे के लिए आधुनिक C++ में `std::vector` और `.at()` इस्तेमाल करें।",
            presets = listOf(
                ExperimentPreset("Safe Index [1]", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "1", MixValueType.INT),
                ExperimentPreset("Buffer Overflow!", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "5", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "cpp_4", lang = LangId.CPP, number = 4,
            titleHi = "If / Else और बिटवाइज़ स्पीड", titleEn = "Branching & Logic",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "C++ में कंडीशन सीधे CPU रजिस्टर स्तर पर चलती है — `0` हमेशा false और कोई भी नॉन-ज़ीरो नंबर true माना जाता है।",
            codeSnippet = "int ping = 24;\nif (ping < 40) {\n    cout << \"Great Ping!\";\n} else {\n    cout << \"High Ping\";\n}",
            visualStepsHi = listOf(
                "ping = 24 गेट में गया।",
                "CPU ने 24 < 40 तुरंत जाँचा।",
                "हरा रास्ता रोशन: \"Great Ping!\"।"
            ),
            usedWhereHi = "BGMI/PUBG नेटवर्क इंजन, सेंसर थ्रेशहोल्ड और रोबोटिक्स में।",
            commonMistakeHi = "`if (x = 5)` गलती से असाइन कर देता है — हमेशा `==` लगाएँ।",
            presets = listOf(
                ExperimentPreset("40 > 24?", "40", MixValueType.INT, MixOperator.GT, "24", MixValueType.INT),
                ExperimentPreset("AND लॉजिक", "true", MixValueType.BOOLEAN, MixOperator.AND, "false", MixValueType.BOOLEAN)
            )
        ),
        ChapterPage(
            id = "cpp_5", lang = LangId.CPP, number = 5,
            titleHi = "फ़ास्ट For लूप पहिया", titleEn = "High-Speed Loops",
            animKind = AnimKind.LOOP_WHEEL,
            summaryHi = "C++ के लूप एक सेकंड में करोड़ों पिक्सेल प्रोसेस कर सकते हैं — इसी वजह से फ़्रेम जेनरेशन और 3D रेंडरिंग इसमें लिखे जाते हैं।",
            codeSnippet = "for (int i = 0; i < 4; i++) {\n    frame += i * 2;\n}",
            visualStepsHi = listOf(
                "i=0 पर frame अपडेट हुआ।",
                "i=1 पर +2 जुड़ा।",
                "i=2 पर +4 जुड़ा।",
                "i=3 पर +6 जुड़कर पूरा हुआ!"
            ),
            usedWhereHi = "वीडियो एनकोडर, Vulkan शेडर, AI Inference और गेम लूप में।",
            commonMistakeHi = "लूप के अंदर अनावश्यक मेमोरी `new` करने से memory leak होता है।",
            presets = listOf(
                ExperimentPreset("गुणा तेज़", "120", MixValueType.INT, MixOperator.MULTIPLY, "2", MixValueType.INT),
                ExperimentPreset("Modulo Wrap", "365", MixValueType.INT, MixOperator.MODULO, "120", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "cpp_6", lang = LangId.CPP, number = 6,
            titleHi = "Class & Memory Blueprint", titleEn = "C++ Classes & RAII",
            animKind = AnimKind.CLASS_BLUEPRINT,
            summaryHi = "C++ क्लास डेटा और फ़ंक्शन को साथ बांधती है और Destructor अपने-आप मेमोरी साफ़ कर देता है (RAII)।",
            codeSnippet = "class Player {\npublic:\n    int hp = 100;\n    void heal(int n) { hp += n; }\n};",
            visualStepsHi = listOf(
                "Player ब्लूप्रिंट तैयार हुआ।",
                "दो अलग खिलाड़ी ऑब्जेक्ट बने।",
                "`heal(25)` ने सिर्फ़ उसी खिलाड़ी की HP बढ़ाई।"
            ),
            usedWhereHi = "गेम कैरेक्टर, ब्राउज़र इंजन (Chrome V8) और एम्बेडेड सिस्टम में।",
            commonMistakeHi = "मैन्युअल `new` किया तो `delete` करना न भूलें — बेहतर है `std::unique_ptr`।",
            presets = listOf(
                ExperimentPreset("HP Heal", "75", MixValueType.INT, MixOperator.PLUS, "25", MixValueType.INT),
                ExperimentPreset("Zero Division", "100", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "cpp_7", lang = LangId.CPP, number = 7,
            titleHi = "Try / Catch सुरक्षा", titleEn = "Exceptions & Safety",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "C++ में एरर पकड़कर सिस्टम क्रैश से बचा जा सकता है — पर असली गेम कोड में पहले से bounds चेक करना सबसे तेज़ रहता है।",
            codeSnippet = "try {\n    throw std::runtime_error(\"Low RAM\");\n} catch (const std::exception& e) {\n    cout << e.what();\n}",
            visualStepsHi = listOf(
                "`throw` से चेतावनी सिग्नल निकला।",
                "`catch` शील्ड ने क्रैश को थामा।",
                "साफ़ एरर लॉग प्रिंट हुआ।"
            ),
            usedWhereHi = "डिवाइस ड्राइवर, रोबोटिक्स सुरक्षा और सर्वर बैकएंड में।",
            commonMistakeHi = "हमेशा `const &` (reference) से exception पकड़ें ताकि एक्स्ट्रा कॉपी न बने।",
            presets = listOf(
                ExperimentPreset("Zero Division", "50", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
                ExperimentPreset("ASCII 'Z' - 1", "Z", MixValueType.CHAR, MixOperator.MINUS, "1", MixValueType.INT)
            )
        ),

        // ================= HTML & CSS (7 Chapters) =================
        ChapterPage(
            id = "web_1", lang = LangId.WEB, number = 1,
            titleHi = "HTML टैग्स (वेब का ढाँचा)", titleEn = "HTML Elements & DOM",
            animKind = AnimKind.WEB_LAYOUT,
            summaryHi = "HTML पेड़ (DOM Tree) की तरह हर चीज़ को डिब्बों (`div`, `h1`, `p`, `button`) में सजाता है। खुला टैग `<div>` हमेशा `</div>` से बंद होता है।",
            codeSnippet = "<div class=\"card\">\n  <h1>नमस्ते इमरान!</h1>\n  <p>यह लाइव वेब कार्ड है।</p>\n  <button>शुरू करें</button>\n</div>",
            visualStepsHi = listOf(
                "बाहरी `.card` कंटेनर बना।",
                "अंदर `h1` हेडिंग ब्लॉक सेट हुआ।",
                "`p` पैराग्राफ़ नीचे आया।",
                "`button` इंटरएक्टिव एलिमेंट जुड़ा।"
            ),
            usedWhereHi = "हर वेबसाइट, ब्लॉग, पोर्टफोलियो और एडमिन डैशबोर्ड में।",
            commonMistakeHi = "टैग बंद करना भूलने से पूरा पेज लेआउट बिगड़ जाता है।",
            presets = listOf(
                ExperimentPreset("Tag जोड़ें", "<h1>", MixValueType.STRING, MixOperator.PLUS, "Hello</h1>", MixValueType.STRING),
                ExperimentPreset("String लंबाई", "CodeVisual", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "web_2", lang = LangId.WEB, number = 2,
            titleHi = "CSS Box Model", titleEn = "Margin, Border, Padding",
            animKind = AnimKind.WEB_LAYOUT,
            summaryHi = "हर HTML एलिमेंट एक बॉक्स है जिसकी 4 परतें हैं: **Content → Padding → Border → Margin**। इससे पेज की दूरी परफ़ेक्ट बनती है।",
            codeSnippet = ".box {\n  padding: 16px;\n  border: 2px solid #22d3ee;\n  margin: 12px;\n  border-radius: 14px;\n}",
            visualStepsHi = listOf(
                "Content बीच में रहा।",
                "Padding ने अंदर की ख़ाली जगह बढ़ाई।",
                "Border ने चमकता किनारा खींचा।",
                "Margin ने बाहर दूसरे बॉक्स से दूरी बनाई।"
            ),
            usedWhereHi = "कार्ड डिज़ाइन, बटन, फ़ॉर्म और मोबाइल रिस्पॉन्सिव पेज में।",
            commonMistakeHi = "`box-sizing: border-box;` न लगाने से padding से बॉक्स की चौड़ाई अनचाहे बढ़ जाती है।",
            presets = listOf(
                ExperimentPreset("कुल चौड़ाई", "200", MixValueType.INT, MixOperator.PLUS, "32", MixValueType.INT),
                ExperimentPreset("Margin जोड़", "12", MixValueType.INT, MixOperator.MULTIPLY, "2", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "web_3", lang = LangId.WEB, number = 3,
            titleHi = "CSS Flexbox अलाइनमेंट", titleEn = "Flexbox Layout",
            animKind = AnimKind.WEB_LAYOUT,
            summaryHi = "`display: flex` से किसी भी बॉक्स को एक लाइन में बराबर बाँटना या ठीक बीचों-बीच लाना (`justify-content: center`) एक लाइन का काम है!",
            codeSnippet = ".row {\n  display: flex;\n  justify-content: space-between;\n  align-items: center;\n  gap: 12px;\n}",
            visualStepsHi = listOf(
                "सभी चाइल्ड बॉक्स एक रो में सज गए।",
                "`justify-content` ने स्पेसिंग बराबर की।",
                "`align-items: center` ने ऊँचाई से केंद्र में लाया।"
            ),
            usedWhereHi = "नेविगेशन बार, कार्ड ग्रिड, टूलबार और चैट UI में।",
            commonMistakeHi = "`flex-wrap: wrap;` न देने से मोबाइल स्क्रीन पर बॉक्स बाहर निकल सकते हैं।",
            presets = listOf(
                ExperimentPreset("Flex Class जोड़", "flex-", MixValueType.STRING, MixOperator.PLUS, "center", MixValueType.STRING),
                ExperimentPreset("Gap + Padding", "12", MixValueType.INT, MixOperator.PLUS, "16", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "web_4", lang = LangId.WEB, number = 4,
            titleHi = "CSS Grid (2D डैशबोर्ड)", titleEn = "CSS Grid",
            animKind = AnimKind.COLLECTION_ARRAY,
            summaryHi = "जहाँ Flexbox 1 लाइन सँभालता है, वहीं CSS Grid एक साथ रो और कॉलम दोनों का 2D डैशबोर्ड बनाता है।",
            codeSnippet = ".grid {\n  display: grid;\n  grid-template-columns: repeat(3, 1fr);\n  gap: 12px;\n}",
            visualStepsHi = listOf(
                "ग्रिड ने 3 बराबर कॉलम बनाए।",
                "कार्ड बारी-बारी सेल 0, 1, 2 में बैठे।",
                "बाक़ी कार्ड अपने-आप अगली रो में पहुँचे।"
            ),
            usedWhereHi = "गैलरी, YouTube होम फ़ीड, ऑनलाइन शॉप और डैशबोर्ड में।",
            commonMistakeHi = "मोबाइल के लिए `auto-fit, minmax(220px, 1fr)` यूज़ करें।",
            presets = listOf(
                ExperimentPreset("3×4 सेल गिनती", "3", MixValueType.INT, MixOperator.MULTIPLY, "4", MixValueType.INT),
                ExperimentPreset("Row चेक", "12", MixValueType.INT, MixOperator.DIVIDE, "3", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "web_5", lang = LangId.WEB, number = 5,
            titleHi = "CSS Variables & Themes", titleEn = "Custom Properties",
            animKind = AnimKind.VARIABLE_BOX,
            summaryHi = "`:root { --accent: #22d3ee; }` में रंग सेव करें — एक जगह बदलो और पूरी वेबसाइट का थीम रंग तुरंत बदल जाएगा!",
            codeSnippet = ":root {\n  --bg: #060b16;\n  --accent: #22d3ee;\n}\n.btn { background: var(--accent); }",
            visualStepsHi = listOf(
                "`:root` में `--accent` रंग स्टोर हुआ।",
                "बटन और बॉर्डर दोनों उसी बॉक्स से जुड़े।",
                "रंग बदलते ही पूरा पेज अपडेट!"
            ),
            usedWhereHi = "Dark/Light मोड, ब्रांड थीम और डिज़ाइन सिस्टम में।",
            commonMistakeHi = "वेरिएबल नाम के आगे दो डैश `--` लगाना ज़रूरी है।",
            presets = listOf(
                ExperimentPreset("Color Hex जोड़", "#", MixValueType.STRING, MixOperator.PLUS, "22D3EE", MixValueType.STRING),
                ExperimentPreset("Hex लंबाई", "#22D3EE", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "web_6", lang = LangId.WEB, number = 6,
            titleHi = "CSS Animation & Transitions", titleEn = "Smooth UI Motion",
            animKind = AnimKind.ASYNC_STREAM,
            summaryHi = "`transition` और `@keyframes` से बटन, कार्ड और लोडर बिना भारी JavaScript के 60/120 FPS पर स्मूथली एनिमेट होते हैं।",
            codeSnippet = ".btn:hover {\n  transform: scale(1.06);\n  transition: transform 0.2s ease;\n}",
            visualStepsHi = listOf(
                "सामान्य स्थिति `scale(1.0)`।",
                "टच/होवर होने पर ट्रांज़िशन शुरू।",
                "200ms में मक्खन जैसा `scale(1.06)`!"
            ),
            usedWhereHi = "आधुनिक लैंडिंग पेज, बटन फ़ीडबैक, मोडल और कार्ड इफ़ेक्ट्स में।",
            commonMistakeHi = "`width/height` एनिमेट करने के बजाय `transform` और `opacity` करें (GPU फ़ास्ट!)।",
            presets = listOf(
                ExperimentPreset("Duration (ms)", "200", MixValueType.INT, MixOperator.MULTIPLY, "2", MixValueType.INT),
                ExperimentPreset("FPS Interval", "1000", MixValueType.INT, MixOperator.DIVIDE, "120", MixValueType.FLOAT)
            )
        ),
        ChapterPage(
            id = "web_7", lang = LangId.WEB, number = 7,
            titleHi = "Responsive Media Query", titleEn = "Mobile First Design",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "`@media (max-width: 768px)` फोन की स्क्रीन पहचानकर लेआउट को लैपटॉप से मोबाइल फ़्रेंडली बना देता है।",
            codeSnippet = "@media (max-width: 768px) {\n  .grid { grid-template-columns: 1fr; }\n}",
            visualStepsHi = listOf(
                "स्क्रीन चौड़ाई गेट पर जाँची गई।",
                "768px से कम मिलने पर मोबाइल CSS लागू हुआ।",
                "कॉलम 1 लाइन में साफ़ सेट हो गए!"
            ),
            usedWhereHi = "हर वेबसाइट को OnePlus फोन और लैपटॉप दोनों पर परफ़ेक्ट दिखाने में।",
            commonMistakeHi = "`<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">` लगाना न भूलें।",
            presets = listOf(
                ExperimentPreset("Width < 768?", "768", MixValueType.INT, MixOperator.GT, "412", MixValueType.INT),
                ExperimentPreset("Pixel Check", "1080", MixValueType.INT, MixOperator.MODULO, "3", MixValueType.INT)
            )
        ),

        // ================= SQL (7 Chapters) =================
        ChapterPage(
            id = "sql_1", lang = LangId.SQL, number = 1,
            titleHi = "SELECT और FROM (टेबल से डेटा)", titleEn = "SELECT Queries",
            animKind = AnimKind.SQL_TABLE,
            summaryHi = "SQL एक साफ़ सवाल पूछने की भाषा है। `SELECT नाम FROM टेबल` बोलो और डेटाबेस करोड़ों पंक्तियों से वही कॉलम तुरंत ला देता है।",
            codeSnippet = "SELECT name, coins\nFROM users\nWHERE coins >= 500\nORDER BY coins DESC;",
            visualStepsHi = listOf(
                "`users` टेबल लोड हुई।",
                "`WHERE coins >= 500` ने मैच होने वाली रो रोशन कीं।",
                "`ORDER BY DESC` ने सबसे ज़्यादा कॉइन ऊपर रखे।",
                "सिर्फ़ `name` और `coins` लौटाए गए!"
            ),
            usedWhereHi = "बैंक स्टेटमेंट, यूज़र डैशबोर्ड, ऐप लॉगिन, ऑर्डर रिपोर्ट में।",
            commonMistakeHi = "बड़ी टेबल पर `SELECT *` की जगह सिर्फ़ ज़रूरी कॉलम चुनें ताकि स्पीड तेज़ रहे।",
            presets = listOf(
                ExperimentPreset("coins > 500 चेक", "750", MixValueType.INT, MixOperator.GT, "500", MixValueType.INT),
                ExperimentPreset("String Match", "Imran", MixValueType.STRING, MixOperator.EQ, "Imran", MixValueType.STRING)
            )
        ),
        ChapterPage(
            id = "sql_2", lang = LangId.SQL, number = 2,
            titleHi = "WHERE फ़िल्टर गेट", titleEn = "Filtering with WHERE",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "`WHERE` हर पंक्ति (row) को शर्त से गुज़ारता है — `AND`, `OR`, `IN`, `LIKE` से बेहद सटीक खोज होती है।",
            codeSnippet = "SELECT * FROM users\nWHERE city = 'Mumbai'\n  AND is_active = TRUE;",
            visualStepsHi = listOf(
                "हर यूज़र पंक्ति फ़िल्टर गेट पर आई।",
                "city='Mumbai' और active=TRUE दोनों चेक हुए।",
                "सिर्फ़ पास हुई पंक्तियाँ रिज़ल्ट में पहुँचीं।"
            ),
            usedWhereHi = "एडमिन पैनल सर्च, फ़्रॉड डिटेक्शन, ई-कॉमर्स फ़िल्टर में।",
            commonMistakeHi = "`UPDATE` या `DELETE` में `WHERE` भूलने से पूरी टेबल बदल/मिट सकती है!",
            presets = listOf(
                ExperimentPreset("AND फ़िल्टर", "true", MixValueType.BOOLEAN, MixOperator.AND, "true", MixValueType.BOOLEAN),
                ExperimentPreset("NULL जाँच सावधानी", "null", MixValueType.NULL, MixOperator.EQ, "null", MixValueType.NULL)
            )
        ),
        ChapterPage(
            id = "sql_3", lang = LangId.SQL, number = 3,
            titleHi = "INSERT, UPDATE, DELETE", titleEn = "Modifying Data (CRUD)",
            animKind = AnimKind.SQL_TABLE,
            summaryHi = "नया रिकॉर्ड जोड़ना (`INSERT`), बदलना (`UPDATE`) और हटाना (`DELETE`) हर ऐप के पीछे की मुख्य CRUD ताक़त है।",
            codeSnippet = "INSERT INTO users (name, coins)\nVALUES ('Imran', 1000);\n\nUPDATE users SET coins = 1200\nWHERE name = 'Imran';",
            visualStepsHi = listOf(
                "`INSERT` ने नई पंक्ति टेबल के नीचे जोड़ी।",
                "`WHERE` ने `'Imran'` वाली पंक्ति लॉक की।",
                "`UPDATE` ने 1000 को बदलकर 1200 किया।"
            ),
            usedWhereHi = "साइनअप, वॉलेट बैलेंस अपडेट, ऑर्डर कैंसल करने में।",
            commonMistakeHi = "टेबल में यूज़र इनपुट सीधे न जोड़ें (SQL Injection खतरा) — Parameterized Query लगाएँ।",
            presets = listOf(
                ExperimentPreset("Balance Update", "1000", MixValueType.INT, MixOperator.PLUS, "200", MixValueType.INT),
                ExperimentPreset("Negative Check", "100", MixValueType.INT, MixOperator.MINUS, "50", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "sql_4", lang = LangId.SQL, number = 4,
            titleHi = "JOIN (दो टेबल जोड़ना)", titleEn = "INNER / LEFT JOIN",
            animKind = AnimKind.DICT_MAP,
            summaryHi = "`JOIN` दो अलग टेबलों (`users` और `orders`) को कॉमन ID (`user_id`) से जोड़कर एक पूरा रिकॉर्ड बनाता है।",
            codeSnippet = "SELECT u.name, o.amount\nFROM users u\nINNER JOIN orders o\n  ON u.id = o.user_id;",
            visualStepsHi = listOf(
                "`users.id` चाबी ने `orders.user_id` खोजा।",
                "मिलते ही दोनों पंक्तियाँ तीर से जुड़ गईं।",
                "नाम और अमाउंट एक साथ आउटपुट में आए!"
            ),
            usedWhereHi = "यूज़र की पूरी ट्रांजैक्शन हिस्ट्री, इनवॉइस और एनालिटिक्स में।",
            commonMistakeHi = "`ON` शर्त न देने पर करोड़ों डुप्लीकेट रो (Cross Join) बन जाती हैं।",
            presets = listOf(
                ExperimentPreset("ID Match चेक", "42", MixValueType.INT, MixOperator.EQ, "42", MixValueType.INT),
                ExperimentPreset("Missing Key", "null", MixValueType.NULL, MixOperator.EQ, "42", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "sql_5", lang = LangId.SQL, number = 5,
            titleHi = "GROUP BY और SUM / COUNT", titleEn = "Aggregation",
            animKind = AnimKind.OPERATOR_PIPE,
            summaryHi = "`SUM`, `AVG`, `COUNT` और `GROUP BY` हज़ारों ट्रांजैक्शन को तुरंत कुल बिक्री या यूज़र गिनती में बदल देते हैं।",
            codeSnippet = "SELECT status, COUNT(*), SUM(amount)\nFROM transactions\nGROUP BY status;",
            visualStepsHi = listOf(
                "सभी 'paid' ट्रांजैक्शन एक ग्रुप में आए।",
                "SUM पाइप ने उनका अमाउंट जोड़ा।",
                "COUNT ने कुल संख्या निकाली।"
            ),
            usedWhereHi = "मासिक कमाई रिपोर्ट, डैशबोर्ड कार्ड और GST सारांश में।",
            commonMistakeHi = "ग्रुप की शर्त के लिए `WHERE` नहीं बल्कि `HAVING` इस्तेमाल होता है।",
            presets = listOf(
                ExperimentPreset("SUM कुल बिक्री", "2500", MixValueType.INT, MixOperator.PLUS, "1800", MixValueType.INT),
                ExperimentPreset("AVG औसत", "4300", MixValueType.INT, MixOperator.DIVIDE, "2", MixValueType.FLOAT)
            )
        ),
        ChapterPage(
            id = "sql_6", lang = LangId.SQL, number = 6,
            titleHi = "INDEX (सुपर-फ़ास्ट खोज)", titleEn = "Database Indexes",
            animKind = AnimKind.MEMORY_POINTER,
            summaryHi = "जैसे किताब के पीछे इंडेक्स से पन्ना तुरंत मिलता है, वैसे ही SQL `INDEX` लाखों रिकॉर्ड में खोज को 100× तेज़ कर देता है।",
            codeSnippet = "CREATE INDEX idx_users_email\nON users(email);",
            visualStepsHi = listOf(
                "बिना इंडेक्स: हर पंक्ति 1-1 करके स्कैन होती है।",
                "इंडेक्स के साथ: पॉइंटर सीधा सही पंक्ति पर कूदता है!",
                "रिज़ल्ट सेकंड की जगह मिलीसेकंड में मिला।"
            ),
            usedWhereHi = "लॉगिन ईमेल खोज, फ़ोन नंबर लुकअप और ऑर्डर ID ट्रैकिंग में।",
            commonMistakeHi = "हर कॉलम पर इंडेक्स न लगाएँ — वरना नया डेटा `INSERT` थोड़ा धीमा हो जाता है।",
            presets = listOf(
                ExperimentPreset("Lookup Index", "[user1,user2,user3]", MixValueType.LIST, MixOperator.INDEX, "1", MixValueType.INT),
                ExperimentPreset("Email Length", "imran@mail.com", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "sql_7", lang = LangId.SQL, number = 7,
            titleHi = "Transactions (बैंक जैसी सुरक्षा)", titleEn = "BEGIN / COMMIT / ROLLBACK",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "बैंक में एक खाते से पैसा कटे और दूसरे में न पहुँचे तो बड़ा नुकसान! `TRANSACTION` गारंटी देता है कि या तो पूरा काम होगा, वरना सब वापस (`ROLLBACK`)।",
            codeSnippet = "BEGIN;\nUPDATE wallet SET bal = bal - 500 WHERE id = 1;\nUPDATE wallet SET bal = bal + 500 WHERE id = 2;\nCOMMIT; -- गड़बड़ी पर ROLLBACK;",
            visualStepsHi = listOf(
                "दोनों अपडेट एक सुरक्षा शील्ड के अंदर चले।",
                "अगर बीच में बिजली/एरर आए → ROLLBACK सब पुराना कर देता है।",
                "सब सही होने पर `COMMIT` स्थायी सेव करता है।"
            ),
            usedWhereHi = "UPI ट्रांसफ़र, कॉइन खरीद/बिक्री और टिकट बुकिंग में।",
            commonMistakeHi = "पैसे से जुड़े दो अपडेट कभी बिना Transaction के अलग-अलग न चलाएँ।",
            presets = listOf(
                ExperimentPreset("Debit शेष", "1000", MixValueType.INT, MixOperator.MINUS, "500", MixValueType.INT),
                ExperimentPreset("Zero Division सुरक्षा", "500", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT)
            )
        ),

        // ================= DART / FLUTTER (7 Chapters) =================
        ChapterPage(
            id = "dart_1", lang = LangId.DART, number = 1,
            titleHi = "final, const और Null Safety", titleEn = "Variables & Safety",
            animKind = AnimKind.VARIABLE_BOX,
            summaryHi = "Dart से बने Flutter ऐप्स एक ही कोड से Android और iOS दोनों पर 120 FPS चलते हैं। `final` और `const` UI को सुपर-फ़ास्ट रखते हैं।",
            codeSnippet = "const String app = \"Flutter Lab\";\nfinal int score = 95;\nString? note; // nullable\nprint(note ?? \"No note\");",
            visualStepsHi = listOf(
                "`const app` कंपाइल टाइम पर लॉक हुआ।",
                "`final score` एक बार 95 से सेट हुआ।",
                "`note ?? \"No note\"` ने null सुरक्षित किया।"
            ),
            usedWhereHi = "क्रॉस-प्लेटफ़ॉर्म स्टार्टअप ऐप्स, फ़िनटेक और डिलीवरी ऐप्स में।",
            commonMistakeHi = "जहाँ हो सके विजेट के आगे `const` लगाएँ ताकि बेवजह री-बिल्ड न हो।",
            presets = listOf(
                ExperimentPreset("Null Check एरर", "null", MixValueType.NULL, MixOperator.METHOD_LEN, "", MixValueType.STRING),
                ExperimentPreset("String + String", "Flutter ", MixValueType.STRING, MixOperator.PLUS, "UI", MixValueType.STRING)
            )
        ),
        ChapterPage(
            id = "dart_2", lang = LangId.DART, number = 2,
            titleHi = "Widget Tree ब्लूप्रिंट", titleEn = "Widgets (Stateless/Stateful)",
            animKind = AnimKind.WEB_LAYOUT,
            summaryHi = "Flutter में हर चीज़ एक **Widget** है — Text, Row, Column, Button सब पेड़ की तरह एक-दूसरे के अंदर सजते हैं।",
            codeSnippet = "Column(\n  children: [\n    Text(\"नमस्ते!\"),\n    ElevatedButton(onPressed: () {}, child: Text(\"दबाएँ\")),\n  ],\n)",
            visualStepsHi = listOf(
                "Column कंटेनर ऊपर से नीचे सजाता है।",
                "पहला चाइल्ड Text ऊपर बैठा।",
                "दूसरा चाइल्ड ElevatedButton नीचे जुड़ा।"
            ),
            usedWhereHi = "सभी Flutter मोबाइल, वेब और डेस्कटॉप स्क्रीन में।",
            commonMistakeHi = "स्क्रीन छोटी होने पर Column को `SingleChildScrollView` में रखें वरना Overflow पट्टी आती है।",
            presets = listOf(
                ExperimentPreset("String लंबाई", "Flutter Widget", MixValueType.STRING, MixOperator.METHOD_LEN, "", MixValueType.INT),
                ExperimentPreset("Padding कुल", "16", MixValueType.INT, MixOperator.MULTIPLY, "2", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "dart_3", lang = LangId.DART, number = 3,
            titleHi = "List, Map और Spread (...)", titleEn = "Collections in Dart",
            animKind = AnimKind.COLLECTION_ARRAY,
            summaryHi = "Dart में `...` (spread operator) से दो लिस्टों को एक लाइन में जोड़ सकते हैं और `if/for` सीधे लिस्ट के अंदर चल जाता है!",
            codeSnippet = "final a = [1, 2];\nfinal b = [...a, 3, 4];\nprint(b); // [1, 2, 3, 4]",
            visualStepsHi = listOf(
                "लिस्ट `a` के बॉक्स `[1, 2]` खुलकर निकले।",
                "उनके आगे `3` और `4` जुड़ गए।",
                "नई लिस्ट `[1, 2, 3, 4]` तैयार!"
            ),
            usedWhereHi = "डायनामिक मेनू, फ़ीड और फ़िल्टर किए गए विजेट्स बनाने में।",
            commonMistakeHi = "बड़ी लिस्ट के लिए हमेशा `ListView.builder` यूज़ करें।",
            presets = listOf(
                ExperimentPreset("List + List", "[1,2]", MixValueType.LIST, MixOperator.PLUS, "[3,4]", MixValueType.LIST),
                ExperimentPreset("Index पढ़ें", "[10,20,30]", MixValueType.LIST, MixOperator.INDEX, "2", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "dart_4", lang = LangId.DART, number = 4,
            titleHi = "If / Switch फ़ैसला गेट", titleEn = "Conditions",
            animKind = AnimKind.IF_ELSE_GATE,
            summaryHi = "Dart 3 में पैटर्न मैचिंग `switch` के साथ आप साफ़, सुरक्षित और बिना किसी छूटे केस के कोड लिखते हैं।",
            codeSnippet = "String status = isPaid ? \"Success\" : \"Pending\";",
            visualStepsHi = listOf(
                "`isPaid` सिग्नल चेक हुआ।",
                "सही होने पर \"Success\" रास्ता चला।",
                "गलत होने पर \"Pending\"।"
            ),
            usedWhereHi = "पेमेंट बैज, थीम स्विच और ऑर्डर ट्रैकिंग में।",
            commonMistakeHi = "असमान टाइप की तुलना करने से बचें।",
            presets = listOf(
                ExperimentPreset("Comparison", "100", MixValueType.INT, MixOperator.GT, "50", MixValueType.INT),
                ExperimentPreset("OR चेक", "false", MixValueType.BOOLEAN, MixOperator.OR, "true", MixValueType.BOOLEAN)
            )
        ),
        ChapterPage(
            id = "dart_5", lang = LangId.DART, number = 5,
            titleHi = "Future & Async/Await लेन", titleEn = "Async Programming",
            animKind = AnimKind.ASYNC_STREAM,
            summaryHi = "`Future` आने वाले रिज़ल्ट का वादा है। `await` लगाकर आप UI फ़्रीज़ किए बिना डेटा लोड कर सकते हैं।",
            codeSnippet = "Future<String> fetchName() async {\n  await Future.delayed(Duration(seconds: 1));\n  return \"Imran\";\n}",
            visualStepsHi = listOf(
                "UI एनिमेशन लेन लगातार चलती रही।",
                "Future लेन में 1 सेकंड का टास्क पूरा हुआ।",
                "\"Imran\" मुख्य लेन में सुरक्षित लौटा।"
            ),
            usedWhereHi = "Firebase Auth, Firestore स्ट्रीम और REST API कॉल में।",
            commonMistakeHi = "`await` के बाद `context` यूज़ करने से पहले `if (mounted)` चेक करें।",
            presets = listOf(
                ExperimentPreset("Delay ms जोड़", "500", MixValueType.INT, MixOperator.PLUS, "500", MixValueType.INT),
                ExperimentPreset("String + Int", "Delay: ", MixValueType.STRING, MixOperator.PLUS, "1000", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "dart_6", lang = LangId.DART, number = 6,
            titleHi = "Class & Named Parameters", titleEn = "OOP & Constructors",
            animKind = AnimKind.CLASS_BLUEPRINT,
            summaryHi = "Dart के `{required this.name}` named parameters कोड को बेहद पढ़ने योग्य बनाते हैं — Flutter इसी की बदौलत इतना आसान लगता है।",
            codeSnippet = "class CoinCard {\n  final String title;\n  final double price;\n  CoinCard({required this.title, required this.price});\n}",
            visualStepsHi = listOf(
                "CoinCard ब्लूप्रिंट तैयार हुआ।",
                "नाम से पैरामीटर भरकर नया कार्ड बना।",
                "हर कार्ड स्वतंत्र डेटा के साथ स्क्रीन पर दिखा।"
            ),
            usedWhereHi = "कस्टम Flutter विजेट, API मॉडल और गेम ऑब्जेक्ट में।",
            commonMistakeHi = "`required` छोड़ने पर नल एरर से बचने के लिए डिफ़ॉल्ट वैल्यू दें।",
            presets = listOf(
                ExperimentPreset("Price + Fee", "99.5", MixValueType.FLOAT, MixOperator.PLUS, "2.5", MixValueType.FLOAT),
                ExperimentPreset("Multiply Qty", "50", MixValueType.INT, MixOperator.MULTIPLY, "3", MixValueType.INT)
            )
        ),
        ChapterPage(
            id = "dart_7", lang = LangId.DART, number = 7,
            titleHi = "Try / Catch एरर शील्ड", titleEn = "Error Handling",
            animKind = AnimKind.ERROR_SHIELD,
            summaryHi = "`try { ... } on FormatException catch (e) { ... }` से आप अलग-अलग तरह के एरर के लिए अलग जवाब दे सकते हैं।",
            codeSnippet = "try {\n  final n = int.parse(\"abc\");\n} on FormatException {\n  print(\"सही नंबर लिखें!\");\n}",
            visualStepsHi = listOf(
                "`int.parse(\"abc\")` से FormatException निकला।",
                "शील्ड ने ठीक उसी प्रकार के एरर को पकड़ा।",
                "ऐप क्रैश की जगह यूज़र को सही संदेश दिखा।"
            ),
            usedWhereHi = "फ़ॉर्म इनपुट, API JSON डिकोडिंग और ऑफ़लाइन स्टोरेज में।",
            commonMistakeHi = "`int.tryParse()` इस्तेमाल करें तो अक्सर `try/catch` की भी ज़रूरत नहीं पड़ती।",
            presets = listOf(
                ExperimentPreset("Divide by 0", "20", MixValueType.INT, MixOperator.DIVIDE, "0", MixValueType.INT),
                ExperimentPreset("Safe Modulo", "20", MixValueType.INT, MixOperator.MODULO, "6", MixValueType.INT)
            )
        )
    )
}
