package com.cubaix.TDenlive.utils;

import java.io.File;
import java.text.NumberFormat;

public class StringUtils {
	
	public static String path2processing(String aPath) {
		try {
			return new File(aPath).getParentFile().getPath()+File.separatorChar
					+"processing_"+new File(aPath).getName();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return null;
	}
	/**
	 * Copy of a video used for the work preview (VideoReader: at the work resolution of the monitor, 15 fps),
	 * in the work folder of the project (TDenlive.getWorkCacheDir()): <video>_<key>_3De_WorkCopyHQ.mp4, the key
	 * telling apart the videos of the same name in different folders.
	 * The copies of 1.11.6 and before (_3De_WorkCopy.mp4, 576 lines at 300 kbit/s, next to the video before
	 * 1.0.16) are no longer used: see oldWorkingCopy().
	 */
	public static String path2workingcopy(String aPath,String aWorkCacheDir) {
		File aIn = new File(aPath);
		String aBase = aIn.getName().replaceAll("[.][^.]*$", "");
		if(aWorkCacheDir == null) {
			return new File(aIn.getParentFile(), aBase+(com.cubaix.TDenlive.ffmpeg.Ffmpeg.isAnaglyph(aPath) ? "_a" : "")+"_3De_WorkCopyHQ.mp4").getPath();
		}
		//An anaglyph: its own copy (layers kept apart, RGB: see Ffmpeg.sdrFilter()), made again from the older ones; an
		//HDR video: converted by the default sigmoid of HdrCompression ("s", the copies of the Mobius curve made again)
		String aKey = Integer.toHexString(aIn.getAbsolutePath().hashCode())+(com.cubaix.TDenlive.ffmpeg.Ffmpeg.isAnaglyph(aPath) ? "a" : "")
				+(com.cubaix.TDenlive.ffmpeg.Ffmpeg.hdrTransfer(aPath) != null ? "s" : "")
				//"t": frames at the times of the original (fps filter, FfmpegTranscoder), the older copies (-r, frames 80 to
				//110 ms early) made again
				+"t"
				//"k": a key image per second (FfmpegTranscoder: -g 15 / x265 keyint 15), the older copies (one every 250
				//images: 1 to 5 s per seek on an i5-6200U) made again
				+"k";
		return new File(aWorkCacheDir, aBase.replaceAll("[^A-Za-z0-9._-]", "_")+"_"+aKey+"_3De_WorkCopyHQ.mp4").getPath();
	}

	/**
	 * Texture copy of a video in the work folder: the same as path2workingcopy() at the VHS height, read by the 3D
	 * models that have the video as texture outside the RENDER mode (VideoReader texture mode)
	 */
	public static String path2texturecopy(String aPath,String aWorkCacheDir) {
		return path2workingcopy(aPath, aWorkCacheDir).replaceAll("_3De_WorkCopyHQ[.]mp4$", "_3De_WorkCopyTex.mp4");
	}

	/**
	 * HDR work copy of an HDR video in the work folder: the same as path2workingcopy() keeping the HDR signal of the
	 * original (HLG / PQ, BT.2020, 10 bits RGB), read instead of the original by the HDR modes outside RENDER
	 * (VideoReader.wantsHdr(): a clip with an HDR compression)
	 */
	public static String path2hdrcopy(String aPath,String aWorkCacheDir) {
		return path2workingcopy(aPath, aWorkCacheDir).replaceAll("_3De_WorkCopyHQ[.]mp4$", "_3De_WorkCopyHDR.mp4");
	}

	//Suffix of the work / HDR copies whose height goes in the name (the texture copy is always at the VHS height)
	static final java.util.regex.Pattern SIZED_SUFFIX = java.util.regex.Pattern.compile("_3De_WorkCopy(HQ|HDR)[.]mp4$");
	//"_<height>p", then the images per second when they are not the 15 of the copies before 2.0.177 (fpsTag())
	static final java.util.regex.Pattern HEIGHT_PART = java.util.regex.Pattern.compile("_([0-9]+)p([0-9.]*)(_3De_WorkCopy(HQ|HDR)[.]mp4)$");

	/**
	 * The work / HDR copy aCopy (path2workingcopy(), path2hdrcopy()) at the height aH: "_<aH>p" before its suffix, one
	 * file per work resolution, kept from one change of the resolution to the next (the copy without height, made
	 * before 1.16.50, is renamed with its height by VideoReader.checkWorkCopy())
	 */
	public static String sizedCopy(String aCopy,int aH) {
		return sizedCopy(aCopy, aH, "");
	}

	/**
	 * The same at aFpsTag images per second ("_576p30"; "": the 15 images per second of the monitor by default, or the
	 * rate of a video slower than that, named as before: fpsTag()): one copy per rate too (the rate of the monitor,
	 * TDConfig.monitorFps)
	 */
	public static String sizedCopy(String aCopy,int aH,String aFpsTag) {
		java.util.regex.Matcher aM = SIZED_SUFFIX.matcher(aCopy);
		return aM.find() ? aCopy.substring(0, aM.start())+"_"+aH+"p"+aFpsTag+aCopy.substring(aM.start()) : aCopy;
	}

	/**
	 * The images per second aFps of a work copy as written in its name (up to 3 decimals: "30", "29.97"), "" when it is
	 * the rate of the copies by default (aDefaultFps: 15, or the rate of a video slower than that)
	 */
	public static String fpsTag(double aFps,double aDefaultFps) {
		if(Math.abs(aFps-aDefaultFps) < 0.0005) {
			return "";
		}
		String aS = String.format(java.util.Locale.ROOT, "%.3f", aFps);
		aS = aS.replaceFirst("0+$", "").replaceFirst("[.]$", "");
		return aS;
	}

	/** The images per second in the name of a sized copy (sizedCopy()), "" for the rate by default or no height */
	public static String copyFpsTag(String aCopy) {
		java.util.regex.Matcher aM = HEIGHT_PART.matcher(new File(aCopy).getName());
		return aM.find() ? aM.group(2) : "";
	}

	/** Height in the name of a sized copy (sizedCopy()), -1 for a copy without height */
	public static int copyHeight(String aCopy) {
		java.util.regex.Matcher aM = HEIGHT_PART.matcher(new File(aCopy).getName());
		return aM.find() ? Integer.parseInt(aM.group(1)) : -1;
	}

	/**
	 * Files of the copy aCopy (without height) in its folder, prefixed by aPrefix ("" or "processing_"): the copy
	 * without height and all its sized ones (sizedCopy()), those that exist
	 */
	public static java.util.List<File> copiesOf(String aCopy,String aPrefix) {
		java.util.ArrayList<File> aL = new java.util.ArrayList<File>();
		File aBase = new File(aCopy);
		File aDir = aBase.getAbsoluteFile().getParentFile();
		java.util.regex.Matcher aM = SIZED_SUFFIX.matcher(aBase.getName());
		if(aDir == null) {
			return aL;
		}
		if(!aM.find()) {
			File aF = new File(aDir, aPrefix+aBase.getName());
			if(aF.isFile()) {
				aL.add(aF);
			}
			return aL;
		}
		String aStem = aPrefix+aBase.getName().substring(0, aM.start());
		String aSuffix = aBase.getName().substring(aM.start());
		java.util.regex.Pattern aP = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(aStem)+"(_[0-9]+p[0-9.]*)?"+java.util.regex.Pattern.quote(aSuffix));
		File[] aFs = aDir.listFiles((d, n) -> aP.matcher(n).matches());
		if(aFs != null) {
			for(File aF : aFs) {
				if(aF.isFile()) {
					aL.add(aF);
				}
			}
		}
		return aL;
	}

	/** The same copy (sized or not, copyHeight()) for the copy without height aOtherCopy: same height */
	public static String sameSizeAs(File aSizedOrNot,String aOtherCopy) {
		int aH = copyHeight(aSizedOrNot.getPath());
		return aH < 0 ? aOtherCopy : sizedCopy(aOtherCopy, aH, copyFpsTag(aSizedOrNot.getPath()));
	}

	/**
	 * Work copy of the same video made by 1.11.6 and before in the work folder (deleted when a new one is made)
	 */
	public static String oldWorkingCopy(String aPath,String aWorkCacheDir) {
		return path2workingcopy(aPath, aWorkCacheDir).replaceAll("_3De_WorkCopyHQ[.]mp4$", "_3De_WorkCopy.mp4");
	}
	
	public static String time2Ffmpeg(long aTimeMS) {
		int aH = (int)(aTimeMS / 3600000);
		int aM = (int)((aTimeMS % 3600000) / 60000);
		int aS = (int)((aTimeMS % 60000) / 1000);
		int aCS = (int)(aTimeMS % 1000)/10;
		NumberFormat aNF = NumberFormat.getInstance();
		aNF.setMinimumIntegerDigits(2);
		return aNF.format(aH)+":"+aNF.format(aM)+":"+aNF.format(aS)+"."+aNF.format(aCS);
	}
	
	public static long ffmpeg2Time(String aClock) {
		if(!aClock.matches("[0-9][0-9]:[0-6][0-9]:[0-6][0-9][.][0-9][0-9]")) {
			return -1;
		}
		int aH = Integer.parseInt(aClock.substring(0, 2));
		int aM = Integer.parseInt(aClock.substring(3, 5));
		int aS = Integer.parseInt(aClock.substring(6, 8));
		int aCS = Integer.parseInt(aClock.substring(9, 11));
		if(aM >= 60 || aS >= 60) {
			return -1;
		}
		return aH*3600000
				+aM*60000
				+aS*1000
				+aCS*10;
	}

	public static String time2Clock(long aTimeMS) {
		int aH = (int)(aTimeMS / 3600000);
		int aM = (int)((aTimeMS % 3600000) / 60000);
		int aS = (int)((aTimeMS % 60000) / 1000);
		int aCS = (int)(aTimeMS % 1000)/10;
		NumberFormat aNF = NumberFormat.getInstance();
		aNF.setMinimumIntegerDigits(2);
		return aNF.format(aH)+":"+aNF.format(aM)+":"+aNF.format(aS)+":"+aNF.format(aCS);
	}
	
	public static long clock2Time(String aClock) {
		if(!aClock.matches("[0-9][0-9]:[0-6][0-9]:[0-6][0-9]:[0-9][0-9]")) {
			return -1;
		}
		int aH = Integer.parseInt(aClock.substring(0, 2));
		int aM = Integer.parseInt(aClock.substring(3, 5));
		int aS = Integer.parseInt(aClock.substring(6, 8));
		int aCS = Integer.parseInt(aClock.substring(9, 11));
		if(aM >= 60 || aS >= 60) {
			return -1;
		}
		return aH*3600000
				+aM*60000
				+aS*1000
				+aCS*10;
	}
}
