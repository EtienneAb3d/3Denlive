package com.cubaix.TDenlive.utils;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * JPS file (JPEG Stereo, VRex): a JPEG whose image holds both views, placed as its stereoscopic descriptor says.
 * The descriptor is in an APP3 block: "_JPSJPS_", a 16-bit length of the descriptor (4), the 32-bit descriptor
 * (big endian, as ExifTool reads it: separation, flags, layout, media type), then a 16-bit length and an ASCII
 * comment. Constants of sdflags.h: media type 0 mono / 1 stereo; layout 1 interleaved, 2 side by side, 3 over /
 * under, 4 anaglyph (mono: the eye, 0 both, 1 left, 2 right); flags 0x01 half height, 0x02 half width, 0x04 left
 * field first (anaglyph: red for the left eye); separation = pixels between the two fields (side by side, over /
 * under). Without block or descriptor: the default of the format, side by side, right view first (crossed), full
 * width and height.
 */
public class JpsReader {
	public static final int INTERLEAVED = 1, SIDE_BY_SIDE = 2, OVER_UNDER = 3, ANAGLYPH = 4;
	static final String ID = "_JPSJPS_";

	public static boolean isJps(String aPath) {
		return aPath != null && aPath.toLowerCase().endsWith(".jps");
	}

	/** Stereoscopic descriptor of a JPS file */
	public static class Descriptor {
		/** Read from the file (false: the default of the format) */
		public boolean found = false;
		public boolean stereo = true;
		/** Stereo: INTERLEAVED... ANAGLYPH; mono: the eye (0 both, 1 left, 2 right) */
		public int layout = SIDE_BY_SIDE;
		public boolean halfHeight = false;
		public boolean halfWidth = false;
		/** Left view first: on the left, on top, the first line (anaglyph: red for the left eye) */
		public boolean leftFirst = false;
		/** Pixels between the two fields (side by side, over / under) */
		public int separation = 0;
		public String comment = null;

		/** Kind of anaglyph (Anaglyph.TYPES) of an anaglyph JPS: red for the eye of the flag, cyan for the other */
		public String anaglyphType() {
			return leftFirst ? "redCyan" : "cyanRed";
		}

		/** Its lines for the metadata tree of the media panel ("[group] name - value"), aLng: language key -> text */
		public String describe(Function<String, String> aLng) {
			String aG = "["+aLng.apply("Jps.Group")+"] ";
			StringBuilder aSB = new StringBuilder();
			aSB.append(aG).append(aLng.apply("Jps.Descriptor")).append(" - ")
				.append(aLng.apply(found ? "Jps.DescriptorFound" : "Jps.DescriptorDefault")).append("\n");
			if(!stereo) {
				aSB.append(aG).append(aLng.apply("Jps.Layout")).append(" - ").append(aLng.apply("Jps.Layout_mono")).append("\n");
				aSB.append(aG).append(aLng.apply("Jps.Eye")).append(" - ")
					.append(aLng.apply(layout == 1 ? "Jps.EyeLeft" : layout == 2 ? "Jps.EyeRight" : "Jps.EyeBoth")).append("\n");
			}
			else {
				String[] aLayouts = {null, "Jps.Layout_interleaved", "Jps.Layout_sbs", "Jps.Layout_ou", "Jps.Layout_anaglyph"};
				aSB.append(aG).append(aLng.apply("Jps.Layout")).append(" - ").append(aLng.apply(aLayouts[layout])).append("\n");
				aSB.append(aG).append(aLng.apply("Jps.Order")).append(" - ").append(aLng.apply(layout == ANAGLYPH
						? (leftFirst ? "Jps.RedLeft" : "Jps.RedRight") : (leftFirst ? "Jps.LeftFirst" : "Jps.RightFirst"))).append("\n");
				if(layout != ANAGLYPH) {
					String aSq = !halfWidth && !halfHeight ? aLng.apply("Jps.SqueezedNo")
							: (halfWidth ? aLng.apply("Jps.SqueezedWidth") : "")+(halfWidth && halfHeight ? ", " : "")
							+(halfHeight ? aLng.apply("Jps.SqueezedHeight") : "");
					aSB.append(aG).append(aLng.apply("Jps.Squeezed")).append(" - ").append(aSq).append("\n");
				}
				if(separation > 0) {
					aSB.append(aG).append(aLng.apply("Jps.Separation")).append(" - ").append(separation).append(" px\n");
				}
			}
			if(comment != null && !comment.isEmpty()) {
				aSB.append(aG).append(aLng.apply("Jps.Comment")).append(" - ").append(comment).append("\n");
			}
			return aSB.toString();
		}

		@Override
		public String toString() {
			return "JPS "+(found ? "" : "(default) ")+(stereo ? "stereo layout "+layout : "mono eye "+layout)
				+(halfWidth ? " half width" : "")+(halfHeight ? " half height" : "")+(leftFirst ? " left first" : " right first")
				+(separation > 0 ? " separation "+separation : "");
		}
	}

	/**
	 * The descriptor of the JPS file aPath: its APP3 block read among the blocks before the image data, else the
	 * default of the format
	 */
	public static Descriptor read(String aPath) {
		Descriptor aD = new Descriptor();
		try(DataInputStream aIn = new DataInputStream(new BufferedInputStream(new FileInputStream(aPath), 65536))) {
			if(aIn.readUnsignedByte() != 0xFF || aIn.readUnsignedByte() != 0xD8) {
				return aD;
			}
			while(true) {
				if(aIn.readUnsignedByte() != 0xFF) {
					return aD;
				}
				int aM = aIn.readUnsignedByte();
				while(aM == 0xFF) {
					//Fill bytes
					aM = aIn.readUnsignedByte();
				}
				if(aM == 0x01 || (aM >= 0xD0 && aM <= 0xD8)) {
					//No length
					continue;
				}
				if(aM == 0xDA || aM == 0xD9) {
					//Start of the image data, end: no block after
					return aD;
				}
				int aLen = aIn.readUnsignedShort()-2;
				if(aLen < 0) {
					return aD;
				}
				if(aM != 0xE3) {
					aIn.skipNBytes(aLen);
					continue;
				}
				byte[] aSeg = new byte[aLen];
				aIn.readFully(aSeg);
				if(parse(aSeg, aD)) {
					return aD;
				}
			}
		}
		catch(java.io.EOFException e) {
			return aD;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return aD;
		}
	}

	static boolean valid(int aType, int aLayout) {
		return (aType == 1 && aLayout >= INTERLEAVED && aLayout <= ANAGLYPH) || (aType == 0 && aLayout >= 0 && aLayout <= 2);
	}

	/** An APP3 block: true when it is the JPS one (aD filled from its descriptor when it has a valid one) */
	static boolean parse(byte[] aSeg, Descriptor aD) {
		if(aSeg.length < 10 || !ID.equals(new String(aSeg, 0, 8, StandardCharsets.ISO_8859_1))) {
			return false;
		}
		int aHdrLen = (aSeg[8]&0xFF) << 8 | (aSeg[9]&0xFF);
		if(aHdrLen >= 4 && aSeg.length >= 14) {
			int b0 = aSeg[10]&0xFF, b1 = aSeg[11]&0xFF, b2 = aSeg[12]&0xFF, b3 = aSeg[13]&0xFF;
			//Big endian (ExifTool): separation, flags, layout, media type; else written the other way round (the
			//example of the specification lists the media type first). A stereo reading first: "01 02 00 00" is a
			//side by side image written the other way round, read big endian it would be a 2D image (rare in a JPS)
			if(b3 == 1 && valid(b3, b2)) {
				set(aD, b3, b2, b1, b0);
			}
			else if(b0 == 1 && valid(b0, b1)) {
				set(aD, b0, b1, b2, b3);
			}
			else if(valid(b3, b2)) {
				set(aD, b3, b2, b1, b0);
			}
			else if(valid(b0, b1)) {
				set(aD, b0, b1, b2, b3);
			}
		}
		//The comment: after the descriptor and its 16-bit length, the rest of the block (as ExifTool)
		int aC = 10+Math.max(0, aHdrLen)+2;
		if(aC < aSeg.length) {
			String aText = new String(aSeg, aC, aSeg.length-aC, StandardCharsets.ISO_8859_1)
					.replaceAll("[\\p{Cntrl}]+", " ").trim();
			aD.comment = aText.isEmpty() ? null : aText;
		}
		return true;
	}

	static void set(Descriptor aD, int aType, int aLayout, int aFlags, int aSeparation) {
		aD.found = true;
		aD.stereo = aType == 1;
		aD.layout = aLayout;
		aD.halfHeight = (aFlags & 0x01) != 0;
		aD.halfWidth = (aFlags & 0x02) != 0;
		aD.leftFirst = (aFlags & 0x04) != 0;
		aD.separation = aSeparation;
	}

	/**
	 * The left and right views of the image aOrig of a stereo JPS (not anaglyph) as its descriptor places them; the
	 * views squeezed stretched back (half width / height), the fields of an interleaved image to the full height;
	 * float images when aFloat (HDR processing)
	 */
	public static BufferedImage[] views(BufferedImage aOrig, Descriptor aD, boolean aFloat) {
		int aW = aOrig.getWidth(), aH = aOrig.getHeight();
		BufferedImage aFirst, aSecond;
		int aFW = aW, aFH = aH;
		boolean aDoubleH = aD.halfHeight;
		if(aD.layout == OVER_UNDER) {
			aFH = Math.max(1, (aH-Math.min(aD.separation, aH-2))/2);
			aFirst = aOrig.getSubimage(0, 0, aW, aFH);
			aSecond = aOrig.getSubimage(0, aH-aFH, aW, aFH);
		}
		else if(aD.layout == INTERLEAVED) {
			aFH = Math.max(1, aH/2);
			aFirst = lines(aOrig, 0, aFH);
			aSecond = lines(aOrig, aH > 1 ? 1 : 0, aFH);
			//Fields of a frame of the full height
			aDoubleH = true;
		}
		else {
			aFW = Math.max(1, (aW-Math.min(aD.separation, aW-2))/2);
			aFirst = aOrig.getSubimage(0, 0, aFW, aH);
			aSecond = aOrig.getSubimage(aW-aFW, 0, aFW, aH);
		}
		int aTW = aD.halfWidth ? 2*aFW : aFW;
		int aTH = aDoubleH ? 2*aFH : aFH;
		BufferedImage aV1 = fit(aFirst, aTW, aTH, aFloat);
		BufferedImage aV2 = fit(aSecond, aTW, aTH, aFloat);
		return aD.leftFirst ? new BufferedImage[] {aV1, aV2} : new BufferedImage[] {aV2, aV1};
	}

	/** The lines aFirst, aFirst + 2... of aSrc (aN lines), in an image of its kind */
	static BufferedImage lines(BufferedImage aSrc, int aFirst, int aN) {
		int aW = aSrc.getWidth();
		WritableRaster aR = aSrc.getColorModel().createCompatibleWritableRaster(aW, aN);
		Object aRow = null;
		for(int y = 0;y < aN;y++) {
			int aY = Math.min(aSrc.getHeight()-1, aFirst+2*y);
			aRow = aSrc.getRaster().getDataElements(0, aY, aW, 1, aRow);
			aR.setDataElements(0, y, aW, 1, aRow);
		}
		return new BufferedImage(aSrc.getColorModel(), aR, aSrc.isAlphaPremultiplied(), null);
	}

	/** aSrc in a new image of aW x aH (bilinear when stretched) */
	static BufferedImage fit(BufferedImage aSrc, int aW, int aH, boolean aFloat) {
		BufferedImage aDst = ImageUtils.createImage(aW, aH, aFloat || FloatDraw.isFloat(aSrc));
		Graphics2D aG = (Graphics2D)aDst.getGraphics();
		aG.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		FloatDraw.draw(aG, aDst, aSrc, AffineTransform.getScaleInstance(aW/(double)aSrc.getWidth(), aH/(double)aSrc.getHeight()), 1f);
		aG.dispose();
		return aDst;
	}
}
