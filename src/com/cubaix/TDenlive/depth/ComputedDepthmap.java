package com.cubaix.TDenlive.depth;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Vector;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.StereoImage;
import com.cubaix.TDenlive.medias.StereoMovie;
import com.cubaix.TDenlive.utils.StringUtils;
import com.cubaix.TDenlive.xml.XmlObject;

/**
 * Depth maps computed for a clip (see DepthConverter), owned by its Depthmap / DepthmapStereo processor.
 * One depth map file per source file, next to it with the same name + SUFFIX (.png for an image, .mp4 without
 * sound for a video), in the same stereo layout (a side by side source gives a side by side depth map); in the
 * work folder of the project when the folder of the source can't be written. The files are found back from the
 * media of the clip: a project only saves <computedDepth>true</computedDepth>, and a packed project gets them
 * next to its medias.
 * They are played by a media not in the media list (a video gets its work copy like any other), given to the clip
 * as a paired clip (Clip.addPairedClip()) with the orientation of the clip media (Clip.followsOrientation).
 * A video is computed only on the media ranges of its clips (DepthRanges): its depth video is then
 * <map>.partial.mp4 + its description, read through a time map (StereoMovie.timeMaps), and the images of a clip outside
 * its pieces are not converted (covers()); a clip made longer gets the computation of its missing part proposed
 * (GUI.DepthmapConvertGUI.offerMissing()).
 */
public class ComputedDepthmap {
	public static final String SUFFIX = "_3eDepthMap";
	//Medias already loaded, by files: an undo or a duplicated clip reuses them
	static HashMap<String,StereoImage> medias = new HashMap<String,StereoImage>();

	//Files of the left and right views (the same one for a single 2D or side by side file)
	public String[] files;
	//Paired clip giving the depth maps (getWorkLeft / getWorkRight)
	public Clip clip;
	Clip target;

	/**
	 * Depth map file of a source file, in aDir (null: next to the source)
	 */
	public static String depthPath(String aSrc,String aDir,boolean aVideo) {
		return depthPath(aSrc, aDir, aVideo, com.cubaix.TDenlive.ffmpeg.Ffmpeg.isAnaglyph(aSrc));
	}

	//An anaglyph: one depth map per view (its color layers), side by side left | right in one file of this suffix
	//(the single map of the anaglyph as a 2D file, before, is not read for it)
	public static final String SUFFIX_ANAGLYPH = SUFFIX+"LR";

	public static String depthPath(String aSrc,String aDir,boolean aVideo,boolean aAnaglyph) {
		File aIn = new File(aSrc);
		String aBase = aIn.getName().replaceAll("[.][^.]*$", "");
		File aDirF = aDir == null ? aIn.getAbsoluteFile().getParentFile() : new File(aDir);
		return new File(aDirF, aBase+(aAnaglyph ? SUFFIX_ANAGLYPH : SUFFIX)+(aVideo ? ".mp4" : ".png")).getPath();
	}

	/**
	 * Stereo layout of the depth map file of a media: that of the source, parallel (2) for an anaglyph
	 */
	public static int layoutOf(StereoImage aSI) {
		return com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(aSI.anaglyph) ? 2 : aSI.origStereo;
	}

	/**
	 * Folder where the depth map of a source is written: its folder if it can be written, else the work folder
	 */
	public static String writeDir(String aWorkDir,String aSrc) {
		File aDir = new File(aSrc).getAbsoluteFile().getParentFile();
		return aDir != null && aDir.canWrite() ? aDir.getPath() : aWorkDir;
	}

	/**
	 * The depth map of a source file: next to it, else in the work folder; a video computed on parts of it (DepthRanges):
	 * its partial depth video; null if none
	 */
	static String findDepth(TDenlive aTDe,String aSrc,boolean aVideo) {
		for(String aDir : new String[] {null, aTDe.getWorkCacheDir()}) {
			String aP = depthPath(aSrc, aDir, aVideo);
			if(new File(aP).isFile()) {
				return aP;
			}
		}
		if(aVideo) {
			for(String aDir : new String[] {null, aTDe.getWorkCacheDir()}) {
				String aOut = depthPath(aSrc, aDir, aVideo);
				if(rangesOf(aOut) != null) {
					return partialPath(aOut);
				}
			}
		}
		return null;
	}

	/**
	 * The depth video of a source on parts of it (frames of the clips, interrupted computation): <map>.partial.mp4,
	 * described by DepthRanges.txtPath(); replaced by the whole map once all its frames are computed in order
	 */
	public static String partialPath(String aOut) {
		return aOut.replaceAll("[.]mp4$", "")+".partial.mp4";
	}

	/**
	 * The pieces computed of the depth video aOut of a source (an interrupted computation of an older version read into
	 * them first), null if it is not computed on parts (whole, or nothing)
	 */
	public static DepthRanges rangesOf(String aOut) {
		DepthConverter.migrateLegacy(aOut);
		return DepthRanges.ofPartial(partialPath(aOut));
	}

	/** The pieces of a depth map file given to a clip (files), null: a whole file */
	static DepthRanges rangesOfFile(String aFile) {
		return aFile != null && aFile.endsWith(".partial.mp4") ? DepthRanges.ofPartial(aFile) : null;
	}

	//Pieces computed of each view {left, right} when its depth video is not whole, null: whole (or an image)
	public DepthRanges[] ranges = {null, null};
	//One of the files is computed on parts of its video only: beyond them, no depth (covers())
	public boolean partial = false;

	/**
	 * The depth maps hold the image of aTarget at aTime (always, unless partial: the frames computed)
	 */
	public boolean covers(Clip aTarget,long aTime) {
		if(!partial || clip == null) {
			return true;
		}
		long aMS = aTarget.mediaTimeMS(aTime);
		for(DepthRanges aR : ranges) {
			if(aR != null && !aR.covers(aMS)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Media times {start, end} (ms, end exclusive) of the video of a clip that it shows
	 */
	public static double[] mediaRange(Clip aC) {
		double aS = Math.max(0, aC.mediaTimeD(aC.getStartTimeMS()));
		double aE = aC.mediaTimeD(aC.getStartTimeMS()+aC.getDurationMS());
		//Views shifted in time after the conversion (processors.ViewTimeShift): their images too
		com.cubaix.TDenlive.processors.ViewTimeShift aVTS = aC.getViewTimeShift(true);
		if(aVTS != null && aC.convertsBeforeShift()) {
			double[] aReach = aVTS.reach();
			aS = Math.max(0, aS-aReach[0]);
			aE += aReach[1];
		}
		long aDur = aC.getMedia() == null ? -1 : aC.getMedia().getDurationMS();
		if(aDur > 0) {
			aE = Math.min(aE, aDur);
		}
		return new double[] {aS, Math.max(aS, aE)};
	}

	/**
	 * Part (0..1) of the images of the clip aC that the depth maps of these pieces hold (1: all, also whole maps)
	 */
	static double coverage(DepthRanges[] aRs,Clip aC) {
		double aMin = 1;
		double[] aMS = mediaRange(aC);
		long aDur = aC.getMedia().getDurationMS();
		for(DepthRanges aR : aRs) {
			if(aR == null) {
				continue;
			}
			aMin = Math.min(aMin, aR.fraction(DepthRanges.startFrame(aMS[0], aR.fps), DepthRanges.endFrame(aMS[1], aR.fps, aDur),
					(long)Math.ceil(aDur*aR.fps/1000)));
		}
		return aMin;
	}

	/** Part (0..1) of the images of the clip aC that these depth maps hold (see coverage(DepthRanges[], Clip)) */
	public double coverage(Clip aC) {
		return partial ? coverage(ranges, aC) : 1;
	}

	/**
	 * Part (0..1) of the images of the clip aC that the depth map files of its media hold, -1 if it has none
	 */
	public static double coverage(TDenlive aTDe,Clip aC) {
		if(!(aC.getMedia() instanceof StereoMovie)) {
			return aC.getMedia() instanceof StereoImage && find(aTDe, (StereoImage)aC.getMedia()) != null ? 1 : -1;
		}
		String[] aFiles = find(aTDe, (StereoImage)aC.getMedia());
		if(aFiles == null) {
			return -1;
		}
		return coverage(new DepthRanges[] {rangesOfFile(aFiles[0]), rangesOfFile(aFiles[1])}, aC);
	}

	/**
	 * Source files of a media: one, or the left and right ones
	 */
	public static String[] sources(StereoImage aSI) {
		if(aSI.origStereo == 0 && aSI.getPathR() != null && !aSI.getPathR().equals(aSI.getPathL())) {
			return new String[] {aSI.getPathL(), aSI.getPathR()};
		}
		return new String[] {aSI.getPathL()};
	}

	/**
	 * Depth map files of the media {left, right}, null if one is missing
	 */
	public static String[] find(TDenlive aTDe,StereoImage aSI) {
		boolean aVideo = aSI instanceof StereoMovie;
		String[] aSrcs = sources(aSI);
		String aL = findDepth(aTDe, aSrcs[0], aVideo);
		String aR = aSrcs.length > 1 ? findDepth(aTDe, aSrcs[1], aVideo) : aL;
		return aL == null || aR == null ? null : new String[] {aL, aR};
	}

	/**
	 * Depth maps of a video computed on parts of it only (DepthRanges: the frames of its clips, an interrupted
	 * computation): the id of their model, "" if unknown (a file of two done, the other not started), null if none
	 * (never computed, or whole)
	 */
	public static String partialModel(TDenlive aTDe,StereoImage aSI) {
		if(!(aSI instanceof StereoMovie)) {
			return null;
		}
		String aModel = null;
		boolean aSomeWhole = false, aAllWhole = true;
		for(String aSrc : sources(aSI)) {
			boolean aWhole = new File(depthPath(aSrc, writeDir(aTDe.getWorkCacheDir(), aSrc), true)).isFile()
					|| new File(depthPath(aSrc, aTDe.getWorkCacheDir(), true)).isFile();
			aSomeWhole |= aWhole;
			aAllWhole &= aWhole;
			if(aWhole) {
				continue;
			}
			for(String aDir : new String[] {writeDir(aTDe.getWorkCacheDir(), aSrc), aTDe.getWorkCacheDir()}) {
				DepthRanges aR = rangesOf(depthPath(aSrc, aDir, true));
				if(aR != null) {
					aModel = aR.model;
					break;
				}
			}
		}
		if(aAllWhole) {
			return null;
		}
		return aModel != null ? aModel : (aSomeWhole ? "" : null);
	}

	/**
	 * Media of the depth map files, in the stereo layout of the source (loaded once, may be called from a worker thread)
	 */
	public static StereoImage loadMedia(TDenlive aTDe,String[] aFiles,int aStereo) throws Exception {
		String aKey = aFiles[0]+"|"+aFiles[1]+"|"+aStereo;
		synchronized (medias) {
			StereoImage aSI = medias.get(aKey);
			if(aSI == null) {
				if(aFiles[0].toLowerCase().endsWith(".mp4")) {
					StereoMovie aSM = new StereoMovie(aTDe);
					//The sound is the one of the clip
					aSM.noSound = true;
					aSI = aSM;
				}
				else {
					aSI = new StereoImage(aTDe);
				}
				//Computed on parts of the video: each view read at the time of the same frame in its file
				setTimeMaps(aSI, aFiles);
				if(aStereo == 1) {
					aSI.loadImageX(aFiles[0], com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER, 0);
				}
				else if(aStereo == 2) {
					aSI.loadImageP(aFiles[0], com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER, 0);
				}
				else {
					aSI.loadImageLR(aFiles[0], aFiles[1], com.cubaix.TDenlive.TDConfig.PROCESSING_MODE_RENDER, 0);
				}
				medias.put(aKey, aSI);
			}
			else {
				setTimeMaps(aSI, aFiles);
			}
			return aSI;
		}
	}

	/**
	 * The time in each depth file of a time of the source, for the files computed on parts of their video (DepthRanges);
	 * the same object for both views when they are the same pieces (the right reader then follows the left one)
	 */
	static void setTimeMaps(StereoImage aSI,String[] aFiles) {
		if(!(aSI instanceof StereoMovie)) {
			return;
		}
		DepthRanges aL = rangesOfFile(aFiles[0]);
		DepthRanges aR = aFiles[1].equals(aFiles[0]) ? aL : rangesOfFile(aFiles[1]);
		if(aL == null && aR == null) {
			((StereoMovie)aSI).timeMaps = null;
			return;
		}
		StereoMovie.TimeMap aML = aL == null ? null : aL::fileTime;
		StereoMovie.TimeMap aMR = aR == aL ? aML : (aR == null ? null : aR::fileTime);
		((StereoMovie)aSI).timeMaps = new StereoMovie.TimeMap[] {aML, aMR};
	}

	/**
	 * Files rewritten (computed again): their medias and video work copies are out of date
	 */
	public static void forget(String aWorkDir,String[] aFiles) {
		synchronized (medias) {
			medias.keySet().removeIf(aK -> aK.contains(aFiles[0]) || aK.contains(aFiles[1]));
		}
		for(String aF : aFiles) {
			if(aF.toLowerCase().endsWith(".mp4")) {
				//The copies of every work resolution (StringUtils.sizedCopy())
				for(File aC : StringUtils.copiesOf(StringUtils.path2workingcopy(aF, aWorkDir), "")) {
					aC.delete();
				}
				new File(StringUtils.path2texturecopy(aF, aWorkDir)).delete();
				for(File aC : StringUtils.copiesOf(StringUtils.path2hdrcopy(aF, aWorkDir), "")) {
					aC.delete();
				}
			}
		}
	}

	/**
	 * Give the depth maps of the media of aTarget (if computed) to aTarget as a paired clip
	 * @return null if there is no depth map file for its media
	 */
	public static ComputedDepthmap attach(TDenlive aTDe,Clip aTarget) throws Exception {
		Media aM = aTarget.getMedia();
		if(!DepthConverter.isConvertible(aM)) {
			return null;
		}
		StereoImage aSI = (StereoImage)aM;
		String[] aFiles = find(aTDe, aSI);
		if(aFiles == null) {
			return null;
		}
		ComputedDepthmap aCD = new ComputedDepthmap();
		aCD.files = aFiles;
		aCD.target = aTarget;
		aCD.ranges = new DepthRanges[] {rangesOfFile(aFiles[0]), rangesOfFile(aFiles[1])};
		aCD.partial = aCD.ranges[0] != null || aCD.ranges[1] != null;
		aCD.clip = aTarget.addPairedClip(loadMedia(aTDe, aFiles, layoutOf(aSI)), 1);
		aCD.clip.followsOrientation = true;
		return aCD;
	}

	/**
	 * Remove the paired clip from the clip (processor removed or depth maps replaced)
	 */
	public void detach() {
		if(target != null && clip != null) {
			target.removePairedClip(clip);
		}
		clip = null;
	}

	public void save(StringBuffer aSB,String aIndent) {
		aSB.append(aIndent+"<computedDepth>true</computedDepth>\n");
	}

	/**
	 * Read by the openProject() of the processors: true if the tag at o is ours, aHas[0] = its value
	 */
	public static boolean read(Vector<XmlObject> aOs,int o,String aTagName,boolean[] aHas) {
		if("computedDepth".equalsIgnoreCase(aTagName)) {
			aHas[0] = Boolean.parseBoolean(aOs.elementAt(o+1).text.trim());
			return true;
		}
		return false;
	}

	/**
	 * Copy the files that are in a work folder into another one (save as)
	 */
	public void copyFromWorkDir(String aFromDir,String aToDir) {
		java.util.ArrayList<String> aPaths = new java.util.ArrayList<String>();
		for(String aPath : files) {
			aPaths.add(aPath);
			if(rangesOfFile(aPath) != null) {
				//Computed on parts of its video: their description
				aPaths.add(DepthRanges.txtPath(aPath));
			}
		}
		for(String aPath : aPaths) {
			try {
				File aFrom = new File(aPath);
				File aTo = new File(aToDir, aFrom.getName());
				if(aFrom.isFile() && !aTo.exists()
						&& aFrom.getAbsoluteFile().getParentFile().equals(new File(aFromDir).getAbsoluteFile())) {
					aTo.getAbsoluteFile().getParentFile().mkdirs();
					Files.copy(aFrom.toPath(), aTo.toPath());
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}
}
