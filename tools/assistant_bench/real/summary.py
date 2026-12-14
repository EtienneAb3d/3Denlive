#!/usr/bin/env python3
"""Totals of a bench on the real application: results.jsonl of run_real_bench.sh (several files: each one)"""
import json, sys

for aPath in sys.argv[1:]:
	r = {}
	for l in open(aPath, encoding="utf-8"):
		if l.strip():
			x = json.loads(l)
			r[x["id"]] = x
	rs = list(r.values())
	err = [x for x in rs if "error" in x]
	ok = [x for x in rs if "error" not in x]
	n = len(rs)
	ms = sum(x["ms"] for x in ok) / max(1, len(ok)) / 1000
	load = sum(x["loadMs"] for x in ok) / max(1, len(ok)) / 1000
	to = sum(1 for x in ok if x.get("timeout"))
	print("== %s: %d cases (%d errors, %d timeouts), %.1f s a request, model loaded in %.1f s" % (aPath, n, len(err), to, ms, load))
	if ok and ok[0].get("mode") == "help":
		q = [x for x in ok if not x.get("do")]
		d = [x for x in ok if x.get("do")]
		print("   help: routed %d / %d, documentation %d / %d, answer %d / %d, all three %d / %d; requests to do kept %d / %d" % (
			sum(1 for x in q if x.get("routed")), len(q), sum(1 for x in q if x.get("docs")), len(q),
			sum(1 for x in q if x.get("answer")), len(q), sum(1 for x in q if x.get("pass")), len(q),
			sum(1 for x in d if x.get("pass")), len(d)))
	else:
		print("   plans exact %d / %d, actions right %d / %d" % (sum(1 for x in ok if x.get("pass")), n,
			sum(1 for x in ok if x.get("actions")), n))
	for x in err:
		print("   error %s: %s" % (x["id"], x["error"]))
