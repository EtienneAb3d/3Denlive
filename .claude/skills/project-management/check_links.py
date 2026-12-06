#!/usr/bin/env python3
"""Checks the links of the Assistant documentation (distrib/Assistant/*.md): every [label](file.md#anchor)
must point to an existing file and to a section whose heading slug starts with the anchor (as
AssistantDocs.linked() resolves them). Prints the broken links, then "bad N". Run from the root of the project."""
import os
import re
import sys

DIR = os.path.join("distrib", "Assistant")


def slug(aHeading):
    return re.sub(r"[^a-z0-9 -]", "", aHeading.lower()).strip().replace(" ", "-")


def main():
    if not os.path.isdir(DIR):
        print("no folder " + DIR + ": run from the root of the project")
        return 2
    aSecs = {}
    for aF in os.listdir(DIR):
        if aF.endswith(".md"):
            with open(os.path.join(DIR, aF), encoding="utf-8") as aIn:
                aSecs[aF] = [slug(h) for h in re.findall(r"(?m)^## (.+)$", aIn.read())]
    aBad = 0
    for aF in sorted(aSecs):
        with open(os.path.join(DIR, aF), encoding="utf-8") as aIn:
            aText = aIn.read()
        for aLabel, aTarget in re.findall(r"\[([^\]]+)\]\(([^)\s]+)\)", aText):
            aFile, _, aAnchor = aTarget.partition("#")
            aFile = aFile or aF
            if not aFile.endswith(".md"):
                continue
            if aFile not in aSecs:
                print("NO FILE   %s: [%s](%s)" % (aF, aLabel, aTarget))
                aBad += 1
            elif aAnchor and not any(s.startswith(aAnchor) for s in aSecs[aFile]):
                print("NO ANCHOR %s: [%s](%s)" % (aF, aLabel, aTarget))
                aBad += 1
    print("bad %d" % aBad)
    return 1 if aBad else 0


if __name__ == "__main__":
    sys.exit(main())
