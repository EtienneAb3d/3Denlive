package com.cubaix.TDenlive.ffmpeg;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Comparator;
import java.util.Vector;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.utils.StringUtils;

public class VideoReader {
	TDenlive tde = null;
	public String path = null;
	Vector<VideoImage> buffer = new Vector<VideoImage>();
	
	public long durationMS = -1;
	public double origFps = 30;
	public int origWidth = 0;
	//Image of a video that can't be decoded (missing file)
	static final int MISSING_W = 640;
	static final int MISSING_H = 360;
	public int origHeight = 0;
	public double currentFps = 30;
	public int currentWidth = 0;
	public int currentHeight = 0;
	public String currentResize = ""; 
	//The decoder gives float HDR images (wantsHdr() when it was started)
	boolean currentHdr = false;
	
	Thread readerTh = null;
	FfmpegDecoder decoder = null;
	int countFrames = 0;
	
	VideoReader sync = null;
	
	//Last image given, and its processing mode: shown again past the last frame of the video
	BufferedImage lastImage = null;
	int lastImageMode = -1;
	
	//Texture mode: reads, outside the RENDER mode, its texture copy at the VHS height (StringUtils.path2texturecopy())
	//instead of the work copy (the 3D models textured by the video, Texture3D.MediaSource)
	public final boolean texture;
	//Height of the texture copies
	public static final int TEXTURE_H = TDConfig.RESVALUES[TDConfig.RES_VHS];

	public VideoReader(TDenlive aTDe,String aPath,VideoReader aSync) {
		this(aTDe, aPath, aSync, false);
	}

	public VideoReader(TDenlive aTDe,String aPath,VideoReader aSync,boolean aTexture) {
		tde = aTDe;
		path = aPath;
		sync = aSync;
		texture = aTexture;

		//Size, duration and rate of the original: known from another reader of the same file (its texture readers,
		//the right reader...), else from a first image decoded at original size (more than a second for a large
		//video on a slow machine, at each new reader)
		String aInfoKey = infoKey(aPath);
		double[] aInfo = aInfoKey == null ? null : INFOS.get(aInfoKey);
		if(aInfo != null) {
			origWidth = (int)aInfo[0];
			origHeight = (int)aInfo[1];
			durationMS = (long)aInfo[2];
			origFps = aInfo[3];
		}
		else {
			read(TDConfig.PROCESSING_MODE_RENDER,0, 1,FfmpegDecoder.FILESIZE,FfmpegDecoder.FILEFPS);
			if(buffer.size() > 0) {
				BufferedImage aBI = buffer.elementAt(0).bi;
				origWidth = aBI.getWidth();
				origHeight = aBI.getHeight();
				if(aInfoKey != null && durationMS >= 0) {
					INFOS.put(aInfoKey, new double[] {origWidth, origHeight, durationMS, origFps});
				}
			}
		}
		if(origWidth > 0 && origHeight > 0) {

			if(new File(workPath(TDConfig.PROCESSING_MODE_WORK)).length() > 0 || new File(unsizedWorkPath()).length() > 0) {
				//Its size checked (or the copy without height of 1.16.49 and before renamed) in the background, not to slow down the loading
				Thread aTh = new Thread(this::checkWorkCopy, "3De-WorkCopyCheck");
				aTh.setDaemon(true);
				aTh.start();
			}
			else {
				checkWorkCopy();
			}
		}
		//Don't keep the RENDER quality
		stopFeed();
		synchronized(READERS) {
			READERS.add(this);
		}
	}

	//Size, duration and rate of the originals {width, height, duration ms, fps} by path|size|date
	static final java.util.Map<String, double[]> INFOS = new java.util.concurrent.ConcurrentHashMap<String, double[]>();

	/** Frame rate of a video file known by a reader of this session, -1 if none */
	public static double knownFps(String aPath) {
		String aKey = infoKey(aPath);
		double[] aInfo = aKey == null ? null : INFOS.get(aKey);
		return aInfo == null ? -1 : aInfo[3];
	}

	static String infoKey(String aPath) {
		File aF = aPath == null ? null : new File(aPath);
		return aF == null || !aF.isFile() ? null : aF.getAbsolutePath()+"|"+aF.length()+"|"+aF.lastModified();
	}

	//Readers of the videos opened (work copies checked again when the work resolution changes)
	static final java.util.Set<VideoReader> READERS = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<VideoReader, Boolean>());
	//Work copies being made in this session -> their job (one ffmpeg pass per video and kind, all its sizes); the end
	//checks them again
	static final java.util.Map<String, Object> MAKING = new java.util.HashMap<String, Object>();

	/** Number of videos whose work copies are being made (or waiting for their turn, FfmpegTranscoder.SLOTS) */
	public static int workCopiesInProgress() {
		synchronized(MAKING) {
			java.util.Set<Object> aJobs = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
			aJobs.addAll(MAKING.values());
			return aJobs.size();
		}
	}

	/** The mode whose resolution a copy has: FULLSCREEN its own, every other mode read from a copy that of WORK */
	static int copyMode(int aProcessingMode) {
		return aProcessingMode == TDConfig.PROCESSING_MODE_FULLSCREEN ? TDConfig.PROCESSING_MODE_FULLSCREEN : TDConfig.PROCESSING_MODE_WORK;
	}

	/** Modes that have their own work copy (all the modes but RENDER read one): the monitor and the full screen player */
	static final int[] COPY_MODES = {TDConfig.PROCESSING_MODE_WORK, TDConfig.PROCESSING_MODE_FULLSCREEN};

	/**
	 * The copy read outside RENDER in aProcessingMode: the work copy at the height of its resolution
	 * (StringUtils.sizedCopy(): one file per resolution, kept when it changes; the monitor and the full screen player
	 * each their own), or the texture copy (always at the VHS height)
	 */
	String workPath(int aProcessingMode) {
		String aDir = tde == null ? null : tde.getWorkCacheDir();
		return texture ? StringUtils.path2texturecopy(path, aDir) : StringUtils.sizedCopy(StringUtils.path2workingcopy(path, aDir), workSize(aProcessingMode)[1], fpsTag());
	}

	/**
	 * Images per second of the work copies of this video: the rate of the monitor (TDConfig.workFps(): 15, the output
	 * rate or the rate of the original, never more than it); the texture copy always at 15 at most
	 */
	double copyFps() {
		double aO = origFps > 0 ? origFps : 15;
		return texture || tde == null ? Math.min(15, aO) : tde.config.workFps(origFps);
	}

	/** The rate of the copies in their name (StringUtils.fpsTag()): "" for 15 (or a slower video), as before 2.0.177 */
	String fpsTag() {
		return texture ? "" : StringUtils.fpsTag(copyFps(), Math.min(15, origFps > 0 ? origFps : 15));
	}

	/** The work copy without height (made before 1.16.50, or the texture copy) */
	String unsizedWorkPath() {
		String aDir = tde == null ? null : tde.getWorkCacheDir();
		return texture ? StringUtils.path2texturecopy(path, aDir) : StringUtils.path2workingcopy(path, aDir);
	}

	/** The HDR work copy without height (StringUtils.path2hdrcopy()) */
	String unsizedHdrPath() {
		return StringUtils.path2hdrcopy(path, tde == null ? null : tde.getWorkCacheDir());
	}

	/** HDR work copy at the height of the resolution of aProcessingMode, read instead of the original by the HDR modes outside RENDER */
	String hdrPath(int aProcessingMode) {
		return StringUtils.sizedCopy(unsizedHdrPath(), workSize(aProcessingMode)[1], fpsTag());
	}

	/**
	 * A copy without height (made before 1.16.50: one file whatever the resolution) renamed with its height, so that
	 * it serves that resolution instead of being made again (removed when a sized one of that height exists)
	 */
	void adoptUnsized(String aUnsized) {
		File aOld = new File(aUnsized);
		if(aOld.length() <= 0 || StringUtils.copyHeight(aUnsized) >= 0 || aUnsized.equals(StringUtils.sizedCopy(aUnsized, 0))) {
			return;
		}
		int aH = videoHeight(aUnsized);
		if(aH <= 0) {
			return;
		}
		File aSized = new File(StringUtils.sizedCopy(aUnsized, aH));
		if(aSized.exists()) {
			aOld.delete();
		}
		else if(aOld.renameTo(aSized)) {
			System.out.println("Work copy kept as "+aSized.getName());
		}
	}

	/**
	 * True when the HDR videos are read outside RENDER from their SDR work copy instead of an HDR one, expanded back to
	 * HDR values by the inverse of the default sigmoid (FfmpegDecoder.sdrToHdr, HdrCompression.expandDefault()): only
	 * when the HDR decoding of a work copy is too slow on this machine (HdrDecodeBench, measured once, kept in 3De.conf:
	 * below MonitorGUI.PLAY_FPS images per second; an i5-6200U played the HDR copy at 1 fps at most). The work copy is
	 * otherwise as faithful as possible to the original (HDR: only its size and rate change), so that the editing sees
	 * what the rendering will give. From the SDR copy the highlights above the white of the default sigmoid (1000 nits)
	 * are clipped and 8 bits of SDR are stretched in them, for the monitor only (the rendering reads the originals).
	 * -Dtde.hdrWorkCopy=on|off forces
	 */
	public static boolean hdrFromSdr(TDenlive aTDe,int aProcessingMode) {
		if(aProcessingMode == TDConfig.PROCESSING_MODE_RENDER) {
			return false;
		}
		String aForce = System.getProperty("tde.hdrWorkCopy", "");
		if("on".equals(aForce)) {
			return false;
		}
		if("off".equals(aForce)) {
			return true;
		}
		return HdrDecodeBench.tooSlow(aTDe);
	}

	//The HDR work copy was wanted in this session (made, then checked again when the work resolution changes)
	volatile boolean hdrCopyWanted = false;
	//HDR copies already asked by hdrWorkPath() in this session (one check each)
	final java.util.Set<String> hdrAsked = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

	/** Height of the copy read in aProcessingMode: the resolution of its mode (copyMode()), the VHS height for a texture */
	int workRes(int aProcessingMode) {
		if(texture) {
			return TEXTURE_H;
		}
		return tde == null ? TDConfig.RESVALUES[TDConfig.RES_DVD] : tde.config.processingResValues[copyMode(aProcessingMode)];
	}

	/**
	 * Resolution of the mode at least that of the original: its work copy keeps the size of the original (only its
	 * frame rate reduced to 15 fps), read as it is (no upscale)
	 */
	boolean useOriginal(int aProcessingMode) {
		return workRes(aProcessingMode) >= origHeight;
	}

	/**
	 * Size of the work copy of aProcessingMode: the height of its resolution (processingResValues[WORK] for the
	 * monitor, [FULLSCREEN] for the full screen player), never enlarged, even sides (libx264 refuses odd sizes:
	 * 1280x704 -> 1047x576)
	 */
	int[] workSize(int aProcessingMode) {
		int aH = Math.min(origHeight, workRes(aProcessingMode));
		int aW = (int)Math.round(aH*origWidth/(double)origHeight);
		return new int[] {Math.max(2, aW / 2 * 2), Math.max(2, aH / 2 * 2)};
	}

	/**
	 * Sizes of the copies to have: one per height among COPY_MODES (the monitor and the full screen player; one
	 * when both have the same), the VHS height for a texture; the HDR copies only for the modes computed in HDR
	 * (none when none is, nor when the HDR decoding is too slow here: hdrFromSdr())
	 */
	java.util.List<int[]> copySizes(boolean aHdr) {
		java.util.ArrayList<int[]> aL = new java.util.ArrayList<int[]>();
		if(texture) {
			aL.add(workSize(TDConfig.PROCESSING_MODE_WORK));
			return aL;
		}
		java.util.HashSet<Integer> aHs = new java.util.HashSet<Integer>();
		for(int aMode : COPY_MODES) {
			if(aHdr && tde != null && !tde.config.processingHdr[aMode]) {
				continue;
			}
			int[] aS = workSize(aMode);
			if(aHs.add(aS[1])) {
				aL.add(aS);
			}
		}
		if(aL.isEmpty() && !aHdr) {
			aL.add(workSize(TDConfig.PROCESSING_MODE_WORK));
		}
		//No HDR copy when no mode of the copies is computed in HDR (monitor and full screen in SDR: the SDR copy only),
		//nor when the HDR values come from the SDR copy (hdrFromSdr(): the HDR decoding too slow here)
		if(aHdr && hdrFromSdr(tde, TDConfig.PROCESSING_MODE_WORK)) {
			aL.clear();
		}
		return aL;
	}

	/**
	 * Makes the work copies missing or not at their size (copySizes(): the resolution of the monitor and that of the
	 * full screen player), else nothing: all in one pass of ffmpeg over the video (FfmpegTranscoder.createWorkCopies(),
	 * several videos at the same time according to the cores, FfmpegTranscoder.SLOTS). At the rate of the monitor (copyFps())
	 * (at the size of the original when the resolution is not below it). Meanwhile the original is read, resized (see
	 * read() and evalResize()).
	 */
	void checkWorkCopy() {
		checkWorkCopy(false);
	}

	/**
	 * aHdr: the same for the HDR work copies (hdrPath(), FfmpegTranscoder.createWorkCopies(..., true, ...)), made the
	 * first time an HDR mode outside RENDER wants the HDR values of the video (wantsHdr(): a clip with an HDR
	 * compression); meanwhile the original is decoded in HDR
	 */
	void checkWorkCopy(boolean aHdr) {
		if(origHeight <= 0 || origWidth <= 0 || (aHdr && texture)) {
			return;
		}
		String aUnsized = aHdr ? unsizedHdrPath() : unsizedWorkPath();
		java.util.ArrayList<String> aPaths = new java.util.ArrayList<String>();
		java.util.ArrayList<int[]> aSizes = new java.util.ArrayList<int[]>();
		Object aJob = new Object();
		synchronized(MAKING) {
			//The copy made before 1.16.50 (without height): kept for its resolution
			adoptUnsized(aUnsized);
			for(int[] aS : copySizes(aHdr)) {
				String aP = texture ? aUnsized : StringUtils.sizedCopy(aUnsized, aS[1], fpsTag());
				if(MAKING.containsKey(aP)) {
					//Checked again at its end
					continue;
				}
				if(new File(aP).length() > 0 && videoHeight(aP) == aS[1]) {
					continue;
				}
				aPaths.add(aP);
				aSizes.add(aS);
				MAKING.put(aP, aJob);
			}
		}
		if(aPaths.isEmpty()) {
			return;
		}
		//Shown over the monitor while copies are made (MonitorGUI.drawWorkCopies())
		redrawMonitor();
		//The readers of that video stop reading those copies (wrong size: made again; the copies of the other
		//resolutions are kept)
		for(VideoReader aVR : readersOf(path)) {
			aVR.restartFeed();
		}
		StringBuffer aSizesSB = new StringBuffer();
		for(int i = 0;i < aPaths.size();i++) {
			new File(aPaths.get(i)).delete();
			new File(StringUtils.path2processing(aPaths.get(i))).delete();//Left by a session stopped while making it
			aSizesSB.append(i > 0 ? ", " : "").append(aSizes.get(i)[0]+"x"+aSizes.get(i)[1]);
		}
		String[] aOuts = aPaths.toArray(new String[0]);
		int[][] aDims = aSizes.toArray(new int[0][]);
		double aWorkFps = copyFps();
		if(aHdr) {
			System.out.println("HDR work copies "+aSizesSB+": "+path);
			new FfmpegTranscoder().createWorkCopies(path, aOuts, aDims, aWorkFps, true, () -> workCopyDone(aPaths, true));
			return;
		}
		//The older copies: frames taken early (no "t" at the end of the key), of an HDR video with the Mobius curve too
		//(no "s" before it either)
		String aNoT = aUnsized.replaceFirst("t(_3De_WorkCopy(HQ|Tex)[.]mp4)$", "$1");
		if(!aNoT.equals(aUnsized)) {
			new File(aNoT).delete();
			if(Ffmpeg.hdrTransfer(path) != null) {
				String aOld = aNoT.replaceFirst("s(_3De_WorkCopy(HQ|Tex)[.]mp4)$", "$1");
				if(!aOld.equals(aNoT)) {
					new File(aOld).delete();
				}
			}
		}
		if(tde != null && !texture) {
			new File(StringUtils.oldWorkingCopy(path, tde.getWorkCacheDir())).delete();
		}
		System.out.println((texture ? "Texture copy " : "Work copies ")+aSizesSB+": "+path);
		new FfmpegTranscoder().createWorkCopies(path, aOuts, aDims, aWorkFps, false, () -> workCopyDone(aPaths, false));
	}

	/** End of the making of the work copies of one pass (made or failed) */
	void workCopyDone(java.util.List<String> aPaths,boolean aHdr) {
		boolean aAllMade = true;
		synchronized(MAKING) {
			for(String aP : aPaths) {
				MAKING.remove(aP);
				aAllMade &= new File(aP).length() > 0;
			}
		}
		//The readers take the new copies; checked again if a resolution changed meanwhile (not after a failure: it
		//would be tried again and again)
		for(VideoReader aVR : readersOf(path)) {
			aVR.restartFeed();
		}
		if(aAllMade) {
			checkWorkCopy(aHdr);
		}
		redrawMonitor();
	}

	/** Height of the first image of a video, -1 if none */
	//Heights of the work copies by path|size|date (a copy made again changes both): one ffmpeg per new reader
	//otherwise (each texture stream, at the start of the clips of a textured 3D model)
	static final java.util.Map<String, Integer> HEIGHTS = new java.util.concurrent.ConcurrentHashMap<String, Integer>();

	static int videoHeight(String aPath) {
		String aKey = infoKey(aPath);
		Integer aKnown = aKey == null ? null : HEIGHTS.get(aKey);
		if(aKnown != null) {
			return aKnown;
		}
		FfmpegDecoder aD = null;
		try {
			aD = new FfmpegDecoder(aPath, 0, 1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS);
			BufferedImage aBI = aD.getImg();
			int aH = aBI == null ? -1 : aBI.getHeight();
			if(aKey != null && aH > 0) {
				HEIGHTS.put(aKey, aH);
			}
			return aH;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return -1;
		}
		finally {
			if(aD != null) {
				aD.stop();
			}
		}
	}

	static java.util.List<VideoReader> readersOf(String aPath) {
		java.util.ArrayList<VideoReader> aL = new java.util.ArrayList<VideoReader>();
		synchronized(READERS) {
			for(VideoReader aVR : READERS) {
				if(aVR.path != null && aVR.path.equals(aPath)) {
					aL.add(aVR);
				}
			}
		}
		return aL;
	}

	/** Next image decoded again from the file now in place (work copy made or removed) */
	void restartFeed() {
		synchronized(buffer) {
			stopFeed();
			buffer.clear();
		}
	}

	void redrawMonitor() {
		if(tde == null || tde.gui == null || tde.gui.display == null || tde.gui.display.isDisposed()) {
			return;
		}
		tde.gui.display.asyncExec(() -> {
			if(tde.gui.monitorGUI != null) {
				tde.gui.monitorGUI.redraw();
			}
		});
	}

	/**
	 * The work resolution of the monitor changed (or its images per second, TDConfig.monitorFps): the work copies of
	 * the videos opened that are not at the new size / rate are made again (in the background), those kept from a
	 * previous time read at once
	 */
	public static void workResChanged() {
		java.util.ArrayList<VideoReader> aL;
		synchronized(READERS) {
			aL = new java.util.ArrayList<VideoReader>(READERS);
		}
		Thread aTh = new Thread(() -> {
			java.util.HashSet<String> aDone = new java.util.HashSet<String>();
			for(VideoReader aVR : aL) {
				if(!aVR.texture) {
					//Read again from the copy of the new resolution (kept from a previous time: nothing made)
					aVR.restartFeed();
				}
				if(aVR.path != null && aDone.add(aVR.texture+"|"+aVR.path)) {
					aVR.checkWorkCopy();
					//The HDR work copy too when there is one or it was wanted
					if(!aVR.texture && !hdrFromSdr(aVR.tde, TDConfig.PROCESSING_MODE_WORK) && (aVR.hdrCopyWanted || !StringUtils.copiesOf(StringUtils.path2hdrcopy(aVR.path, aVR.tde == null ? null : aVR.tde.getWorkCacheDir()), "").isEmpty())) {
						aVR.checkWorkCopy(true);
					}
				}
			}
			for(VideoReader aVR : aL) {
				aVR.redrawMonitor();
				break;
			}
		}, "3De-WorkCopies");
		aTh.setDaemon(true);
		aTh.start();
	}
	
	public void read(int aProcessingMode,long aTimeOffset,int aNbFrames,String aResize,double aFps) {
		long aTime = System.currentTimeMillis();
		String aPath = workPath(aProcessingMode);
		boolean aHdr = wantsHdr(aProcessingMode);
		//HDR values from the SDR copy (HDR decoding too slow here, hdrFromSdr()): read as in SDR, expanded by the decoder
		boolean aFromSdr = aHdr && hdrFromSdr(tde, aProcessingMode);
		if(aFromSdr) {
			if(new File(aPath).length() == 0) {
				aPath = path;
			}
		}
		else if(aHdr && aProcessingMode != TDConfig.PROCESSING_MODE_RENDER) {
			//HDR values outside RENDER: the HDR work copy (the original meanwhile, the copy made in the background)
			aPath = hdrWorkPath(aProcessingMode);
		}
		else if(aProcessingMode == TDConfig.PROCESSING_MODE_RENDER || new File(aPath).length() == 0 || aHdr) {
			aPath = path;
		}
		if(decoder == null) {
			//Frame grid of the file read: the work copies at the rate of the monitor (copyFps(): 15 by default), else
			//the original (known after the first reading, at 0)
			double aFileFps = durationMS < 0 || origFps <= 0 ? -1 : aPath.equals(path) ? origFps : copyFps();
			currentHdr = aHdr;
			if(!aPath.equals(path)) {
				//A work / texture copy, read by seeks all along the editing: kept in the file cache (the originals,
				//read only by the rendering, are not)
				com.cubaix.TDenlive.utils.FileWarmer.warm(aPath);
			}
			decoder = new FfmpegDecoder(aPath,aTimeOffset,-1,aResize,aFps,aFileFps,currentHdr && !aFromSdr);
			decoder.sdrToHdr = aFromSdr;
			countFrames = 0;
			currentResize = aResize;
		}
		for(int f = 0;f < aNbFrames;f++) {
			BufferedImage aBI = decoder.getImg();
			if(aBI == null) {
				//No frame at this time (past the last frame of the video) or decoding error
				break;
			}
			currentFps = decoder.fps;
			currentWidth = aBI.getWidth();
			currentHeight = aBI.getHeight();
			synchronized (buffer) {
				buffer.add(new VideoImage(aBI,Math.round(decoder.firstMS+1000*countFrames/(double)currentFps)));
				countFrames++;
				buffer.sort(new Comparator<VideoImage>() {
					@Override
					public int compare(VideoImage arg0, VideoImage arg1) {
						return (int)(arg0.timePos - arg1.timePos);
					}
				});
			}
		}
		long aDur = System.currentTimeMillis()-aTime;
		if(aNbFrames == 1) {
			//Cost of a seek (a new ffmpeg and its first image), compared by skipForward() to decoding forward
			seekCostMS = seekCostMS < 0 ? aDur : 0.7*seekCostMS+0.3*aDur;
		}
		double aReadFps = (int)(10*1000*aNbFrames/(double)aDur)/10;
		System.out.println("READ: "+aNbFrames+" f "+aDur+" ms "
				+ aReadFps + " fps "
				+aPath);
		if(durationMS < 0) {
			durationMS = decoder.duration;
			origFps = decoder.fps;
			System.out.println("DURATION: "+durationMS+"\n"
					+ "FPS: " +origFps);
		}
		
		startFeed();
	}
	
	void stopFeed() {
		if(decoder != null) {
			decoder.stop();
			decoder = null;
		}
//		if(readerTh != null) {
//			readerTh.stop();
//			readerTh = null;
//		}
	}
	//Closed: no more reading, its feeding thread ends
	volatile boolean closed = false;

	/**
	 * The reader whose decoder this one follows (null: none): the right view of a file follows the left one, unless the
	 * views are read at different times (processors.ViewTimeShift): following it, each image would start its decoder
	 * again at the time of the other view
	 */
	public void follow(VideoReader aSync) {
		synchronized(buffer) {
			sync = aSync;
		}
	}

	/**
	 * No longer used (a stream of texture of StereoMovie.textureViews() replaced): the decoder stopped, the
	 * feeding thread ended
	 */
	public void close() {
		closed = true;
		synchronized(buffer) {
			stopFeed();
			buffer.clear();
		}
		synchronized(READERS) {
			READERS.remove(this);
		}
	}

	/**
	 * The readers of the file aPath closed (a file about to be replaced, e.g. a partial depth video completed: on
	 * Windows an open file cannot be); its media is made again afterwards
	 */
	public static void closeReadersOf(String aPath) {
		java.util.ArrayList<VideoReader> aRs = new java.util.ArrayList<VideoReader>();
		synchronized(READERS) {
			for(VideoReader aR : READERS) {
				if(aR != null && aPath.equals(aR.path)) {
					aRs.add(aR);
				}
			}
		}
		for(VideoReader aR : aRs) {
			aR.close();
		}
	}

	/** Images decoded ahead by the feeding (TDConfig.videoBufferImages, option of the settings) */
	int bufferImages() {
		return tde != null && tde.config != null ? tde.config.videoBuffer() : TDConfig.VIDEO_BUFFER_DEFAULT;
	}

	void startFeed() {
		if(closed || (readerTh != null && readerTh.isAlive())) {
			return;
		}
		readerTh = new Thread(new Runnable() {
			@Override
			public void run() {
				while(!closed) {
					try {
						Thread.sleep(10);
					}
					catch(Throwable t) {
//						t.printStackTrace(System.err);
					}
					while(true) {
						synchronized (buffer) {
							if(decoder == null) {
								break;
							}
							if(buffer.size() >= bufferImages()) {
								break;
							}
							BufferedImage aBI = decoder.getImg();
							if(aBI == null) {
								//??
								break;
							}
							currentFps = decoder.fps;
							buffer.add(new VideoImage(aBI,Math.round(decoder.firstMS+1000*countFrames/(double)currentFps)));
							countFrames++;
							buffer.sort(new Comparator<VideoImage>() {
								@Override
								public int compare(VideoImage arg0, VideoImage arg1) {
									return (int)(arg0.timePos - arg1.timePos);
								}
							});
						}
					}
				}
			}
		});
		readerTh.start();
	}
	
	/**
	 * HDR end to end: in any mode computed in HDR (processingHdr[mode]; the RENDER mode of an HDR rendering,
	 * Ffmpeg.hdrRendering), an HDR video is decoded as float images with its highlights (its HDR work copy outside
	 * RENDER, hdrWorkPath(); the original in RENDER), whatever the processors of its clips; an SDR output gets the
	 * default compression at the end of each clip (Clip.defaultCompression()). In a mode computed in SDR it is tone
	 * mapped by ffmpeg (Ffmpeg.sdrFilter(): its SDR work copy outside RENDER)
	 */
	boolean wantsHdr(int aProcessingMode) {
		boolean aWanted = (aProcessingMode == TDConfig.PROCESSING_MODE_RENDER && Ffmpeg.hdrRendering)
				|| (tde != null && aProcessingMode >= 0 && aProcessingMode < tde.config.processingHdr.length
						&& tde.config.processingHdr[aProcessingMode]);
		//An anaglyph too: linearized layer by layer (Ffmpeg.hdrLinearFilter(path)), its views separated at the loading
		return aWanted && !texture
				&& Ffmpeg.hdrTransfer(path) != null && Ffmpeg.hasZscale();
	}

	/**
	 * The file read for the HDR values outside RENDER: the HDR work copy when it is made (an anaglyph: marked as such,
	 * read with the same filters as the original, Ffmpeg.hdrLinearFilter(path)), else the original, and the copy
	 * asked (made in the background, the readers restarted at its end)
	 */
	String hdrWorkPath(int aProcessingMode) {
		String aCopy = hdrPath(aProcessingMode);
		hdrCopyWanted = true;
		if(hdrAsked.add(aCopy)) {
			//First time in this session for this size (the mode computed in HDR): made with the HDR copies of the
			//other modes computed in HDR, or their size checked, in the background
			Thread aTh = new Thread(() -> checkWorkCopy(true), "3De-HdrWorkCopy");
			aTh.setDaemon(true);
			aTh.start();
		}
		boolean aMaking;
		synchronized(MAKING) {
			aMaking = MAKING.containsKey(aCopy);
		}
		if(!aMaking && new File(aCopy).length() > 0) {
			if(Ffmpeg.isAnaglyph(path)) {
				Ffmpeg.markAnaglyph(aCopy);
			}
			return aCopy;
		}
		return path;
	}

	String evalResize(int aProcessingMode) {
		if(aProcessingMode == TDConfig.PROCESSING_MODE_RENDER) {
			//Allways in original size when rendering, for best quality
			return FfmpegDecoder.FILESIZE;
		}
		//At the size of the work copy (the original resized while it is made)
		if(useOriginal(aProcessingMode)) {
			//No need to upscale: the original as it is
			return FfmpegDecoder.FILESIZE;
		}
		int[] aSize = workSize(aProcessingMode);
		return aSize[0]+"x"+aSize[1];
	}
	
	//Gap ahead of the decoder up to which its images are decoded and dropped instead of a seek (a new ffmpeg, which
	//decodes from the key image before the time anyway: in the work copies, at most every 250 images, about every
	//3 s for the texture copy of DemoLogo)
	static final long FORWARD_MAX_MS = 3000;
	//Measured (smoothed) per reader: the duration of a seek (read() of one image) and of an image decoded forward;
	//a gap is decoded forward only when its images cost less than a seek (HDR on an i5-6200U: a seek 0.4 to 0.8 s,
	//1 to 3 s ahead took 4 to 10 s, so each image of the play was a seek then a long skip)
	volatile double seekCostMS = -1;
	volatile double forwardMSPerImage = -1;

	/**
	 * The image at aTimeOffset decoded forward by the running decoder when the time is at most FORWARD_MAX_MS after
	 * its next image (the images before dropped), null otherwise (buffer locked by the caller). When the montage is
	 * computed slower than the feeding buffer covers (bufferImages()), each image asked was a seek: a new ffmpeg for one
	 * image, which made the play slower still.
	 */
	BufferedImage skipForward(long aTimeOffset) {
		if(decoder == null || closed || currentFps <= 0) {
			return null;
		}
		double aHalf = 500/currentFps;
		long aNext = Math.round(decoder.firstMS+1000*countFrames/currentFps);
		if(aTimeOffset < aNext - aHalf || aTimeOffset - aNext > FORWARD_MAX_MS) {
			return null;
		}
		//Images to decode (the one asked included), against a seek
		double aImages = 1+Math.max(0, (aTimeOffset-aNext)*currentFps/1000.0);
		if(aImages > 1 && seekCostMS > 0 && forwardMSPerImage > 0 && aImages*forwardMSPerImage > seekCostMS) {
			return null;
		}
		long aStartMS = System.currentTimeMillis();
		int aDecoded = 0;
		while(true) {
			BufferedImage aBI = decoder.getImg();
			if(aBI == null) {
				return null;
			}
			aDecoded++;
			currentFps = decoder.fps;
			long aPos = Math.round(decoder.firstMS+1000*countFrames/(double)currentFps);
			countFrames++;
			if(aTimeOffset < aPos + 500/currentFps) {
				buffer.add(new VideoImage(aBI, aPos));
				if(aDecoded > 1) {
					//Measured on the gaps only (a single image may have been waiting in the pipe)
					double aPer = (System.currentTimeMillis()-aStartMS)/(double)aDecoded;
					forwardMSPerImage = forwardMSPerImage < 0 ? aPer : 0.7*forwardMSPerImage+0.3*aPer;
					System.out.println("FORWARD: "+aDecoded+" f "+(System.currentTimeMillis()-aStartMS)+" ms (seek "
							+Math.round(seekCostMS)+" ms, forward "+Math.round(forwardMSPerImage)+" ms/f) "+path);
				}
				return aBI;
			}
		}
	}

	/**
	 * Prepares the images from aTimeOffset in aProcessingMode before they are asked (a clip about to start while
	 * playing, medias.ClipPrefetcher): the decoder started there, its first image decoded, the feeding filling the
	 * buffer (bufferImages()), so that getImage() finds them instead of starting an ffmpeg for its first image. Nothing
	 * when the buffer already holds that image or the decoder is about to give it, with the settings of the mode.
	 */
	public void prefetch(int aProcessingMode,long aTimeOffset) {
		if(closed) {
			return;
		}
		synchronized (buffer) {
			String aResize = evalResize(aProcessingMode);
			FfmpegDecoder aSyncDec = sync != null ? sync.decoder : null;
			boolean aSame = decoder != null
					&& (currentResize == aResize || currentResize.equals(aResize))
					&& currentHdr == wantsHdr(aProcessingMode)
					&& !(aProcessingMode == TDConfig.PROCESSING_MODE_RENDER && origHeight != currentHeight)
					&& !(aSyncDec != null && decoder.timeOffset != aSyncDec.timeOffset);
			if(aSame && currentFps > 0) {
				double aHalf = 500/currentFps;
				for(VideoImage aVI : buffer) {
					if(aVI.bi != null && aTimeOffset >= aVI.timePos-aHalf && aTimeOffset < aVI.timePos+aHalf) {
						return;
					}
				}
				long aNext = Math.round(decoder.firstMS+1000*countFrames/currentFps);
				if(aTimeOffset >= aNext-aHalf && aTimeOffset < aNext+aHalf) {
					return;
				}
			}
			stopFeed();
			buffer.clear();
			read(aProcessingMode, aSyncDec != null ? aSyncDec.timeOffset : aTimeOffset, 1
					, aResize, FfmpegDecoder.FILEFPS);
		}
	}

	public BufferedImage getImage(int aProcessingMode,long aTimeOffset) {
		BufferedImage aBI = null;
		synchronized (buffer) {
			String aResize = evalResize(aProcessingMode);
			//The decoder of the reader this one follows (the left view of the same file), read once: it has none
			//before its first image and while it starts again (a work copy made, another resolution); read twice
			//without that check, a NullPointerException at the opening of 5 % of the projects of the real benches left
			//the monitor black, and the check of an effect by the AI assistant waited for it 10 min
			FfmpegDecoder aSyncDec = sync != null ? sync.decoder : null;
			if((currentResize != aResize && !currentResize.equals(aResize)) 
					|| (decoder != null && currentHdr != wantsHdr(aProcessingMode))
					|| (aProcessingMode == TDConfig.PROCESSING_MODE_RENDER && origHeight != currentHeight)
					|| (aSyncDec != null && decoder != null && decoder.timeOffset != aSyncDec.timeOffset)) {
				stopFeed();
				buffer.clear();
				read(aProcessingMode, (aSyncDec != null && decoder != null ? aSyncDec.timeOffset : aTimeOffset)
						, 1
//						, FfmpegDecoder.FILESIZE
						,aResize
						, FfmpegDecoder.FILEFPS);
			}
			for(int b = 0; b < buffer.size();b++) {
				VideoImage aVI = buffer.elementAt(b);
				if(aVI.bi != null//Why possibly null ?
						&& aTimeOffset >= aVI.timePos-(500/(double)currentFps)
						&& aTimeOffset < aVI.timePos+(500/(double)currentFps)) {
					//Found, keep it if this range comes again
					aBI = aVI.bi;
				}
				if(aVI.bi == null//Why possibly null ?
						|| aTimeOffset > aVI.timePos + (500/(double)currentFps)
						|| aTimeOffset < aVI.timePos - (30*1000/(double)currentFps)) {
					//Not in the good range
					buffer.remove(b);
					b--;
					continue;
				}
			}
			if(aBI == null) {
				//A little ahead of the decoder (a play slower than the feeding: images skipped)
				aBI = skipForward(aTimeOffset);
			}
			if(aBI == null) {
				stopFeed();
				buffer.clear();
				read(aProcessingMode,aTimeOffset, 1
//						,FfmpegDecoder.FILESIZE
						,aResize
						,FfmpegDecoder.FILEFPS);
				if(buffer.size() > 0) {
					aBI = buffer.elementAt(0).bi;
				}
			}
		}
		if(aBI != null) {
			lastImage = aBI;
			lastImageMode = aProcessingMode;
		}
		else if(lastImage != null && lastImageMode == aProcessingMode) {
			//Past the last frame (the clip can last a few ms more than the frames): keep the last one
			aBI = lastImage;
		}
		else if(origWidth > 0 && origHeight > 0) {
			aBI = ImageUtils.createImage(origWidth, origHeight);
		}
		else {
			//Nothing decoded (file missing or unreadable): a black image instead of an error, the project opens
			System.err.println("Video not readable (missing?): "+path);
			aBI = ImageUtils.createImage(MISSING_W, MISSING_H);
		}
		return aBI;
	}
	
    public static void main(String[] args) {
    	try {
    		long aMem = Runtime.getRuntime().totalMemory();
    		System.out.println("MEM: "+aMem);
    		VideoReader aVR = new VideoReader(null,"/home/etienne/3Denlive/Rendered/3De_TutoKeyframes_P.mp4",null);
    		aVR.read(TDConfig.PROCESSING_MODE_WORK,0, 60,FfmpegDecoder.FILESIZE,FfmpegDecoder.FILEFPS);
    		long aMemEnd = Runtime.getRuntime().totalMemory();
    		System.out.println("MEM: "+aMemEnd+"\n"
    				+ "DIFF: "+(aMemEnd-aMem)+" = "+((aMemEnd-aMem)/1000000)+" M");
    	}
    	catch(Throwable t) {
    		t.printStackTrace(System.err);
    	}
    }
}
