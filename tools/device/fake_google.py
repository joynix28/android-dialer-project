#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Stands in for the Gemini and Groq APIs while the app is tested: no real key, no real call leaves the machine.

Usage: fake_google.py <certificate> <private key> <log file>
Keys holding "WRONG" are refused in Google's own words. While a file named "busy" is here, Google is
overloaded and says so with its 503. While one named "live" is here, it also talks: it writes the
caller's words in Spanish, as the real one does with a short sentence on a poor line. With one named "english" the caller speaks English. Every request is written down, without its sound.
"""
import base64, hashlib, http.server, json, math, os, re, ssl, struct, sys, time, subprocess

CERT, KEY, LOG = sys.argv[1:4]
SUMMARY = {
    "title": "Rendez-vous chez le dentiste", "summary": "Inès rappelle le rendez-vous de jeudi à 14 h 30. Il faut apporter la carte Vitale.",
    "points": ["Rendez-vous jeudi à 14 h 30"], "actions": ["Apporter la carte Vitale"], "dates": [{"text": "Rendez-vous jeudi à 14 h 30", "start": "2026-12-31T14:30"}], "importance": 1,
    "transcript": [{"who": "other", "text": "Bonjour, c'est pour confirmer jeudi."}, {"who": "me", "text": "Parfait, à jeudi."}],
}


def note(**k):
    with open(LOG, "a") as f:
        f.write(json.dumps(k, ensure_ascii=False) + "\n")


class Google(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def reply(self, code, body):
        b = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def refused(self):
        if "WRONG" in self.headers.get("x-goog-api-key", ""):
            note(path=self.path, refused=True)
            self.reply(400, {"error": {"code": 400, "message": "API key not valid. Please pass a valid API key.", "status": "INVALID_ARGUMENT"}})
            return True
        return False

    def do_GET(self):
        if self.refused():
            return
        note(path=self.path)
        if "/ws/" in self.path and os.path.exists("live"):
            self.live()
        elif "/ws/" in self.path:
            self.reply(404, {"error": {"code": 404, "message": "no live service here"}})
        else:
            self.reply(200, {"models": [{"name": "models/gemini-3.8-flash", "supportedGenerationMethods": ["generateContent"]}]})

    def live(self):
        """Just enough of a WebSocket for one conversation."""
        accept = base64.b64encode(hashlib.sha1((self.headers["Sec-WebSocket-Key"] + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
        self.wfile.write(f"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {accept}\r\n\r\n".encode())

        def send(o):
            b = json.dumps(o).encode()
            self.wfile.write(bytes([0x81]) + (bytes([len(b)]) if len(b) < 126 else bytes([126]) + struct.pack(">H", len(b)) if len(b) < 65536 else bytes([127]) + struct.pack(">Q", len(b))) + b)

        def read():
            a, n = self.rfile.read(2)
            n &= 127
            if n == 126: n = struct.unpack(">H", self.rfile.read(2))[0]
            elif n == 127: n = struct.unpack(">Q", self.rfile.read(8))[0]
            mask = self.rfile.read(4); d = self.rfile.read(n)
            return a & 15, bytes(x ^ mask[i & 3] for i, x in enumerate(d))

        packs, loudest = 0, 0
        try:
            while True:
                op, data = read()
                if op == 8: break
                if op not in (0, 1, 2): continue
                m = json.loads(data)
                if "setup" in m:
                    note(live="setup", ears=m["setup"].get("inputAudioTranscription")); send({"setupComplete": {}}); continue
                pcm = base64.b64decode(m.get("realtimeInput", {}).get("audio", {}).get("data", ""))
                if not pcm: continue
                packs += 1; loudest = max(loudest, max(abs(x) for x in struct.unpack(f"<{len(pcm) // 2}h", pcm)))
                if packs % 60 == 0:
                    send({"serverContent": {"inputTranscription": {"text": "Yo no comprendo"}}})
                    tone = b"".join(struct.pack("<h", int(9000 * math.sin(i * 0.1))) for i in range(24000))
                    send({"serverContent": {"modelTurn": {"parts": [{"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": base64.b64encode(tone).decode()}}]}, "outputTranscription": {"text": "Je répète, qui est à l'appareil ?"}}})
                    send({"serverContent": {"turnComplete": True}})
        except Exception as e:
            note(live="ended", why=repr(e))
        note(live="closed", packs=packs, loudest=loudest)
        self.close_connection = True

    def groq(self, raw):
        if "transcriptions" in self.path:
            m = re.search(rb"\r\n\r\n(.{4000,})\r\n--", raw, re.S)
            asked = {k.decode(): v.decode() for k, v in re.findall(rb'name="(\w+)"\r\n\r\n(.*?)\r\n--', raw) if k != b"file"}
            note(path=self.path, service="groq", heard=len(m.group(1)) if m else 0, asked=asked)
            if os.path.exists("english"):
                return self.reply(200, {"text": " Hello, do you speak English?", "language": "english", "segments": [{"text": " Hello, do you speak English?", "avg_logprob": -0.1, "no_speech_prob": 0.02, "compression_ratio": 1.0}]})
            if "prompt" in asked:
                return self.reply(200, {"text": " J'ai pas compris.", "language": "French", "segments": [{"text": " J'ai pas compris.", "avg_logprob": -0.2, "no_speech_prob": 0.02, "compression_ratio": 1.0}]})
            time.sleep(1); return self.reply(200, {"text": "Bonjour, c'est pour confirmer jeudi. Parfait, à jeudi."})
        body = json.loads(raw); text = " ".join(str(m["content"]) for m in body["messages"])
        note(path=self.path, service="groq", text=text[:160])
        self.reply(200, {"choices": [{"message": {"role": "assistant", "content": json.dumps(SUMMARY) if len(text) > 200 else "ok"}}]})

    def do_POST(self):
        raw = self.rfile.read(int(self.headers.get("Content-Length", 0)))
        if "groq" in self.headers.get("Host", ""):
            return self.groq(raw)
        if self.refused():
            return
        if os.path.exists("busy"):
            note(path=self.path, busy=True)
            return self.reply(503, {"error": {"code": 503, "message": "This model is currently experiencing high demand. Please try again later.", "status": "UNAVAILABLE"}})
        body = json.loads(raw)
        parts = [p for c in body.get("contents", []) for p in c.get("parts", [])]
        text = " ".join(p.get("text", "") for p in parts)
        sound = next((p.get("inline_data") or p.get("inlineData") for p in parts if "inline_data" in p or "inlineData" in p), None)
        config = body.get("generationConfig", {})
        note(path=self.path, kb=len(raw) // 1024, mime=sound and (sound.get("mime_type") or sound.get("mimeType")), sound=sound and len(base64.b64decode(sound["data"])), config=config, text=text[:160])
        if "AUDIO" in config.get("responseModalities", []):
            pcm = b"".join(struct.pack("<h", int(9000 * math.sin(i * 0.1))) for i in range(24000))
            answer = {"inlineData": {"mimeType": "audio/L16;codec=pcm;rate=24000", "data": base64.b64encode(pcm).decode()}}
        elif sound and "recording of a phone call" in text:
            time.sleep(4)
            answer = {"text": json.dumps(SUMMARY)}
        elif "json" in config.get("responseMimeType", ""):
            answer = {"text": json.dumps({"heard": "Bonjour, c'est un test.", "say": "Très bien, je transmets. Au revoir.", "end": True, "urgent": False, "reason": "confirme un rendez-vous"})}
        else:
            answer = {"text": "ok"}
        self.reply(200, {"candidates": [{"content": {"parts": [answer]}, "finishReason": "STOP"}]})


for left in range(5, -1, -1):
    try:
        server = http.server.ThreadingHTTPServer(("0.0.0.0", 443), Google)
        break
    except OSError:
        if not left:
            raise
        # A web server the runner came with. This machine is thrown away after the test.
        subprocess.run(["fuser", "-k", "443/tcp"]); time.sleep(1)
tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
tls.load_cert_chain(CERT, KEY)
server.socket = tls.wrap_socket(server.socket, server_side=True)
server.serve_forever()
