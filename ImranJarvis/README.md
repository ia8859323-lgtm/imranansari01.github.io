# Imran Jarvis AI (`ImranJarvis-v1.0.apk`)

आपका खुद का **Jarvis-स्टाइल हिंदी / Hinglish / English वॉइस मोबाइल कंट्रोलर** (OnePlus 11 और सभी Android 8.0+ फ़ोन के लिए)।

## मुख्य फ़ीचर
1. **Arc-Reactor Voice Orb (`Jarvis` टैब):** बोलकर या लिखकर आदेश दें (`SpeechRecognizer` + `TextToSpeech` `hi-IN`/`en-IN`)।
2. **पूरा Offline मोबाइल कंट्रोल (बिना API Key):**
   - **कोई भी ऐप खोलें:** `"YouTube खोलो"`, `"BGMI खोलो"`, `"WhatsApp chala do"`, `"Camera open karo"`
   - **हार्डवेयर कंट्रोल:** टॉर्च On/Off, वॉल्यूम (Up/Down/Mute/Max/`%`), ब्राइटनेस, Wi-Fi / Bluetooth / Hotspot / 120Hz Display सेटिंग्स
   - **कॉल, SMS, WhatsApp ड्राफ़्ट, Google & YouTube सर्च**
   - **अलार्म और टाइमर:** `"सुबह 7:30 अलार्म लगाओ"`, `"5 मिनट का टाइमर लगाओ"`
   - **लाइव फ़ोन जानकारी:** बैटरी %, तापमान (°C), खाली RAM, समय और तारीख
3. **Screen Operator (`AccessibilityService` — `ऑटोमेशन` टैब):**
   - होम, बैक, रीसेंट, नोटिफिकेशन, क्विक सेटिंग्स, स्क्रीनशॉट, फ़ोन लॉक
   - असली **ऊपर/नीचे स्क्रॉल जेस्चर**, **स्क्रीन पढ़ना (`read screen`)**, **`tap <text>`**, और **`type <text>`**
   - **फ़्लोटिंग Jarvis बबल** (किसी भी ऐप से 1-टैप में बुलाएँ)
4. **Optional Gemini 2.5 Flash Brain (`दिमाग` टैब):**
   - अपनी निजी Gemini API Key (सिर्फ़ आपके फ़ोन में सेव, कोड में कोई हार्डकोडेड की नहीं) जोड़कर जटिल बातचीत और मल्टी-स्टेप कमांड चलाएँ।
5. **सख्त सुरक्षा लॉक (`सुरक्षा` टैब):**
   - Banking/UPI ऐप्स (GPay, PhonePe, Paytm, BHIM, ICICI, HDFC, SBI, Axis), `ImranCoinWallet`, और पासवर्ड/PIN/OTP फ़ील्ड में ऑटो-क्लिक या टाइप **हमेशा ब्लॉक** रहता है।

## APK कैसे बनाएं
```bash
cd ImranJarvis
gradle testDebugUnitTest assembleRelease
```
