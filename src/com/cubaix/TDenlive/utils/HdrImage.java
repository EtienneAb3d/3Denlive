package com.cubaix.TDenlive.utils;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferFloat;
import java.awt.image.Raster;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import com.cubaix.TDenlive.ffmpeg.Ffmpeg;

/**
 * Still images read with their HDR values (ImageUtils.loadImage(path, true), when the processing is HDR), as float
 * images of the application (values on the sRGB curve extended above 1, 1 = SDR white = 203 nits):
 * <ul>
 * <li>an image coded in HDR (HEIC / AVIF / PNG... whose first image is tagged HLG or PQ): decoded by ffmpeg in
 * linear light as the videos (Ffmpeg.hdrLinearFilter(path), PFM, Ffmpeg.readPfm());</li>
 * <li>an HEIF / AVIF with an ISO 21496-1 gain map (item `tmap` referencing the base image and the gain map; HDR
 * screenshots of macOS, recent photos): ffmpeg does not apply it ("Derived Image item of type tmap is not
 * implemented") but decodes both images (an item alone: -map 0:N, a tile grid: [0:g:N] of a filter graph, found
 * by the item id ffmpeg shows in brackets); the metadata of the `tmap` item are read here (HEIF boxes meta / iinf
 * / iloc / iref / idat) and the gain map applied as the standard says, toward the alternate (HDR) image:
 * log2 boost = min (1 - g) + max g with g = gain^(1/gamma), HDR = (SDR + base offset) x 2^boost - alternate
 * offset, in linear light (base image on the sRGB curve, its primaries kept).</li>
 * </ul>
 * Other images (SDR, the older Apple gain map alone, JPEG Ultra HDR): null, the caller reads them as before
 */
public class HdrImage {
	/** Parameters of an ISO 21496-1 gain map */
	static class GainMap {
		int baseId, gainId;
		double baseHeadroom, altHeadroom;
		int channels = 1;
		double[] min = new double[3], max = new double[3], gamma = new double[3], baseOffset = new double[3], altOffset = new double[3];
	}

	/** Formats that can hold an HDR image (coded HLG / PQ or with a gain map): the others are not probed */
	public static boolean mayBeHdr(String aPath) {
		return aPath != null && aPath.toLowerCase().matches(".*[.](avif|heic|heif|hif|png|jxl|tif|tiff|webp)$");
	}

	//isHdr() by path|size|date
	static final Map<String, Boolean> IS_HDR = new java.util.concurrent.ConcurrentHashMap<String, Boolean>();

	/** True for an image coded in HDR (HLG / PQ) or with a gain map giving more light than its base (cached) */
	public static boolean isHdr(String aPath) {
		try {
			if(!mayBeHdr(aPath) || !new File(aPath).isFile() || Ffmpeg.ffmpegPath() == null) {
				return false;
			}
			File aF = new File(aPath);
			String aKey = aF.getAbsolutePath()+"|"+aF.length()+"|"+aF.lastModified();
			Boolean aB = IS_HDR.get(aKey);
			if(aB == null) {
				GainMap aGM = gainMapOf(aPath);
				aB = (aGM != null && aGM.altHeadroom > aGM.baseHeadroom) || transferOf(aPath) != null;
				IS_HDR.put(aKey, aB);
			}
			return aB;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return false;
		}
	}

	/**
	 * An image coded in HDR (HLG / PQ, no SDR version in the file) loaded for an SDR processing: in linear light, an
	 * anaglyph brought to BT.709 as a whole (Anaglyph.bt2020To709()), then the default compression (the HDR videos:
	 * Ffmpeg.sdrFilter()), 8 bits. Null for another image (SDR, or a gain map: its SDR base is the SDR version)
	 */
	public static BufferedImage loadSdr(String aPath) {
		try {
			if(!mayBeHdr(aPath) || !new File(aPath).isFile() || Ffmpeg.ffmpegPath() == null || transferOf(aPath) == null) {
				return null;
			}
			GainMap aGM = gainMapOf(aPath);
			if(aGM != null) {
				return null;
			}
			BufferedImage aBI = decodeLinear(aPath);
			if(aBI == null) {
				return null;
			}
			if(Ffmpeg.isAnaglyph(aPath)) {
				Anaglyph.bt2020To709(aBI);
			}
			System.out.println("HDR image to SDR (default compression): "+aPath);
			return FloatDraw.clamped(com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aBI));
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	/** Image coded in HDR or with a gain map, null otherwise */
	public static BufferedImage load(String aPath) {
		try {
			if(aPath == null || !new File(aPath).isFile() || Ffmpeg.ffmpegPath() == null) {
				return null;
			}
			GainMap aGM = gainMapOf(aPath);
			if(aGM != null && aGM.altHeadroom > aGM.baseHeadroom) {
				BufferedImage aBI = applyGainMap(aPath, aGM);
				if(aBI != null) {
					System.out.println("HDR image (gain map, headroom x"+String.format("%.1f", Math.pow(2, aGM.altHeadroom))+"): "+aPath);
					return aBI;
				}
			}
			String aT = transferOf(aPath);
			if(aT != null) {
				BufferedImage aBI = decodeLinear(aPath);
				if(aBI != null) {
					System.out.println("HDR image ("+aT+"): "+aPath);
				}
				return aBI;
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return null;
	}

	//------------------------------------------------------------------ ffmpeg

	static final Map<String, List<String>> PROBES = new HashMap<String, List<String>>();

	/** Stream lines of `ffmpeg -i` (cached by path / size / date) */
	static List<String> probe(String aPath) throws Exception {
		File aF = new File(aPath);
		String aKey = aF.getAbsolutePath()+"|"+aF.length()+"|"+aF.lastModified();
		synchronized(PROBES) {
			List<String> aL = PROBES.get(aKey);
			if(aL != null) {
				return aL;
			}
		}
		List<String> aLines = new ArrayList<String>();
		Process aP = new ProcessBuilder(Ffmpeg.ffmpegPath(), "-nostdin", "-hide_banner", "-i", aPath).redirectErrorStream(true).start();
		try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
			String aL;
			while((aL = aR.readLine()) != null) {
				if(aL.contains("Stream #") || aL.contains("Stream group #")) {
					aLines.add(aL);
				}
			}
		}
		aP.waitFor();
		synchronized(PROBES) {
			PROBES.put(aKey, aLines);
		}
		return aLines;
	}

	/** HLG / PQ of the first image of a file coded in HDR (stream or tile grid), null otherwise (SDR, gain map) */
	public static String codedTransfer(String aPath) {
		try {
			return aPath == null || !new File(aPath).isFile() || Ffmpeg.ffmpegPath() == null ? null : transferOf(aPath);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	/** HLG / PQ of the first image (stream or tile grid), null for SDR */
	static String transferOf(String aPath) throws Exception {
		for(String aL : probe(aPath)) {
			if(aL.contains("Video:") || aL.contains("Tile Grid:")) {
				return aL.contains("arib-std-b67") ? "HLG" : aL.contains("smpte2084") ? "PQ" : null;
			}
		}
		return null;
	}

	static final Pattern GROUP = Pattern.compile("Stream group #0:(\\d+)\\[0x([0-9a-fA-F]+)\\]");
	static final Pattern STREAM = Pattern.compile("Stream #0:(\\d+)\\[0x([0-9a-fA-F]+)\\]");

	/** ffmpeg arguments selecting the item aId (a tile grid assembled), null if not found */
	static List<String> select(String aPath,int aId) throws Exception {
		for(String aL : probe(aPath)) {
			Matcher aM = GROUP.matcher(aL);
			if(aM.find() && Integer.parseInt(aM.group(2), 16) == aId) {
				return List.of("-filter_complex", "[0:g:"+aM.group(1)+"]null[o]", "-map", "[o]");
			}
			aM = STREAM.matcher(aL);
			if(aM.find() && Integer.parseInt(aM.group(2), 16) == aId) {
				return List.of("-map", "0:"+aM.group(1));
			}
		}
		return null;
	}

	/** Output of ffmpeg on aPath with the arguments aArgs (one image), null on failure */
	static byte[] run(String aPath,List<String> aArgs) throws Exception {
		List<String> aCmd = new ArrayList<String>();
		aCmd.add(Ffmpeg.ffmpegPath());
		aCmd.add("-nostdin");
		aCmd.add("-hide_banner");
		aCmd.add("-v");
		aCmd.add("error");
		aCmd.add("-i");
		aCmd.add(aPath);
		aCmd.addAll(aArgs);
		Process aP = new ProcessBuilder(aCmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		byte[] aOut;
		try(InputStream aIS = aP.getInputStream()) {
			aOut = aIS.readAllBytes();
		}
		aP.waitFor();
		return aOut.length == 0 ? null : aOut;
	}

	/** First image in linear light (Ffmpeg.hdrLinearFilter(path)) as a float image of the application */
	static BufferedImage decodeLinear(String aPath) throws Exception {
		byte[] aPfm = run(aPath, List.of("-frames:v", "1", "-vf", Ffmpeg.hdrLinearFilter(aPath)
				, "-c:v", "pfm", "-pix_fmt", "gbrpf32le", "-f", "image2pipe", "-"));
		if(aPfm == null) {
			return null;
		}
		return Ffmpeg.readPfm(new java.io.ByteArrayInputStream(aPfm));
	}

	/** Item aId decoded as a PNG (aPixFmt) read by ImageIO */
	static BufferedImage decodeItem(String aPath,int aId,String aPixFmt) throws Exception {
		List<String> aSel = select(aPath, aId);
		if(aSel == null) {
			return null;
		}
		List<String> aArgs = new ArrayList<String>(aSel);
		aArgs.addAll(List.of("-frames:v", "1", "-c:v", "png", "-pix_fmt", aPixFmt, "-f", "image2pipe", "-"));
		byte[] aPng = run(aPath, aArgs);
		return aPng == null ? null : ImageIO.read(new java.io.ByteArrayInputStream(aPng));
	}

	//------------------------------------------------------------------ Gain map

	static BufferedImage applyGainMap(String aPath,GainMap aGM) throws Exception {
		BufferedImage aBase = decodeItem(aPath, aGM.baseId, "rgba64be");
		BufferedImage aGain = decodeItem(aPath, aGM.gainId, aGM.channels == 3 ? "rgb48be" : "gray16be");
		if(aBase == null || aGain == null) {
			return null;
		}
		final int aW = aBase.getWidth(), aH = aBase.getHeight();
		final int aGW = aGain.getWidth(), aGH = aGain.getHeight();
		final Raster aBR = aBase.getRaster(), aGR = aGain.getRaster();
		final int aBBands = aBR.getNumBands(), aGBands = aGR.getNumBands();
		final double aBMax = (1 << aBase.getColorModel().getComponentSize(0))-1;
		final double aGMax = (1 << aGain.getColorModel().getComponentSize(0))-1;
		//Gain map values (0..1) by gain map pixel
		final float[][] aG = new float[aGBands][aGW*aGH];
		for(int c = 0;c < aGBands;c++) {
			int[] aS = aGR.getSamples(0, 0, aGW, aGH, c, (int[])null);
			for(int i = 0;i < aS.length;i++) {
				aG[c][i] = (float)(aS[i]/aGMax);
			}
		}
		BufferedImage aOut = ImageUtils.createHdr(aW, aH);
		final float[] aDB = ((DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		Par.rows(aH, (aY0, aY1) -> {
			int[] aRow = new int[aW*aBBands];
			for(int y = aY0;y < aY1;y++) {
				aBR.getPixels(0, y, aW, 1, aRow);
				//Gain map sampled bilinearly at the center of the pixel
				double aGy = Math.max(0, Math.min(aGH-1, (y+0.5)*aGH/(double)aH-0.5));
				int aGy0 = (int)aGy, aGy1 = Math.min(aGH-1, aGy0+1);
				double aFy = aGy-aGy0;
				for(int x = 0;x < aW;x++) {
					double aGx = Math.max(0, Math.min(aGW-1, (x+0.5)*aGW/(double)aW-0.5));
					int aGx0 = (int)aGx, aGx1 = Math.min(aGW-1, aGx0+1);
					double aFx = aGx-aGx0;
					int p = y*aW+x;
					for(int c = 0;c < 3;c++) {
						int gc = aGBands == 3 ? c : 0, pc = aGM.channels == 3 ? c : 0;
						float[] aGc = aG[gc];
						double g = (aGc[aGy0*aGW+aGx0]*(1-aFx)+aGc[aGy0*aGW+aGx1]*aFx)*(1-aFy)
								+(aGc[aGy1*aGW+aGx0]*(1-aFx)+aGc[aGy1*aGW+aGx1]*aFx)*aFy;
						if(aGM.gamma[pc] != 1 && aGM.gamma[pc] > 0) {
							g = Math.pow(g, 1/aGM.gamma[pc]);
						}
						double aBoost = aGM.min[pc]*(1-g)+aGM.max[pc]*g;
						double aSdr = srgbToLinear(aRow[x*aBBands+c]/aBMax);
						double aLin = (aSdr+aGM.baseOffset[pc])*Math.pow(2, aBoost)-aGM.altOffset[pc];
						aDB[4*p+c] = (float)linearToSrgb(Math.max(0, aLin));
					}
					aDB[4*p+3] = aBBands > 3 ? (float)(aRow[x*aBBands+3]/aBMax) : 1f;
				}
			}
		});
		return aOut;
	}

	static double srgbToLinear(double aV) {
		return aV <= 0.04045 ? aV/12.92 : Math.pow((aV+0.055)/1.055, 2.4);
	}

	static double linearToSrgb(double aL) {
		return aL <= 0.0031308 ? 12.92*aL : 1.055*Math.pow(aL, 1/2.4)-0.055;
	}

	//------------------------------------------------------------------ HEIF boxes

	/** ISO 21496-1 gain map of an HEIF / AVIF file, null if none */
	static GainMap gainMapOf(String aPath) throws Exception {
		String aL = aPath.toLowerCase();
		if(!(aL.endsWith(".heic") || aL.endsWith(".heif") || aL.endsWith(".hif") || aL.endsWith(".avif"))) {
			return null;
		}
		byte[] d = Files.readAllBytes(new File(aPath).toPath());
		int[] aMeta = findBox(d, 0, d.length, "meta");
		if(aMeta == null) {
			return null;
		}
		Map<Integer, String> aTypes = new HashMap<Integer, String>();
		Map<Integer, long[]> aLoc = new HashMap<Integer, long[]>();//construction method, offset, length (first extent)
		List<int[]> aDimg = new ArrayList<int[]>();//from, to...
		int[] aIdat = null;
		for(int s = aMeta[0]+4;s+8 <= aMeta[1];) {
			int[] aB = box(d, s, aMeta[1]);
			if(aB == null) {
				break;
			}
			String t = type(d, s);
			int b = aB[0], e = aB[1];
			if("iinf".equals(t)) {
				int v = d[b] & 0xFF, p = b+4;
				p += v == 0 ? 2 : 4;
				for(;p+8 <= e;) {
					int[] aI = box(d, p, e);
					if(aI == null) {
						break;
					}
					int q = aI[0], vv = d[q] & 0xFF;
					q += 4;
					if(vv >= 2) {
						int aId = vv == 2 ? u16(d, q) : (int)u32(d, q);
						q += vv == 2 ? 2 : 4;
						q += 2;
						aTypes.put(aId, new String(d, q, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
					}
					p = aI[1];
				}
			}
			else if("iloc".equals(t)) {
				int v = d[b] & 0xFF, p = b+4;
				int aOS = (d[p] & 0xFF) >> 4, aLS = d[p] & 0x0F, aBS = (d[p+1] & 0xFF) >> 4, aIS = v == 1 || v == 2 ? d[p+1] & 0x0F : 0;
				p += 2;
				long n = v < 2 ? u16(d, p) : u32(d, p);
				p += v < 2 ? 2 : 4;
				for(long i = 0;i < n;i++) {
					int aId = (int)(v < 2 ? u16(d, p) : u32(d, p));
					p += v < 2 ? 2 : 4;
					int aCM = 0;
					if(v == 1 || v == 2) {
						aCM = u16(d, p) & 0x0F;
						p += 2;
					}
					p += 2;
					long aBase = uN(d, p, aBS);
					p += aBS;
					int aEC = u16(d, p);
					p += 2;
					for(int x = 0;x < aEC;x++) {
						p += aIS;
						long aOff = uN(d, p, aOS);
						p += aOS;
						long aLen = uN(d, p, aLS);
						p += aLS;
						if(x == 0) {
							aLoc.put(aId, new long[] {aCM, aBase+aOff, aLen});
						}
					}
				}
			}
			else if("iref".equals(t)) {
				int v = d[b] & 0xFF, w = v == 0 ? 2 : 4;
				for(int p = b+4;p+8 <= e;) {
					int[] aR = box(d, p, e);
					if(aR == null) {
						break;
					}
					if("dimg".equals(type(d, p))) {
						int q = aR[0];
						int aFrom = (int)uN(d, q, w);
						q += w;
						int c = u16(d, q);
						q += 2;
						int[] aRef = new int[c+1];
						aRef[0] = aFrom;
						for(int i = 0;i < c;i++) {
							aRef[i+1] = (int)uN(d, q+i*w, w);
						}
						aDimg.add(aRef);
					}
					p = aR[1];
				}
			}
			else if("idat".equals(t)) {
				aIdat = aB;
			}
			s = e;
		}
		for(Map.Entry<Integer, String> aE : aTypes.entrySet()) {
			if(!"tmap".equals(aE.getValue())) {
				continue;
			}
			int aTmap = aE.getKey();
			int[] aRef = null;
			for(int[] aR : aDimg) {
				if(aR[0] == aTmap && aR.length >= 3) {
					aRef = aR;
				}
			}
			long[] aL2 = aLoc.get(aTmap);
			if(aRef == null || aL2 == null) {
				continue;
			}
			int aOff = (int)(aL2[0] == 1 ? (aIdat == null ? -1 : aIdat[0]+aL2[1]) : aL2[1]);
			if(aOff < 0 || aOff+aL2[2] > d.length) {
				continue;
			}
			GainMap aGM = parseTmap(d, aOff, (int)aL2[2]);
			if(aGM != null) {
				aGM.baseId = aRef[1];
				aGM.gainId = aRef[2];
				return aGM;
			}
		}
		return null;
	}

	/** Metadata of an ISO 21496-1 gain map (payload of the tmap item) */
	static GainMap parseTmap(byte[] d,int aOff,int aLen) {
		int p = aOff;
		if(aLen < 6 || (d[p] & 0xFF) != 0) {
			return null;//Unknown version
		}
		p += 1+2+2;
		int aFlags = d[p++] & 0xFF;
		GainMap aGM = new GainMap();
		aGM.channels = (aFlags & 0x80) != 0 ? 3 : 1;
		if(aLen < 6+16+40*aGM.channels) {
			return null;
		}
		aGM.baseHeadroom = u32(d, p)/(double)u32(d, p+4);
		p += 8;
		aGM.altHeadroom = u32(d, p)/(double)u32(d, p+4);
		p += 8;
		for(int c = 0;c < aGM.channels;c++) {
			aGM.min[c] = s32(d, p)/(double)u32(d, p+4);
			p += 8;
			aGM.max[c] = s32(d, p)/(double)u32(d, p+4);
			p += 8;
			aGM.gamma[c] = u32(d, p)/(double)u32(d, p+4);
			p += 8;
			aGM.baseOffset[c] = s32(d, p)/(double)u32(d, p+4);
			p += 8;
			aGM.altOffset[c] = s32(d, p)/(double)u32(d, p+4);
			p += 8;
		}
		return aGM;
	}

	static String type(byte[] d,int s) {
		return new String(d, s+4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
	}

	/** {start of the content, end} of the box at s, null if invalid */
	static int[] box(byte[] d,int s,int aEnd) {
		if(s+8 > aEnd) {
			return null;
		}
		long aSize = u32(d, s);
		int h = 8;
		if(aSize == 1) {
			aSize = uN(d, s+8, 8);
			h = 16;
		}
		else if(aSize == 0) {
			aSize = aEnd-s;
		}
		if(aSize < h || s+aSize > aEnd) {
			return null;
		}
		return new int[] {s+h, (int)(s+aSize)};
	}

	static int[] findBox(byte[] d,int s,int e,String aType) {
		for(;s+8 <= e;) {
			int[] aB = box(d, s, e);
			if(aB == null) {
				return null;
			}
			if(aType.equals(type(d, s))) {
				return aB;
			}
			s = aB[1];
		}
		return null;
	}

	static int u16(byte[] d,int p) {
		return (d[p] & 0xFF) << 8 | (d[p+1] & 0xFF);
	}

	static long u32(byte[] d,int p) {
		return uN(d, p, 4);
	}

	static int s32(byte[] d,int p) {
		return (int)uN(d, p, 4);
	}

	static long uN(byte[] d,int p,int n) {
		long v = 0;
		for(int i = 0;i < n;i++) {
			v = v << 8 | (d[p+i] & 0xFF);
		}
		return v;
	}
}
