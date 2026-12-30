package com.imran.mitra;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {

    private static final int REQ_RECORD_AUDIO = 1001;

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer speechRecognizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String pendingSttLang = null;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.parseColor("#0b1120"));
        window.setNavigationBarColor(Color.parseColor("#0b1120"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0b1120"));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return url == null || !url.startsWith("file:///android_asset/");
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        setContentView(webView);
        initTts();
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void initTts() {
        try {
            tts = new TextToSpeech(getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true;
                    Locale hi = new Locale("hi", "IN");
                    int res = tts.isLanguageAvailable(hi);
                    if (res >= TextToSpeech.LANG_AVAILABLE) {
                        tts.setLanguage(hi);
                    }
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('start')");
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('done')");
                        }

                        @Override
                        public void onError(String utteranceId) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('error')");
                        }

                        @Override
                        public void onError(String utteranceId, int errorCode) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('error')");
                        }
                    });
                    emitJs("typeof pickHindiVoice === 'function' && pickHindiVoice()");
                } else {
                    ttsReady = false;
                }
            });
        } catch (Throwable ignored) {
            ttsReady = false;
        }
    }

    private void emitJs(final String script) {
        mainHandler.post(() -> {
            if (webView != null) {
                try {
                    webView.evaluateJavascript(script, null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void emitSttEvent(String event, String payload) {
        String safePayload = payload == null ? "" : JSONObject.quote(payload);
        emitJs("window.__nativeSttEvent && window.__nativeSttEvent(" + JSONObject.quote(event) + ", " + safePayload + ")");
    }

    private void startRecognitionInternal(String lang) {
        mainHandler.post(() -> {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                emitSttEvent("error", "unavailable");
                return;
            }
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
                    speechRecognizer.setRecognitionListener(new RecognitionListener() {
                        @Override
                        public void onReadyForSpeech(Bundle params) {
                            emitSttEvent("ready", "");
                        }

                        @Override
                        public void onBeginningOfSpeech() {
                        }

                        @Override
                        public void onRmsChanged(float rmsdB) {
                            emitSttEvent("rms", String.valueOf(rmsdB));
                        }

                        @Override
                        public void onBufferReceived(byte[] buffer) {
                        }

                        @Override
                        public void onEndOfSpeech() {
                        }

                        @Override
                        public void onError(int error) {
                            String code;
                            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                code = "no_speech";
                            } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                code = "permission";
                            } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                                code = "network";
                            } else {
                                code = "code_" + error;
                            }
                            emitSttEvent("error", code);
                        }

                        @Override
                        public void onResults(Bundle results) {
                            ArrayList<String> matches = results != null
                                    ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    : null;
                            String text = (matches != null && !matches.isEmpty()) ? matches.get(0) : "";
                            emitSttEvent("result", text);
                        }

                        @Override
                        public void onPartialResults(Bundle partialResults) {
                            ArrayList<String> matches = partialResults != null
                                    ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    : null;
                            if (matches != null && !matches.isEmpty()) {
                                emitSttEvent("partial", matches.get(0));
                            }
                        }

                        @Override
                        public void onEvent(int eventType, Bundle params) {
                        }
                    });
                } else {
                    speechRecognizer.cancel();
                }

                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, (lang != null && !lang.isEmpty()) ? lang : "hi-IN");
                intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
                speechRecognizer.startListening(intent);
            } catch (Throwable t) {
                emitSttEvent("error", "init_failed");
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                String lang = pendingSttLang != null ? pendingSttLang : "hi-IN";
                pendingSttLang = null;
                startRecognitionInternal(lang);
            } else {
                pendingSttLang = null;
                emitSttEvent("error", "permission");
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Throwable ignored) {
            }
            speechRecognizer = null;
        }
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
        }
        if (webView != null) {
            try {
                webView.destroy();
            } catch (Throwable ignored) {
            }
            webView = null;
        }
        super.onDestroy();
    }

    public class AndroidBridge {

        @JavascriptInterface
        public boolean speak(String text, String emotion, double pitch, double rate, String voiceName) {
            if (!ttsReady || tts == null || text == null || text.trim().isEmpty()) {
                return false;
            }
            try {
                if (voiceName != null && !voiceName.isEmpty()) {
                    Set<Voice> voices = tts.getVoices();
                    if (voices != null) {
                        for (Voice v : voices) {
                            if (voiceName.equals(v.getName())) {
                                tts.setVoice(v);
                                break;
                            }
                        }
                    }
                } else {
                    Locale hi = new Locale("hi", "IN");
                    if (tts.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE) {
                        tts.setLanguage(hi);
                    }
                }
                tts.setPitch((float) Math.max(0.6, Math.min(2.0, pitch)));
                tts.setSpeechRate((float) Math.max(0.6, Math.min(1.6, rate)));
                String utteranceId = UUID.randomUUID().toString();
                int res = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
                return res == TextToSpeech.SUCCESS;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public void stopSpeaking() {
            if (tts != null) {
                try {
                    tts.stop();
                } catch (Throwable ignored) {
                }
            }
        }

        @JavascriptInterface
        public String getVoicesJson() {
            JSONArray arr = new JSONArray();
            if (ttsReady && tts != null) {
                try {
                    Set<Voice> voices = tts.getVoices();
                    if (voices != null) {
                        for (Voice v : voices) {
                            JSONObject o = new JSONObject();
                            o.put("name", v.getName());
                            Locale loc = v.getLocale();
                            o.put("lang", loc != null ? loc.toLanguageTag() : "");
                            arr.put(o);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return arr.toString();
        }

        @JavascriptInterface
        public void startListening(String lang) {
            mainHandler.post(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    pendingSttLang = (lang != null && !lang.isEmpty()) ? lang : "hi-IN";
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
                    return;
                }
                startRecognitionInternal(lang);
            });
        }

        @JavascriptInterface
        public void stopListening() {
            mainHandler.post(() -> {
                if (speechRecognizer != null) {
                    try {
                        speechRecognizer.stopListening();
                    } catch (Throwable ignored) {
                    }
                }
                emitSttEvent("end", "");
            });
        }

        @JavascriptInterface
        public void vibrate(long ms) {
            try {
                long clamped = Math.max(10L, Math.min(200L, ms));
                Vibrator vibrator;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                    vibrator = vm != null ? vm.getDefaultVibrator() : null;
                } else {
                    vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                }
                if (vibrator != null && vibrator.hasVibrator()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(clamped, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
