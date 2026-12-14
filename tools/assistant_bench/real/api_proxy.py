#!/usr/bin/env python3
"""Relay of an API of chat completions for the real benches: the sandbox of a case has no network and does not hold the
key; the API backend of assistant_chat.py (a model folder holding an api.json with "socket") posts its requests to this
Unix socket, seen in the sandbox through its read-only view of the machine (a socket outside /tmp). The relay adds the
key, sends them to the ONE address of the API (nothing else is reachable through it), waits for the limits of rate
(429: the Retry-After or a growing pause) and tries the errors of the server again; it logs the tokens of each call
(never the content) into <usage>.

  tools/assistant_bench/real/api_proxy.py <socket path> <usage.jsonl>

Environment: MISTRALBASE_URL (the URL of chat completions) and MISTRALAPI_KEY (env.sh of the project, not in Git).
"""
import http.server
import json
import os
import socketserver
import sys
import threading
import time
import urllib.error
import urllib.request

SOCK, USAGE = sys.argv[1], sys.argv[2]
URL = os.environ["MISTRALBASE_URL"]
KEY = os.environ["MISTRALAPI_KEY"]
# Requests sent to the API at once (the client sends several items of a batch at once)
SLOTS = threading.Semaphore(int(os.environ.get("API_SLOTS", "8")))
LOCK = threading.Lock()


class Handler(http.server.BaseHTTPRequestHandler):
	def address_string(self):
		return "sandbox"

	def log_message(self, aFmt, *aArgs):
		pass

	def reply(self, aCode, aBody):
		self.send_response(aCode)
		self.send_header("Content-Type", "application/json")
		self.send_header("Content-Length", str(len(aBody)))
		self.end_headers()
		self.wfile.write(aBody)

	def do_POST(self):
		if not self.path.endswith("/chat/completions"):
			return self.reply(404, b'{"error": "only chat completions"}')
		aData = self.rfile.read(int(self.headers.get("Content-Length") or 0))
		t0 = time.time()
		aCode, aBody = 599, b'{"error": "no answer"}'
		with SLOTS:
			for aTry in range(12):
				aReq = urllib.request.Request(URL, data=aData, headers={"Authorization": "Bearer " + KEY,
					"Content-Type": "application/json", "Accept": "application/json"})
				aWait = None
				try:
					with urllib.request.urlopen(aReq, timeout=170) as aR:
						aCode, aBody = 200, aR.read()
					break
				except urllib.error.HTTPError as e:
					aCode, aBody = e.code, e.read()
					if e.code == 429 or e.code >= 500:
						aWait = float(e.headers.get("Retry-After") or 0) or min(60, 2 * (aTry + 1))
					else:
						break
				except Exception as e:
					aCode, aBody = 599, json.dumps({"error": str(e)}).encode()
					aWait = min(60, 2 * (aTry + 1))
				time.sleep(aWait)
		aU = {}
		if aCode == 200:
			try:
				aU = json.loads(aBody).get("usage") or {}
			except Exception:
				pass
		with LOCK, open(USAGE, "a") as f:
			f.write(json.dumps({"t": round(t0, 2), "s": round(time.time() - t0, 2), "code": aCode, "tries": aTry + 1,
				"prompt": aU.get("prompt_tokens"), "cached": (aU.get("prompt_tokens_details") or {}).get("cached_tokens"),
				"output": aU.get("completion_tokens")}) + "\n")
		self.reply(aCode, aBody)


class Server(socketserver.ThreadingMixIn, socketserver.UnixStreamServer):
	daemon_threads = True


if os.path.exists(SOCK):
	os.unlink(SOCK)
aS = Server(SOCK, Handler)
os.chmod(SOCK, 0o600)
print("relay " + SOCK + " -> " + URL, flush=True)
aS.serve_forever()
