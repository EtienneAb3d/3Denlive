package com.cubaix.TDenlive.processors;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Vector;

import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.xml.XmlObject;

public abstract class Mixer extends Processor {
	double zoom = 1.0;
	double x = 0.0;
	double y = 0.0;
	double lastW = 16;
	double lastH = 9;
	double lastSizedW = 16;
	double lastSizedH = 9;
	//Side of the squares of the checkerboard behind the work preview (pixels of the screen)
	static final int CHECKER_CELL = 5;
	
	public Mixer(TDenlive aTDe, Media aTargetMedia) {
		super(aTDe, aTargetMedia);
	}

	public double getZoom() {
		return zoom;
	}

	public void setZoom(double zoom) {
		this.zoom = zoom;
	}

	public double getX() {
		return x;
	}

	public void setX(double x) {
		this.x = x;
	}

	public double getY() {
		return y;
	}

	public void setY(double y) {
		this.y = y;
	}

	public double getLastW() {
		return lastW;
	}

	public double getLastH() {
		return lastH;
	}

	public double getLastSizedW() {
		return lastSizedW;
	}

	public double getLastSizedH() {
		return lastSizedH;
	}

	/**
	 * Number of views of the frame side by side in the mixed image
	 */
	public int getNbViews() {
		return 1;
	}

	/**
	 * Eye shown in a view: -1 left, 1 right, 0 both (anaglyph...)
	 */
	public int getViewEye(int aView) {
		return 0;
	}

	/**
	 * New mixer of the same kind and mode (default zoom and position)
	 */
	public abstract Mixer copyMode();

	/**
	 * Mixed image of the left and right images (not HDR), fitted in aTargetSize
	 */
	public abstract Image mix2Swt(BufferedImage aLI,BufferedImage aRI,int aProcessingMode,Rectangle aTargetSize);

	/**
	 * Same as mix2Swt(), as bands converted on all the cores (SwtStrips); by default one band
	 */
	public com.cubaix.TDenlive.utils.SwtStrips mix2SwtStrips(BufferedImage aLI,BufferedImage aRI,int aProcessingMode,Rectangle aTargetSize) {
		Image aI = mix2Swt(aLI, aRI, aProcessingMode, aTargetSize);
		return aI == null ? null : com.cubaix.TDenlive.utils.SwtStrips.of(aI);
	}

	/**
	 * Same as process2Swt(), as bands (SwtStrips): mix2SwtStrips() of the final images, one band in HDR
	 */
	public com.cubaix.TDenlive.utils.SwtStrips process2SwtStrips(Media aMedia,int aProcessingMode,Rectangle aTargetSize,long aTime) {
		if(tde.config.processingHdr[aProcessingMode]) {
			Image aI = process2Swt(aMedia, aProcessingMode, aTargetSize, aTime);
			return aI == null ? null : com.cubaix.TDenlive.utils.SwtStrips.of(aI);
		}
		return mix2SwtStrips(aMedia.getFinalLeft(aProcessingMode,aTime), aMedia.getFinalRight(aProcessingMode,aTime), aProcessingMode, aTargetSize);
	}

	/**
	 * True if mix2Hdr() can show this mode: views side by side or a single eye (not the anaglyphs / interlaced)
	 */
	public boolean canMixHdr() {
		return getNbViews() == 2 || getViewEye(0) != 0;
	}

	/**
	 * The views of the mode (side by side or a single eye) fitted in aTargetSize, zoom and position of the mixer, as a
	 * float image (ImageUtils.createHdr()) whose values above 1 are kept (HDR display of the monitor: HdrSurface); null
	 * if !canMixHdr()
	 */
	public BufferedImage mix2Hdr(BufferedImage aLI,BufferedImage aRI,int aProcessingMode,Rectangle aTargetSize) {
		if(!canMixHdr() || aLI == null || aRI == null) {
			return null;
		}
		final int aNb = getNbViews();
		final int aW = aLI.getWidth();
		final int aH = aLI.getHeight();
		double aFact = Math.min(aTargetSize.width/(double)(aNb*aW), aTargetSize.height/(double)aH);
		final int aWidth = (int)(aW*aFact);
		final int aHeight = (int)(aH*aFact);
		if(aWidth <= 0 || aHeight <= 0) {
			return null;
		}
		lastW = aW;
		lastH = aH;
		lastSizedW = aWidth;
		lastSizedH = aHeight;
		BufferedImage aOut = ImageUtils.createHdr(aWidth*aNb, aHeight);
		float[] aO = ((java.awt.image.DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		for(int v = 0;v < aNb;v++) {
			BufferedImage aSrc = getViewEye(v) > 0 ? aRI : aLI;
			//Each view in its own image: a zoomed view does not overflow into the other one
			BufferedImage aV = viewHdr(aSrc, aProcessingMode, aWidth, aHeight);
			float[] aD = ((java.awt.image.DataBufferFloat)aV.getRaster().getDataBuffer()).getData();
			final int aOff = v*aWidth;
			for(int y = 0;y < aHeight;y++) {
				System.arraycopy(aD, y*aWidth*4, aO, (y*aWidth*aNb+aOff)*4, aWidth*4);
			}
		}
		return aOut;
	}

	/**
	 * The part of the view aSrc shown (zoom and position of the mixer, as resize()) as a float image aWidth x aHeight,
	 * values above 1 kept, over the checkerboard in the WORK mode
	 */
	BufferedImage viewHdr(BufferedImage aSrc,int aProcessingMode,int aWidth,int aHeight) {
		int aW = aSrc.getWidth(), aH = aSrc.getHeight();
		double aSX = x*aW+aW*0.5*(1.0-1.0/zoom), aSY = y*aH+aH*0.5*(1.0-1.0/zoom);
		java.awt.geom.AffineTransform aAT = java.awt.geom.AffineTransform.getScaleInstance(aWidth*zoom/aW, aHeight*zoom/aH);
		aAT.translate(-aSX, -aSY);
		BufferedImage aV = ImageUtils.createHdr(aWidth, aHeight);
		if(aProcessingMode == TDConfig.PROCESSING_MODE_WORK) {
			ImageUtils.checkerBck(aV, CHECKER_CELL);
		}
		com.cubaix.TDenlive.utils.FloatDraw.draw(aV, aSrc, aAT, 1f);
		return aV;
	}

	public void resize(BufferedImage aBI,BufferedImage aSizedBI,int aProcessingMode
			,int aW,int aH,int aSizedW,int aSizedH) {
		lastW = aW;
		lastH = aH;
		lastSizedW = aSizedW;
		lastSizedH = aSizedH;
		if(aProcessingMode == TDConfig.PROCESSING_MODE_WORK) {
			//Work preview: the image is drawn over a fixed checkerboard, to see the transparencies
			//not filled (and the missing parts on the margins), black otherwise
			ImageUtils.checkerBck(aSizedBI, CHECKER_CELL);
		}
		Graphics2D aGL2 = (Graphics2D)aSizedBI.getGraphics();
		if(!tde.config.fastMode || aProcessingMode == TDConfig.PROCESSING_MODE_RENDER) {
			aGL2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
			aGL2.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
		}
		//Display: a float image (HDR) clamped (Java2D wraps the values above 1)
		aGL2.drawImage(com.cubaix.TDenlive.utils.FloatDraw.clamped(aBI),0,0,aSizedW,aSizedH
				,(int)(x*aW+aW*0.5*(1.0-1.0/zoom)),(int)(y*aH+aH*0.5*(1.0-1.0/zoom))
				,(int)(x*aW+aW*0.5*(1.0-1.0/zoom)+aW/zoom), (int)(y*aH+aH*0.5*(1.0-1.0/zoom)+aH/zoom),null);
		aGL2.dispose();
	}
}
