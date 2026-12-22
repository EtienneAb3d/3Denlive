package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.audio.AudioMixer;
import com.cubaix.TDenlive.ffmpeg.Ffmpeg;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.VideoTimeLine;

/**
 * The tutorial videos of the AI assistant (RealBench with -Dtde.tuto=on, tools/assistant_bench/tutos/): each case of a
 * bench filmed by the recorder of the application (ScreenRecorder: the whole window, the pointer of the user drawn by the
 * grab), the user's OWN pointer moved for real by XTest (Display.post) to the field of the chat, a click, the request
 * typed there and sent by Enter; the assistant then works with its own violet cursor; at the end the user reads the
 * answer and plays the part of the montage the request changed (a click on the ruler of the monitor 1 s before the first
 * change, Play, Stop), or reads the answer of a help question. The sound played goes with the video: the player of the
 * application writes it into files (-Dtde.audioTap: the virtual display has no sound card), mixed at their time.
 */
public class Tuto {
	/** At most this long of the montage played at the end */
	static final long PLAY_MAX_MS = 10000;
	/** A character typed every */
	static final long CHAR_MS = 55;

	/** The recording started, the pointer of the user put in the middle of the monitor */
	/** The base of the files of the sound played (AudioPlayer, -Dtde.audioTap) */
	static File tap = null;
	/** The clips before the request: UID -> {start, end, fade in, fade out, XML} */
	static java.util.Map<Long,Object[]> before = null;

	static void start(TDenlive aTDe) throws Exception {
		Display aD = aTDe.gui.display;
		tap = new File(System.getProperty("java.io.tmpdir"), "tuto_audio_"+System.nanoTime());
		System.setProperty("tde.audioTap", tap.getAbsolutePath());
		before = clips(aTDe);
		Point[] aMid = {null};
		aD.syncExec(() -> {
			Rectangle aB = aTDe.gui.shell.getBounds();
			aMid[0] = new Point(aB.x+aB.width/2, aB.y+aB.height/3);
		});
		post(aD, SWT.MouseMove, aMid[0].x, aMid[0].y, 0);
		Thread.sleep(300);
		aD.syncExec(() -> ScreenRecorder.start(aTDe));
		Thread.sleep(1500);
		if(!ScreenRecorder.isRecording()) {
			throw new Exception("the recording did not start");
		}
	}

	/** The pointer moved to the field of the chat, a click, the request typed, Enter */
	static void typeRequest(TDenlive aTDe,AssistantGUI aG,String aRequest) throws Exception {
		Display aD = aTDe.gui.display;
		Point[] aAt = {null};
		aD.syncExec(() -> {
			Rectangle aB = aG.text.getBounds();
			aAt[0] = aG.text.getParent().toDisplay(aB.x+Math.min(60, aB.width/4), aB.y+aB.height/2);
		});
		moveTo(aTDe, aAt[0].x, aAt[0].y, 1200);
		Thread.sleep(250);
		click(aD);
		Thread.sleep(700);
		//Focused by the click (the discussion opens); made sure, as a click that missed would type nowhere
		aD.syncExec(() -> {
			if(!aG.text.isFocusControl()) {
				aG.text.setFocus();
			}
		});
		Thread.sleep(400);
		//Each character inserted where the caret is, as typed: the keyboard of the virtual display (us) has no key for
		//the accented letters of the other languages
		for(int i = 0;i < aRequest.length();i++) {
			String aCh = aRequest.substring(i, i+1);
			aD.syncExec(() -> aG.text.insert(aCh));
			Thread.sleep(CHAR_MS+(aCh.equals(" ") ? 40 : 0));
		}
		Thread.sleep(800);
		Event e = new Event();
		e.type = SWT.KeyDown;
		e.keyCode = SWT.CR;
		e.character = '\r';
		aD.syncExec(() -> aD.post(e));
		Event u = new Event();
		u.type = SWT.KeyUp;
		u.keyCode = SWT.CR;
		u.character = '\r';
		aD.syncExec(() -> aD.post(u));
		Thread.sleep(1200);
		if(!aG.busy) {
			//Enter not seen by the field: sent as it would have
			aD.syncExec(() -> {
				if(!aG.busy && aG.text.getText().trim().length() > 0) {
					aG.submit();
				}
			});
		}
		//The pointer out of the way of the discussion and of the monitor (left of the time lines)
		Point[] aRest = {null};
		aD.syncExec(() -> {
			Rectangle aB = aTDe.gui.shell.getBounds();
			aRest[0] = new Point(aB.x+aB.width/3, aB.y+aB.height-120);
		});
		Thread.sleep(500);
		moveTo(aTDe, aRest[0].x, aRest[0].y, 900);
	}

	/**
	 * The end: the answer read; then (not a help question) the montage played from its start, at most PLAY_MAX_MS; the
	 * recording stopped and its file copied to aOut
	 */
	static void finish(TDenlive aTDe,AssistantGUI aG,boolean aHelp,String aChat,File aOut) throws Exception {
		Display aD = aTDe.gui.display;
		//Reading time of the last answer of the chat
		String aLast = aChat == null ? "" : aChat;
		int aChars = aHelp ? aLast.length() : Math.min(aLast.length(), 300);
		long aRead = Math.max(aHelp ? 7000 : 3500, Math.min(aHelp ? 22000 : 7000, aChars*45L));
		Thread.sleep(aRead);
		if(!aHelp) {
			long[] aDur = {0};
			aD.syncExec(() -> aDur[0] = aTDe.timeLineStack == null ? 0 : aTDe.timeLineStack.getMaxTimePosMS());
			Control aStart = keyed(aTDe, aG, "MontageStart");
			Control aPlay = keyed(aTDe, aG, "Play");
			if(aDur[0] > 0 && aPlay != null) {
				if(aStart != null) {
					clickOn(aTDe, aStart);
					Thread.sleep(700);
				}
				//The part the request changed: from 1 s before its first change
				long aFrom = Math.max(0, changeStart(before, clips(aTDe))-1000);
				if(aFrom > 0 && aFrom < aDur[0]) {
					clickRuler(aTDe, aFrom, aDur[0]);
					Thread.sleep(700);
				}
				System.err.println("Tuto: played from "+aFrom+" ms");
				clickOn(aTDe, aPlay);
				long aPlayMs = Math.min(PLAY_MAX_MS, aDur[0]-aFrom+300);
				Thread.sleep(aPlayMs);
				//Still playing: stopped by the same button (Stop now)
				boolean[] aPlaying = {false};
				aD.syncExec(() -> aPlaying[0] = aTDe.gui.playerControlGUI != null && aTDe.gui.playerControlGUI.isPlaying());
				if(aPlaying[0]) {
					Control aStop = keyed(aTDe, aG, "Stop");
					clickOn(aTDe, aStop != null ? aStop : aPlay);
				}
				Thread.sleep(1500);
			}
		}
		stop(aTDe, aOut);
	}

	/** The recording stopped, its file finished and copied to aOut */
	static void stop(TDenlive aTDe,File aOut) {
		ScreenRecorder aRec;
		synchronized(ScreenRecorder.class) {
			aRec = ScreenRecorder.current;
			ScreenRecorder.current = null;
		}
		aTDe.gui.display.syncExec(() -> aTDe.gui.showRecording(false));
		if(aRec == null) {
			System.err.println("Tuto: no recording to stop");
			return;
		}
		ScreenRecorder.finish(aRec);
		try {
			if(!withSound(aRec, aOut)) {
				Files.copy(aRec.file.toPath(), aOut.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			System.err.println("Tuto: video "+aOut+" ("+aOut.length()/1024+" KB)");
		}
		catch(Exception e) {
			e.printStackTrace(System.err);
		}
	}

	/** The clips of the montage: UID -> {start, end, fade in, fade out, XML} */
	static java.util.Map<Long,Object[]> clips(TDenlive aTDe) {
		java.util.Map<Long,Object[]> aM = new java.util.HashMap<Long,Object[]>();
		aTDe.gui.display.syncExec(() -> {
			if(aTDe.timeLineStack == null) {
				return;
			}
			java.util.Vector<VideoTimeLine> aTLs = new java.util.Vector<VideoTimeLine>(aTDe.timeLineStack.videoTimeLineStack);
			aTLs.addAll(aTDe.timeLineStack.audioTimeLineStack);
			for(int l = 0;l < aTLs.size();l++) {
				for(Clip aC : new java.util.Vector<Clip>(aTLs.get(l).clipList)) {
					try {
						StringBuffer aSB = new StringBuffer();
						aC.saveProject(aSB);
						aM.put(aC.UID, new Object[] {aC.getStartTimeMS(), aC.getMaxTimePosMS(), aC.getFadeInMS(), aC.getFadeOutMS(),
								(aTLs.get(l) instanceof com.cubaix.TDenlive.medias.AudioTimeLine ? "A" : "V")+l+aSB});
					}
					catch(Throwable t) {
						t.printStackTrace(System.err);
					}
				}
			}
		});
		return aM;
	}

	/**
	 * Time of the montage where the change of the request starts: the start of a clip added, moved or changed, of a clip
	 * removed, the start of the fade out of a clip of which only the fade out changed; 0 when nothing is seen
	 */
	static long changeStart(java.util.Map<Long,Object[]> aBefore,java.util.Map<Long,Object[]> aAfter) {
		long aT = Long.MAX_VALUE;
		if(aBefore == null) {
			return 0;
		}
		for(java.util.Map.Entry<Long,Object[]> aE : aAfter.entrySet()) {
			Object[] a = aE.getValue(), b = aBefore.get(aE.getKey());
			if(b == null) {
				System.err.println("Tuto: clip added "+aE.getKey()+" at "+a[0]);
				aT = Math.min(aT, (Long)a[0]);
			}
			else if(!a[4].equals(b[4])) {
				//Only the fade out changed: the start, the fade in and the XML without its fade out the same (the end of a
				//sound clip may be known only once its sound is decoded: not compared)
				String aXa = ((String)a[4]).replaceAll("<fadeOutMS>[^<]*</fadeOutMS>", ""), aXb = ((String)b[4]).replaceAll("<fadeOutMS>[^<]*</fadeOutMS>", "");
				boolean aOnlyFadeOut = a[0].equals(b[0]) && a[2].equals(b[2]) && !a[3].equals(b[3]) && aXa.equals(aXb);
				//The same place and fades: an effect added or set; an animation (keys of the 3D objects) is seen from its
				//start, an effect in the middle of the clip, where it is shown whole (not in its fade in: transparent)
				boolean aSamePlace = a[0].equals(b[0]) && a[1].equals(b[1]) && a[2].equals(b[2]) && a[3].equals(b[3]);
				int d = 0;
				while(d < Math.min(aXa.length(), aXb.length()) && aXa.charAt(d) == aXb.charAt(d)) {
					d++;
				}
				String aAround = aXa.substring(Math.max(0, d-200), Math.min(aXa.length(), d+400));
				//A change inside the processor Shapes (a key of the 2D shapes: the XML of a shape is long) is an animation too
				int aShapesAt = aXa.indexOf("<Shapes>");
				boolean aAnim = aAround.contains("<pose>") || aAround.contains("<cam>") || aAround.contains("<Shape>") || (aShapesAt >= 0 && d > aShapesAt);
				long aFrom;
				if(aOnlyFadeOut) {
					aFrom = (Long)a[1]-Math.max((Long)a[3], (Long)b[3]);
				}
				else if(aSamePlace && !aAnim) {
					long aS = (Long)a[0]+(Long)a[2], aEnd = (Long)a[1]-(Long)a[3];
					aFrom = Math.max(aS, (aS+aEnd)/2-2000)+1000;
				}
				else {
					aFrom = (Long)a[0];
				}
				aT = Math.min(aT, aFrom);
				System.err.println("Tuto: clip changed "+aE.getKey()+" start "+a[0]+"/"+b[0]+" end "+a[1]+"/"+b[1]+" fades "+a[2]+"/"+b[2]+" "+a[3]+"/"+b[3]
						+(aOnlyFadeOut ? " (only its fade out)" : " XML at "+d+": "+aXb.substring(Math.max(0, d-60), Math.min(aXb.length(), d+60)).replace('\n', ' ')
						+" -> "+aXa.substring(Math.max(0, d-60), Math.min(aXa.length(), d+60)).replace('\n', ' ')));
			}
		}
		for(java.util.Map.Entry<Long,Object[]> aE : aBefore.entrySet()) {
			if(!aAfter.containsKey(aE.getKey())) {
				aT = Math.min(aT, (Long)aE.getValue()[0]);
			}
		}
		return aT == Long.MAX_VALUE ? 0 : Math.max(0, aT);
	}

	/** The pointer of the user clicks the ruler of the monitor at the time aMS of the montage (aDur long) */
	static void clickRuler(TDenlive aTDe,long aMS,long aDur) throws Exception {
		Point[] aAt = {null};
		int[] aX = {0};
		aTDe.gui.display.syncExec(() -> {
			MonitorRulerGUI aR = aTDe.gui.monitorRulerGUI;
			if(aR == null || aR.canvas == null || aR.canvas.isDisposed()) {
				return;
			}
			Rectangle aC = aR.canvas.getClientArea();
			aX[0] = aR.timeToX(aMS, aDur, aC.width);
			aAt[0] = aR.canvas.toDisplay(aX[0], aC.height/2);
		});
		if(aAt[0] == null) {
			return;
		}
		moveTo(aTDe, aAt[0].x, aAt[0].y, 900);
		Thread.sleep(250);
		click(aTDe.gui.display);
		Thread.sleep(200);
		//The button event of the virtual X server (Xvnc + XTest) reaches GTK with x = 0 whatever the place of the pointer
		//(seen by TutoTest: x -194 on the ruler, with or without window manager): the ruler given the place of the pointer
		//as its own MouseDown would
		aTDe.gui.display.syncExec(() -> {
			MonitorRulerGUI aR = aTDe.gui.monitorRulerGUI;
			if(aR != null && !aR.canvas.isDisposed() && Math.abs(aTDe.timeLineStack.getRequestedTimePosMS()-aMS) > Math.max(100, aDur/50)) {
				aR.moveTo(aX[0]);
			}
		});
		System.err.println("Tuto: ruler clicked at "+aMS+" ms, time cursor "+aTDe.timeLineStack.getRequestedTimePosMS());
	}

	/** The video aRec with the sound played meanwhile (the files of the tap at their time) into aOut; false: none */
	static boolean withSound(ScreenRecorder aRec,File aOut) {
		File aIdx = tap == null ? null : new File(tap.getPath()+".txt");
		System.clearProperty("tde.audioTap");
		if(aIdx == null || !aIdx.exists()) {
			return false;
		}
		try {
			java.util.List<String> aCmd = new java.util.ArrayList<String>(java.util.List.of(Ffmpeg.ffmpegPath(), "-y", "-v", "error", "-i", aRec.file.getPath()));
			StringBuilder aF = new StringBuilder();
			int aN = 0;
			for(String aL : Files.readAllLines(aIdx.toPath())) {
				String[] aP = aL.trim().split(" ");
				File aPcm = new File(tap.getPath()+"_"+aP[0]+".pcm");
				if(aP.length < 2 || !aPcm.exists() || aPcm.length() == 0) {
					continue;
				}
				long aDelay = Math.max(0, Long.parseLong(aP[1])-aRec.startMS);
				aCmd.addAll(java.util.List.of("-f", "s16le", "-ar", ""+AudioMixer.RATE, "-ac", ""+AudioMixer.CHANNELS, "-i", aPcm.getPath()));
				aN++;
				aF.append("[").append(aN).append(":a]adelay=").append(aDelay).append(":all=1[a").append(aN).append("];");
			}
			if(aN == 0) {
				return false;
			}
			for(int i = 1;i <= aN;i++) {
				aF.append("[a").append(i).append("]");
			}
			aF.append("amix=inputs=").append(aN).append(":normalize=0:duration=longest[a]");
			aCmd.addAll(java.util.List.of("-filter_complex", aF.toString(), "-map", "0:v", "-map", "[a]", "-c:v", "copy", "-c:a", "aac", "-b:a", "160k",
					"-movflags", "+faststart", aOut.getPath()));
			Process aP = new ProcessBuilder(aCmd).redirectErrorStream(true).start();
			String aMsg = new String(aP.getInputStream().readAllBytes());
			int aExit = aP.waitFor();
			System.err.println("Tuto: sound of "+aN+" plays mixed into the video, ffmpeg "+aExit+(aMsg.isBlank() ? "" : ": "+aMsg));
			return aExit == 0 && aOut.length() > 0;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return false;
		}
	}

	/** The control of a help key in the main window, null when none */
	static Control keyed(TDenlive aTDe,AssistantGUI aG,String aKey) {
		Control[] aR = {null};
		aTDe.gui.display.syncExec(() -> {
			aR[0] = AssistantDriver.findByKey(aTDe.gui.shell, aKey);
			if(aR[0] != null && (aR[0].isDisposed() || !aR[0].isVisible())) {
				aR[0] = null;
			}
		});
		return aR[0];
	}

	/** The middle of a control, display coordinates (UI thread) */
	static Point center(Control aC) {
		Rectangle aB = aC.getBounds();
		return aC.getParent().toDisplay(aB.x+aB.width/2, aB.y+aB.height/2);
	}

	static void clickOn(TDenlive aTDe,Control aC) throws Exception {
		Point[] aAt = {null};
		aTDe.gui.display.syncExec(() -> aAt[0] = aC.isDisposed() ? null : center(aC));
		if(aAt[0] == null) {
			return;
		}
		moveTo(aTDe, aAt[0].x, aAt[0].y, 900);
		Thread.sleep(250);
		click(aTDe.gui.display);
	}

	/** The real pointer glided to (aX, aY) in aMs (eased) */
	static void moveTo(TDenlive aTDe,int aX,int aY,long aMs) throws Exception {
		Display aD = aTDe.gui.display;
		Point[] aFrom = {null};
		aD.syncExec(() -> aFrom[0] = aD.getCursorLocation());
		int aSteps = (int)Math.max(1, aMs/16);
		for(int i = 1;i <= aSteps;i++) {
			double t = i/(double)aSteps;
			double s = t*t*(3-2*t);
			post(aD, SWT.MouseMove, (int)Math.round(aFrom[0].x+(aX-aFrom[0].x)*s), (int)Math.round(aFrom[0].y+(aY-aFrom[0].y)*s), 0);
			Thread.sleep(16);
		}
	}

	static void click(Display aD) throws Exception {
		post(aD, SWT.MouseDown, 0, 0, 1);
		Thread.sleep(90);
		post(aD, SWT.MouseUp, 0, 0, 1);
	}

	static void post(Display aD,int aType,int aX,int aY,int aButton) {
		Event e = new Event();
		e.type = aType;
		//On the UI thread (SWT refuses it from another thread on GTK)
		aD.syncExec(() -> {
			if(aType == SWT.MouseMove) {
				e.x = aX;
				e.y = aY;
			}
			else {
				//A button: at the place of the pointer (GTK gives the event the x, y posted: 0, 0 by default, which a
				//button ignores but not the ruler of the monitor)
				Point aP = aD.getCursorLocation();
				e.x = aP.x;
				e.y = aP.y;
				e.button = aButton;
			}
			aD.post(e);
		});
	}
}
