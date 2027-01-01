# Imran Digital Coin Wallet v2.2 (Android App)

यह Android (Kotlin + Jetpack Compose + Material 3) प्रोजेक्ट Firebase प्रोजेक्ट (`cardpay-50c00`) और असली UPI पेमेंट ID **`ia8859323@okaxis`** के साथ जुड़ा हुआ है, और **Imran Coin Admin `v2.0.0`** के साथ पूरी तरह कंपैटिबल है।

## सीधा APK डाउनलोड
- [ImranCoinWallet-v2.2.apk डाउनलोड करें](https://github.com/ia8859323-lgtm/imranansari01.github.io/raw/main/ImranCoinWallet/ImranCoinWallet-v2.2.apk)
- `applicationId`: `com.imran.digitalcoin` (`versionName: 2.2.0`, `versionCode: 4`)
- `minSdk 24` (Android 7.0+) | `targetSdk 35` (Android 15)

## `v2.2.0` में क्या फिक्स हुआ
- **QR स्कैन पर `यूज़र नहीं मिला` और गलत यूज़र डिटेक्शन फिक्स:**
  - पहले `parseQrRecipient` सिर्फ़ `uid` निकालकर `username` और `mobile` छोड़ देता था, और `directory/by_uid` मौजूद न होने से `users/{uid}` पर `PERMISSION_DENIED` आकर चुपचाप `यूज़र नहीं मिला` दिखता था।
  - अब स्कैनर `uid`, `mobile` (नॉर्मलाइज़्ड `+91` / `0` सपोर्ट), और `username` (बगैर `@digicoin` भी) — तीनों से सुरक्षित खोज करता है, और QR में मौजूद `uid` से मिलान करके **गलत खाते में पेमेंट रोकता है** (`UidMismatch` सुरक्षा)।
  - URL-encoded QR पेलोड (`digicoin://pay?...`) और पुराने v2.1 अनएन्कोडेड QR दोनों को पूरा सपोर्ट।
  - बैंक UPI QR (`upi://pay`), वेब लिंक (`https://`), या अमान्य/Wi-Fi QR स्कैन होने पर अब गलत टेक्स्ट इनपुट में नहीं जाता — साफ़ हिंदी/English चेतावनी दिखती है।
  - `DashboardScreen` से हार्डकोडेड डमी `Imran Ansari` फ़ॉलबैक हटा दिया गया और लोड होने तक **मेरा QR** लोडर दिखाता है, ताकि कभी किसी दूसरे यूज़र को गलत QR न दिखे।
  - QR जनरेशन को `ErrorCorrectionLevel.M` + `MARGIN = 2` + हाई-कॉन्ट्रास्ट ब्लैक-व्हाइट से और तेज़ व सटीक स्कैन योग्य बनाया गया।
  - पहले से लॉग-इन यूज़र्स का भी ऐप खोलते ही `directory/by_uid`, `by_username`, और `by_mobile` अपने-आप सिंक होता है।
- **एटॉमिक P2P कॉइन ट्रांसफर (`ServerValue.increment` + `database.rules.json`):**
  - पहले गैर-एडमिन यूज़र्स के लिए `balance` और `transactions` लिखने पर नियम `PERMISSION_DENIED` देते थे; अब `database.rules.json` के साथ एक ही एटॉमिक `updateChildren` में डेबिट, क्रेडिट और ट्रांजैक्शन रसीद सुरक्षित रूप से पूरे होते हैं।

## `v2.1.0` में क्या फिक्स हुआ
- **Firebase Console में डिलीट किए गए `/users` नोड का ऑटो-रीक्रिएशन (Auto-Heal):**
  - पहले साइनअप पर `isBlocked: false` लिखने से पुराने `database.rules.json` पर `PERMISSION_DENIED` हो रहा था और वह साइलेंटली इग्नोर हो रहा था — इसलिए यूज़र Auth में तो बन रहा था पर Realtime Database और Admin Panel में नहीं दिख रहा था।
  - अब प्रारंभिक प्रोफ़ाइल निर्माण पुराने और नए दोनों `database.rules.json` पर काम करता है, और किसी भी एरर को साफ़ चेतावनी (`dbWarning`) के रूप में दिखाता है।
  - यदि आप Firebase Console से `/users` डिलीट भी कर दें, तो यूज़र ऐप खोलते/लॉगिन करते ही `/users/{uid}` अपने-आप दोबारा बन जाएगा और **Admin Panel में तुरंत दिखने लगेगा**।

## `v2.0.0` में क्या ठीक हुआ
1. **लॉगिन स्क्रीन और ईमेल वैलिडेशन फिक्स:**
   - ऐप अब सीधे **`लॉगिन` (Sign In)** टैब पर खुलता है और पिछला लॉगिन ईमेल याद रखता है।
   - ईमेल में अनजाने स्पेस (`" "`) या बड़े-छोटे अक्षर ऑटो-साफ़ (`cleanEmail`) होते हैं।
   - Gmail पासवर्ड की जगह Firebase पासवर्ड डालने का साफ़ हिंदी संकेत।
2. **पासवर्ड भूल गए / नया पासवर्ड सेट करें (डायलॉग + सेटिंग्स):**
   - लॉगिन स्क्रीन पर **`पासवर्ड भूल गए / नया पासवर्ड सेट करें?`** दबाने पर नया पॉपअप खुलता है (चाहे मुख्य बॉक्स खाली हो)।
   - लॉगिन के बाद **Profile & Security** सेटिंग्स में भी **`पासवर्ड रीसेट`** बटन दिया गया है।
3. **Firebase Console व Admin `v2.0` से जुड़े अकाउंट के लिए पूरा सपोर्ट:**
   - यदि Admin सीधे **Firebase Console → Authentication → Users** से यूज़र जोड़े या उसका **ईमेल / पासवर्ड** बदले, तो नए ईमेल/पासवर्ड से लॉगिन करते ही प्रोफ़ाइल अपने-आप बनती/सिंक होती है (`user.reload()` + `users/{uid}/email` ऑटो-अपडेट)।
   - यदि Admin यूज़र का **नाम, मोबाइल, यूज़रनेम, बैलेंस, या Block/Unblock** बदले, तो वह यूज़र ऐप में **रियल-टाइम** में तुरंत अपडेट होता है और ऊपर **`सिंक करें` (Refresh)** बटन भी है।
   - RTDB की नियम त्रुटि (`isBlocked: false` on signup) `database.rules.json` में ठीक कर दी गई है और सभी स्नैपशॉट पार्सर टाइप-सेफ़ बना दिए गए हैं।
   - ब्लॉक होने पर Buy/Sell/Transfer तुरंत सुरक्षित रूप से रुकते हैं।

## शामिल मुख्य फ़ीचर
- **Demo Mode पूरी तरह हटाया गया**: सीधे Firebase Live (`cardpay-50c00`), शुरुआती बैलेंस `0.00 COINS`।
- **असली UPI खरीद (Buy Coins)** (`ia8859323@okaxis` QR + `upi://pay` + UTR सबमिट), **UPI बिक्री (Sell)**, और **P2P ट्रांसफर**।
- **My QR Code & Scanner**, **प्राइस चार्ट & एनालिटिक्स**, **ट्रांजैक्शन हिस्ट्री & रसीद**, **4-अंकों का PIN लॉक**, **हिंदी / English टॉगल (`HI | EN`)**।

## Firebase (`cardpay-50c00`) सेटअप
1. **Authentication → Sign-in method** में **Email/Password** चालू रखें।
2. **Realtime Database → Rules** में रूट फ़ाइल [`database.rules.json`](../database.rules.json) पेस्ट करके **Publish** करें।
3. **सुरक्षा नोट:**
   - Firebase Console में पासवर्ड कभी साफ़ अक्षरों (plaintext) में नहीं दिखता — पासवर्ड बदलने के लिए **Reset Password ईमेल लिंक** या Firebase Cloud Functions (`firebase-admin` SDK) उपयोग करें।
   - पर्सनल UPI (`ia8859323@okaxis`) पेमेंट Admin वेरिफिकेशन के बाद ही वॉलेट में जमा होते हैं।

## APK कैसे बनाएं
```bash
cd ImranCoinWallet
gradle testDebugUnitTest assembleRelease
```
आउटपुट APK: `app/build/outputs/apk/release/app-release.apk`

