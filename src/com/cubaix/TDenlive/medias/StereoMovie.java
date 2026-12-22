package com.cubaix.TDenlive.medias;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Vector;

import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ffmpeg.AudioReader;
import com.cubaix.TDenlive.ffmpeg.VideoReader;
import com.cubaix.TDenlive.ffmpeg.VideoThumbnailer;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.utils.StringUtils;
import com.cubaix.TDenlive.xml.XmlObject;

public class StereoMovie extends StereoImage {
	@Override
	public boolean isHdrSource() {
		return (pathL != null && com.cubaix.TDenlive.ffmpeg.Ffmpeg.hdrTransfer(pathL) != null)
				|| (pathR != null && !pathR.equals(pathL) && com.cubaix.TDenlive.ffmpeg.Ffmpeg.hdrTransfer(pathR) != null);
	}

	/** HDR source coded HLG (relative: its display depends on the peak of the screen, Clip.hlgPeakNits) */
	@Override
	public boolean isHlgSource() {
		return pathL != null && "HLG".equals(com.cubaix.TDenlive.ffmpeg.Ffmpeg.hdrTransfer(pathL));
	}

	VideoReader leftReader = null;
	VideoReader rightReader = null;
	String thumbKey = null;//Orientation of the current thumbnail
	VideoThumbnailer thumbnailer = null;
	HashMap<Integer,BufferedImage> stripCache = new HashMap<Integer,BufferedImage>();
	String stripKey = null;
	//No sound track used (e.g. a depth map video: the sound is the one of the clip)
	public boolean noSound = false;

	/** Time in the file of a view for a time of the media it goes with (aProcessingMode: the original or a work copy) */
	public interface TimeMap {
		long fileTime(int aProcessingMode,long aMediaMS);
	}
	//A video holding only parts of another one (depth maps computed on the ranges of the clips, depth.DepthRanges): the
	//time in each file {left, right} for a time of the other video, null: the same time
	public volatile TimeMap[] timeMaps = null;

	/** The time read in the file of a view for the time aTime asked */
	long fileTime(boolean aIsLeft,int aProcessingMode,long aTime) {
		TimeMap[] aMaps = timeMaps;
		TimeMap aM = aMaps == null ? null : aMaps[aIsLeft ? 0 : 1];
		return aM == null ? aTime : aM.fileTime(aProcessingMode, aTime);
	}

	/** The right reader seeks where the left one is, unless their files hold other times (timeMaps) */
	VideoReader syncOfRight() {
		TimeMap[] aMaps = timeMaps;
		return aMaps != null && aMaps[0] != aMaps[1] ? null : leftReader;
	}

	//Media times {left, right} of the views of the image being made, when they differ (processors.ViewTimeShift of
	//the clip, set by reBuild(..., aShift) under the lock of the media), else null: both at the time asked
	long[] viewTimes = null;
	//A file holding both views (side by side, anaglyph) read at the time of the right view: its own reader
	//(shiftReader), so that the reader of the left view keeps its time (no seek back and forth at each image)
	boolean shiftRead = false;
	VideoReader shiftReader = null;
	//Both views read at the time of the right view of a clip converted before its shift (Clip.reBuildConverted(),
	//reBuildAt()): the readers of that time, shiftReader for the left file and shiftRightReader for the right one
	//(following shiftReader as rightReader follows leftReader), so that the readers of each time read forward
	boolean altRead = false;
	VideoReader shiftRightReader = null;

	/** The reader the right reader of the time of the right view follows (as syncOfRight()) */
	VideoReader syncOfAlt() {
		TimeMap[] aMaps = timeMaps;
		return aMaps != null && aMaps[0] != aMaps[1] ? null : shiftReader;
	}

	/** Frame rate of the video (of its left file), -1 when not known yet (no reader of it opened in the session) */
	public double videoFps() {
		VideoReader aR = leftReader;
		double aFps = aR != null && aR.origFps > 0 ? aR.origFps : VideoReader.knownFps(pathL);
		return aFps > 0 ? aFps : -1;
	}

	/** True when both views come from one decoded image (side by side file, anaglyph) */
	boolean viewsInOneImage() {
		return origStereo != 0 || com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(anaglyph);
	}

	/**
	 * Media times {left, right} of the views at aTime for the shift aShift (null: none), by whole frames of the file
	 * read in aProcessingMode (the video in RENDER, its work copy at 15 images per second otherwise): a shift of a
	 * fraction of a frame would give one or the other frame from one image to the next (a depth that flickers). The
	 * view moved is set on the middle of its frame; null when the shift is less than half a frame
	 */
	long[] viewTimes(int aProcessingMode,long aTime,com.cubaix.TDenlive.processors.ViewTimeShift.At aShift) {
		if(aShift == null) {
			return null;
		}
		double aFps = videoFps();
		if(aFps <= 0) {
			aFps = tde.config.outFps;
		}
		if(aProcessingMode != com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER) {
			//The frames of the work copy (the rate of the monitor, TDConfig.monitorFps)
			aFps = tde.config.workFps(aFps);
		}
		double aFrameMS = 1000/aFps;
		long aN = Math.round(aShift.ms/aFrameMS);
		if(aN == 0) {
			return null;
		}
		long aL = 0, aR = 0;
		switch(aShift.view) {
		case com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_LEFT:
			aL = -aN;
			break;
		case com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_BOTH:
			//Half each (the right view one frame more for an odd number)
			aL = -(aN/2);
			aR = aN+aL;
			break;
		default:
			aR = aN;
		}
		long aFrame = Math.round(aTime/aFrameMS);
		return new long[] {viewTime(aTime, aFrame, aL, aFrameMS), viewTime(aTime, aFrame, aR, aFrameMS)};
	}

	/** Time of a view moved by aFrames frames from the frame aFrame of aTime (aTime itself when not moved) */
	long viewTime(long aTime,long aFrame,long aFrames,double aFrameMS) {
		if(aFrames == 0) {
			return aTime;
		}
		long aT = Math.round((aFrame+aFrames)*aFrameMS);
		if(durationMS > 0) {
			aT = Math.min(aT, durationMS-1);
		}
		return Math.max(0, aT);
	}
	//Readers of the texture copies (VHS height), for the 3D models textured by this video (textureViews()): one
	//pair {left, right} per stream (loop range of a face), the most recently used last, TEX_STREAMS at most
	final java.util.LinkedHashMap<String, VideoReader[]> texReaders = new java.util.LinkedHashMap<String, VideoReader[]>(8, 0.75f, true);
	static final int TEX_STREAMS = 4;
	
	public StereoMovie(TDenlive aTDe) {
		super(aTDe);
	}

	@Override
	public int openProject(Vector<XmlObject> aOs, int o) throws Exception {
		return super.openProject(aOs, o,"StereoMovie");
	}

	@Override
	public void saveProject(StringBuffer aSB) throws Exception {
		super.saveProject(aSB,"StereoMovie");
	}

	@Override
	public AudioReader getAudioReader() {
		if(noSound) {
			return null;
		}
		//The sound comes from the left (or single) file, never from the right one of two files
		return AudioReader.get(pathL, tde.getWorkCacheDir());
	}

	@Override
	public AudioReader getAudioReader(boolean aRight) {
		if(aRight && !noSound && origStereo == 0 && pathR != null && !pathR.equals(pathL)) {
			return AudioReader.get(pathR, tde.getWorkCacheDir());
		}
		return getAudioReader();
	}

	@Override
	BufferedImage loadImage(String aPath,int aProcessingMode,long aTime,boolean aIsLeft) throws Exception {
		BufferedImage aBI = null;
		//Two files, or a 2D file read by both readers: each view at its own time (viewTimes, ViewTimeShift); the
		//files holding both views get the times from reloadOrig()
		long[] aVT = viewTimes;
		if(aVT != null && !shiftRead && !viewsInOneImage()) {
			aTime = aVT[aIsLeft ? 0 : 1];
		}
		if(aIsLeft && (shiftRead || altRead)) {
			//The image of the right view of a file holding both, or the left file read at the time of the right view
			//(altRead): its own reader
			if(leftReader == null) {
				leftReader = new VideoReader(tde,aPath,null);
				durationMS = leftReader.durationMS;
				getAudioReader();
			}
			if(shiftReader == null) {
				shiftReader = new VideoReader(tde,aPath,null);
			}
			aBI = shiftReader.getImage(aProcessingMode,fileTime(true, aProcessingMode, aTime));
		}
		else if(aIsLeft) {
			if(leftReader == null) {
				leftReader = new VideoReader(tde,aPath,null);
				durationMS = leftReader.durationMS;
				//Start decoding the sound track in background
				getAudioReader();
			}
			aBI = leftReader.getImage(aProcessingMode,fileTime(true, aProcessingMode, aTime));
		}
		else if(altRead) {
			//The right file at the time of the right view (altRead)
			if(shiftRightReader == null) {
				shiftRightReader = new VideoReader(tde,aPath,syncOfAlt());
			}
			shiftRightReader.follow(syncOfAlt());
			aBI = shiftRightReader.getImage(aProcessingMode,fileTime(false, aProcessingMode, aTime));
		}
		else if(!aIsLeft) {
			if(rightReader == null) {
				rightReader = new VideoReader(tde,aPath,syncOfRight());
			}
			//Not following the left reader while the views are at different times
			rightReader.follow(aVT == null ? syncOfRight() : null);
			aBI = rightReader.getImage(aProcessingMode,fileTime(false, aProcessingMode, aTime));
		}
		//Size of the file (first image decoded at full size by the reader), not of the image read: in the work
		//modes it comes from the work copy (1024x576 for a 4K video)
		VideoReader aReader = aIsLeft ? leftReader : rightReader;
		if(origWidth <= 0 || (aIsLeft && aReader != null && aReader.origWidth > 0 && origWidth != aReader.origWidth)) {
			if(aReader != null && aReader.origWidth > 0) {
				origWidth = aReader.origWidth;
				origHeight = aReader.origHeight;
			}
			else if(origWidth <= 0) {
				origWidth = aBI.getWidth();
				origHeight = aBI.getHeight();
			}
		}
		return aBI;
	}
	
	/**
	 * Images of the media time aTime prepared by the readers of the views (VideoReader.prefetch()), before the
	 * clip shows them (medias.ClipPrefetcher); the readers made as loadImage() makes them
	 */
	void prefetch(int aProcessingMode,long aTime) {
		prefetch(aProcessingMode, aTime, null);
	}

	/**
	 * The same, the views shifted in time by aShift (processors.ViewTimeShift of the clip, null: none); aConverted:
	 * the clip converts its views before the shift (Clip.convertsBeforeShift()): both views at each time, by the
	 * readers of each time (reBuildAt())
	 */
	void prefetch(int aProcessingMode,long aTime,com.cubaix.TDenlive.processors.ViewTimeShift.At aShift,boolean aConverted) {
		long[] aCVT;
		synchronized (this) {
			aCVT = aConverted ? viewTimes(aProcessingMode, aTime, aShift) : null;
		}
		if(aCVT == null) {
			prefetch(aProcessingMode, aTime, aShift);
			return;
		}
		prefetch(aProcessingMode, aCVT[0], null);
		VideoReader aL, aR = null;
		boolean aOne;
		synchronized (this) {
			if(shiftReader == null) {
				shiftReader = new VideoReader(tde,pathL,null);
			}
			aL = shiftReader;
			aOne = viewsInOneImage();
			if(!aOne) {
				if(shiftRightReader == null) {
					shiftRightReader = new VideoReader(tde,pathR,syncOfAlt());
				}
				shiftRightReader.follow(syncOfAlt());
				aR = shiftRightReader;
			}
		}
		aL.prefetch(aProcessingMode, fileTime(true, aProcessingMode, aCVT[1]));
		if(aR != null) {
			aR.prefetch(aProcessingMode, fileTime(false, aProcessingMode, aCVT[1]));
		}
	}

	/** The same, the views shifted in time by aShift (processors.ViewTimeShift of the clip, null: none) */
	void prefetch(int aProcessingMode,long aTime,com.cubaix.TDenlive.processors.ViewTimeShift.At aShift) {
		VideoReader aL, aR = null;
		long[] aVT;
		boolean aOne;
		synchronized (this) {
			if(pathL == null) {
				return;
			}
			if(leftReader == null) {
				leftReader = new VideoReader(tde,pathL,null);
				durationMS = leftReader.durationMS;
				getAudioReader();
			}
			aL = leftReader;
			aVT = viewTimes(aProcessingMode, aTime, aShift);
			aOne = viewsInOneImage();
			//Two files read (an anaglyph: one file, both views from it)
			if(origStereo == 0 && pathR != null && !com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(anaglyph)) {
				if(rightReader == null) {
					rightReader = new VideoReader(tde,pathR,syncOfRight());
				}
				rightReader.follow(aVT == null ? syncOfRight() : null);
				aR = rightReader;
			}
			else if(aVT != null) {
				//The right view of a file holding both, shifted: its own reader
				if(shiftReader == null) {
					shiftReader = new VideoReader(tde,pathL,null);
				}
				aR = shiftReader;
			}
		}
		//Outside the lock of the media: decoding the first image takes a while
		aL.prefetch(aProcessingMode, fileTime(true, aProcessingMode, aVT == null ? aTime : aVT[0]));
		if(aR != null) {
			aR.prefetch(aProcessingMode, fileTime(!(aOne || aR == shiftReader) ? false : true, aProcessingMode, aVT == null ? aTime : aVT[1]));
		}
	}

	@Override
	void reloadOrig(int aProcessingMode,long aTime) throws Exception {
		synchronized (this) {
			long[] aVT = viewTimes;
			if(aVT != null && viewsInOneImage()) {
				//Both views in one image, read at two times: the right view from the image of its time (its own
				//reader), then the left view from the image of the left time
				shiftRead = true;
				try {
					reloadViews(aProcessingMode, aVT[1]);
				}
				finally {
					shiftRead = false;
				}
				BufferedImage aRight = loadedRight;
				reloadViews(aProcessingMode, aVT[0]);
				loadedRight = aRight;
				return;
			}
			//Two files, or a 2D file: each reader at the time of its view (loadImage())
			reloadViews(aProcessingMode, aTime);
		}
	}

	void reloadViews(int aProcessingMode,long aTime) throws Exception {
		switch(origStereo) {
		case 0:
			loadImageLR(pathL,pathR,aProcessingMode,aTime);
			break;
		case 1:
			loadImageX(pathL,aProcessingMode,aTime);
			break;
		case 2:
			loadImageP(pathL,aProcessingMode,aTime);
			break;
		}
	}

	@Override
	public void reBuild(int aProcessingMode,long aTime) {
		reBuild(aProcessingMode, aTime, null);
	}

	/**
	 * Both views of the media at aTime (not shifted), for a pass of a clip converted at the time of each view before
	 * its shift (Clip.reBuildConverted()): aRight = the pass of the time of the right view, read by the readers of
	 * that time (altRead), the other one by the usual readers: the readers of each time read forward
	 */
	public void reBuildAt(int aProcessingMode,long aTime,boolean aRight) {
		synchronized (this) {
			altRead = aRight;
			try {
				reBuild(aProcessingMode, aTime, null);
			}
			finally {
				altRead = false;
			}
		}
	}

	/**
	 * The images of the media at aTime, its views shifted in time by aShift (processors.ViewTimeShift of the clip
	 * being made, null: none): the times of the views set for this image only, under the lock of the media
	 */
	public void reBuild(int aProcessingMode,long aTime,com.cubaix.TDenlive.processors.ViewTimeShift.At aShift) {
		synchronized (this) {
			//Always rebuild from file
			try {
				loadedLeft = loadedRight = workLeft = workRight = null;
				viewTimes = viewTimes(aProcessingMode, aTime, aShift);
				try {
					reloadOrig(aProcessingMode,aTime);
				}
				finally {
					viewTimes = null;
				}
				rotate();
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			getWorkLeft(aProcessingMode,aTime);
			getWorkRight(aProcessingMode,aTime);
			lastProcessedRes = tde.config.processingResValues[aProcessingMode];
			lastProcessedHdr = tde.config.processingHdr[aProcessingMode];
		}
	}
	
	@Override
	public BufferedImage getWorkLeft(int aProcessingMode,long aTime) {
		synchronized (this) {
			return super.getWorkLeft(aProcessingMode,aTime);
		}
	}

	@Override
	public BufferedImage getWorkRight(int aProcessingMode,long aTime) {
		synchronized (this) {
			return super.getWorkRight(aProcessingMode,aTime);
		}
	}


	@Override
	public void loadImageLR(String aPathL, String aPathR,int aProcessingMode, long aTime) throws Exception {
		synchronized (this) {
			super.loadImageLR(aPathL, aPathR,aProcessingMode, aTime);
		}
	}

	@Override
	public void loadImageX(String aPath,int aProcessingMode, long aTime) throws Exception {
		synchronized (this) {
			super.loadImageX(aPath,aProcessingMode,aTime);
		}
	}

	@Override
	public void loadImageP(String aPath,int aProcessingMode, long aTime) throws Exception {
		synchronized (this) {
			super.loadImageP(aPath,aProcessingMode, aTime);
		}
	}

	@Override
	public void loadImageMPO(String aPath) throws Exception {
		synchronized (this) {
			super.loadImageMPO(aPath);
		}
	}

	@Override
	public void rotate() {
		synchronized (this) {
			super.rotate();
		}
	}

	@Override
	public void setWorkLeft(BufferedImage aBI) {
		synchronized (this) {
			super.setWorkLeft(aBI);
		}
	}

	@Override
	public void setWorkRight(BufferedImage aBI) {
		synchronized (this) {
			super.setWorkRight(aBI);
		}
	}

	@Override
	public BufferedImage getFinalLeft(int aProcessingMode, long aTime) {
		synchronized (this) {
			return super.getFinalLeft(aProcessingMode, aTime);
		}
	}

	@Override
	public BufferedImage getFinalRight(int aProcessingMode, long aTime) {
		synchronized (this) {
			return super.getFinalRight(aProcessingMode, aTime);
		}
	}

	@Override
	public void buildThumb() {
		synchronized (this) {
			//The frame is reloaded at each time change: keep the first thumbnail,
			//unless the orientation changed (setRotateL/R clears it)
			String aKey = rotateL+"|"+anamorphW;
			if(hasThumb() && aKey.equals(thumbKey)) {
				return;
			}
			super.buildThumb();
			thumbKey = aKey;
			//Chosen again for this orientation
			thumbChosen = false;
		}
	}
	
	@Override
	public BufferedImage getThumbAwtAt(long aTimeMS) {
		VideoThumbnailer aVT = getThumbnailer();
		int aIdx = aVT == null ? -1 : aVT.getIndex(aTimeMS);
		if(aIdx < 0) {
			//Not yet available
			return getThumbAwt();
		}
		String aKey = rotateL+"|"+anamorphW;
		synchronized (stripCache) {
			if(!aKey.equals(stripKey)) {
				stripCache.clear();
				stripKey = aKey;
			}
			BufferedImage aBI = stripCache.get(aIdx);
			if(aBI == null) {
				aBI = ImageUtils.toRes(orient(aVT.get(aIdx)), tde.config.thumbH, false, true, true);
				stripCache.put(aIdx, aBI);
			}
			return aBI;
		}
	}
	
	//The thumbnail of the media list is the first image that is not empty (ImageUtils.isEmptyImage()), from the end
	//of the opening fades of its montage for the rendering of a montage (TimeLineStack.firstFullImageMS()), taken
	//among the images of the film strip once extracted; thumbChosen: done (or the first image is fine)
	volatile boolean thumbChosen = false;
	boolean choosingThumb = false;

	@Override
	public BufferedImage getThumbAwt() {
		chooseThumb();
		return super.getThumbAwt();
	}

	@Override
	public org.eclipse.swt.graphics.Image getThumbSwt() {
		chooseThumb();
		return super.getThumbSwt();
	}

	/** Media time from which the thumbnail is looked for: the end of the opening fades of its montage, else 0 */
	long thumbFromMS() {
		Montage aM = Montage.of(tde, this);
		return aM == null || aM.isMain() ? 0 : aM.stack.firstFullImageMS();
	}

	void chooseThumb() {
		if(thumbChosen || choosingThumb || pathL == null || "null".equals(pathL)) {
			return;
		}
		synchronized(this) {
			if(thumbChosen || choosingThumb) {
				return;
			}
			choosingThumb = true;
			try {
				long aFrom = thumbFromMS();
				BufferedImage aFirst = super.getThumbAwt();
				if(aFrom <= 0 && aFirst != null && !ImageUtils.isEmptyImage(aFirst)) {
					//The first image is fine
					thumbChosen = true;
					return;
				}
				VideoThumbnailer aVT = getThumbnailer();
				if(aVT == null) {
					return;
				}
				int aStart = aVT.getIndex(aFrom);
				if(aStart < 0) {
					//Not extracted yet: asked again at the next drawing
					return;
				}
				for(int i = aStart;;i++) {
					BufferedImage aS = aVT.get(i);
					if(aS == null) {
						if(aVT.isDone()) {
							//None: the image at the end of the fades, else the first one
							if(aFrom > 0) {
								setThumb(getThumbAwtAt(aFrom));
							}
							thumbChosen = true;
						}
						return;
					}
					if(!ImageUtils.isEmptyImage(aS)) {
						setThumb(getThumbAwtAt(i*aVT.intervalMS));
						thumbChosen = true;
						return;
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				thumbChosen = true;
			}
			finally {
				choosingThumb = false;
			}
		}
	}

	void setThumb(BufferedImage aBI) {
		if(aBI == null) {
			return;
		}
		setThumbAwt(aBI);
		if(tde.gui != null && tde.gui.display != null && !tde.gui.display.isDisposed()) {
			setThumbSwt(ImageUtils.imageToSwt(tde.gui.display, aBI, false));
		}
	}

	VideoThumbnailer getThumbnailer() {
		if(thumbnailer == null && pathL != null && durationMS > 0) {
			synchronized (stripCache) {
				if(thumbnailer == null) {
					//Left view only (see loadImageX / loadImageP)
					String aCrop = origStereo == 1 ? "crop=iw/2:ih:iw/2:0"
							: (origStereo == 2 ? "crop=iw/2:ih:0:0" : null);
					thumbnailer = new VideoThumbnailer(pathL, tde.getWorkCacheDir(), aCrop, tde.config.thumbH, durationMS);
				}
			}
		}
		return thumbnailer;
	}
	
	/**
	 * Both views {left, right} of the video at the media time aTime for the 3D models that have it as texture,
	 * outside the RENDER mode: read from its texture copies at the VHS height in the WorkCache (made in the
	 * background, the original reduced to that size meanwhile), by readers of their own (the clips of the video
	 * keep theirs and the state of the media is not touched), rotation and anamorphosis included; null if missing
	 */
	public BufferedImage[] textureViews(long aTime) {
		return textureViews(aTime, "");
	}

	/**
	 * Same for the stream aStream (loop range of a face): its own readers, so that two faces showing this video
	 * at different times each read it forward, without seeking at each image
	 */
	public BufferedImage[] textureViews(long aTime, String aStream) {
		if(pathL == null) {
			return null;
		}
		VideoReader[] aRs = texReadersOf(aStream);
		synchronized(aRs) {
			try {
				if(aRs[0] == null) {
					aRs[0] = new VideoReader(tde, pathL, null, true);
				}
				VideoReader texLeftReader = aRs[0];
				int aMode = com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_WORK;
				BufferedImage aOrig = texLeftReader.getImage(aMode, aTime);
				if(aOrig == null) {
					return null;
				}
				BufferedImage aL, aR;
				if(origStereo == 1 || origStereo == 2) {
					//Side by side in one file: crossed (right view on the left) or parallel
					int aW = Math.max(1, aOrig.getWidth()/2), aH = aOrig.getHeight();
					BufferedImage aFirst = half(aOrig, 0, aW, aH);
					BufferedImage aSecond = half(aOrig, aW, aW, aH);
					aL = origStereo == 2 ? aFirst : aSecond;
					aR = origStereo == 2 ? aSecond : aFirst;
				}
				else if(com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(anaglyph)) {
					aL = com.cubaix.TDenlive.utils.Anaglyph.view(aOrig, anaglyph, true);
					aR = com.cubaix.TDenlive.utils.Anaglyph.view(aOrig, anaglyph, false);
				}
				else {
					aL = aOrig;
					aR = aOrig;
					if(pathR != null && !pathR.equals(pathL)) {
						if(aRs[1] == null) {
							aRs[1] = new VideoReader(tde, pathR, texLeftReader, true);
						}
						BufferedImage aOR = aRs[1].getImage(aMode, aTime);
						if(aOR != null) {
							aR = aOR;
						}
					}
				}
				BufferedImage aOL = orient(aL, rotateL);
				BufferedImage aORt = aR == aL && rotateR.equals(rotateL) ? aOL : orient(aR, rotateR);
				return new BufferedImage[] {aOL, aORt};
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				return null;
			}
		}
	}

	/** Readers {left, right} of the texture stream aStream (made empty when new; the oldest stream closed) */
	VideoReader[] texReadersOf(String aStream) {
		VideoReader[] aRs;
		synchronized(texReaders) {
			aRs = texReaders.get(aStream);
			if(aRs == null) {
				aRs = new VideoReader[2];
				texReaders.put(aStream, aRs);
				//The stream used the longest ago closed
				while(texReaders.size() > TEX_STREAMS) {
					java.util.Map.Entry<String, VideoReader[]> aOld = texReaders.entrySet().iterator().next();
					texReaders.remove(aOld.getKey());
					for(VideoReader aVR : aOld.getValue()) {
						if(aVR != null) {
							aVR.close();
						}
					}
				}
			}
		}
		return aRs;
	}

	/**
	 * Images of the texture stream aStream prepared from the media time aTime (medias.ClipPrefetcher: a clip of a
	 * 3D model showing this video about to start), as textureViews() will read them: its readers made, decoder
	 * started there, feeding buffer filled
	 */
	void prefetchTexture(long aTime, String aStream) {
		if(pathL == null) {
			return;
		}
		VideoReader[] aRs = texReadersOf(aStream);
		VideoReader aL, aR = null;
		synchronized(aRs) {
			if(aRs[0] == null) {
				aRs[0] = new VideoReader(tde, pathL, null, true);
			}
			aL = aRs[0];
			if(origStereo == 0 && !com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(anaglyph)
					&& pathR != null && !pathR.equals(pathL)) {
				if(aRs[1] == null) {
					aRs[1] = new VideoReader(tde, pathR, aL, true);
				}
				aR = aRs[1];
			}
		}
		//Outside the lock of the stream: decoding the first image takes a while (WORK mode, as textureViews())
		int aMode = com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_WORK;
		aL.prefetch(aMode, aTime);
		if(aR != null) {
			aR.prefetch(aMode, aTime);
		}
	}

	/** Copy of the half of aBI starting at aX (a sub image shares the whole buffer of aBI) */
	static BufferedImage half(BufferedImage aBI, int aX, int aW, int aH) {
		BufferedImage aOut = ImageUtils.createImage(aW, aH, com.cubaix.TDenlive.utils.FloatDraw.isFloat(aBI));
		Graphics2D aG = (Graphics2D)aOut.getGraphics();
		com.cubaix.TDenlive.utils.FloatDraw.draw(aG, aOut, aBI, -aX, 0, 0, 0);
		aG.dispose();
		return aOut;
	}

	/**
	 * Same rotation and anamorphosis as the left view (see StereoImage.rotate())
	 */
	public BufferedImage orient(BufferedImage aBI) {
		return orient(aBI, rotateL);
	}

	/**
	 * Rotation aRotate (degrees) and the anamorphosis of the media
	 */
	BufferedImage orient(BufferedImage aBI, String aRotate) {
		if(aRotate.equals("0") && anamorphW.equals("1")) {
			return aBI;
		}
		int aWidth = aBI.getWidth();
		int aHeight = aBI.getHeight();
		double aAnamorph = Double.parseDouble(anamorphW);
		BufferedImage aOut;
		AffineTransform aAT;
		if(aRotate.equals("180") || aRotate.equals("0")) {
			aOut = ImageUtils.createImage((int)(aAnamorph*aWidth),aHeight,com.cubaix.TDenlive.utils.FloatDraw.isFloat(aBI));
			aAT = AffineTransform.getTranslateInstance(aWidth/2,aHeight/2);
		}
		else {
			aOut = ImageUtils.createImage(aHeight,(int)(aAnamorph*aWidth),com.cubaix.TDenlive.utils.FloatDraw.isFloat(aBI));
			aAT = AffineTransform.getTranslateInstance(aHeight/2,aWidth/2);
		}
		aAT.concatenate(AffineTransform.getRotateInstance(Math.PI*Double.parseDouble(aRotate)/180.0));
		aAT.concatenate(AffineTransform.getTranslateInstance(-aWidth/2,-aHeight/2));
		aAT.concatenate(AffineTransform.getScaleInstance(aAnamorph, 1.0));
		Graphics2D aG = (Graphics2D)aOut.getGraphics();
		com.cubaix.TDenlive.utils.FloatDraw.draw(aG, aOut, aBI, aAT, 1f);
		aG.dispose();
		return aOut;
	}

	@Override
	public Rectangle drawSwt(GC aGC, int aX, int aY, Rectangle aClippingR) {
		synchronized (this) {
			return super.drawSwt(aGC, aX, aY, aClippingR);
		}
	}

	/**
	 * Copy the finished work copies of the views from a previous work folder of the project to the current one
	 */
	public void copyWorkCopies(String aFromDir,String aToDir) {
		for(String aPath : new String[] {pathL, pathR}) {
			if(aPath == null || (aPath == pathR && pathR.equals(pathL))) {
				continue;
			}
			//The work copies (one per work resolution, StringUtils.sizedCopy()), the texture copy (3D models) and the
			//HDR work copies
			for(int aKind = 0;aKind < 3;aKind++) {
				String aFromCopy = aKind == 1 ? StringUtils.path2texturecopy(aPath, aFromDir) : aKind == 2 ? StringUtils.path2hdrcopy(aPath, aFromDir) : StringUtils.path2workingcopy(aPath, aFromDir);
				String aToCopy = aKind == 1 ? StringUtils.path2texturecopy(aPath, aToDir) : aKind == 2 ? StringUtils.path2hdrcopy(aPath, aToDir) : StringUtils.path2workingcopy(aPath, aToDir);
				for(File aFrom : StringUtils.copiesOf(aFromCopy, "")) {
					try {
						File aTo = new File(StringUtils.sameSizeAs(aFrom, aToCopy));
						//Not a legacy one next to the video (still found from the new folder), not one being made
						if(aTo.exists() || !aFrom.getAbsoluteFile().getParentFile().equals(new File(aFromDir).getAbsoluteFile())) {
							continue;
						}
						aTo.getAbsoluteFile().getParentFile().mkdirs();
						Files.copy(aFrom.toPath(), aTo.toPath());
					}
					catch(Throwable t) {
						t.printStackTrace(System.err);
					}
				}
			}
		}
	}
}
