package com.cubaix.TDenlive.GUI;

import java.awt.image.BufferedImage;

import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.ImageTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import com.cubaix.TDenlive.GUI.AppMessageBox;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Media;

/**
 * "Copy" button of the main toolbar (left of the news): a menu to make illustrations, copied to the clipboard as an
 * image: the image of the monitor in its view mode (anaglyph, side by side...) at the resolution of its processing
 * mode (576 lines by default), the window of the application, or the whole screen holding it. The menu is closed and
 * the window painted again before the capture (it is not on the result); a camera shutter sound is played meanwhile.
 * macOS: the window and the screen by screencapture (Screen Recording permission for the other applications shown),
 * elsewhere by a GC on the display.
 */
public class ScreenCopyGUI {
	//Time left to the menu to disappear and to the window to be painted again before the capture
	static final int CAPTURE_DELAY_MS = 250;

	/** The menu below aButton */
	public static void show(TDenlive aTDe, Control aButton) {
		TDeGUI aGUI = aTDe.gui;
		Menu aMenu = new Menu(aButton.getShell(), SWT.POP_UP);
		int aMode = aGUI.monitorGUI != null ? aGUI.monitorGUI.processingMode : TDConfig.PROCESSING_MODE_WORK;
		String aRes = ""+aTDe.config.processingResValues[aMode];
		if(canCopyHdr(aTDe)) {
			//The monitor computed in HDR: an SDR copy (image) or an HDR one (AVIF)
			item(aMenu, aGUI.lngs.get("Copy.MonitorSdr").replace("%RES%", aRes)
					, aGUI.imgsSwt.getIcon("camera.png"), () -> copyMonitor(aTDe, false));
			item(aMenu, aGUI.lngs.get("Copy.MonitorHdr").replace("%RES%", aRes)
					, aGUI.imgsSwt.getIcon("camera.png"), () -> copyMonitor(aTDe, true));
		}
		else {
			item(aMenu, aGUI.lngs.get("Copy.Monitor").replace("%RES%", aRes)
					, aGUI.imgsSwt.getIcon("camera.png"), () -> copyMonitor(aTDe, false));
		}
		if(isMac() && aGUI.monitorGUI != null && aGUI.monitorGUI.isHdrShown()) {
			//The monitor shown in HDR: SDR captures, or HDR ones holding the HDR image of the monitor (AVIF)
			item(aMenu, aGUI.lngs.get("Copy.WindowSdr"), null, () -> copyWindow(aTDe, false));
			item(aMenu, aGUI.lngs.get("Copy.WindowHdr"), null, () -> copyWindow(aTDe, true));
			item(aMenu, aGUI.lngs.get("Copy.ScreenSdr"), null, () -> copyScreen(aTDe, false));
			item(aMenu, aGUI.lngs.get("Copy.ScreenHdr"), null, () -> copyScreen(aTDe, true));
		}
		else {
			item(aMenu, aGUI.lngs.get("Copy.Window"), null, () -> copyWindow(aTDe, false));
			item(aMenu, aGUI.lngs.get("Copy.Screen"), null, () -> copyScreen(aTDe, false));
		}
		//Film the application (Ctrl+Shift+R)
		new MenuItem(aMenu, SWT.SEPARATOR);
		item(aMenu, aGUI.lngs.get(ScreenRecorder.isRecording() ? "Copy.RecordStop" : "Copy.Record").replace("%MOD%", isMac() ? "Cmd" : "Ctrl")
				, null, () -> ScreenRecorder.toggle(aTDe));
		Rectangle aB = aButton.getBounds();
		Point aP = aButton.getParent().toDisplay(aB.x, aB.y+aB.height);
		aMenu.setLocation(aP);
		aMenu.setVisible(true);
	}

	static void item(Menu aMenu, String aText, Image aIcon, Runnable aAction) {
		MenuItem aI = new MenuItem(aMenu, SWT.PUSH);
		aI.setText(aText);
		if(aIcon != null) {
			aI.setImage(aIcon);
		}
		aI.addListener(SWT.Selection, e -> later(aMenu, aAction));
	}

	/** aAction once the menu is gone and the window painted again */
	static void later(Menu aMenu, Runnable aAction) {
		org.eclipse.swt.widgets.Display aD = aMenu.getDisplay();
		aD.asyncExec(() -> {
			if(!aMenu.isDisposed()) {
				aMenu.setVisible(false);
				aMenu.dispose();
			}
			for(org.eclipse.swt.widgets.Shell aS : aD.getShells()) {
				if(!aS.isDisposed()) {
					aS.update();
				}
			}
			aD.timerExec(CAPTURE_DELAY_MS, aAction);
		});
	}

	static boolean isMac() {
		return System.getProperty("os.name").toLowerCase().contains("mac");
	}

	/**
	 * True if the monitor can be copied in HDR: its processing mode computed in HDR, a view mode with an HDR image
	 * (side by side, one eye, a two-color anaglyph; not the interlaced ones)
	 */
	static boolean canCopyHdr(TDenlive aTDe) {
		MonitorGUI aMon = aTDe.gui.monitorGUI;
		if(aMon == null || aMon.mixer == null || !aTDe.config.processingHdr[aMon.processingMode]) {
			return false;
		}
		return aMon.mixer.canMixHdr() || anaglyphType(aMon.mixer) != null;
	}

	static String anaglyphType(com.cubaix.TDenlive.processors.Mixer aMixer) {
		return aMixer instanceof com.cubaix.TDenlive.processors.AnaMixer
				? ((com.cubaix.TDenlive.processors.AnaMixer)aMixer).anaglyphType() : null;
	}

	/**
	 * The monitor in its view mode at the resolution of its processing mode, the part shown by its zoom and position;
	 * aHdr: its values above the SDR white kept, as an HDR AVIF (HdrStill, transfer HLG when the HDR output of the
	 * videos is HLG, else PQ) put on the clipboard as AVIF data and as a file; else an SDR image (the HDR clips tone
	 * mapped by the default compression, as on an SDR monitor)
	 */
	static void copyMonitor(TDenlive aTDe, boolean aHdr) {
		TDeGUI aGUI = aTDe.gui;
		MonitorGUI aMon = aGUI.monitorGUI;
		if(aMon == null || aMon.media == null || aMon.mixer == null) {
			error(aTDe, aGUI.lngs.get("Copy.MonitorEmpty"));
			return;
		}
		PlayerControlGUI.pauseForEdit(aTDe);
		aGUI.shell.setCursor(aGUI.waitCursor);
		Media aMedia = aMon.media;
		int aMode = aMon.processingMode;
		com.cubaix.TDenlive.processors.Mixer aMixer = aMon.mixer.copyMode();
		//The part of the image shown: zoom and position of the monitor
		aMixer.setZoom(aMon.mixer.getZoom());
		aMixer.setX(aMon.mixer.getX());
		aMixer.setY(aMon.mixer.getY());
		shutter();
		//Computed apart under the lock of the monitor (the UI thread must not wait for it: its processors may
		//syncExec), copied by the UI thread
		Thread aTh = new Thread(() -> {
			ImageData aID = null;
			String aErr = null;
			String aHdrPath = null;
			try {
				BufferedImage aL, aR;
				//Not during an image of the AI hole filling precomputation, nor of the monitor
				com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
				try {
					synchronized(aMon) {
						//SDR or HDR whatever the display of the monitor
						com.cubaix.TDenlive.processors.HdrCompression.monitorCopySdr = !aHdr;
						try {
							long aT = aMedia.getRequestedTimePosMS();
							aMedia.reBuild(aMode, aT);
							aL = aMedia.getFinalLeft(aMode, aT);
							aR = aMedia.getFinalRight(aMode, aT);
						}
						finally {
							com.cubaix.TDenlive.processors.HdrCompression.monitorCopySdr = null;
						}
					}
				}
				finally {
					com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
					//The monitor computed again in its own range
					aGUI.display.asyncExec(aMon::redraw);
				}
				if(aL == null || aR == null) {
					throw new Exception(aGUI.lngs.get("Copy.MonitorEmpty"));
				}
				if(aHdr) {
					BufferedImage aBI;
					String aAna = anaglyphType(aMixer);
					if(aMixer.canMixHdr()) {
						aBI = aMixer.mix2Hdr(aL, aR, aMode, new Rectangle(0, 0, aMixer.getNbViews()*aL.getWidth(), aL.getHeight()));
					}
					else {
						aBI = com.cubaix.TDenlive.utils.HdrStill.anaglyph(
								TDeGUI.zoomedHdr(aL, aMixer.getZoom(), aMixer.getX(), aMixer.getY())
								, TDeGUI.zoomedHdr(aR, aMixer.getZoom(), aMixer.getX(), aMixer.getY()), aAna);
					}
					if(aBI == null) {
						throw new Exception(aGUI.lngs.get("Copy.MonitorEmpty"));
					}
					java.io.File aF = hdrCopyFile();
					com.cubaix.TDenlive.utils.HdrStill.save(aF.getAbsolutePath(), aBI, hdrTransfer(aTDe));
					aHdrPath = aF.getAbsolutePath();
				}
				else {
					//At the size of the views: one view (anaglyph...) or both side by side
					Image aI = aMixer.mix2Swt(aL, aR, aMode, new Rectangle(0, 0, 2*aL.getWidth(), aL.getHeight()));
					try {
						aID = aI.getImageData();
					}
					finally {
						aI.dispose();
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aErr = t.getMessage() == null ? t.toString() : t.getMessage();
			}
			final ImageData aFID = aID;
			final String aFHdr = aHdrPath;
			final String aFErr = aErr;
			aGUI.display.asyncExec(() -> {
				if(aGUI.shell.isDisposed()) {
					return;
				}
				aGUI.shell.setCursor(null);
				if(aFHdr != null) {
					hdrToClipboard(aTDe, aFHdr);
				}
				else if(aFID != null) {
					toClipboard(aTDe, aFID);
				}
				else {
					error(aTDe, aFErr);
				}
			});
		}, "3De-CopyMonitor");
		aTh.setDaemon(true);
		aTh.start();
	}

	/**
	 * The image of the monitor (its media at the time cursor, in its processing mode, mixed by its view mode with
	 * its zoom: what the monitor shows, at the size of the views) saved as a PNG into aOut, for the AI assistant.
	 * Not on the UI thread (the media is computed under the lock of the monitor).
	 * @throws Exception when the monitor shows nothing
	 */
	/**
	 * The image of the monitor for the AI assistant, saved as a PNG into aOut. In a mode computed in HDR, its values
	 * kept (no clipping at the SDR white), then the whole image brought to SDR by the default sigmoid of the HDR
	 * compression (HdrCompression.compressDefault(): a normalized scale of light).
	 * @return true if the image was normalized from HDR
	 */
	public static boolean monitorPng(TDenlive aTDe, java.io.File aOut) throws Exception {
		TDeGUI aGUI = aTDe.gui;
		MonitorGUI aMon = aGUI.monitorGUI;
		if(aMon == null || aMon.media == null || aMon.mixer == null) {
			throw new Exception("the monitor shows nothing");
		}
		Media aMedia = aMon.media;
		int aMode = aMon.processingMode;
		com.cubaix.TDenlive.processors.Mixer aMixer = aMon.mixer.copyMode();
		aMixer.setZoom(aMon.mixer.getZoom());
		aMixer.setX(aMon.mixer.getX());
		aMixer.setY(aMon.mixer.getY());
		BufferedImage aL, aR;
		com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
		try {
			synchronized(aMon) {
				//HDR values kept, normalized below
				com.cubaix.TDenlive.processors.HdrCompression.monitorCopySdr = !aTDe.config.processingHdr[aMode];
				try {
					long aT = aMedia.getRequestedTimePosMS();
					aMedia.reBuild(aMode, aT);
					aL = aMedia.getFinalLeft(aMode, aT);
					aR = aMedia.getFinalRight(aMode, aT);
				}
				finally {
					com.cubaix.TDenlive.processors.HdrCompression.monitorCopySdr = null;
				}
			}
		}
		finally {
			com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
			aGUI.display.asyncExec(aMon::redraw);
		}
		if(aL == null || aR == null) {
			throw new Exception("the monitor shows nothing");
		}
		boolean aHdr = aL.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferFloat;
		if(aHdr) {
			aL = com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aL);
			aR = com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aR);
		}
		Image aI = aMixer.mix2Swt(aL, aR, aMode, new Rectangle(0, 0, 2*aL.getWidth(), aL.getHeight()));
		try {
			org.eclipse.swt.graphics.ImageLoader aIL = new org.eclipse.swt.graphics.ImageLoader();
			aIL.data = new ImageData[] {aI.getImageData()};
			aIL.save(aOut.getAbsolutePath(), org.eclipse.swt.SWT.IMAGE_PNG);
		}
		finally {
			aI.dispose();
		}
		return aHdr;
	}

	/**
	 * The main window for the AI assistant (areaPng()), with the monitor shown in HDR put back at its place brought
	 * to SDR by the default sigmoid (the capture of the system clips or misses the HDR layer). Not on the UI thread.
	 * @return true if the monitor part was normalized from HDR
	 */
	public static boolean windowPng(TDenlive aTDe, Rectangle aR, java.io.File aOut) throws Exception {
		Rectangle aMonR = new Rectangle(0, 0, 0, 0);
		BufferedImage[] aMon = {null};
		aTDe.gui.display.syncExec(() -> {
			if(aTDe.gui.monitorGUI != null && aTDe.gui.monitorGUI.isHdrShown()) {
				aMon[0] = aTDe.gui.monitorGUI.hdrShown(aMonR);
			}
		});
		areaPng(aTDe, aR, aOut);
		if(aMon[0] == null) {
			return false;
		}
		BufferedImage aCap = javax.imageio.ImageIO.read(aOut);
		if(aCap == null) {
			return false;
		}
		BufferedImage aOut8 = new BufferedImage(aCap.getWidth(), aCap.getHeight(), BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aOut8.createGraphics();
		try {
			aG.drawImage(aCap, 0, 0, null);
			BufferedImage aSdr = com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aMon[0]);
			//Points -> pixels of the capture (Retina: 2)
			double aK = aCap.getWidth()/(double)aR.width;
			java.awt.geom.AffineTransform aAT = java.awt.geom.AffineTransform.getTranslateInstance(
					(aMonR.x-aR.x)*aK, (aMonR.y-aR.y)*aK);
			aAT.scale(aMonR.width*aK/aSdr.getWidth(), aMonR.height*aK/aSdr.getHeight());
			com.cubaix.TDenlive.utils.FloatDraw.draw(aG, aOut8, aSdr, aAT, 1f);
		}
		finally {
			aG.dispose();
		}
		javax.imageio.ImageIO.write(aOut8, "png", aOut);
		return true;
	}

	/**
	 * The area aR of the screen (display coordinates: the main window) saved as a PNG into aOut, for the AI
	 * assistant: macOS screencapture into the file, else (or when it fails) a copy of the display by SWT on the UI
	 * thread. Not on the UI thread.
	 */
	public static void areaPng(TDenlive aTDe, Rectangle aR, java.io.File aOut) throws Exception {
		aOut.delete();
		if(isMac()) {
			try {
				Process aP = new ProcessBuilder("/usr/sbin/screencapture", "-x", "-t", "png", "-R"
						, aR.x+","+aR.y+","+aR.width+","+aR.height, aOut.getAbsolutePath()).redirectErrorStream(true).start();
				String aMsg = new String(aP.getInputStream().readAllBytes());
				if(aP.waitFor() == 0 && aOut.length() > 0) {
					return;
				}
				System.err.println("AI assistant: screencapture failed: "+aMsg.trim());
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		Throwable[] aErr = {null};
		aTDe.gui.display.syncExec(() -> {
			org.eclipse.swt.widgets.Display aD = aTDe.gui.display;
			Image aI = new Image(aD, aR.width, aR.height);
			GC aGC = new GC(aD);
			try {
				aGC.copyArea(aI, aR.x, aR.y);
				org.eclipse.swt.graphics.ImageLoader aIL = new org.eclipse.swt.graphics.ImageLoader();
				aIL.data = new ImageData[] {aI.getImageData()};
				aIL.save(aOut.getAbsolutePath(), org.eclipse.swt.SWT.IMAGE_PNG);
			}
			catch(Throwable t) {
				aErr[0] = t;
			}
			finally {
				aGC.dispose();
				aI.dispose();
			}
		});
		if(aErr[0] != null) {
			throw new Exception("the window could not be captured: "+aErr[0]);
		}
	}

	/** The main window of the application */
	static void copyWindow(TDenlive aTDe, boolean aHdr) {
		copyArea(aTDe, aTDe.gui.shell.getBounds(), aHdr);
	}

	/** The whole screen holding the main window */
	static void copyScreen(TDenlive aTDe, boolean aHdr) {
		copyArea(aTDe, aTDe.gui.shell.getMonitor().getBounds(), aHdr);
	}

	/**
	 * The area aR of the screen (display coordinates); aHdr (macOS, monitor shown in HDR): the capture of the system
	 * (SDR: screencapture has no HDR option), with the HDR image of the monitor put back at its place, as an HDR
	 * AVIF (see hdrToClipboard())
	 */
	static void copyArea(TDenlive aTDe, Rectangle aR, boolean aHdr) {
		shutter();
		try {
			if(aHdr && isMac()) {
				copyAreaHdr(aTDe, aR);
				return;
			}
			if(isMac()) {
				//-x: no sound of its own, -c: to the clipboard, -R: the area (points)
				Process aP = new ProcessBuilder("/usr/sbin/screencapture", "-x", "-c", "-R"
						, aR.x+","+aR.y+","+aR.width+","+aR.height).redirectErrorStream(true).start();
				String aOut = new String(aP.getInputStream().readAllBytes());
				int aExit = aP.waitFor();
				if(aExit != 0) {
					throw new Exception("screencapture "+aExit+" "+aOut.trim());
				}
				return;
			}
			org.eclipse.swt.widgets.Display aD = aTDe.gui.display;
			Image aI = new Image(aD, aR.width, aR.height);
			GC aGC = new GC(aD);
			try {
				aGC.copyArea(aI, aR.x, aR.y);
			}
			finally {
				aGC.dispose();
			}
			try {
				toClipboard(aTDe, aI.getImageData());
			}
			finally {
				aI.dispose();
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			error(aTDe, t.getMessage() == null ? t.toString() : t.getMessage());
		}
	}

	static void copyAreaHdr(TDenlive aTDe, Rectangle aR) throws Exception {
		TDeGUI aGUI = aTDe.gui;
		Rectangle aMonR = new Rectangle(0, 0, 0, 0);
		BufferedImage aMon = aGUI.monitorGUI != null ? aGUI.monitorGUI.hdrShown(aMonR) : null;
		java.io.File aPng = java.io.File.createTempFile("3De_capture_", ".png");
		Process aP = new ProcessBuilder("/usr/sbin/screencapture", "-x", "-t", "png", "-R"
				, aR.x+","+aR.y+","+aR.width+","+aR.height, aPng.getAbsolutePath()).redirectErrorStream(true).start();
		String aOut = new String(aP.getInputStream().readAllBytes());
		int aExit = aP.waitFor();
		if(aExit != 0 || !aPng.isFile()) {
			throw new Exception("screencapture "+aExit+" "+aOut.trim());
		}
		aGUI.shell.setCursor(aGUI.waitCursor);
		Thread aTh = new Thread(() -> {
			String aErr = null, aPath = null;
			try {
				BufferedImage aCap = javax.imageio.ImageIO.read(aPng);
				if(aCap == null) {
					throw new Exception("capture not read");
				}
				BufferedImage aF = com.cubaix.TDenlive.utils.HdrStill.toFloat(aCap);
				if(aMon != null) {
					//Points -> pixels of the capture (Retina: 2)
					double aK = aCap.getWidth()/(double)aR.width;
					java.awt.geom.AffineTransform aAT = java.awt.geom.AffineTransform.getTranslateInstance(
							(aMonR.x-aR.x)*aK, (aMonR.y-aR.y)*aK);
					aAT.scale(aMonR.width*aK/aMon.getWidth(), aMonR.height*aK/aMon.getHeight());
					com.cubaix.TDenlive.utils.FloatDraw.draw(aF, aMon, aAT, 1f);
				}
				aPath = hdrCopyFile().getAbsolutePath();
				com.cubaix.TDenlive.utils.HdrStill.save(aPath, aF, hdrTransfer(aTDe));
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aErr = t.getMessage() == null ? t.toString() : t.getMessage();
			}
			finally {
				aPng.delete();
			}
			final String aFPath = aPath, aFErr = aErr;
			aGUI.display.asyncExec(() -> {
				if(aGUI.shell.isDisposed()) {
					return;
				}
				aGUI.shell.setCursor(null);
				if(aFPath != null) {
					hdrToClipboard(aTDe, aFPath);
				}
				else {
					error(aTDe, aFErr);
				}
			});
		}, "3De-CopyAreaHdr");
		aTh.setDaemon(true);
		aTh.start();
	}

	/** New file of an HDR copy (AVIF) in the temporary folder */
	static java.io.File hdrCopyFile() {
		java.io.File aDir = new java.io.File(System.getProperty("java.io.tmpdir"), "3Denlive_Copies");
		aDir.mkdirs();
		return new java.io.File(aDir, "3Denlive_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new java.util.Date())
				+com.cubaix.TDenlive.utils.HdrStill.EXT);
	}

	/** Transfer of the HDR copies: HLG when the HDR output of the videos is HLG, else PQ */
	static String hdrTransfer(TDenlive aTDe) {
		return "HLG".equals(aTDe.config.renderOutputHdr) ? "HLG" : "PQ";
	}

	//The clipboard of the application, kept for its whole life: on GTK (Linux) the data are given to the application that
	//pastes when it asks, by this object (SWT clears them when it is disposed: the copy made the sound of the shutter and
	//nothing was in the clipboard); Cocoa and Windows take them at once
	static Clipboard held = null;

	static Clipboard clipboard(TDenlive aTDe) {
		if(held == null || held.isDisposed()) {
			held = new Clipboard(aTDe.gui.display);
		}
		return held;
	}

	static void toClipboard(TDenlive aTDe, ImageData aID) {
		clipboard(aTDe).setContents(new Object[] {aID}, new Transfer[] {ImageTransfer.getInstance()});
	}

	/**
	 * The HDR AVIF file aPath on the clipboard: its data (type public.avif: the applications reading the AVIF images)
	 * and the file itself (Finder, mail, messages...); no SDR image with it, an application could take it instead
	 */
	static void hdrToClipboard(TDenlive aTDe, String aPath) {
		try {
			byte[] aData = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(aPath));
			clipboard(aTDe).setContents(new Object[] {aData, new String[] {aPath}}
					, new Transfer[] {AvifTransfer.INSTANCE, org.eclipse.swt.dnd.FileTransfer.getInstance()});
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			error(aTDe, t.getMessage() == null ? t.toString() : t.getMessage());
		}
	}

	/** Raw AVIF data on the clipboard (type public.avif on macOS, image/avif elsewhere) */
	static class AvifTransfer extends org.eclipse.swt.dnd.ByteArrayTransfer {
		static final String NAME = isMac() ? "public.avif" : "image/avif";
		static final int ID = registerType(NAME);
		static final AvifTransfer INSTANCE = new AvifTransfer();

		@Override
		protected String[] getTypeNames() {
			return new String[] {NAME};
		}

		@Override
		protected int[] getTypeIds() {
			return new int[] {ID};
		}

		@Override
		protected boolean validate(Object aO) {
			return aO instanceof byte[];
		}
	}

	static void error(TDenlive aTDe, String aMsg) {
		AppMessageBox aMB = new AppMessageBox(aTDe.gui.shell, SWT.ICON_ERROR|SWT.OK);
		aMB.setText("3Denlive");
		aMB.setMessage(aTDe.gui.lngs.get("Copy.Failed")+"\n"+aMsg);
		aMB.open();
	}

	//Shutter sound, made once (44.1 kHz mono 16 bits)
	static byte[] SHUTTER = null;
	static final float RATE = 44100f;

	/**
	 * Camera shutter sound (synthesized: the opening then the closing of the shutter, two short clicks of filtered
	 * noise over a low thump), played in the background
	 */
	public static void shutter() {
		Thread aTh = new Thread(() -> {
			try {
				byte[] aPcm = shutterPcm();
				javax.sound.sampled.AudioFormat aF = new javax.sound.sampled.AudioFormat(RATE, 16, 1, true, false);
				javax.sound.sampled.SourceDataLine aLine = javax.sound.sampled.AudioSystem.getSourceDataLine(aF);
				aLine.open(aF, aPcm.length);
				aLine.start();
				aLine.write(aPcm, 0, aPcm.length);
				aLine.drain();
				aLine.close();
			}
			catch(Throwable t) {
				//No sound device: no sound
				System.err.println("Shutter sound: "+t);
			}
		}, "3De-Shutter");
		aTh.setDaemon(true);
		aTh.start();
	}

	static synchronized byte[] shutterPcm() {
		if(SHUTTER == null) {
			int aN = (int)(RATE*0.22);
			double[] aS = new double[aN];
			java.util.Random aRnd = new java.util.Random(3);
			//Two clicks: at 0 and 75 ms
			double[] aStarts = {0.0, 0.075};
			double[] aGains = {1.0, 0.8};
			double aLp = 0, aHpIn = 0, aHpOut = 0;
			for(int i = 0;i < aN;i++) {
				double t = i/RATE;
				double v = 0;
				for(int c = 0;c < aStarts.length;c++) {
					double d = t-aStarts[c];
					if(d >= 0) {
						//Sharp attack, fast decay of the noise; a low thump of the mechanism
						double aEnv = Math.exp(-d/0.012)*(1-Math.exp(-d/0.0004));
						v += aGains[c]*(aEnv*(aRnd.nextDouble()*2-1)
								+0.6*Math.exp(-d/0.02)*Math.sin(2*Math.PI*140*d));
					}
				}
				//Band: a light low pass then a high pass (a dry click, not a hiss)
				aLp += 0.45*(v-aLp);
				aHpOut = 0.97*(aHpOut+aLp-aHpIn);
				aHpIn = aLp;
				aS[i] = aHpOut;
			}
			double aMax = 1e-9;
			for(double v : aS) {
				aMax = Math.max(aMax, Math.abs(v));
			}
			byte[] aB = new byte[2*aN];
			for(int i = 0;i < aN;i++) {
				int v = (int)Math.round(aS[i]/aMax*0.8*32767);
				aB[2*i] = (byte)(v & 0xFF);
				aB[2*i+1] = (byte)((v >> 8) & 0xFF);
			}
			SHUTTER = aB;
		}
		return SHUTTER;
	}
}
