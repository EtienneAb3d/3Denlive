#!/usr/bin/env python3
"""
tools/assistant_bench/MODELS.html: MODELS.md as a page easier to read, made from it and from the results.
- a column of navigation (the sections of the file, a filter of the models);
- the tables of the results: the scores as bars in their cells, sorted by a click on a column, the column of the
  models kept in view; the history grouped by model;
- a chart: the plans exact of each model measured on several versions of the code, by version (hover: every model at
  that version);
- the section of each run folded (a link of a table opens it).
Self-contained (no script or font from the network), light and dark following the system.

    tools/assistant_bench/real/models_html.py      made again from MODELS.md (report.py does it at each report)
"""
import html, json, os, re, sys, time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import report as R

OUT = os.path.join(R.BENCH, "MODELS.html")
ITEM = re.compile(r"^(\s*)([-*]|\d+\.)\s+(.*)$")
FRAC = re.compile(r"^(\d+) / (\d+)( run)?$")
NUM = re.compile(r"^-?\d+(\.\d+)?$")
# The reference palette of the dataviz skill: categorical slots in their fixed order (light, dark)
SERIES = [("#257de0", "#338ced"), ("#f47230", "#e76624"), ("#00b894", "#00a888"), ("#f2a600", "#d28e05"),
	("#ee7fac", "#e24d8b"), ("#008a17", "#0aac23"), ("#6a4ce2", "#9887ef"), ("#ec4647", "#eb6263")]


def slug(aText):
	"""The anchor of a heading, as GitHub and report.anchor() make it"""
	aText = re.sub(r"`([^`]*)`", r"\1", aText)
	aText = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", aText)
	return re.sub(r"[^a-z0-9 _-]", "", aText.lower()).replace(" ", "-")


def inline(aText):
	aCodes = []

	def keep(m):
		aCodes.append("<code>%s</code>" % html.escape(m.group(1)))
		return "\x00%d\x00" % (len(aCodes) - 1)
	t = re.sub(r"`([^`]+)`", keep, aText)
	t = html.escape(t, quote=False)
	t = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", lambda m: '<a href="%s">%s</a>' % (m.group(2).replace('"', "&quot;"), m.group(1)), t)
	t = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", t)
	t = re.sub(r"(?<![\w])_([^_\n]+?)_(?![\w])", r"<em>\1</em>", t)
	return re.sub(r"\x00(\d+)\x00", lambda m: aCodes[int(m.group(1))], t)


def plain(aText):
	"""The text of a cell without its markup (to compare, to sort)"""
	aText = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", aText)
	return re.sub(r"[`*]", "", aText).strip()


def shortStatus(aText):
	"""A state of the queue in a few words: "2.0.167: waiting", "2.0.167: plans 40 / 117 (+1 waiting)" (the whole text on
	hover)"""
	if aText.startswith("obsolete"):
		return "to compute again"
	m = re.match(r"^(\S+): (.*)$", aText)
	if not m:
		return aText
	aParts = m.group(2).split(", ")
	aWait = [x for x in aParts if x.endswith(" waiting")]
	aRun = [re.sub(r"^(\S+) running \((.*)\)$", r"\1 \2", x) for x in aParts if x not in aWait]
	if not aRun:
		return "%s: waiting" % m.group(1)
	return "%s: %s%s" % (m.group(1), ", ".join(aRun), " (+%d waiting)" % len(aWait) if aWait else "")


# Columns of the tables of the models shown in the popup of the icon "i" after the name of the model, not as columns
SECONDARY = ("Parameters", "Download", "Quantization", "Platforms (engine)", "Cards", "Served by", "How a decision is read", "Use of the adapter",
	"Adapter trained on", "Compared with (no adapter)", "GPU memory: how measured")


def infoIcon(aItems):
	"""The icon "i" of a row and its popup (hidden, shown by the script on hover / focus / click): one line per
	secondary column, a cell of several lines (<br>) as lines"""
	aRows = []
	for aHead, aCell in aItems:
		if plain(aCell) in ("", "—"):
			continue
		aParts = [x.strip() for x in re.split(r"<br\s*/?>", aCell)]
		aRows.append('<span class="pr"><span class="k">%s</span><span class="v">%s</span></span>'
			% (inline(aHead), "<br>".join(inline(x) for x in aParts)))
	if not aRows:
		return ""
	return ('<span class="info" tabindex="0" role="button" aria-label="Details">i<span class="pop" hidden>%s</span></span>'
		% "".join(aRows))


def lead(aLine):
	return len(aLine) - len(aLine.lstrip(" "))


class Page:
	def __init__(self, aLines):
		self.l = aLines
		self.n = len(aLines)
		self.region = None
		self.nav = []
		self.modelOpen = False
		self.title = "Models"
		self.lastHead = 0
		self.expl = []

	def fence(self, i):
		aInd = lead(self.l[i])
		i += 1
		aCode = []
		while i < self.n and not self.l[i].strip().startswith("```"):
			x = self.l[i]
			aCode.append(x[aInd:] if x[:aInd].strip() == "" else x)
			i += 1
		return "<pre><code>%s</code></pre>" % html.escape("\n".join(aCode)), i + 1

	def list(self, i, aIndent):
		aOrdered = ITEM.match(self.l[i]).group(2)[0].isdigit()
		aTag = "ol" if aOrdered else "ul"
		aOut = ["<%s>" % aTag]
		while i < self.n:
			m = ITEM.match(self.l[i])
			if not m or len(m.group(1)) != aIndent:
				break
			aBuf, aBody = [m.group(3)], []
			i += 1
			while i < self.n:
				x = self.l[i]
				if not x.strip():
					j = i + 1
					while j < self.n and not self.l[j].strip():
						j += 1
					if j < self.n and lead(self.l[j]) > aIndent:
						i = j
						continue
					if j < self.n and ITEM.match(self.l[j]) and lead(self.l[j]) == aIndent:
						i = j
					break
				if lead(x) <= aIndent:
					break
				mm = ITEM.match(x)
				if mm or x.strip().startswith("```"):
					if aBuf:
						aBody.append(inline(" ".join(aBuf)))
						aBuf = []
					h, i = self.list(i, len(mm.group(1))) if mm else self.fence(i)
					aBody.append(h)
					continue
				aBuf.append(x.strip())
				i += 1
			if aBuf:
				aBody.append(inline(" ".join(aBuf)))
			aOut.append("<li>%s</li>" % "".join(aBody))
		aOut.append("</%s>" % aTag)
		return "".join(aOut), i

	def table(self, i):
		aRows = []
		while i < self.n and self.l[i].strip().startswith("|"):
			x = self.l[i].strip()
			aRows.append([c.strip() for c in re.split(r"(?<!\\)\|", x.strip("|"))])
			i += 1
		aHead, aBody = aRows[0], aRows[2:]
		aSort = self.region in ("latest", "results-drawn", "results-lora", "tutos")
		# The state of each model right after its name (the columns on the right scroll out of view on a narrow screen)
		if aSort and aHead[-1] == "Status":
			aHead = [aHead[0], aHead[-1]] + aHead[1:-1]
			aBody = [[r[0], r[-1]] + r[1:-1] if len(r) == len(aRows[0]) else r for r in aBody]
		aCls = "sortable" if aSort else ("history" if self.region == "results" else "")
		aScore = [bool(re.search(r"/ \d+$", h)) for h in aHead]
		# The secondary columns of a table of the models (engine, platforms, cards, the details of an adapter...): not
		# shown as columns, in the popup of the icon after the name of the model
		aSec = [k for k, h in enumerate(aHead) if aHead[0] == "Model" and h in SECONDARY]
		aOut = ['<div class="tablewrap"><table class="%s"><thead><tr>' % aCls]
		for k, h in enumerate(aHead):
			if k not in aSec:
				aOut.append('<th>%s</th>' % inline(h))
		aOut.append("</tr></thead><tbody>")
		aPrev = None
		for r in aBody:
			aModel = re.sub(r" \(decisions drawn\)$", "", plain(r[0])) if r else ""
			aGrp = self.region == "results" and aPrev is not None and aModel != aPrev
			aPrev = aModel
			# A row of the benches before the tutorials: greyed, to compute again
			aObs = any(plain(c).startswith("obsolete") for c in r)
			aOut.append('<tr%s>' % (' class="%s"' % " ".join(x for x in (("grp" if aGrp else ""), ("obsolete" if aObs else "")) if x) if aGrp or aObs else ""))
			aInfo = infoIcon([(aHead[k], r[k]) for k in aSec]) if aSec and len(r) == len(aHead) else ""
			for k, c in enumerate(r):
				if k in aSec and len(r) == len(aHead):
					continue
				p = plain(c)
				m = FRAC.match(p)
				if k < len(aScore) and aScore[k] and m and int(m.group(2)):
					a, b = int(m.group(1)), int(m.group(2))
					aOut.append('<td class="score%s" data-sort="%d"><span class="v">%s</span><span class="track"><span class="bar" style="--p:%.4f"></span></span></td>'
						% (" part" if m.group(3) else "", a, html.escape(p), a / float(b)))
				elif NUM.match(p):
					aOut.append('<td class="num" data-sort="%s">%s</td>' % (p, html.escape(p)))
				elif p == "—":
					aOut.append('<td class="dim" data-sort="">—</td>')
				elif aHead[k] in ("Quantization", "Served by", "How a decision is read") if k < len(aHead) else False:
					# The short form in the cell (before ";", without the parentheses), the whole text on hover
					aShort = re.sub(r"\s+,", ",", re.sub(r"\s*\([^()]*\)", "", p.split(";")[0])).strip()
					aOut.append('<td class="long" data-sort="%s" title="%s">%s</td>' % (html.escape(p), html.escape(p), html.escape(aShort)))
				elif k < len(aHead) and aHead[k] == "Platforms (engine)":
					# One line per platform (<br> of the cell), each kept whole
					aLines = [x.strip() for x in re.split(r"<br\s*/?>", p)]
					aOut.append('<td class="plat" data-sort="%s">%s</td>' % (html.escape(" ".join(aLines)), "<br>".join(html.escape(x) for x in aLines)))
				elif k < len(aHead) and aHead[k] == "Code tested":
					aOut.append('<td class="code" data-sort="%s">%s</td>' % (html.escape(p), "<br>".join(
						re.sub(r"^(\S+) \((.*)$", r'\1 <span class="bn">(\2</span>', html.escape(x if x.endswith(")") or "(" not in x else x + ")"))
						for x in p.split("), "))))
				elif k < len(aHead) and aHead[k] == "Status":
					aKind = "done" if p == "done" else ("obsolete" if p.startswith("obsolete") else ("running" if "running" in p else ("none" if p.startswith("not measured") else "waiting")))
					aIcon = {"done": "✓", "running": "▶", "waiting": "…", "none": "–", "obsolete": "↻"}[aKind]
					aOut.append('<td class="status %s" data-sort="%s" title="%s"><span class="ico" aria-hidden="true">%s</span> %s</td>'
						% (aKind, html.escape(p), html.escape(p), aIcon, html.escape(shortStatus(p))))
				else:
					aOut.append('<td data-sort="%s">%s%s</td>' % (html.escape(p), inline(c), aInfo if k == 0 else ""))
			aOut.append("</tr>")
		aOut.append("</tbody></table></div>")
		return "".join(aOut), i

	def closeModel(self):
		if self.modelOpen:
			self.modelOpen = False
			return "</div></details>"
		return ""

	def render(self, aChart):
		aOut = []
		i = 0
		while i < self.n:
			x = self.l[i]
			s = x.strip()
			if not s:
				i += 1
				continue
			m = re.match(r"^<!--\s*([\w-]+):(begin|end)\s*-->$", s)
			if m:
				aTable = m.group(1) in ("tutos", "latest", "results-drawn", "results", "results-lora", "lora-jobs")
				if m.group(2) == "begin":
					self.region = m.group(1)
					# The explanations of a table (since its heading) go after it, folded
					if aTable:
						self.expl = aOut[self.lastHead:]
						del aOut[self.lastHead:]
				else:
					if self.region == "reports":
						aOut.append(self.closeModel())
					if aTable and self.expl:
						aOut.append('<details class="howto"><summary>How to read this table</summary>%s</details>' % "\n".join(self.expl))
						self.expl = []
					if self.region == "latest":
						aOut.append(aChart)
					self.region = None
				i += 1
				continue
			if s.startswith("<!--"):
				i += 1
				continue
			m = re.match(r"^(#{1,4})\s+(.*)$", x)
			if m:
				aLevel, aText = len(m.group(1)), m.group(2)
				if aLevel == 1:
					self.title = plain(aText)
					aOut.append("<h1>%s</h1>" % inline(aText))
				elif aLevel == 3 and self.region == "reports":
					aOut.append(self.closeModel())
					self.modelOpen = True
					aOut.append('<details class="model" id="%s"><summary><h3>%s</h3></summary><div class="body">' % (slug(aText), inline(aText)))
				else:
					aOut.append(self.closeModel())
					aId = slug(aText)
					if aLevel == 2:
						self.nav.append((aId, plain(aText), 2))
					elif aLevel == 3 and self.nav:
						self.nav.append((aId, plain(aText), 3))
					aOut.append('<h%d id="%s">%s</h%d>' % (aLevel, aId, inline(aText), aLevel))
					self.lastHead = len(aOut)
				i += 1
				continue
			if s.startswith("```"):
				h, i = self.fence(i)
				aOut.append(h)
				continue
			if s.startswith("|") and i + 1 < self.n and re.match(r"^\|[\s|:-]+\|$", self.l[i + 1].strip()):
				h, i = self.table(i)
				aOut.append(h)
				continue
			m = re.match(r"^<details><summary>(.*)</summary>$", s)
			if m:
				aOut.append('<details class="fails"><summary>%s</summary>' % inline(m.group(1)))
				i += 1
				continue
			if s == "</details>":
				aOut.append("</details>")
				i += 1
				continue
			if ITEM.match(x):
				h, i = self.list(i, lead(x))
				aOut.append(h)
				continue
			aPara = []
			while i < self.n and self.l[i].strip() and not ITEM.match(self.l[i]) and not self.l[i].strip().startswith(("|", "#", "```", "<")):
				aPara.append(self.l[i].strip())
				i += 1
			if aPara:
				aOut.append("<p>%s</p>" % inline(" ".join(aPara)))
			else:
				aOut.append("<p>%s</p>" % inline(s))
				i += 1
		aOut.append(self.closeModel())
		return "\n".join(aOut)


def data():
	"""From the results: the series of the chart (models measured whole on the plans with at least two versions of the
	code), the figures of the head of the page"""
	aCases = R.cases()
	aJobs, aRefs = R.jobs(), R.references()
	aAll = {t: R.stats(t, aCases) for t in list(aJobs) + list(aRefs)}
	aSeries, aBest = [], {"plans": None, "heldout": None}
	aMeasured = aWaiting = 0
	for aK, aRuns in R.groups(aJobs, aRefs).items():
		if R.drawn(aRuns[-1][1]):
			continue
		aPts = [(R.version(j), aAll[t]["plans"]["pass"], aAll[t]["plans"]["total"]) for t, j in aRuns if R.complete(aAll[t]["plans"])]
		if any(aAll[t][b]["n"] for t, j in aRuns for b in R.BENCHES):
			aMeasured += 1
		else:
			aWaiting += 1
		if len(aPts) >= 2:
			aSeries.append({"name": R.baseLabel(aRuns[-1][1]), "pts": [[v, p] for v, p, n in aPts]})
		aCh = R.latest(aRuns, aAll)
		for b in ("plans", "heldout"):
			if aCh[b] and R.complete(aAll[aCh[b][0]][b]):
				s = aAll[aCh[b][0]][b]
				aV = (s["pass"], s["total"], R.baseLabel(aRuns[-1][1]), R.version(aCh[b][1]))
				if aBest[b] is None or aV[0] > aBest[b][0][0]:
					aBest[b] = [aV]
				elif aV[0] == aBest[b][0][0]:
					aBest[b].append(aV)
	# Only as many series as colors: the best by their latest score (then the latest version), not the first models of
	# jobs.json (the chart showed the 8 oldest, none above 108, while the table had 111)
	aSeries.sort(key=lambda s: (s["pts"][-1][1], R.vkey(s["pts"][-1][0])), reverse=True)
	for s in aSeries:
		s["of"] = len(aSeries)
	return aSeries[:len(SERIES)], aBest, aMeasured, aWaiting


def chart(aSeries):
	if not aSeries:
		return ""
	aVers = sorted({v for s in aSeries for v, p in s["pts"]}, key=R.vkey)
	aMin = min(p for s in aSeries for v, p in s["pts"])
	aLo = max(0, (aMin - 3) // 5 * 5)
	aHi = 117
	W, H, L, T, Rm, B = 760, 300, 44, 16, 16, 34
	pw, ph = W - L - Rm, H - T - B

	def X(v):
		return L + (aVers.index(v) + 0.5) * pw / len(aVers)

	def Y(p):
		return T + ph - (p - aLo) * ph / float(aHi - aLo)
	aSvg = ['<svg viewBox="0 0 %d %d" role="img" aria-labelledby="chartTitle" class="chart">' % (W, H)]
	for g in range(int(aLo), aHi + 1, 5):
		aSvg.append('<line class="grid" x1="%d" x2="%d" y1="%.1f" y2="%.1f"/>' % (L, W - Rm, Y(g), Y(g)))
		aSvg.append('<text class="tick" x="%d" y="%.1f" text-anchor="end" dy="0.32em">%d</text>' % (L - 6, Y(g), g))
	aSvg.append('<line class="grid top" x1="%d" x2="%d" y1="%.1f" y2="%.1f"/>' % (L, W - Rm, Y(aHi), Y(aHi)))
	aSvg.append('<line class="axis" x1="%d" x2="%d" y1="%.1f" y2="%.1f"/>' % (L, W - Rm, T + ph, T + ph))
	for v in aVers:
		aSvg.append('<text class="tick" x="%.1f" y="%d" text-anchor="middle">%s</text>' % (X(v), H - B + 18, v))
	for k, s in enumerate(aSeries):
		aPts = " ".join("%.1f,%.1f" % (X(v), Y(p)) for v, p in s["pts"])
		aSvg.append('<polyline class="line s%d" points="%s"/>' % (k, aPts))
	for k, s in enumerate(aSeries):
		for v, p in s["pts"]:
			aSvg.append('<circle class="dot s%d" cx="%.1f" cy="%.1f" r="4"/>' % (k, X(v), Y(p)))
	aSvg.append('<line id="crosshair" class="cross" x1="0" x2="0" y1="%d" y2="%d" visibility="hidden"/>' % (T, T + ph))
	aSvg.append('<rect id="hit" x="%d" y="%d" width="%d" height="%d" fill="transparent"/>' % (L, T, pw, ph))
	aSvg.append("</svg>")
	aLegend = "".join('<span class="key"><svg width="18" height="10" aria-hidden="true"><line class="line s%d" x1="1" x2="17" y1="5" y2="5"/></svg>%s</span>'
		% (k, html.escape(s["name"])) for k, s in enumerate(aSeries))
	aRows = "".join("<tr><th>%s</th>%s</tr>" % (html.escape(s["name"]), "".join("<td>%s</td>" % dict((v, str(p)) for v, p in s["pts"]).get(v, "—") for v in aVers)) for s in aSeries)
	aJs = {"vers": aVers, "series": aSeries, "x": [X(v) for v in aVers], "L": L, "W": W, "pw": pw}
	return ('<section class="chartbox" id="progress"><h3 id="chartTitle">Plans exact out of 117, by version of the code (old test set, before the tutorials)</h3>'
		'<p class="sub">The %d best by their latest score among the %d models measured whole on the plans on at least two versions (the tables below have all of them). '
		'A dot = a run, a line joins the runs of a model. The axis starts at %d; 2.0.148 = the first campaign. '
		'Not comparable with the decisions drawn (Mistral).</p><div class="legend">%s</div><div class="plot">%s<div id="tip" class="tip" hidden></div></div>'
		'<details class="tableview"><summary>Table view</summary><div class="tablewrap"><table><thead><tr><th>Model</th>%s</tr></thead><tbody>%s</tbody></table></div></details>'
		'<script type="application/json" id="chartData">%s</script></section>') % (
		len(aSeries), aSeries[0].get("of", len(aSeries)), aLo, aLegend, "".join(aSvg), "".join("<th>%s</th>" % v for v in aVers), aRows, json.dumps(aJs).replace("</", "<\\/"))


CSS = """
:root{color-scheme:light;--page:#f9f9f9;--surface:#fff;--ink:#191919;--ink2:#666;--grid:#e7e7e7;--axis:#c2c2c2;
--ring:rgba(11,11,11,.10);--accent:#257de0;--bar:#b6d5f8;--barpart:#e3e3e3;--good:#006c10;--code:#f1f1f1;--hl:#eef5fe;%s}
@media (prefers-color-scheme:dark){:root{color-scheme:dark;--page:#0b0b0b;--surface:#191919;--ink:#efefef;--ink2:#9c9c9c;
--grid:#303030;--axis:#474747;--ring:rgba(255,255,255,.10);--accent:#338ced;--bar:#1b4a86;--barpart:#333;--good:#53c556;
--code:#262626;--hl:#13243a;%s}}
*{box-sizing:border-box}html{scroll-behavior:smooth;scroll-padding-top:12px}
body{margin:0;background:var(--page);color:var(--ink);font:14px/1.5 system-ui,-apple-system,"Segoe UI",sans-serif}
.layout{display:grid;grid-template-columns:220px minmax(0,1fr);min-height:100vh}
nav{position:sticky;top:0;height:100vh;overflow:auto;padding:16px 14px;border-right:1px solid var(--ring);background:var(--surface)}
nav .brand{font-weight:600;margin-bottom:10px}nav a{display:block;color:var(--ink2);text-decoration:none;padding:3px 6px;border-radius:6px}
nav a:hover{background:var(--hl);color:var(--ink)}nav a.l3{padding-left:20px;font-size:13px}nav a.obsolete{opacity:.55}
nav input{width:100%%;margin:12px 0 6px;padding:6px 8px;border:1px solid var(--ring);border-radius:6px;background:var(--page);color:var(--ink)}
nav .hint{font-size:12px;color:var(--ink2)}
main{padding:24px 24px 64px;min-width:0}
h1{font-size:24px;margin:0 0 4px}h2{font-size:19px;margin:36px 0 10px;padding-top:8px;border-top:1px solid var(--ring)}
h3{font-size:16px;margin:24px 0 8px}.updated{color:var(--ink2);margin:0 0 18px}
p,li{max-width:110ch}ul,ol{padding-left:22px}li{margin:2px 0}a{color:var(--accent)}
code{font:12.5px ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;background:var(--code);padding:1px 4px;border-radius:4px}
pre{background:var(--code);padding:10px 12px;border-radius:8px;overflow:auto}pre code{padding:0;background:none}
.tiles{display:flex;gap:12px;flex-wrap:wrap;margin:8px 0 22px}
.tile{background:var(--surface);border:1px solid var(--ring);border-radius:10px;padding:12px 16px;min-width:220px}
.tile .label{color:var(--ink2);font-size:13px}.tile .value{font-size:28px;font-weight:600}.tile .note{color:var(--ink2);font-size:12.5px}
.tablewrap{overflow-x:auto;background:var(--surface);border:1px solid var(--ring);border-radius:10px;margin:10px 0 16px}
table{border-collapse:collapse;font-size:13px;width:100%%}
th,td{padding:5px 7px;text-align:left;vertical-align:top;border-bottom:1px solid var(--grid)}
thead th{position:sticky;top:0;background:var(--surface);color:var(--ink2);font-weight:600;font-size:12.5px;z-index:1}
td:first-child,th:first-child{position:sticky;left:0;background:var(--surface);min-width:220px;z-index:1}
thead th:first-child{z-index:2}tbody tr:hover td{background:var(--hl)}
table.sortable thead th{cursor:pointer;user-select:none}table.sortable thead th:hover{color:var(--ink)}
th[data-dir="asc"]::after{content:" ▲"}th[data-dir="desc"]::after{content:" ▼"}
td.num,td.score{text-align:right;font-variant-numeric:tabular-nums;white-space:nowrap}
td.score{min-width:84px}td.score .v{display:block}
td.score .track{display:block;height:4px;margin-top:3px;background:var(--grid);border-radius:2px;overflow:hidden}
td.score .bar{display:block;height:100%%;width:calc(100%% * var(--p));background:var(--accent);border-radius:2px}
td.score.part .bar{background:var(--axis)}td.score.part .v{color:var(--ink2)}
table.sortable td,table.history td{white-space:nowrap}td.long{white-space:normal!important;min-width:9em;max-width:10em;color:var(--ink2)}
td.code{white-space:nowrap}td.plat{white-space:nowrap!important;font-size:12px;color:var(--ink2);line-height:1.35}td.code .bn{color:var(--ink2);font-size:12px}table.sortable td:first-child,table.history td:first-child{white-space:normal;min-width:9em;max-width:13em}
.info{display:inline-flex;align-items:center;justify-content:center;width:15px;height:15px;margin-left:6px;border:1px solid var(--axis);
border-radius:50%%;color:var(--ink2);font:italic 600 10.5px/1 Georgia,serif;cursor:help;vertical-align:1px;user-select:none}
.info:hover,.info:focus{color:var(--surface);background:var(--accent);border-color:var(--accent);outline:none}
.infopop{position:fixed;z-index:50;max-width:min(560px,calc(100vw - 16px));background:var(--surface);border:1px solid var(--ring);
border-radius:8px;padding:6px 12px;font-size:12.5px;box-shadow:0 6px 18px rgba(0,0,0,.16)}
.infopop .pr{display:grid;grid-template-columns:9.5em 1fr;gap:10px;padding:4px 0;border-bottom:1px solid var(--grid)}
.infopop .pr:last-child{border-bottom:none}.infopop .k{color:var(--ink2)}.infopop .v{line-height:1.4}
details.howto{margin:4px 0 18px}details.howto>summary{cursor:pointer;color:var(--ink2)}
td.dim{color:var(--ink2);text-align:center}
td.status{white-space:normal!important;min-width:8.5em;max-width:13em;color:var(--ink2)}td.status.done{color:var(--ink)}td.status.done .ico{color:var(--good);font-weight:700}
td.status.running .ico{color:var(--accent)}
tr.obsolete td{color:var(--ink2)!important;opacity:.55;background:repeating-linear-gradient(135deg,transparent 0 6px,rgba(128,128,128,.06) 6px 12px)}tr.obsolete td a{color:inherit}tr.obsolete .bar{filter:grayscale(1)}
table.history tr.grp td{border-top:2px solid var(--axis)}
.chartbox{background:var(--surface);border:1px solid var(--ring);border-radius:10px;padding:14px 18px;margin:16px 0}
.chartbox h3{margin:0}.chartbox .sub{color:var(--ink2);margin:2px 0 8px;font-size:13px}
.legend{display:flex;gap:16px;flex-wrap:wrap;font-size:13px;color:var(--ink2)}.key{display:inline-flex;align-items:center;gap:6px}
.plot{position:relative}.chart{width:100%%;max-width:900px;height:auto;display:block}
.chart .grid{stroke:var(--grid);stroke-width:1}.chart .axis{stroke:var(--axis);stroke-width:1}
.chart .tick{fill:var(--ink2);font-size:11px;font-variant-numeric:tabular-nums}
.line{fill:none;stroke-width:2;stroke-linejoin:round;stroke-linecap:round}
.dot{stroke:var(--surface);stroke-width:2}.cross{stroke:var(--axis);stroke-width:1}
%s
.tip{position:absolute;pointer-events:none;background:var(--surface);border:1px solid var(--ring);border-radius:8px;
padding:8px 10px;font-size:12.5px;box-shadow:0 4px 14px rgba(0,0,0,.12);min-width:190px}
.tip .h{color:var(--ink2);margin-bottom:4px}.tip .r{display:flex;align-items:center;gap:8px}.tip .r b{min-width:28px;text-align:right}
.tip .r span{color:var(--ink2)}
details.tableview{margin-top:8px}details.tableview summary{color:var(--ink2);cursor:pointer}
details.model{background:var(--surface);border:1px solid var(--ring);border-radius:10px;margin:8px 0}
details.model>summary{cursor:pointer;padding:8px 14px;list-style:none}details.model>summary::-webkit-details-marker{display:none}
details.model>summary h3{display:inline;margin:0;font-size:15px}details.model>summary::before{content:"▸ ";color:var(--ink2)}
details.model[open]>summary::before{content:"▾ "}details.model>.body{padding:0 18px 12px}
details.fails{margin:8px 0}details.fails summary{cursor:pointer;color:var(--ink2)}
@media (max-width:1800px){th,td{padding:4px 5px}table{font-size:12.5px}td.score{min-width:68px}
td.long{max-width:8.5em}table.sortable td:first-child,table.history td:first-child{min-width:8em;max-width:11em}}
@media (max-width:900px){.layout{grid-template-columns:1fr}nav{position:static;height:auto}}
"""

JS = r"""
(function(){
function openTo(id){var el=document.getElementById(id);if(!el)return;var d=el;while(d){if(d.tagName==='DETAILS')d.open=true;d=d.parentElement;}
 el.scrollIntoView();}
window.addEventListener('hashchange',function(){openTo(decodeURIComponent(location.hash.slice(1)));});
if(location.hash)openTo(decodeURIComponent(location.hash.slice(1)));
document.querySelectorAll('a[href^="#"]').forEach(function(a){a.addEventListener('click',function(){var id=decodeURIComponent(a.getAttribute('href').slice(1));setTimeout(function(){openTo(id);},0);});});
document.querySelectorAll('table.sortable').forEach(function(t){
 var ths=t.tHead.rows[0].cells;
 Array.prototype.forEach.call(ths,function(th,k){th.addEventListener('click',function(){
  var dir=th.dataset.dir==='desc'?'asc':'desc';Array.prototype.forEach.call(ths,function(o){delete o.dataset.dir;});th.dataset.dir=dir;
  var rows=Array.prototype.slice.call(t.tBodies[0].rows);
  var num=rows.every(function(r){var v=r.cells[k]?r.cells[k].dataset.sort:'';return v===''||!isNaN(parseFloat(v));});
  rows.sort(function(a,b){var x=a.cells[k]?a.cells[k].dataset.sort:'',y=b.cells[k]?b.cells[k].dataset.sort:'';
   if(x===''&&y!=='')return 1;if(y===''&&x!=='')return -1;
   var c=num?parseFloat(x)-parseFloat(y):x.localeCompare(y);return dir==='asc'?c:-c;});
  rows.forEach(function(r){t.tBodies[0].appendChild(r);});});});});
var pop=document.createElement('div');pop.className='infopop';pop.hidden=true;document.body.appendChild(pop);
var cur=null,hideT=null;
function place(el){var r=el.getBoundingClientRect();pop.hidden=false;var w=pop.offsetWidth,h=pop.offsetHeight,x=r.left,y=r.bottom+6;
 if(x+w>window.innerWidth-8)x=Math.max(8,window.innerWidth-8-w);if(y+h>window.innerHeight-8)y=Math.max(8,r.top-6-h);
 pop.style.left=x+'px';pop.style.top=y+'px';}
function openPop(el){clearTimeout(hideT);if(cur!==el){cur=el;pop.innerHTML=el.querySelector('.pop').innerHTML;}place(el);}
function closePop(){clearTimeout(hideT);pop.hidden=true;cur=null;}
function later(){clearTimeout(hideT);hideT=setTimeout(closePop,250);}
document.querySelectorAll('.info').forEach(function(el){
 el.addEventListener('mouseenter',function(){openPop(el);});el.addEventListener('mouseleave',later);
 el.addEventListener('focus',function(){openPop(el);});el.addEventListener('blur',later);
 el.addEventListener('click',function(e){e.stopPropagation();if(cur===el&&!pop.hidden)closePop();else openPop(el);});
 el.addEventListener('keydown',function(e){if(e.key==='Enter'||e.key===' '){e.preventDefault();openPop(el);}});});
pop.addEventListener('mouseenter',function(){clearTimeout(hideT);});pop.addEventListener('mouseleave',later);
document.addEventListener('keydown',function(e){if(e.key==='Escape')closePop();});
document.addEventListener('click',function(e){if(!pop.hidden&&!pop.contains(e.target))closePop();});
window.addEventListener('scroll',function(){if(cur&&!pop.hidden)place(cur);},true);
var f=document.getElementById('filter');
if(f)f.addEventListener('input',function(){var q=f.value.toLowerCase();
 document.querySelectorAll('details.model').forEach(function(d){d.style.display=!q||d.querySelector('summary').textContent.toLowerCase().indexOf(q)>=0?'':'none';});});
var dataEl=document.getElementById('chartData');
if(dataEl){var D=JSON.parse(dataEl.textContent),svg=document.querySelector('svg.chart'),hit=document.getElementById('hit'),
 cross=document.getElementById('crosshair'),tip=document.getElementById('tip');
 function show(evt){var pt=svg.createSVGPoint();pt.x=evt.clientX;pt.y=evt.clientY;var p=pt.matrixTransform(svg.getScreenCTM().inverse());
  var k=0,best=1e9;D.x.forEach(function(x,i){var d=Math.abs(x-p.x);if(d<best){best=d;k=i;}});
  cross.setAttribute('x1',D.x[k]);cross.setAttribute('x2',D.x[k]);cross.setAttribute('visibility','visible');
  while(tip.firstChild)tip.removeChild(tip.firstChild);
  var h=document.createElement('div');h.className='h';h.textContent='Code '+D.vers[k];tip.appendChild(h);
  D.series.forEach(function(s,i){var r=document.createElement('div');r.className='r';
   var key=document.createElementNS('http://www.w3.org/2000/svg','svg');key.setAttribute('width','14');key.setAttribute('height','8');
   var ln=document.createElementNS('http://www.w3.org/2000/svg','line');ln.setAttribute('class','line s'+i);ln.setAttribute('x1','1');ln.setAttribute('x2','13');ln.setAttribute('y1','4');ln.setAttribute('y2','4');key.appendChild(ln);
   var v=null;s.pts.forEach(function(q){if(q[0]===D.vers[k])v=q[1];});
   var b=document.createElement('b');b.textContent=v===null?'—':v;var n=document.createElement('span');n.textContent=s.name;
   r.appendChild(key);r.appendChild(b);r.appendChild(n);tip.appendChild(r);});
  tip.hidden=false;var box=svg.getBoundingClientRect(),sx=box.width/D.W,left=D.x[k]*sx+12;
  if(left+tip.offsetWidth>box.width)left=D.x[k]*sx-tip.offsetWidth-12;tip.style.left=left+'px';tip.style.top='8px';}
 hit.addEventListener('pointermove',show);hit.addEventListener('pointerleave',function(){tip.hidden=true;cross.setAttribute('visibility','hidden');});}
})();
"""


def write():
	aMd = open(R.MODELS_MD, encoding="utf-8").read()
	aSeries, aBest, aMeasured, aWaiting = data()
	aPage = Page(aMd.split("\n"))
	aBody = aPage.render(chart(aSeries))
	aLightVars = "".join("--s%d:%s;" % (k, c[0]) for k, c in enumerate(SERIES))
	aDarkVars = "".join("--s%d:%s;" % (k, c[1]) for k, c in enumerate(SERIES))
	aSeriesCss = "".join(".line.s%d{stroke:var(--s%d)}.dot.s%d{fill:var(--s%d)}" % (k, k, k, k) for k in range(len(SERIES)))

	def tile(aLabel, aBestOf):
		if not aBestOf:
			return ""
		a = aBestOf[0]
		aNote = "%s · %s" % (a[2], a[3]) + (" (and %d other%s)" % (len(aBestOf) - 1, "s" if len(aBestOf) > 2 else "") if len(aBestOf) > 1 else "")
		return '<div class="tile"><div class="label">%s</div><div class="value">%d / %d</div><div class="note">%s</div></div>' % (aLabel, a[0], a[1], html.escape(aNote))
	# The bench of the tutorials (since 2.0.181) first: the best steps right of its table
	aTuto = ""
	m = re.search(r"<!-- tutos:begin -->(.*?)<!-- tutos:end -->", aMd, re.S)
	if m:
		aR = [[c.strip() for c in l.strip().strip("|").split("|")] for l in m.group(1).strip().splitlines()[2:] if l.startswith("|")]
		aR = [(int(x[3].split("/")[0]), int(x[3].split("/")[1]), x[0]) for x in aR if len(x) > 3 and "/" in x[3]]
		if aR:
			b = max(aR)
			aTuto = '<div class="tile"><div class="label">Tutorials: steps right, best</div><div class="value">%d / %d</div><div class="note">%s</div></div>' % (b[0], b[1], html.escape(b[2]))
	aTiles = ('<div class="tiles">' + aTuto + '%s%s<div class="tile"><div class="label">Models</div><div class="value">%d</div>'
		'<div class="note">measured, %d waiting in the queue</div></div></div>') % (
		tile("Plans exact, best (old test set)", aBest["plans"]), tile("Held-out, best (old test set)", aBest["heldout"]), aMeasured, aWaiting)
	# The results first, right after the introduction (the file keeps them after the method)
	aParts = re.split(r'(?=<h2 id=")', aBody)
	aRes = [x for x in aParts if x.startswith('<h2 id="results"')]
	if aRes and len(aParts) > 2:
		aParts.remove(aRes[0])
		aParts.insert(1, aRes[0])
		aBody = "".join(aParts)
		# The sub-sections of the results (the models whose decisions are drawn, those optimized by a LoRA adapter...)
		# go with it: the entries of level 3 that follow it in the file, up to the next section
		aRes3 = []
		aIn = False
		for x in aPage.nav:
			if x[2] == 2:
				aIn = x[0] == "results"
			elif aIn:
				aRes3.append(x)
		aPage.nav = [x for x in aPage.nav if x not in aRes3]
		aPage.nav.sort(key=lambda x: 0 if x[0] == "results" else 1)
		aPage.nav[1:1] = aRes3
	aUpd = time.strftime("%Y-%m-%d %H:%M", time.localtime(os.path.getmtime(R.MODELS_MD)))
	# The head of the page after the title
	aBody = aBody.replace("</h1>", '</h1>\n<p class="updated">Made from MODELS.md (%s) by real/models_html.py.</p>\n%s' % (aUpd, aTiles), 1)
	aNav = "".join('<a class="l%d" href="#%s">%s</a>' % (lv, i, html.escape(t)) for i, t, lv in aPage.nav)
	# The chart follows the main table of the benches before the tutorials: its entry after that section (obsolete as it)
	aOld = [x for x in aPage.nav if x[1].startswith("The benches before")]
	aEntry = '<a class="l3 obsolete" href="#progress">Progress by version (old test set)</a>'
	if aOld:
		aPrev = '<a class="l%d" href="#%s">%s</a>' % (aOld[0][2], aOld[0][0], html.escape(aOld[0][1]))
		aNav = aNav.replace(aPrev, aPrev + aEntry, 1)
	else:
		aNav = aNav.replace('href="#results">Results</a>', 'href="#results">Results</a>' + aEntry, 1)
	aHtml = ('<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
		'<title>%s</title><style>%s</style></head><body><div class="layout"><nav aria-label="Sections"><div class="brand">AI assistant models</div>%s'
		'<input id="filter" type="search" placeholder="Filter the runs (Report per model)" aria-label="Filter the runs">'
		'<div class="hint">A link of a table opens the section of that run.</div></nav><main>%s</main></div><script>%s</script></body></html>') % (
		html.escape(aPage.title), CSS % (aLightVars, aDarkVars, aSeriesCss), aNav, aBody, JS)
	with open(OUT + ".tmp", "w", encoding="utf-8") as f:
		f.write(aHtml)
	os.replace(OUT + ".tmp", OUT)
	return OUT


if __name__ == "__main__":
	print(write())
