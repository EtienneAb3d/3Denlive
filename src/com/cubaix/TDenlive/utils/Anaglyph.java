package com.cubaix.TDenlive.utils;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;

/**
 * Anaglyph images / videos imported as stereo: each view keeps the color layers of its filter as they are, the others
 * at 0 (red / cyan: the left view = the red layer, the right one = the green and blue layers), alpha kept; 8 bits or
 * HDR as the image given. The anaglyph mode of the monitor / rendering of the same kind (AnaMixer: red from the left
 * view, green and blue from the right one...) gives back the original image.
 */
public class Anaglyph {
	/** Ids of the kinds (saved in the projects, language keys "Anaglyph.Type_<id>"), the left filter first */
	public static final String[] TYPES = {"redCyan", "cyanRed", "greenMagenta", "magentaGreen", "amberBlue", "redBlue", "redGreen"};
	//Layers R, G, B kept (1) for the left view, then for the right one, per kind
	static final float[][][] MASKS = {
		{{1, 0, 0}, {0, 1, 1}},
		{{0, 1, 1}, {1, 0, 0}},
		{{0, 1, 0}, {1, 0, 1}},
		{{1, 0, 1}, {0, 1, 0}},
		{{1, 1, 0}, {0, 0, 1}},
		{{1, 0, 0}, {0, 0, 1}},
		{{1, 0, 0}, {0, 1, 0}},
	};

	//BT.2020 -> BT.709 in linear light
	static final float[][] M2020_709 = {
		{1.6605f, -0.5876f, -0.0728f},
		{-0.1246f, 1.1329f, -0.0083f},
		{-0.0182f, -0.1006f, 1.1187f},
	};

	/**
	 * An HDR anaglyph decoded in linear light with its BT.2020 primaries (Ffmpeg.hdrLinearFilter(path): no zscale
	 * conversion, done there on the 4:2:0 signal it mixed light between the layers) brought to the BT.709 primaries of
	 * the application as a whole, in place (float image: values on the sRGB curve), before the separation of the
	 * views: the true colorimetric conversion of the anaglyph (R' = 1.66 R - 0.59 G - 0.07 B...: its only cross effect
	 * is subtractive, the negative results clipped, never light of a view added to the other). Measured on an HLG
	 * anaglyph against its SDR display by macOS (YouTube on an SDR screen, which converts the same way): without the
	 * conversion the BT.2020 colors were shown as BT.709, dull (saturation 0.082 against 0.124); converted view by
	 * view, without the cross terms, the red was raised 1.66 times and the green 1.13: the trees yellow; converted as
	 * a whole then the sigmoid of HdrCompression: mean error 0.040, the saturation of the capture (0.124)
	 */
	public static void bt2020To709(BufferedImage aView) {
		if(aView == null || !(aView.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferFloat)) {
			return;
		}
		final float[] aD = ((java.awt.image.DataBufferFloat)aView.getRaster().getDataBuffer()).getData();
		final int aW = aView.getWidth();
		//Back to the values by the table of the PFM decoding (a pow per layer and pixel took 30 ms the 720p image)
		final float[] aT = com.cubaix.TDenlive.ffmpeg.Ffmpeg.encodeTable();
		final double aMax = com.cubaix.TDenlive.ffmpeg.Ffmpeg.SQRT_MAX;
		final double aK = com.cubaix.TDenlive.ffmpeg.Ffmpeg.ENC_SIZE/aMax;
		Par.rows(aView.getHeight(), (aY0, aY1) -> {
			for(int p = aY0*aW;p < aY1*aW;p++) {
				double r = lin(aD[4*p]), g = lin(aD[4*p+1]), b = lin(aD[4*p+2]);
				for(int c = 0;c < 3;c++) {
					float[] m = M2020_709[c];
					double l = m[0]*r+m[1]*g+m[2]*b;
					aD[4*p+c] = l <= 0 ? 0 : aT[(int)(Math.min(aMax, Math.sqrt(l))*aK+0.5)];
				}
			}
		});
	}

	static double lin(double aV) {
		//Table of HdrCompression up to 8, pow above
		return com.cubaix.TDenlive.processors.HdrCompression.toLinear(aV);
	}

	public static int indexOf(String aType) {
		for(int t = 0;t < TYPES.length;t++) {
			if(TYPES[t].equalsIgnoreCase(aType)) {
				return t;
			}
		}
		return -1;
	}

	public static boolean isAnaglyph(String aType) {
		return aType != null && indexOf(aType) >= 0;
	}

	/**
	 * The left (aLeft) or right view of the anaglyph aSrc of the kind aType: a new image of the same kind (aSrc is
	 * not changed); aSrc itself for an unknown kind
	 */
	public static BufferedImage view(BufferedImage aSrc, String aType, boolean aLeft) {
		int aT = indexOf(aType);
		if(aSrc == null || aT < 0) {
			return aSrc;
		}
		float[] aW = MASKS[aT][aLeft ? 0 : 1];
		int aWd = aSrc.getWidth(), aH = aSrc.getHeight();
		boolean aHdr = aSrc.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferFloat;
		BufferedImage aOut;
		if(aHdr || aSrc.getType() == BufferedImage.TYPE_INT_ARGB || aSrc.getType() == BufferedImage.TYPE_INT_RGB) {
			aOut = ImageUtils.createImage(aWd, aH, aHdr);
		}
		else {
			//Another kind (ImageIO): read as integer ARGB
			aOut = ImageUtils.createImage(aWd, aH);
			java.awt.Graphics2D aG = aOut.createGraphics();
			aG.drawImage(aSrc, 0, 0, null);
			aG.dispose();
			aSrc = aOut;
			aOut = ImageUtils.createImage(aWd, aH);
		}
		final BufferedImage aIn = aSrc;
		final WritableRaster aOR = aOut.getRaster();
		final int aInBands = aIn.getRaster().getNumBands();
		final int aOutBands = aOR.getNumBands();
		if(aHdr && aInBands == 4 && aOutBands == 4 && aIn.getRaster().getParent() == null
				&& aIn.getRaster().getDataBuffer().getSize() == aWd*aH*4 && aOR.getDataBuffer().getSize() == aWd*aH*4) {
			//Float RGBA of ImageUtils.createHdr(): the arrays directly (getPixels() / setPixels() took 30 ms the 720p pair)
			final float[] aS = ((java.awt.image.DataBufferFloat)aIn.getRaster().getDataBuffer()).getData();
			final float[] aD = ((java.awt.image.DataBufferFloat)aOR.getDataBuffer()).getData();
			Par.rows(aH, (aY0, aY1) -> {
				for(int p = aY0*aWd*4;p < aY1*aWd*4;p += 4) {
					aD[p] = aW[0]*aS[p];
					aD[p+1] = aW[1]*aS[p+1];
					aD[p+2] = aW[2]*aS[p+2];
					aD[p+3] = aS[p+3];
				}
			});
			return aOut;
		}
		Par.rows(aH, (aY0, aY1) -> {
			float[] aRow = new float[aWd*aInBands];
			float[] aDst = new float[aWd*aOutBands];
			for(int y = aY0;y < aY1;y++) {
				aIn.getRaster().getPixels(0, y, aWd, 1, aRow);
				for(int x = 0;x < aWd;x++) {
					int i = x*aInBands, o = x*aOutBands;
					aDst[o] = aW[0]*aRow[i];
					aDst[o+1] = aW[1]*aRow[i+1];
					aDst[o+2] = aW[2]*aRow[i+2];
					if(aOutBands > 3) {
						aDst[o+3] = aInBands > 3 ? aRow[i+3] : (aHdr ? 1f : 255f);
					}
				}
				aOR.setPixels(0, y, aWd, 1, aDst);
			}
		});
		return aOut;
	}

	/**
	 * The anaglyph image again from its two views (view()): the sum of their color layers (each keeps only those of
	 * its filter), alpha of the left one; 8-bit ARGB (thumbnails), values clamped
	 */
	public static BufferedImage combine(BufferedImage aL, BufferedImage aR) {
		if(aL == null || aR == null) {
			return aL != null ? aL : aR;
		}
		aL = FloatDraw.clamped(aL);
		aR = FloatDraw.clamped(aR);
		int aW = Math.min(aL.getWidth(), aR.getWidth()), aH = Math.min(aL.getHeight(), aR.getHeight());
		BufferedImage aOut = new BufferedImage(aW, aH, BufferedImage.TYPE_INT_ARGB);
		for(int y = 0;y < aH;y++) {
			for(int x = 0;x < aW;x++) {
				int l = aL.getRGB(x, y), r = aR.getRGB(x, y);
				int aR8 = Math.min(255, ((l >> 16) & 255)+((r >> 16) & 255));
				int aG8 = Math.min(255, ((l >> 8) & 255)+((r >> 8) & 255));
				int aB8 = Math.min(255, (l & 255)+(r & 255));
				aOut.setRGB(x, y, (l & 0xFF000000) | aR8 << 16 | aG8 << 8 | aB8);
			}
		}
		return aOut;
	}
}
