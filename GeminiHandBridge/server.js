"use strict";

const http = require("http");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || "0.0.0.0";
const BRIDGE_TOKEN = (process.env.BRIDGE_TOKEN || "").trim();
const GEMINI_API_KEY = (process.env.GEMINI_API_KEY || "").trim();
const PUBLIC_DIR = path.join(__dirname, "public");
const MAX_WS_PAYLOAD = 8 * 1024 * 1024;
const WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B05";

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
};

/** @type {Map<string, { phones: Set<object>, controllers: Set<object> }>} */
const rooms = new Map();

function normalizeRoom(raw) {
  return String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9-]/g, "")
    .slice(0, 16);
}

function getRoom(code) {
  let r = rooms.get(code);
  if (!r) {
    r = { phones: new Set(), controllers: new Set() };
    rooms.set(code, r);
  }
  return r;
}

function encodeWsFrame(opcode, payloadBuf) {
  const len = payloadBuf.length;
  let header;
  if (len <= 125) {
    header = Buffer.alloc(2);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = len;
  } else if (len <= 65535) {
    header = Buffer.alloc(4);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payloadBuf]);
}

function createWsConnection(socket, role, roomCode) {
  let closed = false;
  let rxBuffer = Buffer.alloc(0);
  let fragOpcode = 0;
  let fragParts = [];

  const conn = {
    role,
    roomCode,
    deviceName: "",
    sendJson(obj) {
      if (closed || socket.destroyed) return;
      const buf = Buffer.from(JSON.stringify(obj), "utf8");
      socket.write(encodeWsFrame(0x1, buf));
    },
    sendRawText(text) {
      if (closed || socket.destroyed) return;
      const buf = Buffer.from(text, "utf8");
      socket.write(encodeWsFrame(0x1, buf));
    },
    close(code = 1000, reason = "") {
      if (closed) return;
      closed = true;
      try {
        const reasonBuf = Buffer.from(reason, "utf8");
        const payload = Buffer.alloc(2 + reasonBuf.length);
        payload.writeUInt16BE(code, 0);
        reasonBuf.copy(payload, 2);
        if (!socket.destroyed) socket.write(encodeWsFrame(0x8, payload));
      } catch (_) {}
      socket.destroy();
      onDisconnect(conn);
    },
  };

  socket.setNoDelay(true);

  socket.on("data", (chunk) => {
    rxBuffer = Buffer.concat([rxBuffer, chunk]);
    while (rxBuffer.length >= 2) {
      const b0 = rxBuffer[0];
      const b1 = rxBuffer[1];
      const fin = (b0 & 0x80) !== 0;
      const opcode = b0 & 0x0f;
      const masked = (b1 & 0x80) !== 0;
      let payloadLen = b1 & 0x7f;
      let offset = 2;

      if (payloadLen === 126) {
        if (rxBuffer.length < 4) return;
        payloadLen = rxBuffer.readUInt16BE(2);
        offset = 4;
      } else if (payloadLen === 127) {
        if (rxBuffer.length < 10) return;
        const bigLen = rxBuffer.readBigUInt64BE(2);
        if (bigLen > BigInt(MAX_WS_PAYLOAD)) {
          conn.close(1009, "Frame too large");
          return;
        }
        payloadLen = Number(bigLen);
        offset = 10;
      }

      if (payloadLen > MAX_WS_PAYLOAD) {
        conn.close(1009, "Frame too large");
        return;
      }
      if (!masked) {
        conn.close(1002, "Client frames must be masked");
        return;
      }

      const totalLen = offset + 4 + payloadLen;
      if (rxBuffer.length < totalLen) return;

      const mask = rxBuffer.subarray(offset, offset + 4);
      const rawPayload = rxBuffer.subarray(offset + 4, totalLen);
      const payload = Buffer.alloc(payloadLen);
      for (let i = 0; i < payloadLen; i++) {
        payload[i] = rawPayload[i] ^ mask[i & 3];
      }
      rxBuffer = rxBuffer.subarray(totalLen);

      if (opcode === 0x8) {
        conn.close(1000, "bye");
        return;
      }
      if (opcode === 0x9) {
        if (!socket.destroyed) socket.write(encodeWsFrame(0xa, payload));
        continue;
      }
      if (opcode === 0xa) {
        continue;
      }

      if (opcode === 0x0) {
        fragParts.push(payload);
        if (fin) {
          const full = Buffer.concat(fragParts);
          fragParts = [];
          if (fragOpcode === 0x1) handleTextMessage(conn, full.toString("utf8"));
          fragOpcode = 0;
        }
      } else if (opcode === 0x1) {
        if (fin) {
          handleTextMessage(conn, payload.toString("utf8"));
        } else {
          fragOpcode = 0x1;
          fragParts = [payload];
        }
      }
    }
  });

  socket.on("close", () => {
    if (!closed) {
      closed = true;
      onDisconnect(conn);
    }
  });
  socket.on("error", () => {
    if (!closed) {
      closed = true;
      onDisconnect(conn);
    }
  });

  return conn;
}

function broadcastRoomState(roomCode) {
  const room = rooms.get(roomCode);
  if (!room) return;
  const msg = {
    type: "room_state",
    room: roomCode,
    phoneCount: room.phones.size,
    controllerCount: room.controllers.size,
    ts: Date.now(),
  };
  for (const p of room.phones) p.sendJson(msg);
  for (const c of room.controllers) c.sendJson(msg);
}

function onDisconnect(conn) {
  const room = rooms.get(conn.roomCode);
  if (!room) return;
  if (conn.role === "phone") room.phones.delete(conn);
  else room.controllers.delete(conn);

  if (room.phones.size === 0 && room.controllers.size === 0) {
    rooms.delete(conn.roomCode);
  } else {
    broadcastRoomState(conn.roomCode);
  }
}

function handleTextMessage(conn, rawText) {
  let msg;
  try {
    msg = JSON.parse(rawText);
  } catch (_) {
    conn.sendJson({ type: "error", message: "Invalid JSON payload" });
    return;
  }
  const room = rooms.get(conn.roomCode);
  if (!room) return;

  const type = String(msg.type || "").toLowerCase();
  if (type === "ping") {
    conn.sendJson({ type: "pong", ts: msg.ts || Date.now() });
    return;
  }

  if (conn.role === "phone") {
    if (type === "phone_hello") {
      conn.deviceName = String(msg.deviceName || "Android Phone").slice(0, 80);
    }
    // Phone status, screenshots, and tool results forward to linked controllers in the same room
    for (const c of room.controllers) {
      c.sendRawText(rawText);
    }
  } else {
    // Controller tool commands, screen requests, and stream toggles forward to linked phone(s)
    if (room.phones.size === 0 && type === "exec_tool") {
      conn.sendJson({
        type: "tool_result",
        callId: msg.callId || "",
        name: msg.name || "",
        ok: false,
        detail: "कोई फ़ोन इस Room से जुड़ा नहीं है।",
        screenChanged: false,
        protected: false,
      });
      return;
    }
    for (const p of room.phones) {
      p.sendRawText(rawText);
    }
  }
}

async function handleLiveTokenRequest(req, res) {
  if (!GEMINI_API_KEY) {
    res.writeHead(400, { "Content-Type": "application/json; charset=utf-8" });
    res.end(
      JSON.stringify({
        error: "Server पर GEMINI_API_KEY सेट नहीं है। ब्राउज़र में अपनी निजी Gemini API Key डालें या env var सेट करें।",
      })
    );
    return;
  }
  if (BRIDGE_TOKEN) {
    const authHdr = String(req.headers["x-bridge-token"] || "").trim();
    if (authHdr !== BRIDGE_TOKEN) {
      res.writeHead(401, { "Content-Type": "application/json; charset=utf-8" });
      res.end(JSON.stringify({ error: "Invalid bridge token" }));
      return;
    }
  }

  try {
    const expireTime = new Date(Date.now() + 30 * 60 * 1000).toISOString();
    const apiRes = await fetch("https://generativelanguage.googleapis.com/v1beta/auth_tokens", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": GEMINI_API_KEY,
      },
      body: JSON.stringify({
        uses: 1,
        expireTime,
        bidiGenerateContentSetup: {
          model: "models/gemini-live-1",
          generationConfig: {
            responseModalities: ["AUDIO"],
          },
        },
      }),
    });
    const text = await apiRes.text();
    if (!apiRes.ok) {
      res.writeHead(apiRes.status, { "Content-Type": "application/json; charset=utf-8" });
      res.end(JSON.stringify({ error: `Token mint failed (${apiRes.status}): ${text.slice(0, 200)}` }));
      return;
    }
    const data = JSON.parse(text);
    res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
    res.end(JSON.stringify({ token: data.name || data.token || data.auth_token, expireTime }));
  } catch (err) {
    res.writeHead(500, { "Content-Type": "application/json; charset=utf-8" });
    res.end(JSON.stringify({ error: err.message || "Token request failed" }));
  }
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);

  if (url.pathname === "/api/config") {
    res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
    res.end(
      JSON.stringify({
        hasServerKey: Boolean(GEMINI_API_KEY),
        tokenRequired: Boolean(BRIDGE_TOKEN),
        activeRooms: rooms.size,
      })
    );
    return;
  }

  if (url.pathname === "/api/live-token" && req.method === "POST") {
    handleLiveTokenRequest(req, res);
    return;
  }

  if (url.pathname === "/healthz") {
    res.writeHead(200, { "Content-Type": "text/plain" });
    res.end("ok");
    return;
  }

  // Static files with strict path traversal protection
  const relPath = url.pathname === "/" ? "/index.html" : url.pathname;
  const safePath = path.normalize(path.join(PUBLIC_DIR, relPath));
  if (!safePath.startsWith(PUBLIC_DIR)) {
    res.writeHead(403);
    res.end("Forbidden");
    return;
  }

  fs.readFile(safePath, (err, content) => {
    if (err) {
      res.writeHead(404);
      res.end("Not found");
      return;
    }
    const ext = path.extname(safePath).toLowerCase();
    res.writeHead(200, { "Content-Type": MIME[ext] || "application/octet-stream" });
    res.end(content);
  });
});

server.on("upgrade", (req, socket) => {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  if (url.pathname !== "/ws") {
    socket.write("HTTP/1.1 404 Not Found\r\n\r\n");
    socket.destroy();
    return;
  }

  const token = (url.searchParams.get("token") || "").trim();
  if (BRIDGE_TOKEN && token !== BRIDGE_TOKEN) {
    socket.write("HTTP/1.1 401 Unauthorized\r\n\r\n");
    socket.destroy();
    return;
  }

  const role = (url.searchParams.get("role") || "").toLowerCase();
  const roomCode = normalizeRoom(url.searchParams.get("room"));
  if ((role !== "phone" && role !== "controller") || roomCode.length < 4) {
    socket.write("HTTP/1.1 400 Bad Request\r\n\r\n");
    socket.destroy();
    return;
  }

  const clientKey = req.headers["sec-websocket-key"];
  if (!clientKey) {
    socket.write("HTTP/1.1 400 Bad Request\r\n\r\n");
    socket.destroy();
    return;
  }

  const accept = crypto
    .createHash("sha1")
    .update(clientKey + WS_GUID)
    .digest("base64");

  socket.write(
    "HTTP/1.1 101 Switching Protocols\r\n" +
      "Upgrade: websocket\r\n" +
      "Connection: Upgrade\r\n" +
      `Sec-WebSocket-Accept: ${accept}\r\n\r\n`
  );

  const conn = createWsConnection(socket, role, roomCode);
  const room = getRoom(roomCode);
  if (role === "phone") room.phones.add(conn);
  else room.controllers.add(conn);

  broadcastRoomState(roomCode);
});

// Keepalive ping every 30s
const pingTimer = setInterval(() => {
  const pingMsg = { type: "ping", ts: Date.now() };
  for (const room of rooms.values()) {
    for (const p of room.phones) p.sendJson(pingMsg);
    for (const c of room.controllers) c.sendJson(pingMsg);
  }
}, 30_000);
pingTimer.unref();

server.listen(PORT, HOST, () => {
  console.log(`GeminiHandBridge listening on http://${HOST}:${PORT}`);
  console.log(`WebSocket endpoint: ws://${HOST}:${PORT}/ws?role=phone|controller&room=ROOMCODE`);
  console.log(`Bridge Token required: ${BRIDGE_TOKEN ? "YES" : "NO (set BRIDGE_TOKEN env for internet use)"}`);
  console.log(`Server GEMINI_API_KEY configured: ${GEMINI_API_KEY ? "YES (/api/live-token enabled)" : "NO (browser can enter own key)"}`);
});
