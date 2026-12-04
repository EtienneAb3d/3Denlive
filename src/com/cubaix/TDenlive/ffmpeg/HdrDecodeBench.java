package com.cubaix.TDenlive.ffmpeg;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;

/**
 * Speed of the HDR decoding of a work copy on this machine, measured once (the first time an HDR video is read in a
 * mode computed in HDR outside the rendering) and kept in 3De.conf (TDConfig.hdrDecodeFps; remove the tag to measure
 * again): a clip of BENCH_FRAMES images at the work size, coded as the HDR work copies (FfmpegTranscoder: libx265
 * RGB 10 bits HLG CRF 6, a key image per second, noise so that its rate is that of a real video), read as the monitor
 * reads them (FfmpegDecoder in linear light, PFM, Ffmpeg.readPfm()). Below MonitorGUI.PLAY_FPS images per second,
 * the HDR videos are read outside the rendering from their SDR work copy (VideoReader.hdrFromSdr()): the HDR copy is
 * kept wherever its decoding can follow the play, faithful to the original
 */
public class HdrDecodeBench {
	static final int BENCH_FRAMES = 45;
	static final double MIN_FPS = 15;//MonitorGUI.PLAY_FPS
	static boolean failed = false;

	/** True when the HDR decoding of the work copies is too slow here (measured first if not known yet) */
	public static boolean tooSlow(TDenlive aTDe) {
		if(aTDe == null || aTDe.config == null) {
			return false;
		}
		double aFps = aTDe.config.hdrDecodeFps;
		if(aFps < 0) {
			aFps = measure(aTDe);
		}
		return aFps >= 0 && aFps < MIN_FPS;
	}

	/** The measure (once: kept in the config), -1 on failure (the HDR copies, as before) */
	static synchronized double measure(TDenlive aTDe) {
		if(aTDe.config.hdrDecodeFps >= 0) {
			return aTDe.config.hdrDecodeFps;
		}
		if(failed) {
			return -1;
		}
		File aDir = null;
		try {
			aDir = java.nio.file.Files.createTempDirectory("3De_HdrBench").toFile();
			File aClip = new File(aDir, "bench.mp4");
			int aH = Math.max(144, aTDe.config.processingResValues[TDConfig.PROCESSING_MODE_WORK]) / 2 * 2;
			int aW = (int)Math.round(aH*16/9.0) / 2 * 2;
			long aStartMS = System.currentTimeMillis();
			ArrayList<String> aCmd = new ArrayList<String>();
			aCmd.add(Ffmpeg.ffmpegPath());
			aCmd.add("-nostdin"); aCmd.add("-hide_banner"); aCmd.add("-loglevel"); aCmd.add("error");
			aCmd.add("-f"); aCmd.add("lavfi");
			aCmd.add("-i"); aCmd.add("testsrc2=size="+aW+"x"+aH+":rate=15");
			aCmd.add("-frames:v"); aCmd.add(""+BENCH_FRAMES);
			aCmd.add("-vf"); aCmd.add("format=gbrp,noise=alls=16:allf=t+u,format=gbrp10le"
					+",setparams=color_primaries=bt2020:color_trc=arib-std-b67:colorspace=gbr");
			aCmd.add("-vcodec"); aCmd.add("libx265");
			aCmd.add("-preset"); aCmd.add("fast");
			aCmd.add("-crf"); aCmd.add("6");
			aCmd.add("-x265-params"); aCmd.add("log-level=error:keyint=15:min-keyint=15");
			aCmd.add("-pix_fmt"); aCmd.add("gbrp10le");
			aCmd.add("-y"); aCmd.add(aClip.getAbsolutePath());
			Process aP = new ProcessBuilder(aCmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
			if(aP.waitFor() != 0 || aClip.length() == 0) {
				throw new Exception("HDR test clip not made (libx265?)");
			}
			long aMadeMS = System.currentTimeMillis()-aStartMS;
			//Read forward from the start, as the play (the first image: the start of ffmpeg, counted as the seek)
			double aHdrFps = readFps(aClip.getAbsolutePath(), true);
			double aSdrFps = readFps(aClip.getAbsolutePath(), false);
			//A seek in the middle of a group of images, as each image of a slow play
			long aSeekStart = System.currentTimeMillis();
			FfmpegDecoder aD = new FfmpegDecoder(aClip.getAbsolutePath(), 2500, 1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS, 15, true);
			BufferedImage aBI = aD.getImg();
			aD.stop();
			long aSeekMS = System.currentTimeMillis()-aSeekStart;
			if(aHdrFps <= 0 || aBI == null) {
				throw new Exception("HDR test clip not read");
			}
			double aFps = Math.round(aHdrFps*10)/10.0;
			System.err.println("HDR decoding test ("+aW+"x"+aH+", clip made in "+aMadeMS+" ms): "+aFps+" images/s forward, seek "
					+aSeekMS+" ms (SDR: "+Math.round(aSdrFps*10)/10.0+" images/s) -> HDR videos read outside the rendering from their "
					+(aFps < MIN_FPS ? "SDR work copy" : "HDR work copy"));
			aTDe.config.hdrDecodeFps = aFps;
			aTDe.config.saveGeneral(aTDe.configPath);
			return aFps;
		}
		catch(Throwable t) {
			failed = true;
			System.err.println("HDR decoding test failed: the HDR work copies are used");
			t.printStackTrace(System.err);
			return -1;
		}
		finally {
			if(aDir != null) {
				File[] aFs = aDir.listFiles();
				if(aFs != null) {
					for(File aF : aFs) {
						aF.delete();
					}
				}
				aDir.delete();
			}
		}
	}

	/** Images per second read forward after the first one (aHdr: float images in linear light, else 8 bits tone mapped) */
	static double readFps(String aPath,boolean aHdr) {
		FfmpegDecoder aD = new FfmpegDecoder(aPath, 0, -1, FfmpegDecoder.FILESIZE, FfmpegDecoder.FILEFPS, 15, aHdr);
		try {
			if(aD.getImg() == null) {
				return -1;
			}
			long aStart = System.currentTimeMillis();
			int aN = 0;
			while(aD.getImg() != null) {
				aN++;
			}
			long aDur = Math.max(1, System.currentTimeMillis()-aStart);
			return aN < 5 ? -1 : 1000.0*aN/aDur;
		}
		finally {
			aD.stop();
		}
	}
}
