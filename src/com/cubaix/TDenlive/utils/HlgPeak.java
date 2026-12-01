package com.cubaix.TDenlive.utils;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferFloat;

import com.cubaix.TDenlive.processors.HdrCompression;

/**
 * Peak luminance of the display an HLG source is shown on. HLG is relative: BT.2100 maps it to a display of peak Lw
 * by its OOTF, Fd = Lw x Ys^gamma (Ys: scene luminance 0..1), the system gamma following Lw (BT.2390, extended
 * formula: gamma = 1.2 x 1.111^log2(Lw / 1000)). The HLG sources are decoded for the reference display of 1000 nits
 * (Ffmpeg.hdrLinearFilter(): zscale, 1 = 203 nits): apply() turns such an image into the one of a display of Lw nits
 * (the macOS EDR display of an HLG video uses the peak of the screen: about 1600 nits on an XDR screen). Each pixel
 * is scaled in linear light by Fd' / Fd = (Lw / 1000) x Ys^(gamma - 1.2), its color kept.
 */
public class HlgPeak {
	/** Reference display of the decoding (BT.2100) */
	public static final double REF_NITS = 1000;
	/** Nits of the value 1 of the float images (BT.2408) */
	public static final double WHITE_NITS = 203;
	public static final double MIN_NITS = 400, MAX_NITS = 4000;

	/** System gamma of an HLG display of peak aLw nits */
	public static double gamma(double aLw) {
		return 1.2*Math.pow(1.111, Math.log(aLw/REF_NITS)/Math.log(2));
	}

	/** aSrc (float image of an HLG source decoded for 1000 nits) for a display of aLw nits; aSrc itself if 8 bits or 1000 */
	public static BufferedImage apply(BufferedImage aSrc, double aLw) {
		if(aSrc == null || !FloatDraw.isFloat(aSrc) || Math.abs(aLw-REF_NITS) < 0.5) {
			return aSrc;
		}
		final int aW = aSrc.getWidth(), aH = aSrc.getHeight();
		final int aB = aSrc.getRaster().getNumBands();
		final float[] aIn = aSrc.getRaster().getPixels(0, 0, aW, aH, (float[])null);
		BufferedImage aOut = ImageUtils.createHdr(aW, aH);
		final float[] aD = ((DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		final double aGain = aLw/REF_NITS;
		//Fd' / Fd = gain x Ys^(gamma - 1.2), Ys = (Yd / 1000)^(1 / 1.2): one power of the luminance
		final double aExp = (gamma(aLw)-1.2)/1.2;
		Par.rows(aH, (aY0, aY1) -> {
			for(int p = aY0*aW;p < aY1*aW;p++) {
				int i = p*aB, o = p*4;
				double r = HdrCompression.toLinear(aIn[i]);
				double g = HdrCompression.toLinear(aIn[i+Math.min(1, aB-1)]);
				double b = HdrCompression.toLinear(aIn[i+Math.min(2, aB-1)]);
				double aY = (0.2126*r+0.7152*g+0.0722*b)*WHITE_NITS/REF_NITS;
				double k = aY > 0 ? aGain*Math.pow(aY, aExp) : aGain;
				aD[o] = (float)HdrCompression.toValue(r*k);
				aD[o+1] = (float)HdrCompression.toValue(g*k);
				aD[o+2] = (float)HdrCompression.toValue(b*k);
				aD[o+3] = aB > 3 ? aIn[i+3] : 1f;
			}
		});
		return aOut;
	}
}
