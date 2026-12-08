package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ffmpeg.Ffmpeg;

/**
 * Films the application: its whole main window (every panel, the mouse of the user, the mouse of the AI assistant, which
 * is a window of its own) at FPS images per second, into an H.264 video of the sub folder Recorded, next to the folder
 * of the renderings (Rendered). Started and stopped by the menu of the copy button of the toolbar or Ctrl+Shift+R (Cmd+Shift+R
 * on macOS); a red dot on the icon of the button tells that it records.
 * <p>
 * The screen is grabbed by ffmpeg itself (x11grab on Linux, gdigrab on Windows, avfoundation on macOS: the pointer drawn by
 * the grab), so that the application is not slowed down; the file is a fragmented MP4 (readable even when the
 * application is killed during the recording). The area is the one of the window when the recording starts.
 */
public class ScreenRecorder {
	public static final int FPS = 10;

	static ScreenRecorder current = null;
	static boolean hookSet = false;

	final TDenlive tde;
	Process process;
	File file;
	long startMS;

	ScreenRecorder(TDenlive aTDe) {
		tde = aTDe;
	}

	public static synchronized boolean isRecording() {
		return current != null;
	}

	/** The file being written, null when not recording */
	public static synchronized File currentFile() {
		return current == null ? null : current.file;
	}

	/** Started when stopped, stopped when recording (UI thread) */
	public static void toggle(TDenlive aTDe) {
		if(isRecording()) {
			stop(aTDe);
		}
		else {
			start(aTDe);
		}
	}

	/** The folder of the recordings: Recorded, next to the folder of the renderings (Rendered) */
	public static File folder(TDenlive aTDe) {
		File aRendered = new File(aTDe.renderDir);
		File aParent = aRendered.getAbsoluteFile().getParentFile();
		return new File(aParent != null ? aParent : new File(aTDe.tdeDir), "Recorded");
	}

	static String os() {
		String aOs = System.getProperty("os.name").toLowerCase();
		return aOs.contains("mac") ? "mac" : aOs.contains("win") ? "win" : "linux";
	}

	/** The grab device of this system (ffmpeg -devices) */
	static String device() {
		return switch(os()) {
			case "mac" -> "avfoundation";
			case "win" -> "gdigrab";
			default -> "x11grab";
		};
	}

	static Boolean deviceOk = null;

	static synchronized boolean hasDevice() {
		if(deviceOk == null) {
			deviceOk = false;
			String aFfmpeg = Ffmpeg.ffmpegPath();
			if(aFfmpeg != null) {
				try {
					Process aP = new ProcessBuilder(aFfmpeg, "-hide_banner", "-devices").redirectErrorStream(true).start();
					String aOut = new String(aP.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
					aP.waitFor();
					deviceOk = aOut.contains(" "+device()+" ") && Ffmpeg.hasEncoder("libx264");
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
		}
		return deviceOk;
	}

	/**
	 * The index of avfoundation of the screen aScreen (global points): "[4] Capture screen 3" for the screen 3 of the
	 * active displays of CoreGraphics, their order in avfoundation (macDisplayOrder()); -1 when not found. Before, always
	 * the screen 0: a window on another screen (the virtual screen of the end to end tests) was cropped out of the main one
	 */
	static int macScreenIndex(String aFfmpeg,Rectangle aScreen) throws Exception {
		Process aP = new ProcessBuilder(aFfmpeg, "-hide_banner", "-f", "avfoundation", "-list_devices", "true", "-i", "")
				.redirectErrorStream(true).start();
		String aOut = new String(aP.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		aP.waitFor();
		java.util.regex.Matcher aM = java.util.regex.Pattern.compile("\\[(\\d+)\\] Capture screen "+macDisplayOrder(aScreen)+"\\b").matcher(aOut);
		return aM.find() ? Integer.parseInt(aM.group(1)) : -1;
	}

	/**
	 * The place of the display holding the center of aScreen (global points) in CGGetActiveDisplayList, the order of the
	 * "Capture screen N" of avfoundation (ffmpeg lists them so); 0 when not found
	 */
	static int macDisplayOrder(Rectangle aScreen) {
		try(java.lang.foreign.Arena aA = java.lang.foreign.Arena.ofConfined()) {
			java.lang.foreign.Linker aL = java.lang.foreign.Linker.nativeLinker();
			java.lang.foreign.SymbolLookup aCG = java.lang.foreign.SymbolLookup.libraryLookup("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics", aA);
			java.lang.invoke.MethodHandle aList = aL.downcallHandle(aCG.find("CGGetActiveDisplayList").orElseThrow()
					, java.lang.foreign.FunctionDescriptor.of(java.lang.foreign.ValueLayout.JAVA_INT, java.lang.foreign.ValueLayout.JAVA_INT
							, java.lang.foreign.ValueLayout.ADDRESS, java.lang.foreign.ValueLayout.ADDRESS));
			java.lang.foreign.StructLayout aRect = java.lang.foreign.MemoryLayout.structLayout(java.lang.foreign.ValueLayout.JAVA_DOUBLE
					, java.lang.foreign.ValueLayout.JAVA_DOUBLE, java.lang.foreign.ValueLayout.JAVA_DOUBLE, java.lang.foreign.ValueLayout.JAVA_DOUBLE);
			java.lang.invoke.MethodHandle aBounds = aL.downcallHandle(aCG.find("CGDisplayBounds").orElseThrow()
					, java.lang.foreign.FunctionDescriptor.of(aRect, java.lang.foreign.ValueLayout.JAVA_INT));
			java.lang.foreign.MemorySegment aIds = aA.allocate(java.lang.foreign.ValueLayout.JAVA_INT, 32);
			java.lang.foreign.MemorySegment aN = aA.allocate(java.lang.foreign.ValueLayout.JAVA_INT);
			if((int)aList.invoke(32, aIds, aN) != 0) {
				return 0;
			}
			double aCx = aScreen.x+aScreen.width/2.0, aCy = aScreen.y+aScreen.height/2.0;
			for(int i = 0;i < aN.get(java.lang.foreign.ValueLayout.JAVA_INT, 0);i++) {
				java.lang.foreign.MemorySegment aR = (java.lang.foreign.MemorySegment)aBounds.invoke((java.lang.foreign.SegmentAllocator)aA
						, aIds.getAtIndex(java.lang.foreign.ValueLayout.JAVA_INT, i));
				double aX = aR.get(java.lang.foreign.ValueLayout.JAVA_DOUBLE, 0), aY = aR.get(java.lang.foreign.ValueLayout.JAVA_DOUBLE, 8);
				double aW = aR.get(java.lang.foreign.ValueLayout.JAVA_DOUBLE, 16), aH = aR.get(java.lang.foreign.ValueLayout.JAVA_DOUBLE, 24);
				if(aCx >= aX && aCx < aX+aW && aCy >= aY && aCy < aY+aH) {
					return i;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return 0;
	}

	/** The command of ffmpeg for the area aR of the screen (display coordinates, even sizes) */
	static List<String> command(String aFfmpeg,Rectangle aR,Rectangle aScreen,double aScale,File aFile) throws Exception {
		List<String> aC = new ArrayList<String>();
		aC.add(aFfmpeg);
		aC.add("-hide_banner");
		aC.add("-loglevel");
		aC.add("error");
		String aFilter = "format=yuv420p";
		switch(os()) {
		case "mac": {
			int aIdx = macScreenIndex(aFfmpeg, aScreen);
			if(aIdx < 0) {
				throw new Exception("no screen to capture (Screen Recording permission?)");
			}
			aC.addAll(List.of("-f", "avfoundation", "-framerate", ""+FPS, "-capture_cursor", "1", "-i", aIdx+":none"));
			//The grab is in pixels of the screen (points x scale): the window cropped, even sizes
			int aX = (int)Math.round((aR.x-aScreen.x)*aScale), aY = (int)Math.round((aR.y-aScreen.y)*aScale);
			int aW = (int)Math.round(aR.width*aScale)/2*2, aH = (int)Math.round(aR.height*aScale)/2*2;
			aFilter = "crop="+aW+":"+aH+":"+aX+":"+aY+",format=yuv420p";
			break;
		}
		case "win":
			aC.addAll(List.of("-f", "gdigrab", "-framerate", ""+FPS, "-draw_mouse", "1", "-offset_x", ""+aR.x, "-offset_y", ""+aR.y
					, "-video_size", aR.width+"x"+aR.height, "-i", "desktop"));
			break;
		default: {
			String aDisplay = System.getenv("DISPLAY");
			aC.addAll(List.of("-f", "x11grab", "-framerate", ""+FPS, "-draw_mouse", "1", "-video_size", aR.width+"x"+aR.height
					, "-i", (aDisplay == null || aDisplay.isEmpty() ? ":0" : aDisplay)+"+"+aR.x+","+aR.y));
		}
		}
		aC.addAll(List.of("-vf", aFilter, "-c:v", "libx264", "-preset", "ultrafast", "-crf", "24", "-pix_fmt", "yuv420p"
				, "-movflags", "+frag_keyframe+empty_moov", "-y", aFile.getAbsolutePath()));
		return aC;
	}

	/** Starts filming the main window (UI thread) */
	public static void start(TDenlive aTDe) {
		synchronized(ScreenRecorder.class) {
			if(current != null) {
				return;
			}
		}
		TDeGUI aGUI = aTDe.gui;
		try {
			if(Ffmpeg.ffmpegPath() == null || !hasDevice()) {
				error(aTDe, aGUI.lngs.get("Copy.RecordNoDevice"));
				return;
			}
			Rectangle aB = aGUI.shell.getBounds();
			//The area on the screen holding the window (the grab fails beyond the screen), even sizes
			Rectangle aScreen = aGUI.shell.getMonitor().getBounds();
			Rectangle aR = aB.intersection(aScreen);
			aR.width = aR.width/2*2;
			aR.height = aR.height/2*2;
			if(aR.width < 64 || aR.height < 64) {
				error(aTDe, aGUI.lngs.get("Copy.RecordNoDevice"));
				return;
			}
			File aDir = folder(aTDe);
			aDir.mkdirs();
			File aFile = new File(aDir, "Recorded_"+new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date())+".mp4");
			double aScale = Math.max(1, aGUI.shell.getMonitor().getZoom()/100.0);
			ScreenRecorder aRec = new ScreenRecorder(aTDe);
			aRec.file = aFile;
			List<String> aCmd = command(Ffmpeg.ffmpegPath(), aR, aScreen, aScale, aFile);
			System.err.println("Recording: "+String.join(" ", aCmd));
			ProcessBuilder aPB = new ProcessBuilder(aCmd).redirectErrorStream(true);
			aPB.redirectOutput(ProcessBuilder.Redirect.INHERIT);
			aRec.process = aPB.start();
			aRec.startMS = System.currentTimeMillis();
			synchronized(ScreenRecorder.class) {
				current = aRec;
				if(!hookSet) {
					hookSet = true;
					//The file finished when the application quits during a recording
					Runtime.getRuntime().addShutdownHook(new Thread(() -> finish(current), "Recording"));
				}
			}
			//An ffmpeg that stops at once (display not grabbable, no right): said
			new Thread(() -> {
				try {
					int aExit = aRec.process.waitFor();
					synchronized(ScreenRecorder.class) {
						if(current == aRec) {
							current = null;
							aGUI.display.asyncExec(() -> {
								aGUI.showRecording(false);
								error(aTDe, aGUI.lngs.get("Copy.RecordFailed")+" ffmpeg "+aExit);
							});
						}
					}
				}
				catch(InterruptedException e) {
					//The application quits
				}
			}, "Recording watch").start();
			aGUI.showRecording(true);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			error(aTDe, t.getMessage() == null ? t.toString() : t.getMessage());
		}
	}

	/** Stops the recording: the video finished (UI thread) */
	public static void stop(TDenlive aTDe) {
		ScreenRecorder aRec;
		synchronized(ScreenRecorder.class) {
			aRec = current;
			current = null;
		}
		aTDe.gui.showRecording(false);
		if(aRec != null) {
			Thread aT = new Thread(() -> finish(aRec), "Recording stop");
			aT.setDaemon(true);
			aT.start();
		}
	}

	/** "q" to ffmpeg: the end of the file written; killed when it does not answer */
	static void finish(ScreenRecorder aRec) {
		if(aRec == null || aRec.process == null) {
			return;
		}
		try {
			OutputStream aOut = aRec.process.getOutputStream();
			aOut.write('q');
			aOut.flush();
			aOut.close();
			if(!aRec.process.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)) {
				aRec.process.destroy();
				aRec.process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
			}
		}
		catch(Throwable t) {
			aRec.process.destroyForcibly();
		}
		System.err.println("Recording: "+aRec.file+" ("+aRec.file.length()/1024+" KB, "+(System.currentTimeMillis()-aRec.startMS)/1000+" s)");
	}

	static void error(TDenlive aTDe,String aMsg) {
		System.err.println("Recording: "+aMsg);
		ScreenCopyGUI.error(aTDe, aMsg);
	}
}
