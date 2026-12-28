# Imran Digital Coin Wallet (Android App)

यह Android (Kotlin + Jetpack Compose + Material 3) प्रोजेक्ट Firebase प्रोजेक्ट (`cardpay-50c00`) और असली UPI पेमेंट ID **`ia8859323@okaxis`** के साथ जुड़ा हुआ है।

## सीधा APK डाउनलोड
- [ImranCoinWallet-v1.0.apk डाउनलोड करें](https://github.com/ia8859323-lgtm/imranansari01.github.io/raw/main/ImranCoinWallet/ImranCoinWallet-v1.0.apk)
- `minSdk 24` (Android 7.0+) | `targetSdk 35` (Android 15)

## शामिल फ़ीचर
- **Demo Mode पूरी तरह हटा दिया गया**: ऐप अब सीधे Firebase Live (`cardpay-50c00`) पर काम करता है और नए अकाउंट की शुरुआती बैलेंस `0.00 COINS` रहती है।
- **2-Step लॉगिन और रजिस्ट्रेशन**: `+91` मोबाइल नंबर → नाम, ईमेल, `@digicoin` यूजरनेम, पासवर्ड, वैकल्पिक 4-अंकों का PIN।
- **असली UPI खरीद (Buy Coins)**:
  - Merchant UPI ID: **`ia8859323@okaxis`** (Copy बटन के साथ)
  - राशि के अनुसार **ऑटो-जनरेटेड UPI QR कोड** (`GPay / PhonePe / Paytm`)
  - **UPI ऐप से भुगतान करें (`upi://pay`)** बटन
  - **12-अंकों का UTR / Ref ID** सबमिट करके पेंडिंग रिक्वेस्ट (`buy_requests`) बनाना और लाइव स्टेटस (`Pending / Approved / Rejected`) देखना
- **UPI बिक्री (Sell / Withdrawal) & P2P ट्रांसफर**:
  - यूज़र अपना UPI ID डालकर Sell/Withdrawal रिक्वेस्ट (`sell_requests`) भेज सकते हैं
  - **Transfer** टैब से किसी भी दूसरे यूज़र को मोबाइल नंबर, `@digicoin` यूजरनेम या QR स्कैन करके सीधे कॉइन भेज/बेच सकते हैं
- **Admin वेरिफिकेशन पैनल**:
  - `PaymentConfig.ADMIN_EMAIL` (डिफ़ॉल्ट: `ia8859323@gmail.com`) से लॉगिन करने पर **Admin पेमेंट वेरिफिकेशन पैनल** दिखता है जहाँ से हर Buy/Sell रिक्वेस्ट **Approve / Reject** की जा सकती है
  - Approve करते ही बैलेंस सुरक्षित ट्रांजैक्शन से अपडेट होता है और `transactions` में रसीद दर्ज हो जाती है
- **My QR Code & QR Scanner**, **प्राइस चार्ट & एनालिटिक्स**, **ट्रांजैक्शन हिस्ट्री & डिजिटल रसीद**, **4-अंकों का PIN लॉक**, **हिंदी / English टॉगल (`HI | EN`)**

## Firebase (`cardpay-50c00`) सेटअप
1. **Authentication → Sign-in method** में **Email/Password** को Enable करें।
2. **Realtime Database → Rules** में रिपोज़िटरी की रूट फ़ाइल [`database.rules.json`](../database.rules.json) को पेस्ट करके **Publish** करें।
   - यदि आपका Firebase Admin लॉगिन ईमेल `ia8859323@gmail.com` से अलग है, तो [`PaymentConfig.kt`](app/src/main/java/com/imran/digitalcoin/data/PaymentConfig.kt) और [`database.rules.json`](../database.rules.json) दोनों में अपना असली Admin ईमेल बदल लें।
3. **महत्वपूर्ण सुरक्षा नोट**:
   - पर्सनल UPI ID (`ia8859323@okaxis`) के साथ किसी भी नकली `SUCCESS` रिस्पॉन्स से बचने के लिए कॉइन सिर्फ़ **Admin वेरिफिकेशन** के बाद ही जमा होते हैं।
   - 100% ऑटोमैटिक कॉइन क्रेडिटिंग के लिए **Razorpay / Cashfree / PhonePe Payment Gateway + Firebase Cloud Functions Webhook** जोड़ना आवश्यक है।
   - `database.rules.json` में सख्त नियम (`balance` व `transactions` सिर्फ Admin/Server से लिखने योग्य) लगाए गए हैं — क्लाइंट-साइड P2P Transfer को भी प्रोडक्शन में सुरक्षित चलाने के लिए Cloud Functions उपयोग करें।

## APK कैसे बनाएं
```bash
cd ImranCoinWallet
gradle assembleDebug testDebugUnitTest
```
आउटपुट APK: `app/build/outputs/apk/debug/app-debug.apk`
