"use strict";

const assert = require("assert");
const { spawn } = require("child_process");
const net = require("net");
const crypto = require("crypto");
const path = require("path");

const PORT = 18787;
const TOKEN = "test-secret-42";

function connectWs(queryPath) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection(PORT, "127.0.0.1");
    const key = crypto.randomBytes(16).toString("base64");
    const msgs = [];
    let waiters = [];
    let upgraded = false;
    let buf = Buffer.alloc(0);

    socket.on("connect", () => {
      socket.write(
        `GET ${queryPath} HTTP/1.1\r\n` +
          `Host: 127.0.0.1:${PORT}\r\n` +
          `Upgrade: websocket\r\n` +
          `Connection: Upgrade\r\n` +
          `Sec-WebSocket-Key: ${key}\r\n` +
          `Sec-WebSocket-Version: 13\r\n\r\n`
      );
    });

    function pushMsg(obj) {
      if (waiters.length > 0) waiters.shift()(obj);
      else msgs.push(obj);
    }

    socket.on("data", (chunk) => {
      buf = Buffer.concat([buf, chunk]);
      if (!upgraded) {
        const idx = buf.indexOf("\r\n\r\n");
        if (idx === -1) return;
        const head = buf.subarray(0, idx).toString("latin1");
        if (!head.includes(" 101 ")) {
          socket.destroy();
          reject(new Error(`Upgrade rejected: ${head.split("\r\n")[0]}`));
          return;
        }
        upgraded = true;
        buf = buf.subarray(idx + 4);
        resolve({
          send(obj) {
            const payload = Buffer.from(JSON.stringify(obj), "utf8");
            const mask = crypto.randomBytes(4);
            const len = payload.length;
            let hdr;
            if (len <= 125) {
              hdr = Buffer.from([0x81, 0x80 | len]);
            } else {
              hdr = Buffer.alloc(4);
              hdr[0] = 0x81;
              hdr[1] = 0x80 | 126;
              hdr.writeUInt16BE(len, 2);
            }
            const masked = Buffer.alloc(len);
            for (let i = 0; i < len; i++) masked[i] = payload[i] ^ mask[i & 3];
            socket.write(Buffer.concat([hdr, mask, masked]));
          },
          nextMsg(timeoutMs = 2000) {
            if (msgs.length > 0) return Promise.resolve(msgs.shift());
            return new Promise((res, rej) => {
              const t = setTimeout(() => rej(new Error("WS message timeout")), timeoutMs);
              waiters.push((m) => {
                clearTimeout(t);
                res(m);
              });
            });
          },
          close() {
            socket.destroy();
          },
        });
      }

      while (upgraded && buf.length >= 2) {
        let len = buf[1] & 0x7f;
        let off = 2;
        if (len === 126) {
          if (buf.length < 4) return;
          len = buf.readUInt16BE(2);
          off = 4;
        }
        if (buf.length < off + len) return;
        const payload = buf.subarray(off, off + len).toString("utf8");
        buf = buf.subarray(off + len);
        try {
          pushMsg(JSON.parse(payload));
        } catch (_) {}
      }
    });

    socket.on("error", reject);
  });
}

async function run() {
  const proc = spawn(process.execPath, [path.join(__dirname, "server.js")], {
    env: { ...process.env, PORT: String(PORT), BRIDGE_TOKEN: TOKEN },
    stdio: ["ignore", "pipe", "pipe"],
  });

  await new Promise((res, rej) => {
    const timer = setTimeout(() => rej(new Error("Server failed to boot")), 4000);
    proc.stdout.on("data", (d) => {
      if (String(d).includes("listening on")) {
        clearTimeout(timer);
        res();
      }
    });
    proc.stderr.on("data", (d) => process.stderr.write(d));
  });

  try {
    // 1. Wrong token MUST be rejected with 401
    let rejected = false;
    try {
      await connectWs(`/ws?role=phone&room=TEST01&token=wrong`);
    } catch (err) {
      rejected = err.message.includes("401");
    }
    assert.strictEqual(rejected, true, "Expected 401 for wrong bridge token");

    // 2. Connect phone + controller to TEST01, plus stranger to OTHER9
    const phone = await connectWs(`/ws?role=phone&room=TEST01&token=${TOKEN}`);
    const ctrl = await connectWs(`/ws?role=controller&room=TEST01&token=${TOKEN}`);
    const other = await connectWs(`/ws?role=controller&room=OTHER9&token=${TOKEN}`);

    // Drain initial room_state messages
    await phone.nextMsg();
    const stateAfterJoin = await phone.nextMsg();
    assert.strictEqual(stateAfterJoin.controllerCount, 1);
    await ctrl.nextMsg();
    await other.nextMsg();

    // 3. Phone hello forwards to controller ONLY (not OTHER9)
    phone.send({ type: "phone_hello", deviceName: "OnePlus 11", a11yConnected: true });
    const hello = await ctrl.nextMsg();
    assert.strictEqual(hello.deviceName, "OnePlus 11");

    // 4. Controller exec_tool -> Phone -> tool_result -> Controller
    ctrl.send({ type: "exec_tool", callId: "c99", name: "scroll", args: { direction: "down" } });
    const cmd = await phone.nextMsg();
    assert.strictEqual(cmd.callId, "c99");
    assert.strictEqual(cmd.name, "scroll");

    phone.send({ type: "tool_result", callId: "c99", name: "scroll", ok: true, detail: "Scroll done", screenChanged: true });
    const result = await ctrl.nextMsg();
    assert.strictEqual(result.ok, true);
    assert.strictEqual(result.detail, "Scroll done");

    // 5. Verify HTTP config endpoint & path traversal block
    const cfg = await fetch(`http://127.0.0.1:${PORT}/api/config`).then((r) => r.json());
    assert.strictEqual(cfg.tokenRequired, true);
    const trav = await fetch(`http://127.0.0.1:${PORT}/../server.js`);
    assert.strictEqual(trav.status, 404);

    // 6. Verify OTHER9 received zero leaked messages
    let leaked = false;
    try {
      await other.nextMsg(250);
      leaked = true;
    } catch (_) {}
    assert.strictEqual(leaked, false, "Cross-room message leak detected");

    phone.close();
    ctrl.close();
    other.close();
    console.log("ALL GEMINI HAND BRIDGE TESTS PASSED!");
  } finally {
    proc.kill();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
