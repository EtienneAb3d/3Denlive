package com.cubaix.TDenlive.depth;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import javax.imageio.ImageIO;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.ffmpeg.FfmpegDecoder;
import com.cubaix.TDenlive.ffmpeg.FfmpegRawEncoder;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.StereoImage;
import com.cubaix.TDenlive.medias.StereoMovie;
import com.cubaix.TDenlive.utils.StringUtils;

/**
 * Builds the depth maps of an image or a video media with a DepthEstimator: one file per source file,
 * next to it (see ComputedDepthmap.depthPath(): same name + _3eDepthMap, .png or .mp4 without sound),
 * in the same stereo layout (a side by side source gives a side by side map), white = front.
 * The views of the source all get their depth map, whatever the processor: Depthmap uses the left one,
 * DepthmapStereo both.
 */
public class DepthConverter {
	public interface Progress {
		/** Current step (language key, see DepthConvert.* entries), aDone of aTotal (aTotal <= 0: unknown) */
		void status(String aKey,long aDone,long aTotal);
		boolean isCanceled();
		/** Depth maps just computed {left, right} (shown under construction), at aMediaMS in the media (-1: an image) */
		default void frame(BufferedImage aL,BufferedImage aR,double aMediaMS) {
		}
	}

	String tdeDir;
	String workDir;
	DepthModel model;
	Progress progress;
	DepthEstimator estimator = null;
	//Provider used to compute (CPU, WebGPU...), null if all was in the cache (kept after the end)
	public String provider = null;
	//Why the CPU is used (DepthEstimator.CPU_REASON_*), null on the GPU
	public String cpuReason = null;
	//Free GPU memory found (bytes), -1 if unknown
	public long gpuFree = -1;
	//Part of a video done when its computation was interrupted (kept, see rangesPass()), -1 if not
	public double partDone = -1;
	boolean force = false;

	public DepthConverter(String aTdeDir,String aWorkDir,DepthModel aModel,Progress aProgress) {
		tdeDir = aTdeDir;
		workDir = aWorkDir;
		model = aModel;
		progress = aProgress;
	}

	/**
	 * Media that can be converted: still image or video files (not colors, shapes, SVG...)
	 */
	public static boolean isConvertible(Media aM) {
		return aM != null && (aM.getClass() == StereoImage.class || aM.getClass() == StereoMovie.class)
				&& ((StereoImage)aM).getPathL() != null;
	}

	/**
	 * The media is an image (or video) with its depth map, for the Depthmap processor (2D + depth map):
	 * not a single 2D file, and its right view is gray while its left one is not
	 * (a black and white stereo pair counts as an image with its depth map).
	 */
	public static boolean hasDepthmap(StereoImage aSI) {
		String aPL = aSI.getPathL();
		String aPR = aSI.getPathR();
		if(aSI.origStereo == 0 && aPL != null && aPL.equals(aPR)) {
			return false;
		}
		if(aPR != null && aPR.contains(ComputedDepthmap.SUFFIX)) {
			return true;
		}
		BufferedImage aL;
		BufferedImage aR;
		synchronized (aSI) {
			aL = aSI.loadedLeft;
			aR = aSI.loadedRight;
		}
		if(aL == null || aR == null) {
			aL = aSI.getWorkLeft(TDConfig.PROCESSING_MODE_WORK, aSI.getTimePosMS());
			aR = aSI.getWorkRight(TDConfig.PROCESSING_MODE_WORK, aSI.getTimePosMS());
		}
		if(aL == null || aR == null) {
			return true;//Unknown, don't ask
		}
		return isGray(aR) && !isGray(aL);
	}

	/**
	 * At least 97% of the pixels are gray (sampled)
	 */
	static boolean isGray(BufferedImage aBI) {
		int aW = aBI.getWidth();
		int aH = aBI.getHeight();
		int aCount = 0;
		int aGray = 0;
		for(int y = 0;y < 64;y++) {
			for(int x = 0;x < 64;x++) {
				int aP = aBI.getRGB((int)((x+0.5)*aW/64), (int)((y+0.5)*aH/64));
				int aRed = (aP >> 16) & 0xFF;
				int aGreen = (aP >> 8) & 0xFF;
				int aBlue = aP & 0xFF;
				aCount++;
				if(Math.max(Math.abs(aRed-aGreen), Math.max(Math.abs(aGreen-aBlue), Math.abs(aRed-aBlue))) <= 8) {
					aGray++;
				}
			}
		}
		return aGray >= 0.97*aCount;
	}

	boolean canceled() {
		return progress != null && progress.isCanceled();
	}

	void status(String aKey,long aDone,long aTotal) {
		if(estimator != null) {
			//May change during the conversion (GPU failure)
			provider = estimator.provider;
			cpuReason = estimator.cpuReason;
			gpuFree = estimator.gpuFree;
		}
		if(progress != null) {
			progress.status(aKey, aDone, aTotal);
		}
	}

	/**
	 * Download the ONNX Runtime jar and the model if needed, then load the model
	 * @return false if canceled
	 */
	boolean prepare() throws Exception {
		if(estimator != null) {
			return true;
		}
		if(!DepthEstimator.isOrtDownloaded(tdeDir)) {
			if(!DepthEstimator.downloadOrt(tdeDir, downloadProgress("DepthConvert.DownloadingRuntime"))) {
				return false;
			}
		}
		if(!model.isDownloaded(tdeDir)) {
			if(!Downloader.download(model.url, model.getFile(tdeDir), model.size, downloadProgress("DepthConvert.DownloadingModel"))) {
				return false;
			}
		}
		status("DepthConvert.LoadingModel", 0, 0);
		estimator = new DepthEstimator(tdeDir, model);
		return !canceled();
	}

	Downloader.Progress downloadProgress(String aKey) {
		return new Downloader.Progress() {
			@Override
			public void downloaded(long aDone, long aTotal) {
				status(aKey, aDone, aTotal);
			}
			@Override
			public boolean isCanceled() {
				return canceled();
			}
		};
	}

	/**
	 * Builds the depth map files of the media (aForce: even if they exist, e.g. with another model)
	 * @return {left, right} depth map files (see ComputedDepthmap.find()), null if canceled
	 */
	public String[] convert(StereoImage aSI,boolean aForce) throws Exception {
		return convert(aSI, aForce, null);
	}

	/**
	 * Builds the depth map files of the media (aForce: even if they exist, e.g. with another model: those of before
	 * removed). A video: only the frames of aNeeded, the media times {start, end} (ms) used by the clips (null: the whole
	 * video), not computed yet (all of them with aForce): a clip shorter than its video gets the depth of its part only,
	 * and a clip made longer later the part it lacks (see DepthRanges)
	 * @return {left, right} depth map files (see ComputedDepthmap.find()), null if canceled
	 */
	public String[] convert(StereoImage aSI,boolean aForce,java.util.List<double[]> aNeeded) throws Exception {
		try {
			String[] aSrcs = ComputedDepthmap.sources(aSI);
			boolean aVideo = aSI instanceof StereoMovie;
			String[] aOuts = new String[aSrcs.length];
			boolean aAllThere = true;
			for(int i = 0;i < aSrcs.length;i++) {
				aOuts[i] = ComputedDepthmap.depthPath(aSrcs[i], ComputedDepthmap.writeDir(workDir, aSrcs[i]), aVideo);
				aAllThere &= new File(aOuts[i]).isFile();
			}
			String[] aResult = {aOuts[0], aOuts[aOuts.length-1]};
			if(!aVideo) {
				if(aAllThere && !aForce) {
					return aResult;
				}
				force = aForce;
				boolean aDone = convertImage(aSI, aOuts);
				//Medias of the previous files are out of date
				ComputedDepthmap.forget(workDir, aResult);
				return aDone ? aResult : null;
			}
			force = aForce;
			if(aForce) {
				//Computed again: the depth of before (another model?) is not mixed with the new one
				for(String aO : aOuts) {
					deleteAll(aO);
				}
			}
			boolean aDone = convertVideo((StereoMovie)aSI, aSrcs, aOuts, aNeeded);
			//Medias and work copies of the previous files are out of date (the partial ones too)
			ComputedDepthmap.forget(workDir, aResult);
			ComputedDepthmap.forget(workDir, new String[] {ComputedDepthmap.partialPath(aResult[0]), ComputedDepthmap.partialPath(aResult[1])});
			if(!aDone) {
				return null;
			}
			String[] aFiles = new String[2];
			for(int i = 0;i < 2;i++) {
				String aO = aResult[i];
				aFiles[i] = new File(aO).isFile() ? aO : ComputedDepthmap.partialPath(aO);
				if(!new File(aFiles[i]).isFile()) {
					return null;
				}
			}
			return aFiles;
		}
		finally {
			if(estimator != null) {
				estimator.close();
				estimator = null;
			}
		}
	}

	static BufferedImage toRgb(BufferedImage aBI) {
		BufferedImage aOut = new BufferedImage(aBI.getWidth(), aBI.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D aG = aOut.createGraphics();
		aG.drawImage(aBI, 0, 0, null);
		aG.dispose();
		return aOut;
	}

	BufferedImage depthImage(BufferedImage aBI) throws Exception {
		Object[] aRes = estimator.estimate(aBI);
		float[] aDepth = (float[])aRes[0];
		float[] aRange = DepthEstimator.range(aDepth);
		return DepthEstimator.toImage(aDepth, (Integer)aRes[1], (Integer)aRes[2], aRange[0], aRange[1], aBI.getWidth(), aBI.getHeight());
	}

	/**
	 * PNG written beside then renamed: never a partial file under the final name
	 */
	static void writePng(BufferedImage aBI,String aPath) throws Exception {
		File aTmp = new File(StringUtils.path2processing(aPath));
		ImageIO.write(aBI, "png", aTmp);
		Files.move(aTmp.toPath(), new File(aPath).toPath(), StandardCopyOption.REPLACE_EXISTING);
	}

	boolean convertImage(StereoImage aSI,String[] aOuts) throws Exception {
		//Views as loaded (split side by side, MPO), before rotation: the depth maps follow the rotation of the media
		BufferedImage aL;
		BufferedImage aR;
		synchronized (aSI) {
			aL = toRgb(aSI.loadedLeft);
			aR = aSI.loadedRight == null ? aL : toRgb(aSI.loadedRight);
		}
		if(!prepare()) {
			return false;
		}
		if(aOuts.length == 2) {
			//Two files: one map each
			status("DepthConvert.Computing", 0, 2);
			BufferedImage aDL = depthImage(aL);
			writePng(aDL, aOuts[0]);
			if(canceled()) {
				return false;
			}
			status("DepthConvert.Computing", 1, 2);
			BufferedImage aDR = depthImage(aR);
			writePng(aDR, aOuts[1]);
			showFrame(aDL, aDR, -1);
			return !canceled();
		}
		boolean aAna = com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(aSI.anaglyph);
		if(aSI.origStereo == 0 && !aAna) {
			//A single 2D image
			status("DepthConvert.Computing", 0, 1);
			BufferedImage aD = depthImage(aL);
			writePng(aD, aOuts[0]);
			showFrame(aD, aD, -1);
			return !canceled();
		}
		//Side by side (or MPO): both maps in the layout of the source, X (1) = right|left, P (2) = left|right;
		//an anaglyph: one map per view (each in gray from its own color layers), left|right
		BufferedImage aDL, aDR;
		status("DepthConvert.Computing", 0, 2);
		if(aAna) {
			BufferedImage[] aDs = depthPair(gray(aL), gray(aR), null);
			aDL = aDs[0];
			aDR = aDs[1];
		}
		else {
			aDL = depthImage(aL);
			if(canceled()) {
				return false;
			}
			status("DepthConvert.Computing", 1, 2);
			aDR = depthImage(aR);
		}
		int aW = aDL.getWidth();
		BufferedImage aSbs = new BufferedImage(2*aW, aDL.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D aG = aSbs.createGraphics();
		aG.drawImage(aSI.origStereo == 1 ? aDR : aDL, 0, 0, null);
		aG.drawImage(aSI.origStereo == 1 ? aDL : aDR, aW, 0, aW, aDL.getHeight(), null);
		aG.dispose();
		writePng(aSbs, aOuts[0]);
		showFrame(aDL, aDR, -1);
		return !canceled();
	}

	/**
	 * A view of an anaglyph in gray: the mean of its color layers that hold something (the others are 0), the same
	 * value on R, G, B (the depth model was trained on images of all the layers, a red-only view is far from them)
	 */
	static BufferedImage gray(BufferedImage aView) {
		int aW = aView.getWidth(), aH = aView.getHeight();
		int[] aPix = aView.getRGB(0, 0, aW, aH, null, 0, aW);
		long[] aSum = new long[3];
		for(int p : aPix) {
			aSum[0] += (p>>16) & 0xFF;
			aSum[1] += (p>>8) & 0xFF;
			aSum[2] += p & 0xFF;
		}
		boolean[] aIn = new boolean[3];
		int aN = 0;
		for(int c = 0;c < 3;c++) {
			aIn[c] = aSum[c] > 4L*aPix.length/255+aPix.length/100;
			if(aIn[c]) {
				aN++;
			}
		}
		if(aN == 0) {
			aIn[0] = aIn[1] = aIn[2] = true;
			aN = 3;
		}
		BufferedImage aOut = new BufferedImage(aW, aH, BufferedImage.TYPE_INT_RGB);
		int[] aG = new int[aPix.length];
		for(int i = 0;i < aPix.length;i++) {
			int p = aPix[i];
			int v = ((aIn[0] ? (p>>16) & 0xFF : 0)+(aIn[1] ? (p>>8) & 0xFF : 0)+(aIn[2] ? p & 0xFF : 0))/aN;
			aG[i] = (v<<16)|(v<<8)|v;
		}
		aOut.setRGB(0, 0, aW, aH, aG, 0, aW);
		return aOut;
	}

	/**
	 * Depth range smoothed along the frames of a video (no flicker of the levels)
	 */
	static class Levels {
		float low = Float.NaN;
		float high = Float.NaN;

		void add(float[] aRange) {
			if(Float.isNaN(low)) {
				low = aRange[0];
				high = aRange[1];
			}
			else {
				low = 0.9f*low+0.1f*aRange[0];
				high = 0.9f*high+0.1f*aRange[1];
			}
		}
	}

	/**
	 * Frame rate of a source video: known by its reader, else read from its first image
	 */
	static double fpsOf(String aPath) {
		double aFps = com.cubaix.TDenlive.ffmpeg.VideoReader.knownFps(aPath);
		if(aFps > 0) {
			return aFps;
		}
		FfmpegDecoder aDec = new FfmpegDecoder(aPath, 0, 1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS);
		try {
			aDec.getImg();
			aFps = aDec.getFps();
		}
		finally {
			aDec.stop();
		}
		if(aFps <= 0) {
			System.err.println("Unknown frame rate, 25 used: "+aPath);
			aFps = 25;
		}
		return aFps;
	}

	/**
	 * Frames of the source needed for the media times aNeeded ({start, end} ms, null: all), merged, in order
	 */
	static java.util.List<long[]> neededFrames(java.util.List<double[]> aNeeded,double aFps,double aDurMS) {
		java.util.ArrayList<long[]> aRs = new java.util.ArrayList<long[]>();
		if(aNeeded == null) {
			aRs.add(new long[] {0, Long.MAX_VALUE});
			return aRs;
		}
		for(double[] aN : aNeeded) {
			long aS = DepthRanges.startFrame(aN[0], aFps);
			long aE = DepthRanges.endFrame(aN[1], aFps, aDurMS);
			if(aE > aS) {
				aRs.add(new long[] {aS, aE});
			}
		}
		aRs.sort((a, b) -> Long.compare(a[0], b[0]));
		java.util.ArrayList<long[]> aMerged = new java.util.ArrayList<long[]>();
		for(long[] aR : aRs) {
			long[] aLast = aMerged.isEmpty() ? null : aMerged.get(aMerged.size()-1);
			if(aLast != null && aR[0] <= aLast[1]) {
				aLast[1] = Math.max(aLast[1], aR[1]);
			}
			else {
				aMerged.add(new long[] {aR[0], aR[1]});
			}
		}
		return aMerged;
	}

	boolean convertVideo(StereoMovie aSM,String[] aSrcs,String[] aOuts,java.util.List<double[]> aNeeded) throws Exception {
		//Side by side: the two halves of each frame, in the same place in the map
		boolean aSplit = aSM.origStereo != 0;
		boolean aCrossed = aSrcs.length == 1 && aSM.origStereo == 1;
		String aAna = com.cubaix.TDenlive.utils.Anaglyph.isAnaglyph(aSM.anaglyph) ? aSM.anaglyph : null;
		double aDurMS = aSM.getDurationMS();
		DepthRanges[] aRs = new DepthRanges[aSrcs.length];
		java.util.List<java.util.List<long[]>> aTodo = new java.util.ArrayList<java.util.List<long[]>>();
		long aTotal = 0;
		for(int i = 0;i < aSrcs.length;i++) {
			java.util.ArrayList<long[]> aMissing = new java.util.ArrayList<long[]>();
			aTodo.add(aMissing);
			if(new File(aOuts[i]).isFile()) {
				//The whole depth video (a file of two already done before an interruption)
				continue;
			}
			DepthRanges aR = ComputedDepthmap.rangesOf(aOuts[i]);
			if(aR != null && !model.id.equals(aR.model)) {
				//Another model: its depth is not that of the new one, computed again
				System.out.println("Depth map of another model ("+aR.model+") computed again with "+model.id+": "+aOuts[i]);
				deleteAll(aOuts[i]);
				aR = null;
			}
			if(aR == null) {
				aR = new DepthRanges(model.id, fpsOf(aSrcs[i]));
			}
			aRs[i] = aR;
			long aEstimate = (long)Math.ceil(aDurMS*aR.fps/1000);
			for(long[] aN : neededFrames(aNeeded, aR.fps, aDurMS)) {
				aMissing.addAll(aR.missing(aN[0], aN[1]));
			}
			for(long[] aM : aMissing) {
				aTotal += Math.max(1, aR.endOf(aM[1], aEstimate)-aM[0]);
			}
		}
		if(aTotal == 0) {
			//All there
			return true;
		}
		if(!prepare()) {
			return false;
		}
		long[] aProgress = {0, aTotal};
		for(int i = 0;i < aSrcs.length;i++) {
			if(aTodo.get(i).isEmpty()) {
				continue;
			}
			if(!rangesPass(aSrcs[i], aOuts[i], aRs[i], aTodo.get(i), aSplit, aCrossed, aAna, aProgress)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The depth maps of the two views of a pair with the same levels (the range of both, smoothed along the frames
	 * when aLevels is shared), so that both eyes have the same depth scale
	 */
	BufferedImage[] depthPair(BufferedImage aL,BufferedImage aR,Levels aLevels) throws Exception {
		Object[] aEL = estimator.estimate(aL);
		Object[] aER = estimator.estimate(aR);
		float[] aRL = DepthEstimator.range((float[])aEL[0]);
		float[] aRR = DepthEstimator.range((float[])aER[0]);
		float[] aRange = {Math.min(aRL[0], aRR[0]), Math.max(aRL[1], aRR[1])};
		float aLow, aHigh;
		if(aLevels != null) {
			aLevels.add(aRange);
			aLow = aLevels.low;
			aHigh = aLevels.high;
		}
		else {
			aLow = aRange[0];
			aHigh = aRange[1];
		}
		return new BufferedImage[] {
				DepthEstimator.toImage((float[])aEL[0], (Integer)aEL[1], (Integer)aEL[2], aLow, aHigh, aL.getWidth(), aL.getHeight()),
				DepthEstimator.toImage((float[])aER[0], (Integer)aER[1], (Integer)aER[2], aLow, aHigh, aR.getWidth(), aR.getHeight())};
	}

	BufferedImage depthOf(BufferedImage aView,Levels aLevels) throws Exception {
		Object[] aRes = estimator.estimate(aView);
		float[] aDepth = (float[])aRes[0];
		aLevels.add(DepthEstimator.range(aDepth));
		return DepthEstimator.toImage(aDepth, (Integer)aRes[1], (Integer)aRes[2], aLevels.low, aLevels.high, aView.getWidth(), aView.getHeight());
	}

	void showFrame(BufferedImage aL,BufferedImage aR,double aMediaMS) {
		if(progress != null) {
			try {
				progress.frame(aL, aR, aMediaMS);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}

	/**
	 * Computation interrupted by a version before the computation on ranges (2.0.144): aOut + PARTS (properties: model,
	 * fps, frames done, segments, levels), segments aOut.part<k>.mp4 (frames 0.. in order). Read once into the partial
	 * depth video and its description (migrateLegacy()), then removed.
	 */
	public static final String PARTS = ".parts";

	static String segment(String aOut,int k) {
		return aOut+".part"+k+".mp4";
	}

	static java.util.Properties readParts(String aOut) {
		File aF = new File(aOut+PARTS);
		if(!aF.isFile()) {
			return null;
		}
		java.util.Properties aP = new java.util.Properties();
		try(java.io.InputStream aIn = new java.io.FileInputStream(aF)) {
			aP.load(aIn);
			return aP;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	static void deleteParts(String aOut) {
		java.util.Properties aP = readParts(aOut);
		int aSegs = aP == null ? 0 : Integer.parseInt(aP.getProperty("segments", "0"));
		for(int k = 1;k <= Math.max(aSegs, 50);k++) {
			File aS = new File(segment(aOut, k));
			if(!aS.delete() && k > aSegs) {
				break;
			}
		}
		new File(aOut+PARTS).delete();
	}

	/**
	 * An interrupted computation of a version before the ranges: its frames 0..F as the first piece of the partial depth
	 * video (made from its segments when missing), its levels kept; its own files removed
	 */
	static synchronized void migrateLegacy(String aOut) {
		java.util.Properties aP = readParts(aOut);
		if(aP == null) {
			return;
		}
		try {
			int aSegs = Integer.parseInt(aP.getProperty("segments", "0"));
			long aFrames = Long.parseLong(aP.getProperty("frames", "0"));
			double aFps = Double.parseDouble(aP.getProperty("fps", "-1"));
			String aPartial = ComputedDepthmap.partialPath(aOut);
			if(aSegs > 0 && aFrames > 0 && aFps > 0 && !new File(aOut).isFile()) {
				if(!new File(aPartial).isFile() && new File(segment(aOut, aSegs)).isFile()) {
					java.util.ArrayList<String> aFiles = new java.util.ArrayList<String>();
					for(int k = 1;k <= aSegs;k++) {
						aFiles.add(segment(aOut, k));
					}
					concat(aFiles, aPartial);
				}
				if(new File(aPartial).isFile()) {
					DepthRanges aR = new DepthRanges(aP.getProperty("model", ""), aFps);
					aR.pieces.add(new long[] {0, aFrames, 0});
					aR.levels.add(new float[] {
							Float.parseFloat(aP.getProperty("low0", "NaN")), Float.parseFloat(aP.getProperty("high0", "NaN")),
							Float.parseFloat(aP.getProperty("low1", "NaN")), Float.parseFloat(aP.getProperty("high1", "NaN"))});
					aR.fileFrames = aFrames;
					aR.write(aPartial);
					System.out.println("Depth map interrupted by an older version: frames 0-"+aFrames+" kept: "+aPartial);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		deleteParts(aOut);
	}

	/**
	 * All the depth files of the source of aOut: whole, partial and its description, runs, older interrupted computation
	 */
	public static void deleteAll(String aOut) {
		deleteParts(aOut);
		String aPartial = ComputedDepthmap.partialPath(aOut);
		for(String aF : new String[] {aOut, aPartial, DepthRanges.txtPath(aPartial)}) {
			File aFile = new File(aF);
			if(aFile.exists() && !aFile.delete()) {
				System.err.println("Depth map not removed (in use?): "+aF);
			}
		}
		for(int k = 1;k <= 64;k++) {
			if(!new File(run(aOut, k)).delete() && k > 8) {
				break;
			}
		}
	}

	/** The frames of a range computed by this run, before they are appended to the partial depth video */
	static String run(String aOut,int k) {
		return aOut+".run"+k+".mp4";
	}

	/**
	 * The videos aFiles one after the other into aDest (ffmpeg concat, no new encoding: same encoder, same size and rate)
	 */
	static boolean concat(java.util.List<String> aFiles,String aDest) throws Exception {
		String aTmp = StringUtils.path2processing(aDest);
		if(aFiles.size() == 1) {
			Files.copy(new File(aFiles.get(0)).toPath(), new File(aTmp).toPath(), StandardCopyOption.REPLACE_EXISTING);
			Files.move(new File(aTmp).toPath(), new File(aDest).toPath(), StandardCopyOption.REPLACE_EXISTING);
			return true;
		}
		File aList = new File(aDest+".list.txt");
		StringBuilder aSB = new StringBuilder();
		for(String aF : aFiles) {
			aSB.append("file '").append(new File(aF).getAbsolutePath().replace("'", "'\\''")).append("'\n");
		}
		Files.writeString(aList.toPath(), aSB.toString());
		java.util.ArrayList<String> aCmd = new java.util.ArrayList<String>();
		aCmd.add(com.cubaix.TDenlive.ffmpeg.Ffmpeg.ffmpegPath());
		aCmd.add("-hide_banner");
		aCmd.add("-loglevel"); aCmd.add("error");
		aCmd.add("-f"); aCmd.add("concat");
		aCmd.add("-safe"); aCmd.add("0");
		aCmd.add("-i"); aCmd.add(aList.getPath());
		aCmd.add("-c"); aCmd.add("copy");
		aCmd.add("-y");
		aCmd.add(aTmp);
		System.out.println("cmd: "+String.join(" ", aCmd));
		Process aP = new ProcessBuilder(aCmd).redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.INHERIT).start();
		int aRC = aP.waitFor();
		aList.delete();
		if(aRC != 0 || !new File(aTmp).isFile()) {
			System.err.println("ffmpeg concat exit "+aRC+": "+aDest);
			new File(aTmp).delete();
			return false;
		}
		Files.move(new File(aTmp).toPath(), new File(aDest).toPath(), StandardCopyOption.REPLACE_EXISTING);
		return true;
	}

	/**
	 * The frames aMissing ({start, end} of the source, end Long.MAX_VALUE: to its end) of the source aPath, one run each
	 * (decoded from its first frame), appended to its partial depth video (interrupted too: the frames done are kept),
	 * described with its pieces by aR. A range next to the end of a piece continues its depth levels. Once the pieces are
	 * the whole source in order: the whole depth video aOut.
	 * aProgress: {frames done, frames to do} of the whole computation
	 */
	boolean rangesPass(String aPath,String aOut,DepthRanges aR,java.util.List<long[]> aMissing,boolean aSplit,boolean aCrossed,
			String aAnaglyph,long[] aProgress) throws Exception {
		String aPartial = ComputedDepthmap.partialPath(aOut);
		if(!new File(aPartial).isFile()) {
			//Its pieces are in the file: none without it
			aR.pieces.clear();
			aR.levels.clear();
			aR.fileFrames = 0;
		}
		java.util.ArrayList<String> aRuns = new java.util.ArrayList<String>();
		long aFileFrames = aR.fileFrames;
		boolean aOk = true;
		try {
			for(long[] aM : aMissing) {
				if(canceled()) {
					break;
				}
				long aStart = aM[0];
				long aEnd = aR.total >= 0 ? Math.min(aM[1], aR.total) : aM[1];
				if(aStart >= aEnd) {
					continue;
				}
				Levels[] aLevels = {new Levels(), new Levels()};
				float[] aBefore = aR.levelsBefore(aStart);
				if(aBefore != null) {
					//Next to a piece: its levels continued (no jump of the depth scale)
					aLevels[0].low = aBefore[0];
					aLevels[0].high = aBefore[1];
					aLevels[1].low = aBefore[2];
					aLevels[1].high = aBefore[3];
				}
				int aPad = DepthRanges.pad(aStart, aFileFrames, aR.fps);
				String aRun = run(aOut, aRuns.size()+1);
				System.out.println("Depth map: frames "+aStart+"-"+(aEnd == Long.MAX_VALUE ? "end" : ""+aEnd)+" of "+aPath);
				long[] aDone = framesPass(aPath, aRun, aStart, aEnd, aPad, aR.fps, aLevels, aSplit, aCrossed, aAnaglyph, aProgress);
				if(aDone[0] > 0) {
					aRuns.add(aRun);
					aR.pieces.add(new long[] {aStart, aDone[0], aFileFrames+aPad});
					aR.levels.add(new float[] {aLevels[0].low, aLevels[0].high, aLevels[1].low, aLevels[1].high});
					aFileFrames += aPad+aDone[0];
				}
				else {
					new File(aRun).delete();
				}
				if(aDone[1] == 1) {
					//The end of the source reached: its frames known
					aR.total = aStart+Math.max(0, aDone[0]);
				}
				if(aDone[0] < 0) {
					aOk = false;
					break;
				}
			}
		}
		finally {
			if(!aRuns.isEmpty()) {
				if(!canceled()) {
					//Joined (no counter: elapsed time shown)
					status("DepthConvert.Finishing", 0, 0);
				}
				try {
					//Its readers of before closed (the original is read in RENDER and while its work copy is made): on
					//Windows an open file cannot be replaced; still held (a copy being made), tried again for 10 s
					com.cubaix.TDenlive.ffmpeg.VideoReader.closeReadersOf(aPartial);
					boolean aJoined = false;
					for(int aTry = 0;aTry < 10 && !aJoined;aTry++) {
						if(aTry > 0) {
							Thread.sleep(1000);
						}
						try {
							aJoined = join(aPartial, aRuns);
						}
						catch(Throwable t) {
							System.err.println("Depth map not joined yet (attempt "+(aTry+1)+"): "+t);
						}
					}
					if(aJoined) {
						aR.fileFrames = aFileFrames;
						aR.write(aPartial);
						if(canceled()) {
							//Interrupted: the frames done are kept, shown and used
							partDone = 1;
						}
					}
					else {
						aOk = false;
					}
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
					aOk = false;
				}
				for(String aRun : aRuns) {
					new File(aRun).delete();
				}
			}
		}
		if(aOk && aR.isWhole()) {
			//The whole source in order: the whole depth video
			try {
				Files.move(new File(aPartial).toPath(), new File(aOut).toPath(), StandardCopyOption.REPLACE_EXISTING);
				new File(DepthRanges.txtPath(aPartial)).delete();
				System.out.println("Depth map complete: "+aOut);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return aOk && !canceled();
	}

	/** The runs appended to the partial depth video aPartial (made from them when missing) */
	static boolean join(String aPartial,java.util.List<String> aRuns) throws Exception {
		java.util.ArrayList<String> aFiles = new java.util.ArrayList<String>();
		boolean aHad = new File(aPartial).isFile();
		if(aHad) {
			aFiles.add(aPartial);
		}
		aFiles.addAll(aRuns);
		if(!aHad && aRuns.size() == 1) {
			Files.move(new File(aRuns.get(0)).toPath(), new File(aPartial).toPath(), StandardCopyOption.REPLACE_EXISTING);
			return true;
		}
		return concat(aFiles, aPartial);
	}

	/**
	 * The depth of the frames [aStart, aEnd) of the source aPath (aEnd Long.MAX_VALUE: to its end) into aRun, after aPad
	 * copies of its first frame (DepthRanges.pad())
	 * @return {frames done, 1 if the end of the source was reached}; frames -1 if the encoding failed
	 */
	long[] framesPass(String aPath,String aRun,long aStart,long aEnd,int aPad,double aFps,Levels[] aLevels,boolean aSplit,
			boolean aCrossed,String aAnaglyph,long[] aProgress) throws Exception {
		//Seek on the frame grid of the source: its frame aStart first
		FfmpegDecoder aDec = aStart > 0
				? new FfmpegDecoder(aPath, Math.round(aStart*1000.0/aFps), -1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS, aFps)
				: new FfmpegDecoder(aPath, 0, -1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS);
		FfmpegRawEncoder aEnc = null;
		long aFrame = aStart;
		boolean aEof = false;
		boolean aOk = true;
		try {
			while(!canceled() && aFrame < aEnd) {
				BufferedImage aBI = aDec.getImg();
				if(aBI == null) {
					aEof = true;
					break;
				}
				status("DepthConvert.Computing", aProgress[0], aProgress[1]);
				BufferedImage aDepth;
				double aMediaMS = aFrame*1000.0/aFps;
				if(aAnaglyph != null) {
					//An anaglyph: its views from its color layers, each in gray, their maps left|right
					BufferedImage[] aDs = depthPair(gray(com.cubaix.TDenlive.utils.Anaglyph.view(toRgb(aBI), aAnaglyph, true)),
							gray(com.cubaix.TDenlive.utils.Anaglyph.view(toRgb(aBI), aAnaglyph, false)), aLevels[0]);
					BufferedImage aD0 = aDs[0], aD1 = aDs[1];
					int aW = aD0.getWidth(), aH = aD0.getHeight();
					aDepth = new BufferedImage(2*aW, aH, BufferedImage.TYPE_INT_RGB);
					Graphics2D aG = aDepth.createGraphics();
					aG.drawImage(aD0, 0, 0, null);
					aG.drawImage(aD1, aW, 0, null);
					aG.dispose();
					showFrame(aD0, aD1, aMediaMS);
				}
				else if(aSplit) {
					int aW = aBI.getWidth()/2;
					int aH = aBI.getHeight();
					aDepth = new BufferedImage(2*aW, aH, BufferedImage.TYPE_INT_RGB);
					Graphics2D aG = aDepth.createGraphics();
					BufferedImage aD0 = depthOf(aBI.getSubimage(0, 0, aW, aH), aLevels[0]);
					BufferedImage aD1 = depthOf(aBI.getSubimage(aW, 0, aW, aH), aLevels[1]);
					aG.drawImage(aD0, 0, 0, null);
					aG.drawImage(aD1, aW, 0, null);
					aG.dispose();
					//Crossed: the left half is the right view
					showFrame(aCrossed ? aD1 : aD0, aCrossed ? aD0 : aD1, aMediaMS);
				}
				else {
					aDepth = depthOf(aBI, aLevels[0]);
					showFrame(aDepth, aDepth, aMediaMS);
				}
				if(aEnc == null) {
					aEnc = new FfmpegRawEncoder(aRun, aDepth.getWidth(), aDepth.getHeight(), aFps);
					//Its first frame repeated: the shift between the source and the file nearly a step of the work copies
					for(int p = 0;p < aPad;p++) {
						aEnc.addImg(aDepth);
					}
				}
				aEnc.addImg(aDepth);
				aFrame++;
				aProgress[0]++;
			}
		}
		finally {
			aDec.stop();
			//Interrupted too: the frames done are kept
			if(aEnc != null && !aEnc.finish(true)) {
				aOk = false;
			}
		}
		if(!aOk) {
			return new long[] {-1, 0};
		}
		return new long[] {aEnc == null ? 0 : aFrame-aStart, aEof ? 1 : 0};
	}
}
