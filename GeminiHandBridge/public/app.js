const $ = (id) => document.getElementById(id);

const BRIDGE_STATE = {
  ws: null,
  connected: false,
  phoneCount: 0,
  streaming: false,
  hasServerKey: false,
  pendingCalls: new Map(),
};

const LIVE_STATE = {
  ws: null,
  setupComplete: false,
  muted: false,
  thinkingLevel: "LOW",
  micStream: null,
  captureCtx: null,
  workletNode: null,
  playCtx: null,
  nextPlayTime: 0,
  activeSources: [],
  sawNonZeroOutput: false,
  userBuf: "",
  modelBuf: "",
};

const PHONE_TOOLS = [
  { name: "get_screen", description: "Reads the linked phone UI tree and refreshes screenshot.", parameters: { type: "OBJECT", properties: {} } },
  {
    name: "tap_element",
    description: "Taps an element [id] from get_screen on the linked phone.",
    parameters: { type: "OBJECT", properties: { id: { type: "INTEGER" }, label: { type: "STRING" } }, required: ["id"] },
  },
  {
    name: "tap_at",
    description: "Taps normalized (0..1000) coordinates on the phone screen.",
    parameters: { type: "OBJECT", properties: { x: { type: "NUMBER" }, y: { type: "NUMBER" }, label: { type: "STRING" } }, required: ["x", "y"] },
  },
  {
    name: "double_tap",
    description: "Double-taps normalized coordinates (great for liking Shorts/Reels).",
    parameters: { type: "OBJECT", properties: { x: { type: "NUMBER" }, y: { type: "NUMBER" }, label: { type: "STRING" } }, required: ["x", "y"] },
  },
  {
    name: "tap_text",
    description: "Finds and taps a button matching text (supports Hindi/English synonyms).",
    parameters: { type: "OBJECT", properties: { text: { type: "STRING" } }, required: ["text"] },
  },
  {
    name: "scroll",
    description: "Scrolls the phone screen smoothly.",
    parameters: { type: "OBJECT", properties: { direction: { type: "STRING", enum: ["down", "up", "left", "right"] } }, required: ["direction"] },
  },
  {
    name: "type_text",
    description: "Types text into the focused phone text field.",
    parameters: { type: "OBJECT", properties: { text: { type: "STRING" }, press_enter: { type: "BOOLEAN" } }, required: ["text"] },
  },
  {
    name: "open_app",
    description: "Opens an installed Android app (YouTube, Chrome, WhatsApp, Camera, Settings, etc.).",
    parameters: { type: "OBJECT", properties: { app_name: { type: "STRING" } }, required: ["app_name"] },
  },
  {
    name: "navigate",
    description: "Presses a global Android nav action.",
    parameters: {
      type: "OBJECT",
      properties: { action: { type: "STRING", enum: ["HOME", "BACK", "RECENTS", "NOTIFICATIONS", "QUICK_SETTINGS", "SCREENSHOT"] } },
      required: ["action"],
    },
  },
  {
    name: "device_control",
    description: "Controls torch, volume, brightness, youtube_search, web_search, settings, alarm, timer, status, time_date.",
    parameters: {
      type: "OBJECT",
      properties: {
        kind: { type: "STRING", enum: ["torch", "volume", "brightness", "youtube_search", "web_search", "setting", "alarm", "timer", "status", "time_date"] },
        value: { type: "STRING" },
      },
      required: ["kind"],
    },
  },
];

function appendLog(kind, label, text) {
  const feed = $("activityFeed");
  const item = document.createElement("div");
  item.className = `log-item log-${kind}`;
  const meta = document.createElement("div");
  meta.className = "log-meta";
  const who = document.createElement("span");
  who.textContent = label;
  const ts = document.createElement("span");
  ts.textContent = new Date().toLocaleTimeString();
  meta.append(who, ts);
  const body = document.createElement("div");
  body.textContent = text;
  item.append(meta, body);
  feed.prepend(item);
  while (feed.children.length > 80) {
    feed.lastElementChild.remove();
  }
}

function setBadge(el, text, cls) {
  el.textContent = text;
  el.className = `badge ${cls}`;
}

function updateControls() {
  const phoneReady = BRIDGE_STATE.connected && BRIDGE_STATE.phoneCount > 0;
  $("connectBridgeBtn").disabled = BRIDGE_STATE.connected;
  $("disconnectBridgeBtn").disabled = !BRIDGE_STATE.connected;
  $("refreshScreenBtn").disabled = !phoneReady;
  $("toggleStreamBtn").disabled = !phoneReady;
  $("toggleStreamBtn").textContent = BRIDGE_STATE.streaming ? "👁 1 FPS ON" : "👁 1 FPS OFF";
  document.querySelectorAll("[data-tool]").forEach((btn) => {
    btn.disabled = !phoneReady;
  });

  const liveOpen = Boolean(LIVE_STATE.ws);
  $("startLiveBtn").disabled = liveOpen;
  $("stopLiveBtn").disabled = !liveOpen;
  $("muteMicBtn").disabled = !liveOpen;
  $("muteMicBtn").textContent = LIVE_STATE.muted ? "🔇 Unmute" : "🎤 Mute";
  $("sendTextBtn").disabled = !LIVE_STATE.setupComplete;
}

function uint8ToBase64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
  }
  return btoa(binary);
}

function base64ToUint8(b64) {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function loadServerConfig() {
  try {
    const res = await fetch("/api/config");
    if (!res.ok) return;
    const cfg = await res.json();
    BRIDGE_STATE.hasServerKey = Boolean(cfg.hasServerKey);
    $("serverKeyNote").hidden = !cfg.hasServerKey;
    $("apiKeyField").hidden = cfg.hasServerKey;
  } catch (_) {}
  const cachedKey = sessionStorage.getItem("gemini_hand_key");
  if (cachedKey) $("apiKeyInput").value = cachedKey;
}

function connectBridge() {
  const room = $("roomInput").value.trim().toUpperCase().replace(/[^A-Z0-9-]/g, "");
  if (room.length < 4) {
    appendLog("error", "BRIDGE", "कम से कम 4 अक्षर का Room Code डालें।");
    return;
  }
  $("roomInput").value = room;
  const token = $("bridgeTokenInput").value.trim();
  const proto = location.protocol === "https:" ? "wss:" : "ws:";
  const url = new URL(`${proto}//${location.host}/ws`);
  url.searchParams.set("role", "controller");
  url.searchParams.set("room", room);
  if (token) url.searchParams.set("token", token);

  const ws = new WebSocket(url.toString());
  BRIDGE_STATE.ws = ws;

  ws.onopen = () => {
    BRIDGE_STATE.connected = true;
    setBadge($("bridgeBadge"), `Bridge: ${room}`, "badge-on");
    appendLog("tool", "BRIDGE", `Room ${room} से जुड़ गए! अब फ़ोन को जोड़ें।`);
    updateControls();
  };

  ws.onmessage = (ev) => {
    let msg;
    try {
      msg = JSON.parse(ev.data);
    } catch (_) {
      return;
    }
    if (msg.type === "ping") {
      ws.send(JSON.stringify({ type: "pong", ts: msg.ts }));
      return;
    }
    if (msg.type === "room_state") {
      BRIDGE_STATE.phoneCount = Number(msg.phoneCount || 0);
      setBadge(
        $("phoneBadge"),
        `Phone: ${BRIDGE_STATE.phoneCount}`,
        BRIDGE_STATE.phoneCount > 0 ? "badge-on" : "badge-off"
      );
      if (BRIDGE_STATE.phoneCount > 0) {
        ws.send(JSON.stringify({ type: "request_screen", includeTree: true }));
      }
      updateControls();
      return;
    }
    if (msg.type === "phone_hello") {
      appendLog("tool", "PHONE", `${msg.deviceName || "Android"} जुड़ा • Accessibility: ${msg.a11yConnected ? "ON" : "OFF"}`);
      return;
    }
    if (msg.type === "screen_frame") {
      renderPhoneScreen(msg);
      if (LIVE_STATE.setupComplete && msg.jpegBase64 && !msg.protected) {
        sendLiveVideoFrame(msg.jpegBase64);
      }
      return;
    }
    if (msg.type === "tool_result") {
      appendLog(msg.ok ? "tool" : "error", `HAND:${msg.name}`, `${msg.ok ? "OK" : "FAIL"} — ${msg.detail}`);
      const pending = BRIDGE_STATE.pendingCalls.get(msg.callId);
      if (pending) {
        BRIDGE_STATE.pendingCalls.delete(msg.callId);
        pending(msg);
      }
    }
  };

  ws.onclose = (ev) => {
    BRIDGE_STATE.ws = null;
    BRIDGE_STATE.connected = false;
    BRIDGE_STATE.phoneCount = 0;
    BRIDGE_STATE.streaming = false;
    setBadge($("bridgeBadge"), "Bridge: OFF", "badge-off");
    setBadge($("phoneBadge"), "Phone: 0", "badge-off");
    appendLog("error", "BRIDGE", `बंद हुआ (code ${ev.code})`);
    updateControls();
  };

  ws.onerror = () => {
    setBadge($("bridgeBadge"), "Bridge: ERR", "badge-err");
  };
}

function disconnectBridge() {
  if (BRIDGE_STATE.ws) BRIDGE_STATE.ws.close(1000, "Controller disconnected");
}

function renderPhoneScreen(msg) {
  $("appNameChip").textContent = msg.packageName || "Screen";
  const img = $("phoneScreenImg");
  const placeholder = $("phonePlaceholder");
  const prot = $("protectedOverlay");

  if (msg.protected) {
    img.hidden = true;
    placeholder.hidden = true;
    prot.hidden = false;
    return;
  }
  prot.hidden = true;
  if (msg.jpegBase64) {
    img.src = `data:image/jpeg;base64,${msg.jpegBase64}`;
    img.hidden = false;
    placeholder.hidden = true;
  }
}

function dispatchToolToPhone(callId, name, args) {
  return new Promise((resolve) => {
    if (!BRIDGE_STATE.ws || BRIDGE_STATE.ws.readyState !== WebSocket.OPEN) {
      resolve({ ok: false, detail: "Bridge कनेक्ट नहीं है।", screenChanged: false, protected: false });
      return;
    }
    const timer = setTimeout(() => {
      BRIDGE_STATE.pendingCalls.delete(callId);
      resolve({ ok: false, detail: "Phone timeout (15s)", screenChanged: false, protected: false });
    }, 15_000);
    BRIDGE_STATE.pendingCalls.set(callId, (result) => {
      clearTimeout(timer);
      resolve(result);
    });
    BRIDGE_STATE.ws.send(JSON.stringify({ type: "exec_tool", callId, name, args: args || {} }));
  });
}

function sendLiveVideoFrame(jpegBase64) {
  if (!LIVE_STATE.ws || LIVE_STATE.ws.readyState !== WebSocket.OPEN || !LIVE_STATE.setupComplete) return;
  LIVE_STATE.ws.send(
    JSON.stringify({
      realtimeInput: {
        video: { data: jpegBase64, mimeType: "image/jpeg" },
      },
    })
  );
}

function flushPlayback() {
  for (const src of LIVE_STATE.activeSources) {
    try { src.stop(); } catch (_) {}
  }
  LIVE_STATE.activeSources = [];
  LIVE_STATE.sawNonZeroOutput = false;
  if (LIVE_STATE.playCtx) {
    LIVE_STATE.nextPlayTime = LIVE_STATE.playCtx.currentTime;
  }
}

function schedulePcm24k(bytes) {
  if (!LIVE_STATE.sawNonZeroOutput) {
    if (bytes.length === 0 || (bytes.length <= 4 && bytes.every((b) => b === 0))) return;
    LIVE_STATE.sawNonZeroOutput = true;
  }
  if (!LIVE_STATE.playCtx) {
    LIVE_STATE.playCtx = new AudioContext({ sampleRate: 24000 });
    LIVE_STATE.nextPlayTime = LIVE_STATE.playCtx.currentTime;
  }
  const ctx = LIVE_STATE.playCtx;
  if (ctx.state === "suspended") ctx.resume();
  const sampleCount = Math.floor(bytes.length / 2);
  if (sampleCount <= 0) return;

  const buffer = ctx.createBuffer(1, sampleCount, 24000);
  const channel = buffer.getChannelData(0);
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  for (let i = 0; i < sampleCount; i++) {
    channel[i] = view.getInt16(i * 2, true) / 0x8000;
  }
  const src = ctx.createBufferSource();
  src.buffer = buffer;
  src.connect(ctx.destination);
  const startAt = Math.max(ctx.currentTime + 0.02, LIVE_STATE.nextPlayTime);
  src.start(startAt);
  LIVE_STATE.nextPlayTime = startAt + buffer.duration;
  LIVE_STATE.activeSources.push(src);
  src.onended = () => {
    LIVE_STATE.activeSources = LIVE_STATE.activeSources.filter((s) => s !== src);
  };
}

async function startMicCapture() {
  const stream = await navigator.mediaDevices.getUserMedia({
    audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
  });
  const ctx = new AudioContext();
  await ctx.audioWorklet.addModule("/audio-worklet.js");
  const source = ctx.createMediaStreamSource(stream);
  const node = new AudioWorkletNode(ctx, "pcm-16k-capture");
  node.port.onmessage = (ev) => {
    if (LIVE_STATE.muted || !LIVE_STATE.setupComplete || !LIVE_STATE.ws || LIVE_STATE.ws.readyState !== WebSocket.OPEN) return;
    const b64 = uint8ToBase64(new Uint8Array(ev.data));
    LIVE_STATE.ws.send(
      JSON.stringify({
        realtimeInput: {
          audio: { data: b64, mimeType: "audio/pcm;rate=16000" },
        },
      })
    );
  };
  source.connect(node);
  LIVE_STATE.micStream = stream;
  LIVE_STATE.captureCtx = ctx;
  LIVE_STATE.workletNode = node;
}

async function startGeminiLive() {
  let wsUrl = "";
  const apiKey = $("apiKeyInput").value.trim();

  if (BRIDGE_STATE.hasServerKey && !apiKey) {
    const tokenRes = await fetch("/api/live-token", {
      method: "POST",
      headers: { "x-bridge-token": $("bridgeTokenInput").value.trim() },
    });
    const data = await tokenRes.json();
    if (!tokenRes.ok || !data.token) {
      appendLog("error", "GEMINI", data.error || "Ephemeral token नहीं मिला।");
      return;
    }
    wsUrl = `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained?access_token=${encodeURIComponent(data.token)}`;
  } else {
    if (!apiKey) {
      appendLog("error", "GEMINI", "पहले Gemini API Key डालें (या server पर GEMINI_API_KEY सेट करें)।");
      return;
    }
    sessionStorage.setItem("gemini_hand_key", apiKey);
    wsUrl = `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${encodeURIComponent(apiKey)}`;
  }

  try {
    await startMicCapture();
  } catch (err) {
    appendLog("error", "MIC", `माइक अनुमति नहीं मिली: ${err.message}`);
    return;
  }

  const voiceName = $("voiceSelect").value || "Fola";
  const thinkingLevel = $("modeSelect").value || "LOW";
  LIVE_STATE.thinkingLevel = thinkingLevel;
  LIVE_STATE.setupComplete = false;
  LIVE_STATE.userBuf = "";
  LIVE_STATE.modelBuf = "";

  const nonBlocking = thinkingLevel === "LOW";
  const functionDeclarations = PHONE_TOOLS.map((t) =>
    nonBlocking ? { ...t, behavior: "NON_BLOCKING" } : { ...t }
  );

  const ws = new WebSocket(wsUrl);
  LIVE_STATE.ws = ws;
  setBadge($("geminiBadge"), "Gemini: ...", "badge-live");
  updateControls();

  ws.onopen = () => {
    const genCfg = {
      responseModalities: ["AUDIO"],
      speechConfig: {
        voiceConfig: {
          prebuiltVoiceConfig: { voiceName },
        },
      },
    };
    if (thinkingLevel === "LOW") {
      genCfg.thinkingConfig = { thinkingLevel: "LOW" };
    }
    ws.send(
      JSON.stringify({
        setup: {
          model: "models/gemini-live-1",
          generationConfig: genCfg,
          systemInstruction: {
            parts: [
              {
                text: "You are Imran Jarvis — Gemini with real hands linked online to the user's Android phone via GeminiHandBridge. Speak concisely in warm Hindi/Hinglish/English matching the user. Use tools (get_screen, tap_element, tap_at, double_tap, tap_text, scroll, type_text, open_app, navigate, device_control) to see and operate the phone. Never touch banking, UPI, wallet, password, PIN, or OTP screens.",
              },
            ],
          },
          inputAudioTranscription: {},
          outputAudioTranscription: {},
          tools: [{ functionDeclarations }],
        },
      })
    );
  };

  ws.onmessage = async (ev) => {
    const raw = typeof ev.data === "string" ? ev.data : await ev.data.text();
    let msg;
    try {
      msg = JSON.parse(raw);
    } catch (_) {
      return;
    }

    if (msg.setupComplete) {
      LIVE_STATE.setupComplete = true;
      setBadge($("geminiBadge"), "Gemini: LIVE", "badge-live");
      appendLog("gemini", "GEMINI", "Live कॉल कनेक्ट! अब सीधे बोलकर फ़ोन कंट्रोल करें।");
      updateControls();
      return;
    }

    if (msg.error) {
      appendLog("error", "GEMINI", msg.error.message || JSON.stringify(msg.error));
      return;
    }

    if (msg.toolCall?.functionCalls) {
      for (const call of msg.toolCall.functionCalls) {
        appendLog("tool", `CALL:${call.name}`, JSON.stringify(call.args || {}));
        const res = await dispatchToolToPhone(call.id || `c_${Date.now()}`, call.name, call.args || {});
        if (LIVE_STATE.ws && LIVE_STATE.ws.readyState === WebSocket.OPEN) {
          LIVE_STATE.ws.send(
            JSON.stringify({
              toolResponse: {
                functionResponses: [
                  {
                    id: call.id,
                    name: call.name,
                    response: {
                      ok: res.ok,
                      detail: res.detail,
                      screen_changed: res.screenChanged,
                      protected: res.protected,
                      screen_tree: res.screenTree || "",
                    },
                  },
                ],
              },
            })
          );
        }
      }
    }

    const sc = msg.serverContent;
    if (!sc) return;
    if (sc.interrupted) {
      flushPlayback();
      flushTranscripts();
    }
    if (sc.inputTranscription?.text) LIVE_STATE.userBuf += sc.inputTranscription.text;
    if (sc.outputTranscription?.text) LIVE_STATE.modelBuf += sc.outputTranscription.text;

    for (const part of sc.modelTurn?.parts || []) {
      if (part.inlineData?.mimeType?.toLowerCase().startsWith("audio/pcm") && part.inlineData.data) {
        schedulePcm24k(base64ToUint8(part.inlineData.data));
      }
    }
    const status = sc.interactionStatus || msg.interactionStatus;
    if (sc.turnComplete && (LIVE_STATE.thinkingLevel !== "LOW" || !status || status === "IDLE")) {
      flushTranscripts();
    }
  };

  ws.onclose = (ev) => {
    stopGeminiLive(true);
    appendLog("error", "GEMINI", `सत्र समाप्त (code ${ev.code})`);
  };

  ws.onerror = () => {
    setBadge($("geminiBadge"), "Gemini: ERR", "badge-err");
  };
}

function flushTranscripts() {
  if (LIVE_STATE.userBuf.trim()) {
    appendLog("user", "आप", LIVE_STATE.userBuf.trim());
    LIVE_STATE.userBuf = "";
  }
  if (LIVE_STATE.modelBuf.trim()) {
    appendLog("gemini", "GEMINI", LIVE_STATE.modelBuf.trim());
    LIVE_STATE.modelBuf = "";
  }
}

function stopGeminiLive(silent = false) {
  flushPlayback();
  flushTranscripts();
  if (LIVE_STATE.workletNode) {
    LIVE_STATE.workletNode.disconnect();
    LIVE_STATE.workletNode = null;
  }
  if (LIVE_STATE.captureCtx) {
    LIVE_STATE.captureCtx.close().catch(() => {});
    LIVE_STATE.captureCtx = null;
  }
  if (LIVE_STATE.micStream) {
    LIVE_STATE.micStream.getTracks().forEach((t) => t.stop());
    LIVE_STATE.micStream = null;
  }
  const ws = LIVE_STATE.ws;
  LIVE_STATE.ws = null;
  LIVE_STATE.setupComplete = false;
  LIVE_STATE.muted = false;
  if (ws && ws.readyState === WebSocket.OPEN) ws.close(1000, "Done");
  setBadge($("geminiBadge"), "Gemini: OFF", "badge-off");
  if (!silent) appendLog("gemini", "GEMINI", "Live कॉल बंद कर दी गई।");
  updateControls();
}

// Event bindings
$("genRoomBtn").addEventListener("click", () => {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let code = "";
  for (let i = 0; i < 6; i++) code += chars[Math.floor(Math.random() * chars.length)];
  $("roomInput").value = code;
});
$("connectBridgeBtn").addEventListener("click", connectBridge);
$("disconnectBridgeBtn").addEventListener("click", disconnectBridge);
$("startLiveBtn").addEventListener("click", startGeminiLive);
$("stopLiveBtn").addEventListener("click", () => stopGeminiLive(false));
$("muteMicBtn").addEventListener("click", () => {
  LIVE_STATE.muted = !LIVE_STATE.muted;
  updateControls();
});
$("sendTextBtn").addEventListener("click", () => {
  const txt = $("textPromptInput").value.trim();
  if (!txt || !LIVE_STATE.setupComplete || !LIVE_STATE.ws) return;
  $("textPromptInput").value = "";
  LIVE_STATE.ws.send(JSON.stringify({ realtimeInput: { text: txt } }));
  appendLog("user", "TEXT", txt);
});
$("textPromptInput").addEventListener("keydown", (ev) => {
  if (ev.key === "Enter") $("sendTextBtn").click();
});
$("refreshScreenBtn").addEventListener("click", () => {
  if (BRIDGE_STATE.ws) BRIDGE_STATE.ws.send(JSON.stringify({ type: "request_screen", includeTree: true }));
});
$("toggleStreamBtn").addEventListener("click", () => {
  if (!BRIDGE_STATE.ws) return;
  BRIDGE_STATE.streaming = !BRIDGE_STATE.streaming;
  BRIDGE_STATE.ws.send(JSON.stringify({ type: "stream_control", enabled: BRIDGE_STATE.streaming }));
  updateControls();
});
$("clearLogBtn").addEventListener("click", () => {
  $("activityFeed").textContent = "";
});
document.querySelectorAll("[data-tool]").forEach((btn) => {
  btn.addEventListener("click", () => {
    const name = btn.dataset.tool;
    const args = JSON.parse(btn.dataset.args || "{}");
    dispatchToolToPhone(`manual_${Date.now()}`, name, args);
  });
});
$("phoneScreenImg").addEventListener("click", (ev) => {
  const rect = ev.currentTarget.getBoundingClientRect();
  if (!rect.width || !rect.height) return;
  const x = Math.round(((ev.clientX - rect.left) / rect.width) * 1000);
  const y = Math.round(((ev.clientY - rect.top) / rect.height) * 1000);
  dispatchToolToPhone(`click_${Date.now()}`, "tap_at", { x, y, label: "Manual tap" });
  appendLog("tool", "MANUAL TAP", `(${x}, ${y})`);
});

loadServerConfig();
updateControls();
