package com.cubaix.TDenlive.utils;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ffmpeg.Ffmpeg;
import com.cubaix.TDenlive.processors.Renderer;

/**
 * HDR still images (instant images of an HDR rendering): AVIF 10 bits 4:4:4, BT.2020, HLG or PQ (transfer()), encoded by ffmpeg (libaom-av1, still picture, CRF 6: about 1 MB and 2.7 s
 * for a 4K image, mean error 2 / 1023 on an HLG video). AVIF rather than a 16-bit PNG with a cICP chunk: shown in HDR
 * by Safari, Chrome, Edge, Preview and Photos of macOS, much smaller. The pixels are those of the HDR video rendering
 * (Renderer.hdrInto(): 1 = the SDR white at 203 nits). Read back in HDR by HdrImage (coded HLG / PQ).
 */
public class HdrStill {
	public static final String EXT = ".avif";

	/**
	 * The transfer of the HDR still images when the RENDER mode is computed in HDR: that of the HDR output of the
	 * videos when it is HLG, else PQ (the whole range: HLG is capped at the 1000 nits of its reference display);
	 * null when the RENDER mode is SDR (8-bit PNG: ImageUtils.saveImage())
	 */
	public static String transfer(TDenlive aTDe) {
		if(aTDe == null || !aTDe.config.processingHdr[TDConfig.PROCESSING_MODE_RENDER]) {
			return null;
		}
		String aOut = aTDe.config.renderOutputHdr;
		return "HLG".equals(aOut) ? "HLG" : "PQ";
	}

	/** aBI (8 bits or HDR) written as an HDR AVIF of the transfer aHdr at aPath; a failure throws */
	public static void save(String aPath, BufferedImage aBI, String aHdr) throws Exception {
		String aFfmpeg = Ffmpeg.ffmpegPath();
		if(aFfmpeg == null) {
			throw new java.io.IOException("ffmpeg not found");
		}
		//4:4:4 even sizes are not required, but the encoder wants at least 2 x 2
		int aW = Math.max(2, aBI.getWidth()), aH = Math.max(2, aBI.getHeight());
		byte[] aRaw = new byte[aW*aH*6];
		Renderer.hdrInto(aBI, aW, aH, aHdr, aRaw, aW, 0);
		String aTrc = "PQ".equals(aHdr) ? "smpte2084" : "arib-std-b67";
		File aOut = new File(aPath);
		aOut.delete();
		List<String> aCmd = List.of(aFfmpeg, "-nostdin", "-hide_banner", "-v", "error", "-y",
				"-f", "rawvideo", "-pix_fmt", "rgb48le", "-s", aW+"x"+aH, "-i", "pipe:0",
				//Tags of the frames (the encoder takes them from the filters), RGB -> YCbCr BT.2020 full range
				"-vf", "setparams=color_primaries=bt2020:color_trc="+aTrc+":colorspace=gbr:range=pc"
						+",scale=out_color_matrix=bt2020:out_range=pc,format=yuv444p10le,setparams=colorspace=bt2020nc:range=pc",
				"-frames:v", "1", "-c:v", "libaom-av1", "-still-picture", "1", "-crf", "6", "-cpu-used", "8", "-row-mt", "1",
				aOut.getAbsolutePath());
		Process aP = new ProcessBuilder(aCmd).redirectErrorStream(true).start();
		ByteArrayOutputStream aLog = new ByteArrayOutputStream();
		Thread aTh = new Thread(() -> {
			try(InputStream aIn = aP.getInputStream()) {
				aIn.transferTo(aLog);
			}
			catch(Throwable t) {
			}
		});
		aTh.start();
		try(OutputStream aOS = aP.getOutputStream()) {
			aOS.write(aRaw);
		}
		int aExit = aP.waitFor();
		aTh.join();
		if(aExit != 0 || !aOut.isFile() || aOut.length() == 0) {
			throw new java.io.IOException("HDR image not written ("+aExit+"): "+aPath+"\n"+aLog.toString().trim());
		}
		System.out.println("HDR image ("+aHdr+", AVIF): "+aPath);
	}

	/**
	 * The anaglyph of the kind aType of two views of any range (HDR kept): each view keeps the color layers of its
	 * filter (Anaglyph.view()), summed; float RGBA (alpha of the left view)
	 */
	public static BufferedImage anaglyph(BufferedImage aL, BufferedImage aR, String aType) {
		BufferedImage aVL = Anaglyph.view(toFloat(aL), aType, true);
		BufferedImage aVR = Anaglyph.view(toFloat(aR), aType, false);
		int aW = Math.min(aVL.getWidth(), aVR.getWidth()), aH = Math.min(aVL.getHeight(), aVR.getHeight());
		BufferedImage aOut = ImageUtils.createImage(aW, aH, true);
		final java.awt.image.WritableRaster aO = aOut.getRaster();
		final java.awt.image.Raster aRL = aVL.getRaster(), aRR = aVR.getRaster();
		final int aBL = aRL.getNumBands(), aBR = aRR.getNumBands(), aBO = aO.getNumBands();
		Par.rows(aH, (aY0, aY1) -> {
			float[] aRowL = new float[aW*aBL], aRowR = new float[aW*aBR], aDst = new float[aW*aBO];
			for(int y = aY0;y < aY1;y++) {
				aRL.getPixels(0, y, aW, 1, aRowL);
				aRR.getPixels(0, y, aW, 1, aRowR);
				for(int x = 0;x < aW;x++) {
					for(int c = 0;c < 3;c++) {
						aDst[x*aBO+c] = aRowL[x*aBL+c]+aRowR[x*aBR+c];
					}
					if(aBO > 3) {
						aDst[x*aBO+3] = aBL > 3 ? aRowL[x*aBL+3] : 1f;
					}
				}
				aO.setPixels(0, y, aW, 1, aDst);
			}
		});
		return aOut;
	}

	/** aBI as a float image (itself when it is one) */
	public static BufferedImage toFloat(BufferedImage aBI) {
		if(aBI == null || FloatDraw.isFloat(aBI)) {
			return aBI;
		}
		BufferedImage aOut = ImageUtils.createImage(aBI.getWidth(), aBI.getHeight(), true);
		FloatDraw.draw(aOut, aBI, null, 1f);
		return aOut;
	}
}
