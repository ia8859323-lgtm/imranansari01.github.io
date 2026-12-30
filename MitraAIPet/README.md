# मित्र AI पेट (Mitra AI Pet) — v2.0.0 (`MitraAIPet-v2.0.apk`)

**ऑफ़लाइन हिंदी AI वॉइस पेट + इन-ऐप लोकल LLM डाउनलोडर & लोडर (`llama.cpp`)** — अब आप ऐप के अंदर से ही **`.gguf` स्मॉल LLM मॉडल डाउनलोड, लोड, अनलोड और डिलीट** कर सकते हैं (या फ़ोन स्टोरेज से कोई भी `.gguf` चुन सकते हैं)!

## डाउनलोड
- **[MitraAIPet-v2.0.apk](./MitraAIPet-v2.0.apk)** *(नया! `llama.cpp` ARM64 इंजन के साथ, `minSdk 26` / Android 8.0+, `targetSdk 35`)*
- **[MitraAIPet-v1.0.apk](./MitraAIPet-v1.0.apk)** *(पुराना अल्ट्रा-लाइट `57 KB` वर्ज़न — बिना `INTERNET` परमिशन के)*

## v2.0.0 में क्या नया है?
1. **इन-ऐप `.gguf` मॉडल डाउनलोडर (`📦 लोकल LLM` टैब):**
   - **SmolLM2 135M Instruct (`Q4_K_M`, 105 MB)** — सबसे हल्का व तेज़ (English-first)
   - **Gemma 3 270M IT (`Q4_K_M`, 253 MB)** — बेस्ट छोटा हिंदी/Multilingual मॉडल (Google open-source)
   - **Qwen2.5 0.5B Instruct (`Q2_K`, 415 MB)** — हल्का Qwen हिंदी चैट
   - **Qwen2.5 0.5B Instruct (`Q4_K_M`, 491 MB)** — सबसे स्मार्ट हिंदी/Hinglish दोस्ती
   - **कस्टम HTTPS `.gguf` लिंक डाउनलोडर** + लाइव प्रोग्रेस (%, MB, स्पीड, रद्द करें बटन)
   - **`📂 फ़ोन से .gguf फ़ाइल चुनें`** (Android SAF पिकर) + GGUF हेडर जाँच + फ्री स्टोरेज चेक!
2. **असली ऑन-डिवाइस `llama.cpp` इंफ़रेंस (`dev.ffmpegkit-maintained:llama-android:0.1.1`):**
   - CPU/NEON, `arm64-v8a`, 16 KB पेज-साइज रेडी (Android 15+)।
   - डाउनलोड के बाद **Airplane Mode** में भी 100% ऑफ़लाइन हिंदी जवाब + `tok/s` स्पीड!
   - `[happy]`, `[angry]`, `[laugh]`, `[love]`, `[pout]`, `[sad]`, `[shy]`, `[sleepy]` टैग्स से पेट का चेहरा, मूड मीटर और आवाज़ अपने-आप चलते हैं!
3. **डुअल ब्रेन + डुअल ऑडियो:**
   - मॉडल लोड न हो तो तुरंत **Mitra Lite JS** चलता है; मॉडल लोड हो तो **लोकल LLM** चलता है।
   - सुनने के लिए नेटिव Android `SpeechRecognizer` (`hi-IN`, लाइव वेवफ़ॉर्म), बोलने के लिए Android `TextToSpeech` + ऑटो **क्यूट रोबोट पेट आवाज़** बैकअप।

## रीबिल्ड
```bash
gradle assembleRelease --no-daemon
```
APK `app/build/outputs/apk/release/app-release.apk` पर बनता है।
