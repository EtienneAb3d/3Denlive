package com.cubaix.TDenlive.GUI;

import java.util.Map;

import com.cubaix.TDenlive.TDenlive;

/**
 * The gestures of the assistant on the real application, without a model: each step line done by AssistantGUI.doStep()
 * as the planner does it, its result checked (a step that fails, the value of the slider not set). Written because
 * every set_value of the real runs failed ("not a slider or a number") while the benches counted the plans right.
 * Usage (in the sandbox of real/driver_test.sh): DriverTest <project.3De> <report.txt>
 */
public class DriverTest {
	/** {step line, text the result must hold, text the state after must hold (null: not checked)} */
	static final String[][] STEPS = {
		{"select_clip name=Beach.mp4 line=V2", "clicked", null},
		{"add_processor name=ColorTemperature clip=Beach.mp4", "", null},
		{"set_value key=ColorTemperature_kelvin value=8000", "to 8000", "kelvin=8000"},
		{"add_processor name=Vibrance clip=Beach.mp4", "", null},
		{"set_value key=Vibrance_intensity value=40", "to 40", "intensity=40"},
		{"add_processor name=HueSaturation clip=Beach.mp4", "", null},
		{"set_value key=Saturation value=-10000", "to -10000", null},
		{"add_processor name=BrightnessContrast clip=Beach.mp4", "", null},
		{"set_value key=Brightness value=1500", "to 1500", null},
		{"add_processor name=Volume clip=Music.mp3", "", null},
		{"set_value key=Gain value=5000", "to 5000", null},
		//A setting of an effect already on the clip, its panel closed (the clips shown again): opened by its title (2.0.167,
		//processor=, AssistantDriver.openProcessorPanel())
		{"select_clip name=Beach.mp4 line=V2", "clicked", null},
		{"set_value key=ColorTemperature_kelvin value=9000 processor=ColorTemperature", "to 9000", "kelvin=9000"},
		//Left / right time shift of the views (2.0.175, processors.ViewTimeShift): its key at the start of the clip, its
		//field in ms typed, the shift in the state of the clip (its views checked after the steps, viewTimeShiftChecks())
		{"set_time seconds=0", "", null},
		{"add_processor name=ViewTimeShift clip=Beach.mp4", "", null},
		{"type key=ViewTimeShiftMs text=200", "", "effect ViewTimeShift: shift=200, view=Right"},
		//One file per eye: the right file typed into the second chooser (2.0.149; without right= it stayed open)
		{"add_media layout=left_right path=~/v/left.mp4 right=~/v/right.mp4", "left.mp4 / right.mp4", "left.mp4 / right.mp4"},
		//A JPS (stereo JPEG) imported as 2D on purpose: the layout written in the file wins (2.0.169, JpsReader; the file
		//written by writeJps(): left view red on the left, right view blue, descriptor "left field first")
		{"add_media layout=2d path=~/v/stereo_test.jps", "stereo_test.jps", "stereo_test.jps (image, 3D)"},
		//A video of 30 images per second (written by writeFps30()) for the images per second of the monitor (2.0.177)
		{"add_media layout=2d path=~/v/fps30.mp4", "fps30.mp4", "fps30.mp4"},
		//The auto rotation of a 3D model said by the state (2.0.159: checked by the code, AssistantPlanner.spinText())
		{"edit_3d_model name=Logo3D spin=72", "a turn in 5.0 s", "Logo3D (3D model, 3D, turns all the time: a turn in 5.0 s)"},
	};

	/** A video of 4 s at 30 images per second, 640 x 360, a different image at each frame (testsrc2 moves) */
	static void writeFps30(java.io.File aF) throws Exception {
		aF.getParentFile().mkdirs();
		Process aP = new ProcessBuilder(com.cubaix.TDenlive.ffmpeg.Ffmpeg.ffmpegPath(), "-y", "-loglevel", "error", "-f", "lavfi",
				"-i", "testsrc2=size=640x360:rate=30", "-t", "4", "-pix_fmt", "yuv420p", "-vcodec", "libx264", aF.getPath())
				.redirectErrorStream(true).start();
		aP.getInputStream().readAllBytes();
		aP.waitFor();
	}

	/** The left view of a video in the mode of the monitor (WORK: its work copy) at aTime, sampled */
	static double[] workView(TDenlive aTDe,com.cubaix.TDenlive.medias.StereoMovie aSM,long aTime) {
		int aMode = com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_WORK;
		synchronized(aTDe.gui.monitorGUI) {
			aSM.reBuild(aMode, aTime);
			return gray(aSM.getWorkLeft(aMode, aTime));
		}
	}

	/** Waits (60 s at most) for no work copy being made and a work copy of fps30.mp4 whose name ends with aEnd */
	static boolean waitCopy(TDenlive aTDe,String aEnd) throws Exception {
		long aT0 = System.currentTimeMillis();
		while(System.currentTimeMillis()-aT0 < 60000) {
			java.io.File[] aFs = new java.io.File(aTDe.getWorkCacheDir()).listFiles((d, n) -> n.startsWith("fps30") && n.endsWith(aEnd));
			if(aFs != null && aFs.length > 0 && aFs[0].length() > 0 && com.cubaix.TDenlive.ffmpeg.VideoReader.workCopiesInProgress() == 0) {
				Thread.sleep(500);
				return true;
			}
			Thread.sleep(500);
		}
		return false;
	}

	/**
	 * Images per second of the monitor (TDConfig.monitorFps): fps30.mp4 read in the monitor at 1000 and 1025 ms gives the
	 * same image with the copy at 15 fps (frame 15 both), two images with the output rate (30 fps: frames 30 and 31),
	 * from a copy named "_<h>p30"; the play rate of the monitor follows
	 */
	static int monitorFpsChecks(TDenlive aTDe,StringBuilder aOut) throws Exception {
		com.cubaix.TDenlive.medias.StereoMovie aSM = null;
		for(com.cubaix.TDenlive.medias.Media aM : aTDe.mediaList.mediaList) {
			if(aM instanceof com.cubaix.TDenlive.medias.StereoMovie aV && "fps30.mp4".equals(aV.fileName)) {
				aSM = aV;
			}
		}
		if(aSM == null) {
			aOut.append("CHECK FAIL monitor fps: fps30.mp4 not in the media list\n");
			return 1;
		}
		com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
		try {
			int aFails = 0;
			workView(aTDe, aSM, 0);
			boolean aMade15 = waitCopy(aTDe, "p_3De_WorkCopyHQ.mp4");
			double aD15 = diff(workView(aTDe, aSM, 1000), workView(aTDe, aSM, 1025));
			long aMS15 = MonitorGUI.playFrameMS(aTDe);
			aTDe.gui.display.syncExec(() -> aTDe.gui.monitorControlGUI.setMonitorFps(com.cubaix.TDenlive.TDConfig.MONITOR_FPS_OUTPUT));
			workView(aTDe, aSM, 0);
			boolean aMade30 = waitCopy(aTDe, "p30_3De_WorkCopyHQ.mp4");
			double aD30 = diff(workView(aTDe, aSM, 1000), workView(aTDe, aSM, 1025));
			long aMS30 = MonitorGUI.playFrameMS(aTDe);
			boolean aOk = aMade15 && aMade30 && aD15 < 0.5 && aD30 > 1 && aMS15 == 67 && aMS30 == 33;
			aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(String.format(java.util.Locale.ROOT,
					"monitor fps: copy 15 made %b, 1000 vs 1025 ms %.2f, play %d ms; output (30 fps) copy made %b, 1000 vs 1025 ms %.2f, play %d ms\n",
					aMade15, aD15, aMS15, aMade30, aD30, aMS30));
			aFails += aOk ? 0 : 1;
			java.io.File[] aFs = new java.io.File(aTDe.getWorkCacheDir()).listFiles((d, n) -> n.startsWith("fps30"));
			if(aFs != null) {
				for(java.io.File aF : aFs) {
					aOut.append("  ").append(aF.getName()).append(" ").append(aF.length()).append("\n");
				}
			}
			aTDe.gui.display.syncExec(() -> aTDe.gui.monitorControlGUI.setMonitorFps(com.cubaix.TDenlive.TDConfig.MONITOR_FPS_15));
			return aFails;
		}
		finally {
			com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
		}
	}

	/** A JPS of 640 x 240: left view red on the left, right view blue, APP3 "_JPSJPS_" side by side, left field first */
	static void writeJps(java.io.File aF) throws Exception {
		java.awt.image.BufferedImage aBI = new java.awt.image.BufferedImage(640, 240, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aBI.createGraphics();
		aG.setColor(java.awt.Color.RED);
		aG.fillRect(0, 0, 320, 240);
		aG.setColor(java.awt.Color.BLUE);
		aG.fillRect(320, 0, 320, 240);
		aG.dispose();
		java.io.ByteArrayOutputStream aJ = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(aBI, "jpg", aJ);
		byte[] aJpg = aJ.toByteArray();
		byte[] aApp3 = {(byte)0xFF, (byte)0xE3, 0, 16, '_', 'J', 'P', 'S', 'J', 'P', 'S', '_', 0, 4, 0, 4, 2, 1};
		java.io.ByteArrayOutputStream aO = new java.io.ByteArrayOutputStream();
		aO.write(aJpg, 0, 2);
		aO.write(aApp3);
		aO.write(aJpg, 2, aJpg.length-2);
		aF.getParentFile().mkdirs();
		java.nio.file.Files.write(aF.toPath(), aO.toByteArray());
	}

	static String color(java.awt.image.BufferedImage aBI) {
		if(aBI == null) {
			return "none";
		}
		float[] aP = aBI.getRaster().getPixel(aBI.getWidth()/2, aBI.getHeight()/2, (float[])null);
		float aK = com.cubaix.TDenlive.utils.FloatDraw.isFloat(aBI) ? 1f : 1/255f;
		float r = aP[0]*aK, b = aP[2]*aK;
		return r > 0.8f && b < 0.25f ? "red" : b > 0.8f && r < 0.25f ? "blue" : "other";
	}

	/** Luminances of an image on a grid of 64 x 36 samples (0..255) */
	static double[] gray(java.awt.image.BufferedImage aBI) {
		double[] aG = new double[64*36];
		float aK = com.cubaix.TDenlive.utils.FloatDraw.isFloat(aBI) ? 255f : 1f;
		float[] aP = null;
		for(int y = 0;y < 36;y++) {
			for(int x = 0;x < 64;x++) {
				aP = aBI.getRaster().getPixel((2*x+1)*aBI.getWidth()/128, (2*y+1)*aBI.getHeight()/72, aP);
				aG[y*64+x] = (0.299*aP[0]+0.587*aP[1]+0.114*aP[2])*aK;
			}
		}
		return aG;
	}

	/** Mean absolute difference of two sampled images */
	static double diff(double[] a,double[] b) {
		double aS = 0;
		for(int i = 0;i < a.length;i++) {
			aS += Math.abs(a[i]-b[i]);
		}
		return aS/a.length;
	}

	/** The views {left, right} of a video at aTime in RENDER mode, shifted by aShift (null: none), sampled */
	static double[][] views(TDenlive aTDe,com.cubaix.TDenlive.medias.StereoMovie aSM,long aTime,
			com.cubaix.TDenlive.processors.ViewTimeShift.At aShift) {
		int aMode = com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER;
		synchronized(aTDe.gui.monitorGUI) {
			aSM.reBuild(aMode, aTime, aShift);
			return new double[][] {gray(aSM.getWorkLeft(aMode, aTime)), gray(aSM.getWorkRight(aMode, aTime))};
		}
	}

	/** The views {left, right} of a clip at aTime (time line) in RENDER mode, after its processors, sampled */
	static double[][] clipViews(TDenlive aTDe,com.cubaix.TDenlive.medias.Clip aC,long aTime) {
		int aMode = com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER;
		synchronized(aTDe.gui.monitorGUI) {
			aTDe.timeLineStack.reBuild(aMode, aTime);
			java.awt.image.BufferedImage[] aLR = aC.lastFinal();
			return new double[][] {gray(aLR[0]), gray(aLR[1])};
		}
	}

	/**
	 * The views of the left / right time shift: for a 2D video (Beach.mp4, two readers of one file) and a side by side
	 * one (Forest.mp4, both views in one image: its own reader for the shifted view), each option (right, left, both
	 * 50 / 50) gives each view the image of the video at its own time, by whole frames: compared with the views read at
	 * those times without shift; then the clip of Beach.mp4 with the processor set by the steps (200 ms, right view):
	 * its right view at t = its left view at t + 200 ms, and its XML read back
	 */
	static int viewTimeShiftChecks(TDenlive aTDe,StringBuilder aOut) throws Exception {
		int aFails = 0;
		com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
		try {
			for(String aName : new String[] {"Beach.mp4", "Forest.mp4"}) {
				com.cubaix.TDenlive.medias.StereoMovie aSM = null;
				for(com.cubaix.TDenlive.medias.Media aM : aTDe.mediaList.mediaList) {
					if(aM instanceof com.cubaix.TDenlive.medias.StereoMovie aS && aName.equals(aS.fileName)) {
						aSM = aS;
					}
				}
				if(aSM == null) {
					aOut.append("CHECK FAIL time shift: no media ").append(aName).append("\n");
					aFails++;
					continue;
				}
				views(aTDe, aSM, 0, null);
				double aF = 1000/aSM.videoFps();
				long aT = Math.round(60*aF);
				double[][] aNow = views(aTDe, aSM, aT, null);
				double aMotion = diff(aNow[1], views(aTDe, aSM, Math.round(63*aF), null)[1]);
				aOut.append(String.format(java.util.Locale.ROOT, "TIME SHIFT %s: %.2f images/s, motion in 3 frames %.2f\n",
						aName, aSM.videoFps(), aMotion));
				//{view option, frames of the left view, frames of the right view}
				int[][] aCases = {{com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_RIGHT, 0, 3},
						{com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_LEFT, -3, 0},
						{com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_BOTH, -1, 2}};
				for(int[] aC : aCases) {
					double[][] aS = views(aTDe, aSM, aT, new com.cubaix.TDenlive.processors.ViewTimeShift.At(3*aF, aC[0]));
					double aDL = diff(aS[0], views(aTDe, aSM, Math.round((60+aC[1])*aF), null)[0]);
					double aDR = diff(aS[1], views(aTDe, aSM, Math.round((60+aC[2])*aF), null)[1]);
					boolean aOk = aDL < 0.5 && aDR < 0.5 && aMotion > 2;
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(String.format(java.util.Locale.ROOT,
							"time shift %s %s: left = frame %+d (diff %.2f), right = frame %+d (diff %.2f)\n", aName,
							com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_TAGS[aC[0]], aC[1], aDL, aC[2], aDR));
					aFails += aOk ? 0 : 1;
				}
			}
			//The clip of Beach.mp4 with the processor of the steps
			com.cubaix.TDenlive.medias.Clip aClip = null;
			com.cubaix.TDenlive.processors.ViewTimeShift aVTS = null;
			for(com.cubaix.TDenlive.medias.Media aM : aTDe.mediaList.mediaList) {
				if(!"Beach.mp4".equals(aM.fileName)) {
					continue;
				}
				for(com.cubaix.TDenlive.medias.Clip aC : aTDe.timeLineStack.clipsOf(aM)) {
					if(aC.getViewTimeShift(false) != null) {
						aClip = aC;
						aVTS = aC.getViewTimeShift(false);
					}
				}
			}
			if(aVTS == null) {
				aOut.append("CHECK FAIL time shift: no clip of Beach.mp4 with the processor\n");
				return aFails+1;
			}
			int aPos = aClip.getProcessors().indexOf(aVTS);
			double[][] aAt = clipViews(aTDe, aClip, 4000);
			double[][] aLater = clipViews(aTDe, aClip, 4200);
			double aD = diff(aAt[1], aLater[0]);
			double aD0 = diff(aAt[1], aAt[0]);
			boolean aOk = aD < 0.5 && aD0 > 1 && aD0 > 3 * aD && aPos == 1 && aVTS.isUnmovable;
			aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(String.format(java.util.Locale.ROOT,
					"clip with the time shift: right view at 4.0 s vs left view at 4.2 s diff %.2f, vs left view at 4.0 s %.2f,"
					+ " place in the stack %d\n", aD, aD0, aPos));
			aFails += aOk ? 0 : 1;
			//Saved and read back: the key and the view
			aVTS.setView(com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_BOTH);
			StringBuffer aSB = new StringBuffer();
			aVTS.saveProject(aSB);
			java.util.Vector<com.cubaix.TDenlive.xml.XmlObject> aOs = new com.cubaix.TDenlive.xml.XmlMinimalParser().parseXml(aSB.toString());
			int aO = 0;
			while(aO < aOs.size() && !(aOs.elementAt(aO) instanceof com.cubaix.TDenlive.xml.XmlTag)) {
				aO++;
			}
			com.cubaix.TDenlive.processors.ViewTimeShift aCopy = new com.cubaix.TDenlive.processors.ViewTimeShift(aTDe, aClip);
			aCopy.openProject(aOs, aO);
			aOk = Math.abs(aCopy.getShift(0)-200) < 0.01 && aCopy.getView() == com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_BOTH;
			aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("time shift saved and read back: shift=").append(aCopy.getShift(0))
				.append(" view=").append(com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_TAGS[aCopy.getView()])
				.append("\n  ").append(aSB.toString().trim().replace("\n", "\n  ")).append("\n");
			aFails += aOk ? 0 : 1;
			aVTS.setView(com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_RIGHT);
			//Converted before the shift (2D -> stereo, Depthmap: the right view of the 2D media as its depth map): the
			//conversion made at the time of each view, the shift taken after it. The left view = the conversion at t,
			//the right view = the conversion at t + 200 ms (read before the conversion, both would come from t)
			final com.cubaix.TDenlive.medias.Clip aCl = aClip;
			final com.cubaix.TDenlive.processors.Processor[] aDM = new com.cubaix.TDenlive.processors.Processor[1];
			aTDe.gui.display.syncExec(() -> aDM[0] = aCl.addProcessor("Depthmap"));
			if(aDM[0] == null) {
				aOut.append("CHECK FAIL time shift after a conversion: Depthmap not added\n");
				aFails++;
			}
			else {
				try {
					boolean aConv = aClip.convertsBeforeShift();
					int aDPos = aClip.getProcessors().indexOf(aDM[0]);
					int aSPos = aClip.getProcessors().indexOf(aVTS);
					double[][] aSh = clipViews(aTDe, aClip, 4000);
					aVTS.isActive = false;
					double[][] aN0 = clipViews(aTDe, aClip, 4000);
					double[][] aN1 = clipViews(aTDe, aClip, 4200);
					aVTS.isActive = true;
					double aDL = diff(aSh[0], aN0[0]), aDR = diff(aSh[1], aN1[1]), aDRNow = diff(aSh[1], aN0[1]);
					double aDepth = diff(aN0[0], aN0[1]);
					aOk = aConv && aDPos >= 0 && aDPos < aSPos && aDL < 0.5 && aDR < 0.5 && aDRNow > 1 && aDRNow > 3 * aDR;
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(String.format(java.util.Locale.ROOT,
							"time shift after a conversion (Depthmap at %d, shift at %d, converted first %b): left = conversion at 4.0 s"
							+ " (diff %.2f), right = conversion at 4.2 s (diff %.2f), vs conversion at 4.0 s %.2f; L / R of the conversion %.2f\n",
							aDPos, aSPos, aConv, aDL, aDR, aDRNow, aDepth));
					aFails += aOk ? 0 : 1;
				}
				finally {
					aVTS.isActive = true;
					aTDe.gui.display.syncExec(() -> aCl.removeProcessor(aDM[0]));
				}
			}
		}
		finally {
			com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
		}
		return aFails;
	}

	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			StringBuilder aOut = new StringBuilder();
			int aFails = 0;
			try {
				long aT0 = System.currentTimeMillis();
				while(aTDe.gui == null || aTDe.gui.assistantGUI == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()
						|| aTDe.gui.assistantGUI.planner == null) {
					Thread.sleep(500);
					if(System.currentTimeMillis()-aT0 > 120000) {
						throw new Exception("the application did not start");
					}
				}
				writeJps(new java.io.File(System.getProperty("user.home"), "v/stereo_test.jps"));
				writeFps30(new java.io.File(System.getProperty("user.home"), "v/fps30.mp4"));
				AssistantGUI aG = aTDe.gui.assistantGUI;
				aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(0, 0, 1920, 1040));
				Thread.sleep(8000);
				for(String[] aS : STEPS) {
					Map<String,Object> aStep = AssistantGUI.stepLine(aS[0]);
					String aR = aG.doStep(aStep);
					boolean aOk = aR != null && aR.contains(aS[1].startsWith("to ") ? "to " : aS[1]);
					java.util.regex.Matcher aM = java.util.regex.Pattern.compile(" to (-?\\d+)(?=\\s|$)").matcher(aR == null ? "" : aR);
					if(aOk && aS[1].startsWith("to ")) {
						//A drag is precise to a pixel of the bar (about 70 units of a slider of 20000 on 280 px), as for the user
						aOk = aM.find() && Math.abs(Integer.parseInt(aM.group(1))-Integer.parseInt(aS[1].substring(3))) <= 150;
					}
					String aState = null;
					if(aOk && aS[2] != null) {
						aState = aG.planner.executorState();
						//A slider: the state shows the value the drag reported (its precision checked above: a pixel of the
						//bar, whose width follows the processors panel)
						String aWanted = aS[1].startsWith("to ") ? aS[2].replaceAll("=-?\\d+$", "="+aM.group(1)) : aS[2];
						aOk = aState.contains(aWanted);
					}
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(aS[0]).append(" -> ")
						.append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					if(!aOk && aState != null) {
						aOut.append("  state: ").append(aState.replace("\n", "\n  ")).append("\n");
					}
					aFails += aOk ? 0 : 1;
				}
				aFails += viewTimeShiftChecks(aTDe, aOut);
				aFails += monitorFpsChecks(aTDe, aOut);
				//The views of the JPS: the left one red (on the left of the file), the right one blue, its descriptor in the
				//metadata of the media panel
				{
					com.cubaix.TDenlive.medias.StereoImage aJps = null;
					for(com.cubaix.TDenlive.medias.Media aM : aTDe.mediaList.mediaList) {
						if(aM instanceof com.cubaix.TDenlive.medias.StereoImage aSI && "stereo_test.jps".equals(aSI.fileName)) {
							aJps = aSI;
						}
					}
					String aGot = aJps == null ? "no media" : color(aJps.loadedLeft)+"/"+color(aJps.loadedRight)+" "
							+aJps.loadedLeft.getWidth()+"x"+aJps.loadedLeft.getHeight()+" stereo="+aJps.origStereo;
					boolean aOk = aGot.equals("red/blue 320x240 stereo=2") && aJps.metaData.contains("JPS");
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("views of the JPS -> ").append(aGot).append("\n");
					if(aJps != null) {
						aOut.append("  metadata: ").append(String.join(" | ", aJps.metaData.lines().filter(l -> l.contains("JPS")).toList())).append("\n");
					}
					aFails += aOk ? 0 : 1;
				}
				//The texture of one object of a 3D model, its objects read as the planner reads them (2.0.161,
				//AssistantPlanner.modelObjects() / materialSteps())
				AssistantPlanner.AppWorld aW = new AssistantPlanner.AppWorld(aG);
				java.util.List<String[]> aObjs = aW.modelObjects("Logo3D");
				aOut.append("OBJECTS OF Logo3D:");
				for(String[] aO : aObjs == null ? java.util.List.<String[]>of() : aObjs) {
					aOut.append(" [").append(String.join(" | ", aO)).append("]");
				}
				aOut.append("\n");
				if(aObjs == null || aObjs.isEmpty()) {
					aOut.append("CHECK FAIL modelObjects: none\n");
					aFails++;
				}
				else {
					String aLabel = aObjs.get(0)[0];
					String aR = aG.doStep(AssistantGUI.stepLine("edit_3d_model name=Logo3D target="+aLabel+" texture=Pale planks"));
					boolean aOk = false;
					for(String[] aO : aW.modelObjects("Logo3D")) {
						aOk |= aO[0].equals(aLabel) && aO[2].equals("Pale planks");
					}
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("edit_3d_model target="+aLabel+" texture=Pale planks -> ")
						.append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					aFails += aOk ? 0 : 1;
				}
				aOut.append("\n").append(aG.planner.executorState()).append("\n");
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aOut.append("ERROR ").append(t).append("\n");
				aFails++;
			}
			try {
				java.nio.file.Files.writeString(new java.io.File(aArgs[1]).toPath(), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.print(aOut);
			System.exit(aFails == 0 ? 0 : 1);
		}, "DriverTest");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aArgs[0]);
	}
}
