#!/usr/bin/env python3
"""
The world of the benches on the REAL application (run_real_bench.sh): the projects of projects.json as real .3De files with
real medias, and the files of the disk the requests name (~/Videos/Lac miroir alpin_2.mp4, the projects Corbier, Coaster,
Mountain, Vienne, Demos/Remix...), so that the assistant sees the application as a user has it (window, thumbnails, film strips)
and acts on it for real.

    tools/assistant_bench/real/make_world.py [-f]

Output: tools/assistant_bench/real/world/home = the content of the home folder of a run (gitignored), copied before
each case. The medias are short extracts (10 to 20 s, 540 lines) made by ffmpeg from the demos of the application
(~/3Denlive/Demos: Surf.jpg, Corbier.jpg, the stereo pair of DemoLogo, the videos of Remix and CorbierDoublage...);
a source missing: a synthetic picture / sound of ffmpeg instead. -f: everything made again.
Each world of projects.json -> its project (WORLDS); its medias / clips / lines are those of projects.json.
"""
import json, os, shutil, subprocess, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
OUT = os.path.join(BENCH, "real", "world")
HOME = os.path.join(OUT, "home")
TDE = os.path.join(HOME, "3Denlive")
MEDIA = os.path.join(OUT, "media")
DEMOS = os.path.expanduser("~/3Denlive/Demos")
FFMPEG = os.path.join(ROOT, "distrib", "ffmpeg", "ffmpeg-amd64")
if not os.path.exists(FFMPEG):
	FFMPEG = shutil.which("ffmpeg")
FORCE = "-f" in sys.argv

# The world of projects.json -> the folder of its project under ~/3Denlive (None: a new project, never saved)
WORLDS = {"demo": "Corbier", "trip": "Savoie", "board": "Assistant", "library": "TestAssistant", "jasmine": "TestAssistant", "empty": None,
		  # The worlds of the training bench (cases_train.json, lora/make_train_cases.py): never those of the held-out
		  "studio": "Studio", "album": "Album"}
EMPTY_DIR = ".bench/Empty"

W, H = 960, 540


def ff(*aArgs):
	aCmd = [FFMPEG, "-hide_banner", "-loglevel", "error", "-y"] + list(aArgs)
	subprocess.run(aCmd, check=True)


def src(aRel):
	aP = os.path.join(DEMOS, aRel)
	return aP if os.path.exists(aP) else None


def still_video(aOut, aImage, aSec, aSbsRight=None, aCrossed=False):
	"""A slow zoom on a still image (a stereo pair: both views side by side, left first; crossed: right first)"""
	aZoom = "zoompan=z='min(zoom+0.0006,1.15)':d=%d:x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':s=%dx%d:fps=15" % (aSec * 15, W, H)
	if aImage is None:
		aIn = ["-f", "lavfi", "-i", "testsrc2=s=%dx%d:r=15" % (W, H)]
		aF = "[0:v]format=yuv420p[v]" if aSbsRight is None else "[0:v]split[a][b];[a][b]hstack,format=yuv420p[v]"
		ff(*aIn, "-filter_complex", aF, "-map", "[v]", "-t", str(aSec), "-c:v", "libx264", "-crf", "26", "-preset", "veryfast", aOut)
		return
	aCrop = "scale=-2:1200,crop='min(iw,ih*16/9)':'min(ih,iw*9/16)',"
	if aSbsRight is None:
		ff("-loop", "1", "-i", aImage, "-filter_complex", "[0:v]" + aCrop + aZoom + ",format=yuv420p[v]", "-map", "[v]",
		   "-t", str(aSec), "-c:v", "libx264", "-crf", "26", "-preset", "veryfast", aOut)
		return
	aPair = "[l][r]hstack" if not aCrossed else "[r][l]hstack"
	ff("-loop", "1", "-i", aImage, "-loop", "1", "-i", aSbsRight, "-filter_complex",
	   "[0:v]" + aCrop + aZoom + "[l];[1:v]" + aCrop + aZoom + "[r];" + aPair + ",format=yuv420p[v]", "-map", "[v]",
	   "-t", str(aSec), "-c:v", "libx264", "-crf", "26", "-preset", "veryfast", aOut)


def clip_video(aOut, aSource, aStart, aSec, aSbs=False, aCrossed=False, aCodec="h264", aSound=True):
	"""An extract of a video (aSbs: the same frames twice, the right view 12 pixels further: a stereo file)"""
	if aSource is None:
		still_video(aOut, None, aSec, aSbsRight="x" if aSbs else None)
		return
	aScale = "scale=%d:%d:force_original_aspect_ratio=increase,crop=%d:%d,fps=15" % (W, H, W, H)
	if aSbs:
		aF = "[0:v]%s,split[a][b];[b]crop=iw-12:ih:12:0,pad=iw+12:ih:0:0[c];%s,format=yuv420p[v]" % (aScale, "[c][a]hstack" if aCrossed else "[a][c]hstack")
	else:
		aF = "[0:v]%s,format=yuv420p[v]" % aScale
	aV = ["-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-b:v", "600k"] if aCodec == "vp9" else \
		["-c:v", "libx264", "-crf", "26", "-preset", "veryfast"]
	aA = (["-map", "0:a:0?", "-c:a", "libopus" if aCodec == "vp9" else "aac", "-b:a", "96k"] if aSound else ["-an"])
	ff("-ss", str(aStart), "-i", aSource, "-filter_complex", aF, "-map", "[v]", *aA, "-t", str(aSec), *aV, aOut)


def sound(aOut, aSource, aStart, aSec):
	if aSource is None:
		ff("-f", "lavfi", "-i", "sine=frequency=440:sample_rate=48000", "-t", str(aSec), aOut)
		return
	ff("-ss", str(aStart), "-i", aSource, "-vn", "-map", "0:a:0", "-t", str(aSec), "-ac", "2", "-ar", "48000", aOut)


def image(aOut, aSource, aWidth=1600):
	if aSource is None:
		ff("-f", "lavfi", "-i", "testsrc2=s=1600x900", "-frames:v", "1", aOut)
		return
	ff("-i", aSource, "-vf", "scale=%d:-2" % aWidth, "-frames:v", "1", aOut)


def anaglyph(aOut, aLeft, aRight):
	if aLeft is None:
		image(aOut, None)
		return
	ff("-i", aLeft, "-i", aRight, "-filter_complex",
	   "[0:v]scale=1600:-2,format=rgb24,extractplanes=r[lr];[1:v]scale=1600:-2,format=rgb24,extractplanes=g+b[rg][rb];"
	   "[rg][rb][lr]mergeplanes=0x001020:gbrp,format=rgb24",
	   "-frames:v", "1", aOut)


def medias():
	"""The medias of the worlds and of the disk, made once (-f: again)"""
	os.makedirs(MEDIA, exist_ok=True)
	surf, corbier = src("Demo2D3DScene/Surf.jpg"), src("Demo2D3DScene/Corbier.jpg")
	vl, vr = src("DemoLogo/Vienne2L_20201117_140643.jpg"), src("DemoLogo/Vienne2R_20201117_140653.jpg")
	heart = src("Remix/Jasmine Rae - Heartbeat.webm")
	remix = src("Remix/Jasmine Rae - Heartbeat remix.mp4")
	ski = src("CorbierDoublage/Les 50 ans de la station du Corbier en Savoie.mp4")
	anim = src("StereoMasque/AI-Anim_0001_P.mp4")
	music = src("DemoLogo/Inspired.mp3")
	todo = [
		("Beach.mp4", lambda p: still_video(p, surf, 14)),
		("Forest.mp4", lambda p: still_video(p, vl, 12, vr)),
		("Ski_SBS.mp4", lambda p: clip_video(p, ski, 20, 20, aSbs=True)),
		("Heartbeat.webm", lambda p: clip_video(p, heart, 30, 20, aCodec="vp9")),
		("Jasmine clip.mp4", lambda p: clip_video(p, heart, 60, 20)),
		("Lake.jpg", lambda p: image(p, corbier)),
		("Music.mp3", lambda p: sound(p, music, 0, 30) if music is None else ff("-i", music, "-t", "30", "-c:a", "libmp3lame", "-b:a", "128k", p)),
		("Voice.wav", lambda p: sound(p, ski, 5, 12)),
		("Coaster_SBS.mp4", lambda p: clip_video(p, anim, 0, 5, aSound=False) if anim is None else ff("-stream_loop", "1", "-i", anim, "-vf", "scale=%d:%d,fps=15,format=yuv420p" % (2 * W, H), "-an", "-t", "10", "-c:v", "libx264", "-crf", "26", "-preset", "veryfast", p)),
		("Mountain.jpg", lambda p: image(p, corbier, 1280)),
		("Sea_sunset.mp4", lambda p: still_video(p, surf, 10)),
		# The files of the disk the requests name
		("Ski.mp4", lambda p: clip_video(p, ski, 40, 10)),
		("Lac_SBS.mp4", lambda p: still_video(p, vl, 8, vr)),
		("intro.mp3", lambda p: sound(p, music, 30, 12) if music is None else ff("-ss", "30", "-i", music, "-t", "12", "-c:a", "libmp3lame", "-b:a", "128k", p)),
		("rotcyan.png", lambda p: anaglyph(p, vl, vr)),
		("jardin.jpg", lambda p: image(p, surf)),
		("gara.mp4", lambda p: clip_video(p, ski, 60, 8)),
		("rio_X.mp4", lambda p: still_video(p, vl, 8, vr, aCrossed=True)),
		("left.mp4", lambda p: still_video(p, vl, 8)),
		("right.mp4", lambda p: still_video(p, vr, 8)),
		("dog.mp4", lambda p: clip_video(p, ski, 80, 8)),
		("Heartbeat remix.mp4", lambda p: ff("-ss", "30", "-i", remix, "-map", "0", "-t", "20", "-c", "copy", p) if remix else clip_video(p, None, 0, 20)),
		("Heartbeat original.webm", lambda p: ff("-ss", "30", "-i", heart, "-t", "20", "-c", "copy", p) if heart else clip_video(p, None, 0, 20, aCodec="vp9")),
	]
	# The medias of the plans / held-out / help worlds (2.0.180): the demos of the application under their ORIGINAL names,
	# what the requests say of them is what they show (Corbier.jpg = a panorama of the ski resort, Surf.jpg = a
	# snowboarder, the archive video of Le Corbier in black and white, the real roller coaster anaglyph in HLG...)
	coaster = os.path.expanduser("~/3Denlive/Coaster/Coaster Kondaa Walibi HDR POV.webm")
	coaster = coaster if os.path.exists(coaster) else None
	lac = src("StereoMasque/Lac miroir alpin_2.mp4")
	sleigh = src("AI-Anim-Inpainting/AI_20261113_115150.mp4")
	voice = src("CorbierDoublage/Les 50 ans de la station du Corbier en Savoie - EN_2.wav")
	# Demos of the web site not in ~/3Denlive/Demos (DemoTransparency, DemoFraming), copied there once
	dl = os.path.join(OUT, "sources")
	def extra(aRel):
		aP = os.path.join(dl, aRel)
		return aP if os.path.exists(aP) else None
	clown, nyl, nyr = extra("ClownX.jpg"), extra("NY_L_0017.JPG"), extra("NY_R_0017.JPG")
	todo += [
		("Corbier.jpg", lambda p: image(p, corbier, 1920)),
		("Surf.jpg", lambda p: image(p, surf, 1920)),
		("Les 50 ans de la station du Corbier en Savoie.mp4", lambda p: clip_video(p, ski, 20, 20)),
		("Inspired.mp3", lambda p: ff("-i", music, "-t", "30", "-c:a", "libmp3lame", "-b:a", "128k", p) if music else sound(p, None, 0, 30)),
		("Lac miroir alpin_2.mp4", lambda p: shutil.copy2(lac, p) if lac else still_video(p, None, 5, aSbsRight="x")),
		("Les 50 ans de la station du Corbier en Savoie - EN_2.wav", lambda p: sound(p, voice, 5, 12)),
		("Coaster Kondaa Walibi HDR POV.webm", lambda p: ff("-ss", "30", "-i", coaster, "-t", "12", "-vf", "scale=1280:720:flags=lanczos,fps=25",
			"-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-b:v", "3M", "-pix_fmt", "yuv444p10le",
			"-color_primaries", "bt2020", "-color_trc", "arib-std-b67", "-colorspace", "bt2020nc", "-c:a", "libopus", "-b:a", "96k", p)
			if coaster else clip_video(p, None, 0, 12, aCodec="vp9")),
		("Coaster Kondaa Walibi HDR POV.png", lambda p: ff("-ss", "40", "-i", coaster, "-vf", "scale=1280:720", "-frames:v", "1", p) if coaster else anaglyph(p, vl, vr)),
		("Jasmine Rae - Heartbeat.webm", lambda p: clip_video(p, heart, 30, 20, aCodec="vp9")),
		("Jasmine Rae - Heartbeat remix.mp4", lambda p: ff("-ss", "30", "-i", remix, "-map", "0", "-t", "20", "-c", "copy", p) if remix else clip_video(p, None, 0, 20)),
		("AI_20261113_115150.mp4", lambda p: shutil.copy2(sleigh, p) if sleigh else clip_video(p, None, 0, 5)),
		("ClownX.jpg", lambda p: shutil.copy2(clown, p) if clown else still_video(p, None, 1)),
		("NY_L_0017.JPG", lambda p: image(p, nyl, 1600)),
		("NY_R_0017.JPG", lambda p: image(p, nyr, 1600)),
		("Vienne2L_20201117_140643.jpg", lambda p: image(p, vl, 1920)),
		("Vienne2R_20201117_140653.jpg", lambda p: image(p, vr, 1920)),
		# The files of the tutorials (tutos/tutos.json), demos of the web site under their names and formats
		("Corbier video 12s.mp4", lambda p: clip_video(p, ski, 20, 12)),
		("LEFT.JPG", lambda p: image(p, extra("LEFT.JPG"), 1600)),
		("RIGHT.JPG", lambda p: image(p, extra("RIGHT.JPG"), 1600)),
		("GirlJump.jpg", lambda p: ff("-i", extra("GirlJump.jpg"), "-vf", "scale=-2:1440", "-frames:v", "1", p)),
		("20240111_103226.jpg", lambda p: image(p, extra("20240111_103226.jpg"), 1920)),
		("20170313-112836_islande__L0-R0.mpo", lambda p: shutil.copy2(extra("20170313-112836_islande__L0-R0.mpo"), p)),
		("Ouroboros.mp3", lambda p: ff("-i", extra("Ouroboros.mp3"), "-t", "40", "-c:a", "libmp3lame", "-b:a", "128k", p)),
	]
	for aName, aMake in todo:
		aP = os.path.join(MEDIA, aName)
		if FORCE or not os.path.exists(aP):
			print("make", aName, flush=True)
			aMake(aP)


def duration_ms(aPath):
	r = subprocess.run([FFMPEG.replace("ffmpeg-amd64", "ffmpeg-amd64"), "-hide_banner", "-i", aPath], capture_output=True, text=True)
	for aL in r.stderr.splitlines():
		aL = aL.strip()
		if aL.startswith("Duration:"):
			h, m, s = aL.split()[1].rstrip(",").split(":")
			return int(round((int(h) * 3600 + int(m) * 60 + float(s)) * 1000))
	return 5000


UID = [1797000000000]


def uid():
	UID[0] += 1
	return UID[0]


def enc(aText):
	"""Shape.encode(): '=' then the text, spaces as '+' (the encoding of the names in the projects)"""
	return "=" + aText.replace("%", "%25").replace("+", "%2B").replace(" ", "+")


def base_media(aTag, aU, aStereo, aPathL, aPathR, aMs, aExtra=""):
	return ("\t\t<%s>\n\t\t\t<UID>%d</UID>\n\t\t\t<stereo>%d</stereo>\n\t\t\t<pathL>%s</pathL>\n\t\t\t<pathR>%s</pathR>\n"
			"\t\t\t<rotateL>0</rotateL>\n\t\t\t<rotateR>0</rotateR>\n\t\t\t<durationMS>%d</durationMS>\n\t\t\t<anamorphW>1</anamorphW>\n%s\t\t</%s>\n"
			% (aTag, aU, aStereo, aPathL, aPathR, aMs, aExtra, aTag))


LOGO_MODEL = """			<Model3D>
				<name>%s</name>
				<target>0.0;0.5;-0.09999999925494193</target>
				<yaw>35.0</yaw>
				<pitch>25.0</pitch>
				<distance>8.39417063605316</distance>
				<fov>40.0</fov>
				<depth>0.035</depth>
				<spin>0.0</spin>
				<lamp>0;0.0;50.0;6.0</lamp>
				<lastId>2</lastId>
				<Object3D>
					<id>2</id>
					<type>Group</type>
					<pos>0.0;0.5;-0.075</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.0;1.0;1.0</scale>
					<color>4886745</color>
				</Object3D>
				<Object3D>
					<id>0</id>
					<type>Cube</type>
					<parent>2</parent>
					<pos>0.0;0.0;-0.075</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>5.5;1.6000000000000003;0.3</scale>
					<color>4886745</color>
					<texture>bmp:wood/Wood066</texture>
					<color2>16777215</color2>
					<texRepeat>1.0;1.0</texRepeat>
					<texOffset>0.0;0.0</texOffset>
					<texScale>100.0</texScale>
					<texRot>0.0</texRot>
				</Object3D>
				<Object3D>
					<id>1</id>
					<type>Text</type>
					<parent>2</parent>
					<pos>0.0;0.0;0.075</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.0;1.0;1.0</scale>
					<color>15229004</color>
					<texture>bmp:brushed/BrushedAluminum</texture>
					<color2>16777215</color2>
					<texRepeat>1.0;1.0</texRepeat>
					<texOffset>0.0;0.0</texOffset>
					<texScale>100.0</texScale>
					<texRot>0.0</texRot>
					<text>%s</text>
					<fontName>=Roboto</fontName>
					<bold>false</bold>
					<italic>false</italic>
					<extrusion>0.2</extrusion>
				</Object3D>
			</Model3D>
"""

STATUE_MODEL = """			<Model3D>
				<name>=Statue</name>
				<target>0.0;1.0;0.0</target>
				<yaw>35.0</yaw>
				<pitch>15.0</pitch>
				<distance>7.0</distance>
				<fov>40.0</fov>
				<depth>0.035</depth>
				<spin>0.0</spin>
				<lamp>0;0.0;50.0;6.0</lamp>
				<lastId>3</lastId>
				<Object3D>
					<id>3</id>
					<type>Group</type>
					<pos>0.0;0.0;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.0;1.0;1.0</scale>
					<color>11184810</color>
				</Object3D>
				<Object3D>
					<id>0</id>
					<type>Cube</type>
					<parent>3</parent>
					<pos>0.0;0.25;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.4;0.5;1.4</scale>
					<color>9474192</color>
				</Object3D>
				<Object3D>
					<id>1</id>
					<type>Cylinder</type>
					<parent>3</parent>
					<pos>0.0;1.1;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>0.6;1.2;0.6</scale>
					<color>13421772</color>
				</Object3D>
				<Object3D>
					<id>2</id>
					<type>Sphere</type>
					<parent>3</parent>
					<pos>0.0;2.0;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>0.6;0.6;0.6</scale>
					<color>13421772</color>
				</Object3D>
			</Model3D>
"""


TITLE_MODEL = """			<Model3D>
				<name>%s</name>
				<target>0.0;0.5;0.0</target>
				<yaw>20.0</yaw>
				<pitch>10.0</pitch>
				<distance>9.0</distance>
				<fov>40.0</fov>
				<depth>0.035</depth>
				<spin>0.0</spin>
				<lamp>0;0.0;50.0;6.0</lamp>
				<lastId>1</lastId>
				<Object3D>
					<id>0</id>
					<type>Text</type>
					<pos>0.0;0.5;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.0;1.0;1.0</scale>
					<color>16777215</color>
					<text>%s</text>
					<fontName>=Roboto</fontName>
					<bold>true</bold>
					<italic>false</italic>
					<extrusion>0.2</extrusion>
				</Object3D>
			</Model3D>
"""

SNOWMAN_MODEL = """			<Model3D>
				<name>%s</name>
				<target>0.0;1.1;0.0</target>
				<yaw>30.0</yaw>
				<pitch>12.0</pitch>
				<distance>6.5</distance>
				<fov>40.0</fov>
				<depth>0.035</depth>
				<spin>0.0</spin>
				<lamp>0;0.0;50.0;6.0</lamp>
				<lastId>5</lastId>
				<Object3D>
					<id>5</id>
					<type>Group</type>
					<pos>0.0;0.0;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.0;1.0;1.0</scale>
					<color>16777215</color>
				</Object3D>
				<Object3D>
					<id>0</id>
					<type>Sphere</type>
					<parent>5</parent>
					<pos>0.0;0.55;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>1.1;1.1;1.1</scale>
					<color>16777215</color>
				</Object3D>
				<Object3D>
					<id>1</id>
					<type>Sphere</type>
					<parent>5</parent>
					<pos>0.0;1.45;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>0.8;0.8;0.8</scale>
					<color>16777215</color>
				</Object3D>
				<Object3D>
					<id>2</id>
					<type>Sphere</type>
					<parent>5</parent>
					<pos>0.0;2.1;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>0.55;0.55;0.55</scale>
					<color>16777215</color>
				</Object3D>
				<Object3D>
					<id>3</id>
					<type>Cone</type>
					<parent>5</parent>
					<pos>0.0;2.1;0.35</pos>
					<rot>90.0;0.0;0.0</rot>
					<scale>0.1;0.3;0.1</scale>
					<color>16744448</color>
				</Object3D>
				<Object3D>
					<id>4</id>
					<type>Cylinder</type>
					<parent>5</parent>
					<pos>0.0;2.45;0.0</pos>
					<rot>0.0;0.0;0.0</rot>
					<scale>0.45;0.35;0.45</scale>
					<color>2105376</color>
				</Object3D>
			</Model3D>
"""


def title_shapes(aText):
	return ("\t\t\t<libName>%s</libName>\n\t\t\t<Shape>\n\t\t\t\t<id>0</id>\n\t\t\t\t<type>10</type>\n"
			"\t\t\t\t<pts>0.25,0.40;0.75,0.40;0.75,0.60;0.25,0.60</pts>\n\t\t\t\t<filled>true</filled>\n\t\t\t\t<fillColor>-1</fillColor>\n"
			"\t\t\t\t<stroked>true</stroked>\n\t\t\t\t<strokeColor>-16777216</strokeColor>\n\t\t\t\t<strokeWidth>0.006</strokeWidth>\n"
			"\t\t\t\t<strokeStyle>0</strokeStyle>\n\t\t\t\t<depth>-0.0255</depth>\n\t\t\t\t<opacity>1.0</opacity>\n\t\t\t\t<hidden>false</hidden>\n"
			"\t\t\t\t<text>%s</text>\n\t\t\t\t<fontName>=Roboto</fontName>\n\t\t\t\t<bold>true</bold>\n\t\t\t\t<italic>false</italic>\n"
			"\t\t\t\t<align>1</align>\n\t\t\t</Shape>\n" % (enc(aText), enc(aText)))


ALIGNER = """					<Processors>
						<StereoAligner>
							<secureCropLeft>false</secureCropLeft>
							<secureCropRight>false</secureCropRight>
							<secureCropTop>true</secureCropTop>
							<secureCropBottom>true</secureCropBottom>
							<secureResize>true</secureResize>
							<showSecureCropBox>true</showSecureCropBox>
							<xL>0.0</xL>
							<yL>0.0</yL>
							<xR>0.0</xR>
							<yR>0.0</yR>
							<wL>1.0</wL>
							<hL>1.0</hL>
							<wR>1.0</wR>
							<hR>1.0</hR>
							<rL>0.0</rL>
							<rR>0.0</rR>
							<time>0</time>
						</StereoAligner>
					</Processors>
"""


def clip_xml(aMediaUid, aStart, aEnd, aFadeIn=0, aFadeOut=0, aVideo=True):
	return ("\t\t\t\t<Clip>\n\t\t\t\t\t<UID>%d</UID>\n\t\t\t\t\t<Media UID='%d'>\n\t\t\t\t\t\t<startTimeMS>%d</startTimeMS>\n"
			"\t\t\t\t\t\t<shiftTimeMS>0</shiftTimeMS>\n\t\t\t\t\t\t<durationMS>%d</durationMS>\n\t\t\t\t\t\t<keysShiftMS>0</keysShiftMS>\n"
			"\t\t\t\t\t\t<fadeInMS>%d</fadeInMS>\n\t\t\t\t\t\t<fadeOutMS>%d</fadeOutMS>\n\t\t\t\t\t</Media>\n%s\t\t\t\t\t<soundOn>true</soundOn>\n\t\t\t\t</Clip>\n"
			% (uid(), aMediaUid, int(aStart * 1000), int((aEnd - aStart) * 1000), aFadeIn, aFadeOut,
			   ALIGNER if aVideo else "\t\t\t\t\t<Processors>\n\t\t\t\t\t</Processors>\n"))


# The medias of the worlds: name -> (kind of block, file in MEDIA, stereo layout)
MEDIA_DEFS = {
	"Beach.mp4": ("movie", "Beach.mp4", 0),
	"Forest.mp4": ("movie", "Forest.mp4", 2),
	"Ski_SBS.mp4": ("movie", "Ski_SBS.mp4", 2),
	"Heartbeat.webm": ("movie", "Heartbeat.webm", 0),
	"Jasmine clip.mp4": ("movie", "Jasmine clip.mp4", 0),
	"Lake.jpg": ("image", "Lake.jpg", 0),
	"Music.mp3": ("audio", "Music.mp3", 0),
	"Voice.wav": ("audio", "Voice.wav", 0),
	"Coaster_SBS.mp4": ("movie", "Coaster_SBS.mp4", 2),
	"Mountain.jpg": ("image", "Mountain.jpg", 0),
	"Sea_sunset.mp4": ("movie", "Sea_sunset.mp4", 0),
	"Heartbeat remix.mp4": ("movie", "Heartbeat remix.mp4", 0),
	"Heartbeat original.webm": ("movie", "Heartbeat original.webm", 0),
	# The worlds of the plans / held-out / help benches: original names of the demos
	"Corbier.jpg": ("image", "Corbier.jpg", 0),
	"Surf.jpg": ("image", "Surf.jpg", 0),
	"Les 50 ans de la station du Corbier en Savoie.mp4": ("movie", "Les 50 ans de la station du Corbier en Savoie.mp4", 0),
	"Inspired.mp3": ("audio", "Inspired.mp3", 0),
	"Lac miroir alpin_2.mp4": ("movie", "Lac miroir alpin_2.mp4", 0),
	"Les 50 ans de la station du Corbier en Savoie - EN_2.wav": ("audio", "Les 50 ans de la station du Corbier en Savoie - EN_2.wav", 0),
	"Coaster Kondaa Walibi HDR POV.webm": ("movie", "Coaster Kondaa Walibi HDR POV.webm", 0, "\t\t\t<anaglyph>redCyan</anaglyph>\n"),
	"Jasmine Rae - Heartbeat.webm": ("movie", "Jasmine Rae - Heartbeat.webm", 0),
	"Jasmine Rae - Heartbeat remix.mp4": ("movie", "Jasmine Rae - Heartbeat remix.mp4", 0),
	# A stereo pair of two files: "<left> / <right>"
	"Vienne2L_20201117_140643.jpg": ("pair", "Vienne2L_20201117_140643.jpg", 0, "Vienne2R_20201117_140653.jpg"),
}


def project(aDir, aName, aMedias, aLines, aClips):
	"""A .3De with its medias copied next to it. aMedias: names; aLines: V1.. A1..; aClips: {name, line, start, end, extra}"""
	os.makedirs(aDir, exist_ok=True)
	aUids, aXml, aLong = {}, [], {}
	for aM in aMedias:
		u = uid()
		aUids[aM] = u
		if aM == "Color":
			aXml.append(base_media("ColorBck", u, 0, "null", "null", 5000, "\t\t\t<color>-16777216</color>\n"))
		elif aM in ("Logo3D", "3Denlive logo"):
			aXml.append(base_media("Model3DMedia", u, 0, "null", "null", 5000, LOGO_MODEL % (enc(aM), enc("3Denlive"))))
		elif aM == "Statue":
			aXml.append(base_media("Model3DMedia", u, 0, "null", "null", 5000, STATUE_MODEL))
		elif aM == "Title":
			aXml.append(base_media("ShapesMedia", u, 0, "null", "null", 5000, title_shapes("Title")))
		elif aM == "Titre 3D":
			aXml.append(base_media("Model3DMedia", u, 0, "null", "null", 5000, TITLE_MODEL % (enc(aM), enc("Le Corbier"))))
		elif aM == "Bonhomme de neige":
			aXml.append(base_media("Model3DMedia", u, 0, "null", "null", 5000, SNOWMAN_MODEL % enc(aM)))
		else:
			aDef = MEDIA_DEFS[aM]
			aKind, aFile, aStereo = aDef[:3]
			aSrc = os.path.join(MEDIA, aFile)
			shutil.copy2(aSrc, os.path.join(aDir, aM))
			if aKind == "pair":
				shutil.copy2(os.path.join(MEDIA, aDef[3]), os.path.join(aDir, aDef[3]))
				aXml.append(base_media("StereoImage", u, 0, aM, aDef[3], 5000))
				continue
			if aKind == "audio":
				ms = duration_ms(aSrc)
				aXml.append("\t\t<AudioMedia>\n\t\t\t<UID>%d</UID>\n\t\t\t<path>%s</path>\n\t\t\t<durationMS>%d</durationMS>\n\t\t</AudioMedia>\n" % (u, aM, ms))
			elif aKind == "image":
				aXml.append(base_media("StereoImage", u, aStereo, aM, aM, 5000))
			else:
				ms = duration_ms(aSrc)
				aLong[aM] = ms
				aXml.append(base_media("StereoMovie", u, aStereo, aM, aM, ms, aDef[3] if len(aDef) > 3 else ""))
	aLineXml = []
	for aL in aLines:
		aIn = []
		for aC in aClips:
			if aC["line"] != aL:
				continue
			aFi = aFo = 0
			aExtra = aC.get("extra", "")
			if "fade in 1.0" in aExtra:
				aFi = 1000
			if "fade out 1.0" in aExtra:
				aFo = 1000
			aIn.append(clip_xml(aUids[aC["name"]], aC["start"], aC["end"], aFi, aFo, not aL.startswith("A")))
		if aL.startswith("A"):
			aLineXml.append("\t\t\t<AudioTimeLine>\n\t\t\t\t<isActive>true</isActive>\n%s\t\t\t</AudioTimeLine>\n" % "".join(aIn))
		else:
			aLineXml.append("\t\t\t<VideoTimeLine>\n\t\t\t\t<isActive>true</isActive>\n\t\t\t\t<soundSource>left</soundSource>\n%s\t\t\t</VideoTimeLine>\n" % "".join(aIn))
	# Saved as the application saves: V1 first, the audio lines after the video lines
	aVideo = [x for x, l in zip(aLineXml, aLines) if not l.startswith("A")]
	aAudio = [x for x, l in zip(aLineXml, aLines) if l.startswith("A")]
	aText = ("<3De>\n\t<outRatio>1.7777777777777777</outRatio>\n\t<outRatioName>1er</outRatioName>\n\t<MediaList>\n%s\t</MediaList>\n"
			 "\t<TimeLineList>\n\t\t<TimeLineStack>\n%s\t\t</TimeLineStack>\n\t</TimeLineList>\n</3De>\n"
			 % ("".join(aXml), "".join(aVideo + aAudio)))
	with open(os.path.join(aDir, aName + ".3De"), "w", encoding="utf-8") as f:
		f.write(aText)


def main():
	if not FFMPEG:
		sys.exit("No ffmpeg")
	medias()
	if os.path.exists(HOME):
		shutil.rmtree(HOME)
	os.makedirs(TDE)
	worlds = json.load(open(os.path.join(BENCH, "projects.json"), encoding="utf-8"))
	# The projects of the worlds (Demo is also a project of the disk: the world demo opens it)
	for aW, aFolder in WORLDS.items():
		aP = worlds[aW]
		aDir = os.path.join(OUT, "worlds", aW)
		if os.path.exists(aDir):
			shutil.rmtree(aDir)
		aName = aFolder or "Empty"
		project(aDir, aName, [m["name"] for m in aP["medias"]], aP["lines"], aP["clips"])
	# The projects of the disk (projects.json): Corbier (the world demo), Coaster (the real roller coaster anaglyph in
	# HLG), Mountain (the photos of Le Corbier), Vienne (a stereo pair of a garden in Vienna), Demos/Remix (the remix
	# its montage uses, the original video in its library only)
	# Only the projects of the demos of the web site (3denlive.com/demos): Demos/Remix
	project(os.path.join(TDE, "Demos", "Remix"), "Remix", ["Jasmine Rae - Heartbeat remix.mp4", "Jasmine Rae - Heartbeat.webm"], ["V1", "V2", "A1"],
			[{"name": "Jasmine Rae - Heartbeat remix.mp4", "line": "V1", "start": 0, "end": 20}])
	# The files of the disk the requests name (~ = the home of the run), under their original names
	for aRel, aFile in [("Videos/Jasmine Rae - Heartbeat.webm", "Jasmine Rae - Heartbeat.webm"),
						("Videos/Lac miroir alpin_2.mp4", "Lac miroir alpin_2.mp4"), ("Music/Inspired.mp3", "Inspired.mp3"),
						("Bilder/Coaster Kondaa Walibi HDR POV.png", "Coaster Kondaa Walibi HDR POV.png"), ("Fotos/Surf.jpg", "Surf.jpg"),
						("Video/AI_20261113_115150.mp4", "AI_20261113_115150.mp4"), ("Imagens/ClownX.jpg", "ClownX.jpg"),
						("v/NY_L_0017.JPG", "NY_L_0017.JPG"), ("v/NY_R_0017.JPG", "NY_R_0017.JPG"),
						("v/AI_20261113_115150.mp4", "AI_20261113_115150.mp4")]:
		aP = os.path.join(HOME, aRel)
		os.makedirs(os.path.dirname(aP), exist_ok=True)
		shutil.copy2(os.path.join(MEDIA, aFile), aP)
	# The files of the tutorials (tutos/tutos.json): the demos, under their original names and formats
	for aRel, aFile in [("Videos/Les 50 ans de la station du Corbier en Savoie.mp4", "Corbier video 12s.mp4"),
						("Photos/Surf.jpg", "Surf.jpg"), ("Photos/LEFT.JPG", "LEFT.JPG"), ("Photos/RIGHT.JPG", "RIGHT.JPG"),
						("Photos/ClownX.jpg", "ClownX.jpg"), ("Photos/GirlJump.jpg", "GirlJump.jpg"),
						("Photos/20240111_103226.jpg", "20240111_103226.jpg"),
						("Photos/20170313-112836_islande__L0-R0.mpo", "20170313-112836_islande__L0-R0.mpo"),
						("Music/Inspired.mp3", "Inspired.mp3"), ("Music/Ouroboros.mp3", "Ouroboros.mp3")]:
		aP = os.path.join(HOME, aRel)
		os.makedirs(os.path.dirname(aP), exist_ok=True)
		shutil.copy2(os.path.join(MEDIA, aFile), aP)
	# The files of the disk the training requests name (cases_train.json): copies of the medias, under other names
	for aRel, aFile in [("Clips/mer.mp4", "Ski.mp4"), ("Photos/chateau.jpg", "jardin.jpg"), ("Sons/pluie.mp3", "intro.mp3"),
						("3D/vallee_SBS.mp4", "Lac_SBS.mp4"), ("3D/pont_X.mp4", "rio_X.mp4"), ("Anaglyphes/tour.png", "rotcyan.png")]:
		aP = os.path.join(HOME, aRel)
		os.makedirs(os.path.dirname(aP), exist_ok=True)
		shutil.copy2(os.path.join(MEDIA, aFile), aP)
	with open(os.path.join(OUT, "worlds.json"), "w", encoding="utf-8") as f:
		json.dump({w: {"dir": (d or EMPTY_DIR), "file": (d or "Empty") + ".3De", "saved": d is not None} for w, d in WORLDS.items()}, f, indent=1)
	print("world:", OUT)


if __name__ == "__main__":
	main()
