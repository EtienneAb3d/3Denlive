package com.cubaix.TDenlive.processors;

import com.cubaix.TDenlive.utils.Par;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedWriter;
import java.util.Vector;

import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.xml.XmlObject;

public class EdgeDetector extends Processor {
    private static final double SCALE = 1.8D;

	public EdgeDetector(TDenlive aTDe,Media aTargetMedia) {
		super(aTDe,aTargetMedia);
	}

	@Override
	public String getClassName() {return "EdgeDetector";}

	@Override
	public int openProject(Vector<XmlObject> aOs, int o) throws Exception {
		return o;
	}

	@Override
	public void saveProject(StringBuffer aSB) throws Exception {}

	@Override
	void setDescr() {
	}

	@Override
	public Image process2Swt(Media aMedia, int aProcessingMode, Rectangle aTargetSize, long aTime) {
		return null;
	}

	@Override
	public void process2Awt(Media aMedia, int aProcessingMode, long aTime) {
		try {
			Par.Task aThL = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aBIL = aMedia.getFinalLeft(aProcessingMode,aTime);
					if(aBIL == null) {
						//Not available? Possibly the AutoAligner processor
						return;
					}
					BufferedImage aProcessedBIL = tde.config.processingHdr[aProcessingMode]?
							processAwtHdr(aBIL):processAwtImage(aBIL);
					aMedia.setWorkLeft(aProcessedBIL);
				}
			});
			aThL.start();
			Par.Task aThR = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aBIR = aMedia.getFinalRight(aProcessingMode,aTime);
					if(aBIR == null) {
						//Not available? Possibly the AutoAligner processor
						return;
					}
					BufferedImage aProcessedBIR = tde.config.processingHdr[aProcessingMode]?
							processAwtHdr(aBIR):processAwtImage(aBIR);
					aMedia.setWorkRight(aProcessedBIR);
				}
			});
			aThR.start();
			aThL.join();
			aThR.join();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	/**
	 * Sobel edges of each color layer of an 8-bit image, in a new image (the input is never changed): magnitude / SCALE,
	 * at most 255, opaque, black border
	 */
	BufferedImage processAwtImage(BufferedImage aBI) {
		final int aW = aBI.getWidth(), aH = aBI.getHeight();
		final int[] aIn = aBI.getRGB(0, 0, aW, aH, null, 0, aW);
		BufferedImage aOut = com.cubaix.TDenlive.utils.ImageUtils.createImage(aW, aH);
		final int[] aO = ((DataBufferInt)aOut.getRaster().getDataBuffer()).getData();
		Par.rows(aH, (aY0, aY1) -> {
			for(int y = aY0;y < aY1;y++) {
				for(int x = 0;x < aW;x++) {
					if(x == 0 || y == 0 || x == aW-1 || y == aH-1) {
						aO[y*aW+x] = 0xFF000000;
						continue;
					}
					int aPix = 0xFF000000;
					for(int aShift = 16;aShift >= 0;aShift -= 8) {
						double aM = sobel(aIn, y*aW+x, aW, aShift);
						aPix |= Math.min(255, (int)(aM/SCALE)) << aShift;
					}
					aO[y*aW+x] = aPix;
				}
			}
		});
		return aOut;
	}

	/**
	 * The same on a float image (HDR processing): each layer in the values of the image (1 = SDR white), magnitude /
	 * SCALE, values above 1 kept (edges of the highlights brighter), opaque, black border
	 */
	BufferedImage processAwtHdr(BufferedImage aBI) {
		final int aW = aBI.getWidth(), aH = aBI.getHeight();
		final int aB = aBI.getRaster().getNumBands();
		final float[] aIn = aBI.getRaster().getPixels(0, 0, aW, aH, (float[])null);
		BufferedImage aOut = com.cubaix.TDenlive.utils.ImageUtils.createHdr(aW, aH);
		final float[] aO = ((java.awt.image.DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		Par.rows(aH, (aY0, aY1) -> {
			for(int y = aY0;y < aY1;y++) {
				for(int x = 0;x < aW;x++) {
					int o = (y*aW+x)*4;
					aO[o+3] = 1f;
					if(x == 0 || y == 0 || x == aW-1 || y == aH-1) {
						continue;
					}
					for(int c = 0;c < 3;c++) {
						aO[o+c] = (float)(sobel(aIn, y*aW+x, aW, aB, Math.min(c, aB-1))/SCALE);
					}
				}
			}
		});
		return aOut;
	}

	/** Former filter, kept as it is for AutoAligner / AutoDepthmap (their results depend on it) */
	public int[] filterRGBAll( int width, int height, int[] rgbPixels ){
		int[] newPixels = new int[height*width];
		long sum1, sum2;
		double sum;
		int r, g, b;

		// First and last rows are black.
		try{
			for ( int col = 0; col < width; ++col ){
				newPixels[0 * width + col] = 0xff000000;
				newPixels[(height - 1) * width + col] = 0xff000000;
			}
		} catch (RuntimeException e) { throw e; }
		try {
			for ( int row = 1; row < height - 1; ++row ){
				// First and last columns are black too.
				newPixels[row * width + 0] = 0xff000000;
				newPixels[row * width + width - 1] = 0xff000000;
				// The real pixels.
				for ( int col = 1; col < width - 1; ++col ){
					sum1 =
							rgbPixels[(row - 1) * width + col + 1]>>16&0xFF -
						rgbPixels[(row - 1) * width + col - 1]>>16&0xFF +
					2 * (
							rgbPixels[row * width + col + 1] >>16&0xFF -
							rgbPixels[row * width + col - 1] >>16&0xFF
							) +
					rgbPixels[(row + 1) * width + col + 1]>>16&0xFF -
					rgbPixels[(row + 1) * width + col - 1] >>16&0xFF;
					sum2 = (
							rgbPixels[(row + 1) * width + col - 1]>>16&0xFF +
							2 *  rgbPixels[(row + 1) * width + col]>>16&0xFF +
							rgbPixels[(row + 1) * width + col + 1]>>16&0xFF
							) - (
									rgbPixels[(row - 1) * width + col - 1]>>16&0xFF +
									2 *  rgbPixels[(row - 1) * width + col]>>16&0xFF +
									rgbPixels[(row - 1) * width + col + 1]>>16&0xFF
									);
					sum = Math.sqrt( (double) ( sum1*sum1 + sum2*sum2 ) ) / SCALE;
					r = Math.min( (int) sum, 255 );

					sum1 =
							rgbPixels[(row - 1) * width + col + 1]>>8&0xFF -
							rgbPixels[(row - 1) * width + col - 1]>>8&0xFF +
							2 * (
									rgbPixels[row * width + col + 1]>>8&0xFF -
									rgbPixels[row * width + col - 1]>>8&0xFF
									) +
							rgbPixels[(row + 1) * width + col + 1]>>8&0xFF -
							rgbPixels[(row + 1) * width + col - 1]>>8&0xFF;
					sum2 = (
									rgbPixels[(row + 1) * width + col - 1]>>8&0xFF +
									2 *  rgbPixels[(row + 1) * width + col]>>8&0xFF +
									rgbPixels[(row + 1) * width + col + 1]>>8&0xFF
									) - (
											rgbPixels[(row - 1) * width + col - 1]>>8&0xFF +
											2 *  rgbPixels[(row - 1) * width + col]>>8&0xFF +
											rgbPixels[(row - 1) * width + col + 1]>>8&0xFF
											);
					
					sum = Math.sqrt( (double) ( sum1*sum1 + sum2*sum2 ) ) / SCALE;
					g = Math.min( (int) sum, 255 );

					sum1 =
									rgbPixels[(row - 1) * width + col + 1]&0xFF -
									rgbPixels[(row - 1) * width + col - 1]&0xFF +
									2 * (
											rgbPixels[row * width + col + 1]&0xFF -
											rgbPixels[row * width + col - 1]&0xFF
											) +
									rgbPixels[(row + 1) * width + col + 1]&0xFF -
									rgbPixels[(row + 1) * width + col - 1]&0xFF;
					sum2 = (
									rgbPixels[(row + 1) * width + col - 1]&0xFF +
									2 *  rgbPixels[(row + 1) * width + col]&0xFF +
									rgbPixels[(row + 1) * width + col + 1]&0xFF
									) - (
											rgbPixels[(row - 1) * width + col - 1]&0xFF +
											2 *  rgbPixels[(row - 1) * width + col]&0xFF +
											rgbPixels[(row - 1) * width + col + 1]&0xFF
											);
					sum = Math.sqrt( (double) ( sum1*sum1 + sum2*sum2 ) ) / SCALE;
					b = Math.min( (int) sum, 255 );

					r = b = g = (r+g+b)/3;

					newPixels[row * width + col] =
									0xff000000 | ( r << 16 ) | ( g << 8 ) | b;
				}
			}
		} 
		catch (RuntimeException e)
		{ throw e; }
		return newPixels;
	}

	/** Magnitude of the Sobel gradient at the pixel aP of ARGB pixels (layer at aShift) */
	static double sobel(int[] aIn, int aP, int aW, int aShift) {
		int a = (aIn[aP-aW-1] >> aShift) & 0xFF, b = (aIn[aP-aW] >> aShift) & 0xFF, c = (aIn[aP-aW+1] >> aShift) & 0xFF;
		int d = (aIn[aP-1] >> aShift) & 0xFF, f = (aIn[aP+1] >> aShift) & 0xFF;
		int g = (aIn[aP+aW-1] >> aShift) & 0xFF, h = (aIn[aP+aW] >> aShift) & 0xFF, i = (aIn[aP+aW+1] >> aShift) & 0xFF;
		return magnitude(a, b, c, d, f, g, h, i);
	}

	/** Magnitude of the Sobel gradient at the pixel aP of float pixels of aB bands (band aC) */
	static double sobel(float[] aIn, int aP, int aW, int aB, int aC) {
		double a = aIn[(aP-aW-1)*aB+aC], b = aIn[(aP-aW)*aB+aC], c = aIn[(aP-aW+1)*aB+aC];
		double d = aIn[(aP-1)*aB+aC], f = aIn[(aP+1)*aB+aC];
		double g = aIn[(aP+aW-1)*aB+aC], h = aIn[(aP+aW)*aB+aC], i = aIn[(aP+aW+1)*aB+aC];
		return magnitude(a, b, c, d, f, g, h, i);
	}

	/** a b c / d . f / g h i */
	static double magnitude(double a, double b, double c, double d, double f, double g, double h, double i) {
		double aGx = c-a+2*(f-d)+i-g;
		double aGy = g+2*h+i-(a+2*b+c);
		return Math.sqrt(aGx*aGx+aGy*aGy);
	}
}
