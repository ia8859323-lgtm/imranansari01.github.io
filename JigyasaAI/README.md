# जिज्ञासा AI (Jigyasa AI) — v1.0.0 (`JigyasaAI-v1.0.apk`)

**ऑफ़लाइन + ऑनलाइन हाइब्रिड सेल्फ-लर्निंग Android AI साथी** — बंडल्ड **44 MB ऑफ़लाइन हिंदी Vosk स्पीच मॉडल (`vosk-model-small-hi-0.22`)**, **आन्या (Female) & आर्यन (Male) रियल-टाइम एनिमेटेड अवतार**, **`onRangeStart` लाइव लिप-सिंक**, और **सख्त टर्न-टेकिंग लॉक (सुनना और टास्क कभी एक साथ नहीं)** के साथ।

## डाउनलोड
- **[JigyasaAI-v1.0.apk](./JigyasaAI-v1.0.apk)** (`50.7 MB`, `minSdk 26` / Android 8.0+, `targetSdk 35`, `arm64-v8a` + `armeabi-v7a`, APK Signature Scheme v2)

## मुख्य फ़ीचर्स
- **100% ऑफ़लाइन हिंदी सुनना (Vosk STT):** `assets/model-hi/` के रूप में APK में बंडल्ड — पहली बार खुलने पर कुछ सेकंड में डिवाइस पर तैयार होता है, फिर बिना इंटरनेट काम करता है। लाइव RMS वेवफ़ॉर्म और ऑटो-साइलेंस स्टॉप शामिल।
- **स्विचेबल सिस्टम वॉइस इंजन:** Hinglish / English के लिए सेटिंग्स में **Android सिस्टम / Google वॉइस (`SpeechRecognizer`)** चुन सकते हैं।
- **नेटिव ऑडियो आउटपुट + लाइव लिप-सिंक:** Android `TextToSpeech` (मेल/फीमेल आवाज़ चयन, लंबे उत्तरों के लिए sentence chunking, `AudioFocus`) + `AudioTrack` PCM टर्न-टेकिंग चाइम्स।
- **सख्त टर्न-टेकिंग FSM लॉक:** `सुनना → विराम (Gap) → टास्क/सोच (माइक लॉक) → बोलना व लिप-सिंक (माइक लॉक) → विराम` — Kotlin और JS दोनों स्तर पर लागू।
- **सेल्फ-लर्निंग व सुधार स्मृति:** हर उत्तर पर `👍 सही` / `👎 सुधारें`, टीच स्टूडियो (तथ्य, व्यवहार, कोडिंग, विज़ुअल इमेज), जिज्ञासा क्यू, **SAF `.json` Export/Import**, और लोकल LLM (`Ollama`/`LM Studio`) + निजी **Gemini API Key** डिस्टिलेशन कनेक्टर।

## रीबिल्ड नोट
`app/src/main/assets/model-hi/` (बड़ा 44 MB ऑफ़लाइन हिंदी मॉडल) गिट सोर्स से बाहर रखा गया है; डाउनलोड योग्य `JigyasaAI-v1.0.apk` में यह पहले से शामिल है। सोर्स से दोबारा बनाने के लिए [`vosk-model-small-hi-0.22`](https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip) अनज़िप करके `app/src/main/assets/model-hi/` में रखें और `gradle assembleRelease` चलाएँ।
