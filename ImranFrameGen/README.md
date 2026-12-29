# FrameGen Studio (`ImranFrameGen v1.0.0`)

OnePlus 11 (Snapdragon 8 Gen 2 • 120Hz LTPO OLED) और अन्य Android डिवाइसों के लिए **100% सुरक्षित व बैन-फ़्री** फ़्रेम इंटरपोलेशन स्टूडियो, स्क्रीन रिकॉर्डर, और 120Hz कंपैरिज़न लैब।

## सीधा APK डाउनलोड
- [ImranFrameGen-v1.0.apk डाउनलोड करें (Direct)](https://github.com/ia8859323-lgtm/imranansari01.github.io/raw/main/ImranFrameGen/ImranFrameGen-v1.0.apk)
- `applicationId`: `com.imran.framegen` (`versionName: 1.0.0`, `versionCode: 1`)
- `minSdk 26` (Android 8.0+) | `targetSdk 35` (Android 15)
- APK साइज़: **`987 KB`** (R8 minified, v2-signed)

## मुख्य फ़ीचर
1. **120Hz लाइव लैब:** एक ही स्क्रीन पर `30 FPS` बनाम `60 FPS` बनाम `120 FPS (इंटरपोलेटेड)` की लाइव तुलना — स्पीड स्लाइडर, मोशन वेक्टर प्रीव्यू, और फ़्रेम-टाइम ग्राफ़ (`ms`)।
2. **स्टूडियो (`30→60` / `60→120 FPS` वीडियो इंटरपोलेटर):**
   - गैलरी से कोई भी 30 या 60 FPS वीडियो चुनें।
   - 3 असली मोड: `फ़ास्ट ब्लेंड`, `मोशन फ़्लो (ब्लॉक-मैचिंग ऑप्टिकल फ़्लो)`, और `हाइब्रिड शार्प` (HUD/क्रॉसहेयर के लिए)।
   - `720p Fast` / `1080p HD` और `10s / 30s / पूरा वीडियो` विकल्प।
   - ऑडियो पासथ्रू के साथ असली 60 या 120 FPS MP4 सीधे **`Movies/ImranFrameGen/`** में सेव होता है।
3. **इन-ऐप स्क्रीन रिकॉर्डर:** `MediaProjection` (`foregroundServiceType="mediaProjection"`) से 30/60 FPS रिकॉर्डिंग + 1-टैप `2× FPS बनाएं`।
4. **डिवाइस मॉनिटर:** लाइव Display Hz, सपोर्टेड रिफ़्रेश रेट (`60/90/120Hz`), SoC, बैटरी तापमान (`°C`), RAM उपयोग, और HW H.264 एनकोडर मैक्स FPS।

## सुरक्षा नोट
यह ऐप किसी भी गेम की फ़ाइल या मेमोरी से छेड़छाड़ नहीं करता — केवल रिकॉर्ड किए गए वीडियो और आपके डिस्प्ले का उपयोग करता है।

## APK कैसे बनाएं
```bash
cd ImranFrameGen
gradle testDebugUnitTest assembleRelease
```
आउटपुट: `app/build/outputs/apk/release/app-release.apk`
