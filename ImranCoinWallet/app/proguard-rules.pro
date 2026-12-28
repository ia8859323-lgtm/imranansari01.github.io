# Keep app data models and generic metadata for Firebase serialization
-keepclassmembers class com.imran.digitalcoin.data.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep ZXing QR scanner activities and embedded camera classes
-keep class com.imran.digitalcoin.ui.screens.PortraitCaptureActivity { *; }
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-dontwarn com.journeyapps.barcodescanner.**

# Keep Firebase runtime reflection bits
-keepattributes SourceFile,LineNumberTable
-dontwarn com.google.firebase.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
