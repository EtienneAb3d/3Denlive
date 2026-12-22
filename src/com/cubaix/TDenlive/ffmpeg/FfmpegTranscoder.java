package com.cubaix.TDenlive.ffmpeg;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

import org.eclipse.swt.graphics.Path;

import com.cubaix.TDenlive.utils.StringUtils;

public class FfmpegTranscoder extends Ffmpeg {

	public FfmpegTranscoder() {
	}

	//Work copies being made: their transcoder and start time (progress shown over the monitor)
	public static int activeCount() {
		return ACTIVE.size();
	}

	static final java.util.concurrent.ConcurrentHashMap<FfmpegTranscoder,Long> ACTIVE = new java.util.concurrent.ConcurrentHashMap<FfmpegTranscoder,Long>();

	/**
	 * Progress of the work copies being made: {ms done, ms in all, ms since the start of the oldest}, null when
	 * the durations are not known yet (or none is being made)
	 */
	public static long[] workCopyProgress() {
		long aDone = 0, aTotal = 0, aStart = Long.MAX_VALUE;
		for(java.util.Map.Entry<FfmpegTranscoder,Long> aE : ACTIVE.entrySet()) {
			FfmpegTranscoder aT = aE.getKey();
			if(aT.duration <= 0) {
				return null;
			}
			aTotal += aT.duration;
			aDone += Math.max(0, Math.min(aT.duration, aT.progressMS));
			aStart = Math.min(aStart, aE.getValue());
		}
		if(aTotal <= 0) {
			return null;
		}
		return new long[] {aDone, aTotal, System.currentTimeMillis()-aStart};
	}

	public void createWorkCopy(String aPathIn,String aPathWork,int aWidth,int aHeight,double aFps) {
		createWorkCopy(aPathIn, aPathWork, aWidth, aHeight, aFps, null);
	}

	/** aDone (may be null) runs in the thread of the encoding once it is over, made or failed */
	public void createWorkCopy(String aPathIn,String aPathWork,int aWidth,int aHeight,double aFps,Runnable aDone) {
		createWorkCopy(aPathIn, aPathWork, aWidth, aHeight, aFps, false, aDone);
	}

	/**
	 * aHdr: the HDR work copy of an HDR video (StringUtils.path2hdrcopy()): its signal kept (HLG / PQ, BT.2020
	 * primaries), resized in linear light as the HDR decoding of the original (hdrLinearFilter() + zscale), back to its
	 * transfer, RGB 10 bits (the layers of an anaglyph apart), libx265 CRF 6: decoded in linear light, mean error 0.5 / 255
	 * on the values of the application against the original decoded at the same size (12 bits: no better, the
	 * compression dominates), decoded at 330 images per second in 720p (the 4K VP9 original: 70)
	 */
	public void createWorkCopy(String aPathIn,String aPathWork,int aWidth,int aHeight,double aFps,boolean aHdr,Runnable aDone) {
		createWorkCopies(aPathIn, new String[] {aPathWork}, new int[][] {{aWidth, aHeight}}, aFps, aHdr, aDone);
	}

	/**
	 * Work copies made at the same time: at most this number of ffmpeg processes making copies (each one encodes on
	 * several cores already, and decodes the original): a quarter of the cores, 1 to 4
	 */
	static final int PARALLEL = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()/4));
	static final java.util.concurrent.Semaphore SLOTS = new java.util.concurrent.Semaphore(PARALLEL, true);

	/**
	 * The work copies aPathWorks of one video at the sizes aSizes ({width, height} each: the resolutions of the
	 * monitor and of the full screen player), in one pass: ffmpeg decodes the original once and feeds one output per
	 * size, each with its own filters (the frames of the 15 fps grid, tone mapping, resizing) and encoder. Waits for
	 * a slot (SLOTS: PARALLEL videos at the same time); aDone as for createWorkCopy()
	 */
	public void createWorkCopies(String aPathIn,String[] aPathWorks,int[][] aSizes,double aFps,boolean aHdr,Runnable aDone) {
		Thread aTh = new Thread(new Runnable() {
			@Override
			public void run() {
				boolean aSlot = false;
				try {
					SLOTS.acquire();
					aSlot = true;
					String aPI = aPathIn;
					String ffmpegPath = getFfmpeg();
//					if(File.separatorChar == '/') {
//						ffmpegPath = ffmpegPath.replaceAll(" ", "\\");
//						aPI = aPI.replaceAll(" ", "\\");
//						aPW = aPW.replaceAll(" ", "\\");
//					}
//					else {
//						ffmpegPath = "\""+ffmpegPath+"\"";
//						aPI = "\""+aPI+"\"";
//						aPW = "\""+aPW+"\"";
//					}
//					String aCmd = ffmpegPath
//							+ " -i "+aPI
////							+ " -c:v copy"
//							+ " -s "+aWidth+"x"+aHeight
//							+ " -r "+aFps
//							+ " -an"//No audio
//							+ " -b:v 300k"//Low bitrate
//							//							+ " -threads auto"
//							+ " -vcodec libx264"
//							//							+ " -pix_fmt rgb24"
//							+ " "+StringUtils.path2processing(aPW);
					ArrayList<String> aCmdA = new ArrayList<String>();
					aCmdA.add(ffmpegPath);
					aCmdA.add("-i"); aCmdA.add(aPI);
					//One output per size, the options of each repeated before its file
					for(int o = 0;o < aPathWorks.length;o++) {
					String aPW = aPathWorks[o];
					int aWidth = aSizes[o][0], aHeight = aSizes[o][1];
					new File(aPW).getAbsoluteFile().getParentFile().mkdirs();
					//A key image per second (the rate of the copy: TDConfig.monitorFps)
					int aGop = (int)Math.max(1, Math.round(aFps));
					//Frames on the grid k / aFps, as the SDR copy (see below)
					String aFpsH = "setpts=PTS-if(gt(FRAME_RATE\\,0)\\,0.5/FRAME_RATE\\,0)/TB,fps="+aFps+":round=up:start_time=0";
					if(aHdr) {
						String aTrc = "PQ".equals(hdrTransfer(aPI)) ? "smpte2084" : "arib-std-b67";
						aCmdA.add("-vf"); aCmdA.add(aFpsH+",zscale=t=linear:npl=203,format=gbrpf32le"
								+",zscale=w="+aWidth+":h="+aHeight+":f=bilinear,format=gbrpf32le"
								+",zscale=t="+aTrc+":npl=203,format=gbrp10le"
								//Tags of the frames (the encoder takes them from the filters): read back as the original
								+",setparams=color_primaries=bt2020:color_trc="+aTrc+":colorspace=gbr");
						aCmdA.add("-an");
						aCmdA.add("-vcodec"); aCmdA.add("libx265");
						aCmdA.add("-preset"); aCmdA.add("fast");
						aCmdA.add("-crf"); aCmdA.add("6");
						aCmdA.add("-x265-params"); aCmdA.add("log-level=error:keyint="+aGop+":min-keyint="+aGop);//A key image per second at 15 fps: a seek decodes at most 15 images (250 by default: 1 to 3 s on an i5-6200U)
						aCmdA.add("-pix_fmt"); aCmdA.add("gbrp10le");
						aCmdA.add(StringUtils.path2processing(aPW));
					}
					else {
						//HDR video: the copy is tone mapped to SDR BT.709 (read as such afterwards)
						//Resized in its linear float part, before the table of the sigmoid (sdrFilter(path, w, h))
						String aSdr = sdrFilter(aPI, aWidth, aHeight);
						//Anaglyph: its layers are views, coded as RGB (libx264rgb: the 3 layers at the same quality; measured on
						//an HLG anaglyph, error of the red layer on fine details 1.1 / 255 against 8.0 in 4:2:0 and 2.9 in 4:4:4);
						//an HDR video too: sdrFilter() gives RGB values on the sRGB curve, kept as they are (no matrix)
						boolean aAna = isAnaglyph(aPI) || aSdr != null;
						//Frames of the copy: the frame of the original nearest to each time k / aFps, as the decoder of the
						//original gives it (FfmpegDecoder: nearest frame of its grid). The output option -r took frames 80 to
						//110 ms early (measured at 24 to 60 fps, mp4 / webm / mkv): another image at the same time when the
						//original is read instead (HDR compression, rendering), a zoom on a traveling. The frames moved back
						//by half a frame of the source, then fps rounding up = the last frame at or before k / aFps + half a frame
						String aFpsF = "setpts=PTS-if(gt(FRAME_RATE\\,0)\\,0.5/FRAME_RATE\\,0)/TB,fps="+aFps+":round=up:start_time=0";
						if(aSdr == null && !aAna) {
							aCmdA.add("-vf"); aCmdA.add(aFpsF);
						}
						else if(aSdr != null) {
							aSdr = aFpsF+","+aSdr;
						}
						if(aAna) {
							//Tagged SDR in the frames (the encoder takes them from the filters, not from -color_trc)
							aSdr = (aSdr == null ? aFpsF+",format=gbrp" : aSdr)+",setparams=color_primaries=bt709:color_trc=bt709:colorspace=gbr";
							aCmdA.add("-vf"); aCmdA.add(aSdr);
							//Read back as SDR as it is (not tone mapped again: the HDR tags of the source would be copied)
							aCmdA.add("-color_primaries"); aCmdA.add("bt709");
							aCmdA.add("-color_trc"); aCmdA.add("bt709");
							aCmdA.add("-colorspace"); aCmdA.add("rgb");
							aSdr = null;
						}
						if(aSdr != null) {
							aCmdA.add("-vf"); aCmdA.add(aSdr);
							aCmdA.add("-color_primaries"); aCmdA.add("bt709");
							aCmdA.add("-color_trc"); aCmdA.add("bt709");
							aCmdA.add("-colorspace"); aCmdA.add("bt709");
						}
						aCmdA.add("-s"); aCmdA.add(aWidth+"x"+aHeight);
						aCmdA.add("-an"); //No audio
						//Constant quality (a fixed 300 kbit/s gave blocks at the work resolution of the monitor)
						aCmdA.add("-vcodec"); aCmdA.add(aAna ? "libx264rgb" : "libx264");
						aCmdA.add("-crf"); aCmdA.add("18");
						aCmdA.add("-preset"); aCmdA.add("veryfast");
						//A key image per second at 15 fps: a seek decodes at most 15 images (250 by default: 5 s on an i5-6200U)
						aCmdA.add("-g"); aCmdA.add(""+aGop);
						aCmdA.add("-pix_fmt"); aCmdA.add(aAna ? "gbrp" : "yuv420p");
						aCmdA.add(StringUtils.path2processing(aPW));
					}
					}
					String[] aCmd = new String[aCmdA.size()];
					StringBuffer aCmdSB = new StringBuffer();
					for(int c = 0;c < aCmdA.size();c++) {
						aCmd[c] = aCmdA.get(c);
						aCmdSB.append(aCmd[c]+" ");
					}
					System.out.println("cmd: "+aCmdSB.toString());
					ACTIVE.put(FfmpegTranscoder.this, System.currentTimeMillis());
					Process p = Runtime.getRuntime().exec(aCmd);
					//Below the normal priority: the user keeps the hand on the machine (Windows crashed with an i5-6200U)
					com.cubaix.TDenlive.utils.LowPriority.apply(p);
					StreamReader ffmpegOut = new StreamReader(p.getInputStream());
					StreamReader ffmpegErr = new StreamReader(p.getErrorStream());
					Thread aThOut = new Thread(ffmpegOut);
					aThOut.start();
					Thread aThIn = new Thread(ffmpegErr);
					aThIn.start();
					int aExit = p.waitFor();
					for(String aPW : aPathWorks) {
						File aProcessing = new File(StringUtils.path2processing(aPW));
						if(aExit != 0 || aProcessing.length() == 0) {
							//Failed: no work copy, the original is read
							System.err.println("Work copy failed (ffmpeg exit "+aExit+"): "+aPI+" -> "+new File(aPW).getName());
							aProcessing.delete();
							continue;
						}
						Files.move(Paths.get(StringUtils.path2processing(aPW)), Paths.get(aPW), StandardCopyOption.REPLACE_EXISTING);
					}
					aThIn.interrupt();
					aThOut.interrupt();
					ffmpegOut.inputStream.close();
					ffmpegErr.inputStream.close();
					p.destroy();//Be sure it's killed
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
				finally {
					if(aSlot) {
						SLOTS.release();
					}
				}
				ACTIVE.remove(FfmpegTranscoder.this);
				if(aDone != null) {
					try {
						aDone.run();
					}
					catch(Throwable t) {
						t.printStackTrace(System.err);
					}
				}
			}
		});
		aTh.start();
	}
}
