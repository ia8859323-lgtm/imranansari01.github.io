# Imran Digital Coin Wallet (Android App)

यह Android (Kotlin + Jetpack Compose + Material 3) प्रोजेक्ट `test_coin_face2-4x53n6.html` रेफरेंस और मौजूदा Firebase प्रोजेक्ट (`cardpay-50c00`) को ध्यान में रखकर बनाया गया है।

## सीधा APK डाउनलोड (2.4 MB)
- [ImranCoinWallet-v1.0.apk डाउनलोड करें](https://github.com/ia8859323-lgtm/imranansari01.github.io/raw/main/ImranCoinWallet/ImranCoinWallet-v1.0.apk)
- `minSdk 24` (Android 7.0+) | `targetSdk 35` (Android 15) | APK Signature Scheme v2 verified

## शामिल फ़ीचर
- **2-Step लॉगिन और रजिस्ट्रेशन**: `+91` मोबाइल नंबर → नाम, ईमेल, `@digicoin` यूजरनेम, पासवर्ड, वैकल्पिक 4-अंकों का PIN
- **Firebase Live (`cardpay-50c00`) + Offline Demo Mode**:
  - `users/{uid}` और `transactions/{pushId}` स्कीमा आपके `index with comments.html` से compatible है।
  - Firebase में Email/Password Authentication बंद होने पर ऐप तुरंत स्पष्ट संदेश दिखाता है और **Offline Demo Mode** में सभी फ़ीचर टेस्ट करने देता है।
- **My QR Code & QR Scanner**:
  - कैमरा से QR स्कैन करें (ZXing Portrait Scanner)
  - अपना ब्रांडेड QR कोड जनरेट करें, **गैलरी में सेव करें**, और **Share** करें।
- **ट्रेडिंग (Buy / Sell)**: लाइव INR कैलकुलेटर, प्रीसेट अमाउंट चिप्स और कन्फर्मेशन डायलॉग (सिम्युलेटेड/डेमो ट्रेड)।
- **ट्रांसफर (P2P)**: मोबाइल नंबर, `@digicoin` यूजरनेम या UID से लाइव अकाउंट वेरिफिकेशन और रोलबैक सेफ्टी।
- **प्राइस चार्ट & एनालिटिक्स**: `1D / 1W / 1M / 1Y` इंटरएक्टिव कैनवास चार्ट (टच करके कीमत देखें) + Inflow vs Outflow सारांश।
- **ट्रांजैक्शन हिस्ट्री & डिजिटल रसीद**: सर्च, फ़िल्टर चिप्स (`All / Buy / Sell / Sent / Received`), और Share होने वाली डिजिटल रसीद।
- **4-अंकों का सुरक्षा PIN लॉक**: SHA-256 hashed PIN स्टोरेज, ऐप खोलने और ट्रांसफर/बिक्री से पहले सुरक्षा वेरिफिकेशन।
- **हिंदी / English टॉगल (`हिं | EN`)**: पूरे ऐप में तुरंत भाषा बदलें।

## Firebase (`cardpay-50c00`) सेटअप
1. Firebase Console खोलें → प्रोजेक्ट **cardpay-50c00** चुनें।
2. **Authentication → Sign-in method** में जाकर **Email/Password** को Enable करें।
3. **Realtime Database → Rules** सुनिश्चित करें कि लॉगिन किए हुए यूज़र `users` और `transactions` पढ़/लिख सकें:
```json
{
  "rules": {
    "users": {
      ".read": "auth != null",
      "$uid": {
        ".write": "auth != null"
      }
    },
    "transactions": {
      ".read": "auth != null",
      ".write": "auth != null"
    }
  }
}
```
> नोट: प्रोडक्शन उपयोग के लिए सर्वर-साइड Cloud Functions के ज़रिए बैलेंस ट्रांजैक्शन वैलिडेट करना बेहतर होता है।

## APK कैसे बनाएं
```bash
cd ImranCoinWallet
gradle assembleDebug testDebugUnitTest
```
आउटपुट APK यहाँ मिलेगा:
`app/build/outputs/apk/debug/app-debug.apk`
