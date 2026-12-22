#!/usr/bin/env python3
"""The STANDARD configuration of a new installation for the tests (3De.conf), not the one of the user: the language of
the interface (EN: a first start asks it), the decoding speed of the HDR videos measured on this machine
(<hdrDecodeFps>: a measure, not a setting) and, given, the tags to keep from the configuration of the user (the model
of the assistant of the end to end tests...); the defaults of TDConfig for everything else.

    real/standard_conf.py <3De.conf written> <3De.conf of the user> [tag to keep...]
"""
import re, sys

aOut, aUser = sys.argv[1], sys.argv[2]
aKeep = ["hdrDecodeFps"] + sys.argv[3:]
aTags = {"lng": "EN"}
try:
	aText = open(aUser, encoding="utf-8").read()
	for k in aKeep:
		aM = re.search(r"<%s>([^<]*)</%s>" % (k, k), aText)
		if aM:
			aTags[k] = aM.group(1)
except Exception:
	pass
open(aOut, "w", encoding="utf-8").write("".join("<%s>%s</%s>\n" % (k, v, k) for k, v in aTags.items()))
