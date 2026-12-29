-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class com.imran.jigyasa.** {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.sun.jna.**
