#!/usr/bin/env python3
"""The training cases of the LoRA adapters on the tutorials (tutos/tutos_train.json): each step of tutos/tutos.json asked
in the five other languages (its "titles": the same request translated), from the same official start state, with the
same plan expected. Run by run_real_bench.sh <model> tutos_train (as the tutorials: in a sandbox, from the state the
official tutorials left before the step), their decisions become the training data of the adapters (lora/make_dataset.py):
a variant of a step goes into the fold of its series, so that an adapter measured on a step never learned that step in
any language.

	tools/assistant_bench/tutos/make_tuto_train.py
"""
import json, os

HERE = os.path.dirname(os.path.abspath(__file__))


def main():
	aT = json.load(open(os.path.join(HERE, "tutos.json"), encoding="utf-8"))
	aGroupOf = {c: g["id"] for g in aT["groups"] for c in g["cases"]}
	aOut = []
	for c in aT["cases"]:
		for aLng, aReq in sorted(c.get("titles", {}).items()):
			if aLng.upper() == c["lng"].upper() or not aReq.strip():
				continue
			v = {k: c[k] for k in ("group", "cat", "expect", "after", "project", "conf") if k in c}
			v.update({"id": "%s_%s" % (c["id"], aLng.lower()), "lng": aLng.upper(), "request": aReq, "variantOf": c["id"],
					  "series": aGroupOf.get(c["id"], "")})
			aOut.append(v)
	json.dump({"about": "Each step of tutos.json in the other languages, same start state and plan: training of the LoRA adapters (make_tuto_train.py)",
			   "cases": aOut}, open(os.path.join(HERE, "tutos_train.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
	print(len(aOut), "cases -> tutos_train.json")


if __name__ == "__main__":
	main()
