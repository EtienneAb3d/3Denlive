package com.cubaix.TDenlive.depth;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import com.cubaix.TDenlive.TDConfig;

/**
 * The frames of a source video whose depth is computed, when its depth video is not whole: DepthConverter computes only
 * the media ranges of the clips that use the depth map (a clip shorter than its video), and an interrupted computation
 * keeps the frames done. The depth video of the source (ComputedDepthmap.depthPath()) is then
 * <map>.partial.mp4 (ComputedDepthmap.partialPath()), described by <map>.partial.txt (txtPath()): its pieces, each a
 * run of frames of the source {start frame, frames, first frame in the file}, in their order in the file (any order of
 * the source: a part computed later is appended), each one preceded in the file by a few copies of its first frame
 * (pad()) so that the shift between the source and the file is nearly a multiple of 1/15 s, the step of the work
 * copies: the work copy of the depth video then gives the depth of the image of the work copy of the source.
 * Also model, frame rate, frames of the source once its end was reached (total), depth levels at the end of each piece
 * (a piece computed next to it continues them).
 * A media time of the source is read in the depth video at the time of the same frame in its piece (fileTime()); the
 * frames of no piece are not covered (covers()): the depth processors do not convert them.
 * Once the pieces are the whole source in order, the file becomes the whole depth map (DepthConverter.finishRanges()).
 */
public class DepthRanges {
	public static final String TXT = ".txt";
	//Step of the work copies (VideoReader: 15 fps)
	static final double COPY_FPS = 15;
	//At most this many copies of the first frame before a piece (pad())
	static final int PAD_MAX = 16;

	public String model = "";
	public double fps = 25;
	//Frames of the source, -1 until its end was reached by a computation
	public long total = -1;
	//{start frame in the source, frames, first frame in the file}, in the order of the file
	public final ArrayList<long[]> pieces = new ArrayList<long[]>();
	//Depth levels at the end of each piece {low view 0, high view 0, low view 1, high view 1} (NaN: unknown)
	public final ArrayList<float[]> levels = new ArrayList<float[]>();
	//Frames of the file (pieces and their copies of the first frame)
	public long fileFrames = 0;

	public DepthRanges(String aModel,double aFps) {
		model = aModel == null ? "" : aModel;
		fps = aFps;
	}

	/** Description of the partial depth video aPartial (<map>.partial.mp4 -> <map>.partial.txt) */
	public static String txtPath(String aPartial) {
		return aPartial.replaceAll("[.]mp4$", "")+TXT;
	}

	//Read once per version of the file (polled by the panels, checked after each change of the project)
	static final java.util.Map<String,Object[]> CACHE = new java.util.concurrent.ConcurrentHashMap<String,Object[]>();

	/**
	 * The pieces of the partial depth video aPartial, null if it has no description (or none can be read)
	 */
	public static DepthRanges ofPartial(String aPartial) {
		File aF = new File(txtPath(aPartial));
		if(!aF.isFile() || !new File(aPartial).isFile()) {
			return null;
		}
		String aKey = aF.getAbsolutePath();
		Object[] aC = CACHE.get(aKey);
		if(aC != null && (Long)aC[0] == aF.lastModified() && (Long)aC[1] == aF.length()) {
			return (DepthRanges)aC[2];
		}
		Properties aP = new Properties();
		try(java.io.InputStream aIn = new java.io.FileInputStream(aF)) {
			aP.load(aIn);
			DepthRanges aR = new DepthRanges(aP.getProperty("model", ""), Double.parseDouble(aP.getProperty("fps", "25")));
			aR.total = Long.parseLong(aP.getProperty("total", "-1"));
			int aN = Integer.parseInt(aP.getProperty("pieces", "0"));
			for(int i = 1;i <= aN;i++) {
				String[] aV = aP.getProperty("piece"+i, "").split(";");
				if(aV.length < 3) {
					continue;
				}
				aR.pieces.add(new long[] {Long.parseLong(aV[0]), Long.parseLong(aV[1]), Long.parseLong(aV[2])});
				aR.levels.add(parseLevels(aP.getProperty("levels"+i)));
			}
			aR.fileFrames = Long.parseLong(aP.getProperty("fileFrames", "0"));
			for(long[] aPc : aR.pieces) {
				aR.fileFrames = Math.max(aR.fileFrames, aPc[2]+aPc[1]);
			}
			if(aR.fps <= 0) {
				return null;
			}
			CACHE.put(aKey, new Object[] {aF.lastModified(), aF.length(), aR});
			return aR;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	static float[] parseLevels(String aS) {
		float[] aL = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
		if(aS != null) {
			String[] aV = aS.split(";");
			for(int i = 0;i < Math.min(4, aV.length);i++) {
				try {
					aL[i] = Float.parseFloat(aV[i]);
				}
				catch(Throwable t) {
				}
			}
		}
		return aL;
	}

	/** Written beside then renamed: never half a description */
	public void write(String aPartial) throws Exception {
		Properties aP = new Properties();
		aP.setProperty("model", model);
		aP.setProperty("fps", ""+fps);
		if(total >= 0) {
			aP.setProperty("total", ""+total);
		}
		aP.setProperty("fileFrames", ""+fileFrames);
		aP.setProperty("pieces", ""+pieces.size());
		for(int i = 0;i < pieces.size();i++) {
			long[] aPc = pieces.get(i);
			aP.setProperty("piece"+(i+1), aPc[0]+";"+aPc[1]+";"+aPc[2]);
			float[] aL = levels.get(i);
			aP.setProperty("levels"+(i+1), aL[0]+";"+aL[1]+";"+aL[2]+";"+aL[3]);
		}
		File aF = new File(txtPath(aPartial));
		File aTmp = new File(aF.getPath()+".tmp");
		try(java.io.OutputStream aO = new java.io.FileOutputStream(aTmp)) {
			aP.store(aO, "3Denlive depth map computed on parts of its video: pieces = start frame;frames;first frame in the file");
		}
		Files.move(aTmp.toPath(), aF.toPath(), StandardCopyOption.REPLACE_EXISTING);
		CACHE.remove(aF.getAbsolutePath());
	}

	//------------------------------------------------------------------ Frames and times

	/** First frame of the source needed for the media time aMS (a start) */
	public static long startFrame(double aMS,double aFps) {
		return Math.max(0, (long)Math.floor(aMS*aFps/1000+1e-3));
	}

	/**
	 * Frame after the last one needed for the media time aMS (an end, exclusive: the last image shown is just before it),
	 * one more for the roundings; Long.MAX_VALUE (to the end of the source) when aMS is within a frame of its end aDurMS
	 */
	public static long endFrame(double aMS,double aFps,double aDurMS) {
		if(aDurMS > 0 && aMS >= aDurMS-1000/aFps) {
			return Long.MAX_VALUE;
		}
		return Math.max(0, (long)Math.floor(aMS*aFps/1000+1e-3))+2;
	}

	/** Frame shown at the media time aMS */
	public long frameOf(double aMS) {
		return Math.max(0, Math.round(aMS*fps/1000));
	}

	/** Index of the piece holding the frame aF, -1 if none */
	int pieceOf(long aF) {
		for(int i = 0;i < pieces.size();i++) {
			long[] aPc = pieces.get(i);
			if(aF >= aPc[0] && aF < aPc[0]+aPc[1]) {
				return i;
			}
		}
		return -1;
	}

	/** The image of the source at the media time aMS has its depth */
	public boolean covers(double aMS) {
		long aF = frameOf(aMS);
		if(pieceOf(aF) >= 0) {
			return true;
		}
		//Past the last frame of the source (a clip lasts a few ms more than its frames): its last frame
		return total > 0 && aF >= total && pieceOf(total-1) >= 0;
	}

	/**
	 * Time in the depth video of the media time aMS of the source: in RENDER, the same frame of its piece (the original
	 * read on its frame grid); in the other modes (read from the work copy, 15 fps) shifted by the multiple of 1/15 s
	 * nearest to the shift of the piece, so that the work copy gives the image of the same time of the copy of the
	 * source. A frame of no piece: the nearest piece (not converted, see covers(): no seek elsewhere in the file)
	 */
	public long fileTime(int aProcessingMode,long aMS) {
		if(pieces.isEmpty()) {
			return aMS;
		}
		long aF = frameOf(aMS);
		int aI = pieceOf(aF);
		if(aI < 0) {
			long aBest = Long.MAX_VALUE;
			for(int i = 0;i < pieces.size();i++) {
				long[] aPc = pieces.get(i);
				long aD = aF < aPc[0] ? aPc[0]-aF : aF-(aPc[0]+aPc[1]-1);
				if(aD < aBest) {
					aBest = aD;
					aI = i;
				}
			}
			long[] aPc = pieces.get(aI);
			aMS = Math.round(Math.max(aPc[0], Math.min(aPc[0]+aPc[1]-1, aF))*1000.0/fps);
		}
		long[] aPc = pieces.get(aI);
		double aShift = (aPc[0]-aPc[2])*1000.0/fps;
		if(aProcessingMode != TDConfig.PROCESSING_MODE_RENDER) {
			//On the frames of the work copy of the depth video (the rate of the monitor, TDConfig.monitorFps)
			double aCopyFps = TDConfig.copyFps(fps);
			aShift = Math.round(aShift*aCopyFps/1000)*1000/aCopyFps;
		}
		return Math.max(0, Math.round(aMS-aShift));
	}

	/**
	 * Copies of the first frame to write before a piece starting at the frame aStart of the source, appended to a file
	 * of aFileFrames frames: the shift between the source and the file then nearly a multiple of 1/15 s (fileTime())
	 */
	public static int pad(long aStart,long aFileFrames,double aFps) {
		int aBest = 0;
		double aBestD = 2;
		for(int p = 0;p < PAD_MAX;p++) {
			double aSteps = (aStart-aFileFrames-p)*COPY_FPS/aFps;
			double aD = Math.abs(aSteps-Math.rint(aSteps));
			if(aD < aBestD-1e-9) {
				aBestD = aD;
				aBest = p;
			}
		}
		return aBest;
	}

	//------------------------------------------------------------------ Ranges

	/** End of the frames of the source for a range to its end: total if known, else aEstimate */
	long endOf(long aEnd,long aEstimate) {
		if(aEnd != Long.MAX_VALUE) {
			return aEnd;
		}
		return total >= 0 ? total : aEstimate;
	}

	/**
	 * Frames of [aFrom, aTo) not computed (aTo Long.MAX_VALUE: to the end of the source, unknown until reached), in order
	 */
	public List<long[]> missing(long aFrom,long aTo) {
		ArrayList<long[]> aOut = new ArrayList<long[]>();
		if(total >= 0) {
			aTo = Math.min(aTo, total);
		}
		ArrayList<long[]> aSorted = new ArrayList<long[]>(pieces);
		aSorted.sort((a, b) -> Long.compare(a[0], b[0]));
		long aPos = aFrom;
		for(long[] aPc : aSorted) {
			if(aPos >= aTo) {
				break;
			}
			long aS = aPc[0], aE = aPc[0]+aPc[1];
			if(aE <= aPos) {
				continue;
			}
			if(aS > aPos) {
				aOut.add(new long[] {aPos, Math.min(aS, aTo)});
			}
			aPos = Math.max(aPos, aE);
		}
		if(aPos < aTo) {
			aOut.add(new long[] {aPos, aTo});
		}
		return aOut;
	}

	/**
	 * Part of the frames [aFrom, aTo) computed (0..1), aTo Long.MAX_VALUE: to the end (aEstimate frames if not reached)
	 */
	public double fraction(long aFrom,long aTo,long aEstimate) {
		long aEnd = endOf(aTo, aEstimate);
		if(aEnd <= aFrom) {
			//Nothing needed, or past the end
			return aTo == Long.MAX_VALUE && total < 0 ? 0 : 1;
		}
		long aMissing = 0;
		for(long[] aM : missing(aFrom, aTo)) {
			aMissing += endOf(aM[1], aEstimate)-aM[0];
		}
		if(aTo == Long.MAX_VALUE && total < 0 && aMissing == 0) {
			//The end not reached yet: one frame at least is missing
			aMissing = 1;
		}
		return Math.max(0, Math.min(1, 1-aMissing/(double)(aEnd-aFrom)));
	}

	/** The levels at the end of the piece ending just before the frame aStart (a piece computed next to it), null if none */
	public float[] levelsBefore(long aStart) {
		for(int i = 0;i < pieces.size();i++) {
			long[] aPc = pieces.get(i);
			if(aPc[0]+aPc[1] == aStart) {
				return levels.get(i);
			}
		}
		return null;
	}

	/** The pieces are the whole source, in order and without copies of first frames: a whole depth video */
	public boolean isWhole() {
		if(total < 0 || pieces.isEmpty()) {
			return false;
		}
		long aPos = 0;
		for(long[] aPc : pieces) {
			if(aPc[0] != aPos || aPc[2] != aPos) {
				return false;
			}
			aPos += aPc[1];
		}
		return aPos >= total && fileFrames == aPos;
	}
}
