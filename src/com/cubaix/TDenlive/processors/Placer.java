package com.cubaix.TDenlive.processors;

import com.cubaix.TDenlive.utils.Par;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Vector;

import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class Placer extends Processor implements Simulable {
	class Key{
		double x = 0;
		double y = 0;
		double scale = 1.0;
		long time = 0;
	}
	Vector<Key> keys = new Vector<Key>();
	
	public Placer(TDenlive aTDe,Media aTargetMedia) {
		super(aTDe,aTargetMedia);
		isExpended = true;
		keys.add(new Key());
	}

	@Override
	public String getClassName() {return "Placer";}
	
	@Override
	public int openProject(Vector<XmlObject> aOs, int o) throws Exception {
		keys.clear();
		for(;o < aOs.size();o++) {
			XmlObject aO = aOs.elementAt(o);
			if(aO instanceof XmlTag) {
				XmlTag aT = (XmlTag)aO;
				if("/Placer".equalsIgnoreCase(aT.tagName)) {
					return o;
				}
				if("x".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.add(new Key());
					keys.lastElement().x = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("y".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().y = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("scale".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().scale = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("time".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().time = Long.parseLong(aOs.elementAt(o).text);
				}
			}
		}
		if(keys.size() <= 0) {
			keys.add(new Key());
		}
		return o;
	}
	
	@Override
	public void saveProject(StringBuffer aSB) throws Exception {
		aSB.append("						<Placer>\n");
		for(Key aK : keys) {
			aSB.append("							<x>" + aK.x + "</x>\n");
			aSB.append("							<y>" + aK.y + "</y>\n");
			aSB.append("							<scale>" + aK.scale + "</scale>\n");
			aSB.append("							<time>" + aK.time + "</time>\n");
		}
		aSB.append("						</Placer>\n");
	}

	@Override
	void setDescr() {
		name = tde.gui.lngs.get("Processor.Placer");
		icon = "move.gif";
	}

	public boolean isZero() {
		for(Key aK : keys) {
			if(!(aK.x == 0 && aK.y == 0 && aK.scale == 1.0)) {
				return false;
			}
		}
		return true; 
	}
	
	public int getNbKeys() {
		return keys.size();
	}
	
	public int addKeyGT(long aTime){
		if(aTime < ((Clip)targetMedia).getStartTimeMS() || keyTime(aTime) <= 0 || aTime > ((Clip)targetMedia).getStartTimeMS() + ((Clip)targetMedia).getDurationMS()) {
			//Can't insert outside
			return -1;
		}
		Key aKey = getInterKeyGT(aTime);
		for(int k = keys.size() - 1;k >= 0;k--) {
			Key aK = keys.elementAt(k);
			if(aK.time <= aKey.time) {
				keys.add(k+1, aKey);
				return k+1;
			}
		}
		//??
		keys.add(aKey);
		return 0;
	}
	
	public void deleteKey(int aKey) {
		//Can't delete first
		if(aKey <= 0 || aKey >= keys.size()) {
			return;
		}
		keys.remove(aKey);
	}
	
	public int getPrevKeyGT(long aTime){
		long aT = keyTime(aTime);
		for(int k = keys.size() - 1;k >= 0;k--) {
			Key aK = keys.elementAt(k);
			if(aK.time <= aT) {
				return k;
			}
		}
		//No key before
		return -1;
	}
	
	public int getNextKeyGT(long aTime){
		long aT = keyTime(aTime);
		for(int k = 0;k < keys.size();k++) {
			Key aK = keys.elementAt(k);
			if(aK.time > aT) {
				return k;
			}
		}
		//No key after
		return -1;
	}
	
	public double getX(int aKey) {
		return key(aKey).x;
	}

	public void setX(int aKey,double x) {
		warnNextAlignments();
		key(aKey).x = x;
	}

	public double getY(int aKey) {
		return key(aKey).y;
	}

	public void setY(int aKey,double y) {
		warnNextAlignments();
		key(aKey).y = y;
	}

	public double getScale(int aKey) {
		return key(aKey).scale;
	}

	public void setScale(int aKey,double scale) {
		warnNextAlignments();
		key(aKey).scale = scale;
	}
	
	public long getTime(int aKey) {
		return key(aKey).time;
	}

	public void warnNextAlignments() {
		//Changing the placement will alter next alignments !
		boolean aSawMe = false;
		for(Processor aP : ((Clip)targetMedia).getProcessors()) {
			if(this == aP) {
				aSawMe = true;
			}
			if(aSawMe && 
					(aP instanceof StereoAligner
							|| aP instanceof Cropper)
					&& !aP.isWarning) {
				aP.isWarning = true;
				tde.gui.display.asyncExec(new Runnable() {
					@Override
					public void run() {
						//Force refresh
						tde.gui.processorGUI.setProcessors(((Clip)targetMedia).getProcessors());
					}
				});
			}
		}
	}
	
	@Override
	public Image process2Swt(Media aMedia,int aProcessingMode,Rectangle aTargetSize,long aTime) {
		// TODO Auto-generated method stub
		return null;
	}

	/** Values interpolated at the time cursor, for the display (index DISPLAY_KEY, UI thread only) */
	Key displayKey = null;

	@Override
	public boolean setDisplayKeyGT(long aTime) {
		try {
			displayKey = getInterKeyGT(aTime);
		}
		catch(Throwable t) {
			displayKey = null;
		}
		return displayKey != null;
	}

	/** The key aKey, or the display key */
	Key key(int aKey) {
		return aKey == DISPLAY_KEY && displayKey != null ? displayKey : keys.elementAt(aKey);
	}

	Key getInterKeyGT(long aTimePos){
		long aTime = keyTime(aTimePos);
		for(int k = keys.size()-1;k >= 0;k--) {
			Key aKey = keys.elementAt(k);
			if(aKey.time <= aTime) {
				if(k == keys.size()-1) {
					Key aInter = new Key();
					aInter.x = aKey.x;
					aInter.y = aKey.y;
					aInter.scale = aKey.scale;
					aInter.time = aTime;
					return aInter;
				}
				Key aNext = keys.elementAt(k+1);
				Key aInter = new Key();
				double aFact = (aTime-aKey.time)/(double)(aNext.time-aKey.time);
				aInter.x = aKey.x*(1.0-aFact)+aNext.x*aFact;
				aInter.y = aKey.y*(1.0-aFact)+aNext.y*aFact;
				aInter.scale = aKey.scale*(1.0-aFact)+aNext.scale*aFact;
				aInter.time = aTime;
				return aInter;
			}
		}
		//??
		Key aKey = keys.firstElement();
		Key aInter = new Key();
		aInter.x = aKey.x;
		aInter.y = aKey.y;
		aInter.scale = aKey.scale;
		aInter.time = aTime;
		return aInter;
	}
	
	@Override
	public AffineTransform getGeometry(int aEye,long aTime,int aProcessingMode,int aInW,int aInH,int[] aOutSize) {
		if(isZero()) {
			return super.getGeometry(aEye, aTime, aProcessingMode, aInW, aInH, aOutSize);
		}
		//Same as process2Awt()
		int aWidthOut = (int)(tde.config.outRatio*tde.config.processingResValues[aProcessingMode]);
		int aHeightOut = tde.config.processingResValues[aProcessingMode];
		aOutSize[0] = aWidthOut;
		aOutSize[1] = aHeightOut;
		Key aKey = getInterKeyGT(aTime);
		AffineTransform aAT = new AffineTransform();
		aAT.translate(aKey.x * (aWidthOut+aInW*aKey.scale)/2,aKey.y * (aHeightOut+aInH*aKey.scale)/2);
		aAT.translate(aInW/2.0, aInH/2.0);
		aAT.scale(aKey.scale, aKey.scale);
		aAT.translate(-aInW/2.0, -aInH/2.0);
		return aAT;
	}

	@Override
	public String stateAt(int aProcessingMode,long aTime) {
		if(isZero()) {
			return "0";
		}
		Key aK = getInterKeyGT(aTime);
		return aK.x+","+aK.y+","+aK.scale;
	}

	@Override
	public void process2Awt(Media aMedia,int aProcessingMode,long aTime) {
		if(isZero()) {
			return;
		}
		try {
			Par.Task aThL = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aBIL = aMedia.getWorkLeft(aProcessingMode,aTime);
					int aWidth = aBIL.getWidth();
					int aHeight = aBIL.getHeight();
					int aWidthOut = (int)(tde.config.outRatio*tde.config.processingResValues[aProcessingMode]);
					int aHeightOut = tde.config.processingResValues[aProcessingMode];
					BufferedImage aProcessedBIL = ImageUtils.createImage(aWidthOut,aHeightOut,tde.config.processingHdr[aProcessingMode]);
					Graphics2D aGL2 = (Graphics2D)aProcessedBIL.getGraphics();
					Key aKey = getInterKeyGT(aTime);
					AffineTransform aATL = new AffineTransform();
					aATL.translate(aKey.x * (aWidthOut+aWidth*aKey.scale)/2,aKey.y * (aHeightOut+aHeight*aKey.scale)/2);
					aATL.translate(aWidth/2.0, aHeight/2.0);
					aATL.scale(aKey.scale, aKey.scale);
					aATL.translate(-aWidth/2.0, -aHeight/2.0);
					if(!tde.config.fastMode || aProcessingMode == TDConfig.PROCESSING_MODE_RENDER) {
						aGL2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
						aGL2.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
					}
					com.cubaix.TDenlive.utils.FloatDraw.draw(aGL2, aProcessedBIL, aBIL, aATL, 1f);
					aGL2.dispose();
					aMedia.setWorkLeft(aProcessedBIL);
				}
			});
			aThL.start();
			Par.Task aThR = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aBIR = aMedia.getWorkRight(aProcessingMode,aTime);
					int aWidth = aBIR.getWidth();
					int aHeight = aBIR.getHeight();
					int aWidthOut = (int)(tde.config.outRatio*tde.config.processingResValues[aProcessingMode]);
					int aHeightOut = tde.config.processingResValues[aProcessingMode];
					BufferedImage aProcessedBIR = ImageUtils.createImage(aWidthOut,aHeightOut,tde.config.processingHdr[aProcessingMode]);
					Graphics2D aGR2 = (Graphics2D)aProcessedBIR.getGraphics();
					AffineTransform aATR = new AffineTransform();
					Key aKey = getInterKeyGT(aTime);
					aATR.translate(aKey.x * (aWidthOut+aWidth*aKey.scale)/2,aKey.y * (aHeightOut+aHeight*aKey.scale)/2);
					aATR.translate(aWidth/2.0, aHeight/2.0);
					aATR.scale(aKey.scale, aKey.scale);
					aATR.translate(-aWidth/2.0, -aHeight/2.0);
					if(!tde.config.fastMode || aProcessingMode == TDConfig.PROCESSING_MODE_RENDER) {
						aGR2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
						aGR2.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
					}
					com.cubaix.TDenlive.utils.FloatDraw.draw(aGR2, aProcessedBIR, aBIR, aATR, 1f);
					aGR2.dispose();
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


	/** Slider S (-10000..10000) -> scale, as PlacerGUI */
	public static double bar2Scale(int aValue) {
		if(aValue <= 0) {
			return Math.pow(((aValue/10000.0)+1.0),2.0);
		}
		return 1.0+(Math.pow(((aValue/10000.0)+1.0),10.0)-1.0)/10;
	}

	public static int scale2bar(double aValue) {
		if(aValue <= 1) {
			return (int)((Math.pow(aValue,1/2.0)-1.0)*10000);
		}
		return (int)((Math.pow(((aValue-1.0)*10)+1.0,1/10.0)-1.0)*10000);
	}

	@Override
	public String[][] tools() {
		return new String[][] {
			{"fit", "fill=<0..1>", "USE IT for a goal of size (\"half of the screen\": 0.5): the value of the slider S for "
				+"which the image takes that part of the frame (its larger side), with X / Y of that time"},
			{"box", "s=<list> (and x=, y= sliders; the others: the values at that time)", "for each value of the sliders "
				+"S / X / Y: where the image is in the frame (x, y, w, h in % of the frame) and whether it goes out of it"},
		};
	}

	/** Box of the content of an input image of aInW x aInH (content box aC) placed by (aX, aY, aS) in the frame */
	double[] placed(int aInW,int aInH,int[] aC,double aX,double aY,double aS) {
		//The frame of the montage, as process2Awt() (the image entering it comes from the monitor, WORK mode)
		int aHO = tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK];
		int aWO = (int)(tde.config.outRatio*aHO);
		double aTX = aX*(aWO+aInW*aS)/2+aInW/2.0, aTY = aY*(aHO+aInH*aS)/2+aInH/2.0;
		double aX0 = aTX+(aC[0]-aInW/2.0)*aS, aY0 = aTY+(aC[1]-aInH/2.0)*aS;
		double aW = aC[2]*aS, aH = aC[3]*aS;
		return new double[] {100*aX0/aWO, 100*aY0/aHO, 100*aW/aWO, 100*aH/aHO};
	}

	@Override
	public String callTool(String aName,java.util.Map<String,String> aArgs,long aTime,java.util.function.Supplier<BufferedImage> aInput) throws Exception {
		BufferedImage aIn = aInput.get();
		if(aIn == null) {
			throw new Exception("no image entering the Placer at that time");
		}
		int aInW = aIn.getWidth(), aInH = aIn.getHeight();
		int[] aC = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(aIn);
		if(aC == null) {
			return "the image entering the Placer is empty";
		}
		Key aK = getInterKeyGT(aTime);
		if("fit".equals(aName)) {
			double aFill = aArgs.get("fill") == null ? 0.9 : Double.parseDouble(aArgs.get("fill"));
			if(aFill > 1.5) {
				aFill /= 100;
			}
			double[] aB1 = placed(aInW, aInH, aC, 0, 0, 1);
			double aS = aFill*100/Math.max(aB1[2], aB1[3]);
			int aBar = scale2bar(aS);
			double[] aB = placed(aInW, aInH, aC, aK.x, aK.y, bar2Scale(aBar));
			return "S="+aBar+String.format(java.util.Locale.ROOT, " (scale %.2f): x %.0f, y %.0f, w %.0f, h %.0f %% of the frame", bar2Scale(aBar),
					aB[0], aB[1], aB[2], aB[3])+(aB[0] < 0 || aB[1] < 0 || aB[0]+aB[2] > 100 || aB[1]+aB[3] > 100 ? ", GOES OUT OF THE FRAME" : ", inside");
		}
		if("box".equals(aName)) {
			java.util.List<Double> aSs = Simulable.values(aArgs.get("s"));
			if(aSs.isEmpty()) {
				aSs.add((double)scale2bar(aK.scale));
			}
			java.util.List<Double> aXs = Simulable.values(aArgs.get("x")), aYs = Simulable.values(aArgs.get("y"));
			StringBuilder aSB = new StringBuilder();
			for(double aSV : aSs) {
				double aX = aXs.isEmpty() ? aK.x : aXs.get(0)/10000.0, aY = aYs.isEmpty() ? aK.y : -aYs.get(0)/10000.0;
				double[] aB = placed(aInW, aInH, aC, aX, aY, bar2Scale((int)aSV));
				aSB.append(aSB.length() > 0 ? "; " : "").append("S=").append((int)aSV).append(String.format(java.util.Locale.ROOT,
						": x %.0f, y %.0f, w %.0f, h %.0f %%", aB[0], aB[1], aB[2], aB[3]))
					.append(aB[0] < 0 || aB[1] < 0 || aB[0]+aB[2] > 100 || aB[1]+aB[3] > 100 ? ", GOES OUT OF THE FRAME" : ", inside");
			}
			return aSB.toString();
		}
		throw new Exception("no tool "+aName);
	}
}
