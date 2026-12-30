# GeminiHandBridge — Real-Time Phone Linking Relay

`ImranJarvis v4.0.0` (Android) को किसी भी PC या वेब ब्राउज़र के **Gemini Live (`gemini-live-1`)** से जोड़ने वाला **Zero-Dependency Node.js WebSocket Relay + Live Web Console**।

## 1) कैसे चलाएँ? (कोई `npm install` नहीं चाहिए!)

```bash
cd GeminiHandBridge
# लोकल टेस्टिंग के लिए:
node server.js

# इंटरनेट / पब्लिक होस्ट पर सुरक्षित चलाने के लिए:
BRIDGE_TOKEN="आपका-मज़बूत-टोकन" GEMINI_API_KEY="AIza..." PORT=8787 node server.js
```

अब ब्राउज़र में खोलें: `http://localhost:8787` (या अपने PC का LAN IP जैसे `http://192.168.1.5:8787`)।

## 2) फ़ोन से लिंक करें (`ImranJarvis v4.0.0`)
1. फ़ोन के **ऑटो** टैब में **Accessibility Service** चालू करें।
2. **लिंक** टैब खोलें।
3. `Bridge URL` में डालें:
   - लोकल Wi-Fi पर: `ws://192.168.1.5:8787`
   - ऑनलाइन होस्ट (HTTPS) पर: `wss://your-bridge-domain.com`
4. ब्राउज़र कंसोल वाला ही **6-अक्षर का Room Code** (और अगर सेट किया हो तो `Bridge Token`) डालें।
5. **`फ़ोन को Bridge से जोड़ें`** दबाएँ!

## 3) ऑटोमेटेड टेस्ट
```bash
npm test
```

## सुरक्षा
- `BRIDGE_TOKEN` सेट होने पर बिना सही टोकन के कोई भी WebSocket कनेक्शन `401 Unauthorized` से ब्लॉक होता है।
- Room Code अलग-अलग फ़ोन/कंट्रोलर को पूरी तरह आइसोलेट रखता है।
- बैंकिंग/UPI/वॉलेट और पासवर्ड/PIN/OTP स्क्रीन फ़ोन पर `JarvisSafetyGuard` द्वारा हमेशा ब्लॉक रहती हैं — उनका स्क्रीनशॉट कभी भेजा नहीं जाता।
