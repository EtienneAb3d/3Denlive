package com.cubaix.TDenlive.utils;

import java.awt.image.BufferedImage;

/**
 * Measures of an image without showing it (tools of the AI assistant, AssistantTools): the box of what it shows
 * (its pixels not transparent, or those that differ from the color of its corners), unions, edges, light.
 */
public class ImageMeasure {

	/**
	 * Bounding box of what the clip shows: its pixels not transparent; when it has no transparent pixel (an image
	 * made opaque on the way, a background), its pixels that differ from the color of its corners. {x, y, w, h},
	 * null if none
	 */
	public static int[] opaqueBox(java.awt.image.BufferedImage aI) {
		int[] aB = alphaBox(aI);
		if(aB != null && aB[0] == 0 && aB[1] == 0 && aB[2] == aI.getWidth() && aB[3] == aI.getHeight()) {
			int[] aC = colorBox(aI);
			if(aC != null) {
				return aC;
			}
		}
		return aB;
	}
	/** Bounding box of the pixels whose color differs from the mean of the four corners (the background) */
	public static int[] colorBox(java.awt.image.BufferedImage aI) {
		int aW = aI.getWidth(), aH = aI.getHeight();
		java.awt.image.Raster aR = aI.getRaster();
		boolean aFloat = aR.getTransferType() == java.awt.image.DataBuffer.TYPE_FLOAT;
		int aBands = Math.min(3, aR.getNumBands());
		float[] aBck = new float[aBands];
		float[] aPx = new float[aR.getNumBands()];
		int[][] aCorners = {{0, 0}, {aW-1, 0}, {0, aH-1}, {aW-1, aH-1}};
		for(int[] aCo : aCorners) {
			float[] aV = colorAt(aI, aCo[0], aCo[1], aFloat, aPx);
			for(int b = 0;b < aBands;b++) {
				aBck[b] += aV[b]/4;
			}
		}
		//The corners must agree: a background, not a photo
		for(int[] aCo : aCorners) {
			float[] aV = colorAt(aI, aCo[0], aCo[1], aFloat, aPx);
			for(int b = 0;b < aBands;b++) {
				if(Math.abs(aV[b]-aBck[b]) > (aFloat ? 0.04f : 10)) {
					return null;
				}
			}
		}
		float aTol = aFloat ? 0.04f : 10;
		int aX0 = aW, aY0 = aH, aX1 = -1, aY1 = -1;
		for(int y = 0;y < aH;y++) {
			for(int x = 0;x < aW;x++) {
				float[] aV = colorAt(aI, x, y, aFloat, aPx);
				for(int b = 0;b < aBands;b++) {
					if(Math.abs(aV[b]-aBck[b]) > aTol) {
						aX0 = Math.min(aX0, x);
						aX1 = Math.max(aX1, x);
						aY0 = Math.min(aY0, y);
						aY1 = Math.max(aY1, y);
						break;
					}
				}
			}
		}
		return aX1 < 0 ? null : new int[] {aX0, aY0, aX1-aX0+1, aY1-aY0+1};
	}
	public static float[] colorAt(java.awt.image.BufferedImage aI,int aX,int aY,boolean aFloat,float[] aPx) {
		if(aFloat) {
			return aI.getRaster().getPixel(aX, aY, aPx);
		}
		int aRGB = aI.getRGB(aX, aY);
		aPx[0] = (aRGB >> 16) & 0xFF;
		aPx[1] = (aRGB >> 8) & 0xFF;
		aPx[2] = aRGB & 0xFF;
		return aPx;
	}
	/** Bounding box of the pixels not transparent (alpha above 16, 0.06 for a float image): {x, y, w, h}, null if none */
	public static int[] alphaBox(java.awt.image.BufferedImage aI) {
		if(aI == null) {
			return null;
		}
		int aW = aI.getWidth(), aH = aI.getHeight();
		if(!aI.getColorModel().hasAlpha()) {
			return new int[] {0, 0, aW, aH};
		}
		int aX0 = aW, aY0 = aH, aX1 = -1, aY1 = -1;
		java.awt.image.Raster aR = aI.getAlphaRaster();
		if(aR == null) {
			return new int[] {0, 0, aW, aH};
		}
		float[] aRow = new float[aW];
		//Float images (HDR): alpha 0..1; else 0..255
		float aMin = aI.getRaster().getTransferType() == java.awt.image.DataBuffer.TYPE_FLOAT ? 0.06f : 16;
		for(int y = 0;y < aH;y++) {
			aR.getSamples(0, y, aW, 1, 0, aRow);
			for(int x = 0;x < aW;x++) {
				if(aRow[x] > aMin) {
					aX0 = Math.min(aX0, x);
					aX1 = Math.max(aX1, x);
					aY0 = Math.min(aY0, y);
					aY1 = Math.max(aY1, y);
				}
			}
		}
		return aX1 < 0 ? null : new int[] {aX0, aY0, aX1-aX0+1, aY1-aY0+1};
	}
	public static int[] union(int[] aA,int[] aB) {
		if(aA == null) {
			return aB;
		}
		if(aB == null) {
			return aA;
		}
		int aX0 = Math.min(aA[0], aB[0]), aY0 = Math.min(aA[1], aB[1]);
		return new int[] {aX0, aY0, Math.max(aA[0]+aA[2], aB[0]+aB[2])-aX0, Math.max(aA[1]+aA[3], aB[1]+aB[3])-aY0};
	}
	public static boolean touches(int[] aB,int aW,int aH) {
		return aB[0] <= 0 || aB[1] <= 0 || aB[0]+aB[2] >= aW || aB[1]+aB[3] >= aH;
	}

	/**
	 * Light of an image: {mean luminance 0..1, 5th percentile, 95th percentile, mean saturation 0..1, part of the
	 * pixels at the white (above 0.98)}, on its pixels not transparent; HDR values clamped to 1
	 */
	public static double[] light(BufferedImage aI) {
		int aW = aI.getWidth(), aH = aI.getHeight();
		int aStep = Math.max(1, (int)Math.sqrt(aW*(double)aH/40000));
		int[] aHist = new int[256];
		double aSum = 0, aSat = 0;
		int aN = 0, aWhite = 0;
		java.awt.image.Raster aR = aI.getRaster();
		boolean aFloat = aR.getTransferType() == java.awt.image.DataBuffer.TYPE_FLOAT;
		float[] aPx = new float[aR.getNumBands()];
		boolean aAlpha = aI.getColorModel().hasAlpha();
		for(int y = 0;y < aH;y += aStep) {
			for(int x = 0;x < aW;x += aStep) {
				float r, g, b, a;
				if(aFloat) {
					aR.getPixel(x, y, aPx);
					r = Math.min(1, aPx[0]); g = Math.min(1, aPx[1]); b = Math.min(1, aPx[2]);
					a = aPx.length > 3 ? aPx[3] : 1;
				}
				else {
					int aRGB = aI.getRGB(x, y);
					a = aAlpha ? ((aRGB >>> 24) & 0xFF)/255f : 1;
					r = ((aRGB >> 16) & 0xFF)/255f; g = ((aRGB >> 8) & 0xFF)/255f; b = (aRGB & 0xFF)/255f;
				}
				if(a < 0.06f) {
					continue;
				}
				double aY = 0.2126*r+0.7152*g+0.0722*b;
				double aMax = Math.max(r, Math.max(g, b)), aMin = Math.min(r, Math.min(g, b));
				aSat += aMax <= 0 ? 0 : (aMax-aMin)/aMax;
				aSum += aY;
				aHist[(int)Math.max(0, Math.min(255, Math.round(aY*255)))]++;
				aWhite += aY > 0.98 ? 1 : 0;
				aN++;
			}
		}
		if(aN == 0) {
			return new double[] {0, 0, 0, 0, 0};
		}
		return new double[] {aSum/aN, percentile(aHist, aN, 0.05), percentile(aHist, aN, 0.95), aSat/aN, aWhite/(double)aN};
	}

	static double percentile(int[] aHist,int aN,double aP) {
		int aC = 0;
		for(int i = 0;i < 256;i++) {
			aC += aHist[i];
			if(aC >= aP*aN) {
				return i/255.0;
			}
		}
		return 1;
	}
}
