package com.cubaix.TDenlive.processors;

import com.cubaix.TDenlive.utils.Par;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferFloat;
import java.awt.image.DataBufferInt;
import java.util.Vector;

import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.depth.ComputedDepthmap;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.processors.Chromakey.Key;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class DepthmapStereo extends Processor {
	class Key{
		double d = 0;
		double x = 0;
		double p = 0;
		//Mix of the depth map on the source before the conversion (0: source, 1: depth map)
		double m = 0;
		long time = 0;
		boolean blackIsFront = true;
		Clip depthmapClipMedia = null;
	}
	Vector<Key> keys = new Vector<Key>();
	//Depth maps computed for the clip (see depth.DepthConverter), null if none
	public ComputedDepthmap computed = null;
	//Show the depth map instead of the result on the monitor (not when rendering, not saved)
	public boolean showDepth = false;
	//Holes of the conversion left transparent, neither interpolated nor inpainted (monitor and rendering; saved when set)
	public boolean showHoles = false;
	//Recolorization: each view takes the color layers it lacks (an anaglyph imported) from the other view, at the
	//pixel given by the depth maps (setting of the clip, saved), see depth.Recolorizer; the conversion and its hole
	//filling then work on the recolorized views
	public boolean recolor = false;
	//Anaglyph converted as it is (not recolorized): its holes filled (interpolation / AI) on the recolorized views,
	//then given back with the color layers of each view (convertRecolorFilled(), option of the clip)
	public boolean recolorFill = false;
	final com.cubaix.TDenlive.depth.Recolorizer recolorizer = new com.cubaix.TDenlive.depth.Recolorizer();
	//The same for the pass at the time of the right view of a clip shifted after its conversion (Processor.passKey):
	//its fit of the image before follows its own times
	final com.cubaix.TDenlive.depth.Recolorizer recolorizerRight = new com.cubaix.TDenlive.depth.Recolorizer();

	com.cubaix.TDenlive.depth.Recolorizer recolorizer() {
		return PASS_RIGHT.equals(passKey) ? recolorizerRight : recolorizer;
	}
	//Holes filled by an inpainting model instead of the interpolation (option, saved), see Inpainting
	public Inpainting inpainting = new Inpainting(this, aT -> {
		Key aK = getInterKeyGT(aT);
		return aK.d+";"+aK.x+";"+aK.p+";"+aK.m+";"+aK.blackIsFront+";"+(aK.depthmapClipMedia == null ? (computed != null) : aK.depthmapClipMedia.getMedia().UID)+(recolor ? ";recolor" : "")+(!recolor && recolorFill ? ";recolorFill" : "");
	});
	
	public DepthmapStereo(TDenlive aTDe,Media aTargetMedia) {
		super(aTDe,aTargetMedia);
		//Always the first processor after the TimeController (see Clip.placeDepthProcessor())
		isUnmovable = true;
		isExpended = true;
		keys.add(new Key());
	}

	@Override
	public String getClassName() {return "DepthmapStereo";}
	
	@Override
	public int openProject(Vector<XmlObject> aOs, int o) throws Exception {
		keys.clear();
		boolean[] aHasComputed = {false};
		for(;o < aOs.size();o++) {
			XmlObject aO = aOs.elementAt(o);
			if(aO instanceof XmlTag) {
				XmlTag aT = (XmlTag)aO;
				if("/DepthmapStereo".equalsIgnoreCase(aT.tagName)) {
					if(aHasComputed[0]) {
						attachComputed();
					}
					return o;
				}
				if(ComputedDepthmap.read(aOs, o, aT.tagName, aHasComputed)) {
					continue;
				}
				if("d".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.add(new Key());
					keys.lastElement().d = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("x".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().x = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("p".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().p = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("m".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().m = Double.parseDouble(aOs.elementAt(o).text);
				}
				if("time".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().time = Long.parseLong(aOs.elementAt(o).text);
				}
				if("inpaint".equalsIgnoreCase(aT.tagName)) {
					o++;
					inpainting.setOldOption(Boolean.parseBoolean(aOs.elementAt(o).text));
				}
				if("recolor".equalsIgnoreCase(aT.tagName)) {
					o++;
					recolor = Boolean.parseBoolean(aOs.elementAt(o).text);
				}
				if("recolorFill".equalsIgnoreCase(aT.tagName)) {
					o++;
					recolorFill = Boolean.parseBoolean(aOs.elementAt(o).text);
				}
				if("showHoles".equalsIgnoreCase(aT.tagName)) {
					o++;
					showHoles = Boolean.parseBoolean(aOs.elementAt(o).text);
				}
				if("inpaintModes".equalsIgnoreCase(aT.tagName)) {
					o++;
					inpainting.setModesText(aOs.elementAt(o).text);
				}
				if("blackIsFront".equalsIgnoreCase(aT.tagName)) {
					o++;
					keys.lastElement().blackIsFront = Boolean.parseBoolean(aOs.elementAt(o).text);
				}
				if("depthmapClipMedia".equalsIgnoreCase(aT.tagName)) {
					o++;
					long aMediaId = Long.parseLong(aOs.elementAt(o).text);
					if(aMediaId >= 0) {
						keys.lastElement().depthmapClipMedia = ((Clip)targetMedia).addPairedClip(tde.mediaList.getMediaByUID(aMediaId), 1);
					}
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
		aSB.append("						<DepthmapStereo>\n");
		for(Key aK : keys) {
			aSB.append("							<d>" + aK.d + "</d>\n");
			aSB.append("							<x>" + aK.x + "</x>\n");
			aSB.append("							<p>" + aK.p + "</p>\n");
			aSB.append("							<m>" + aK.m + "</m>\n");
			aSB.append("							<time>" + aK.time + "</time>\n");
			aSB.append("							<blackIsFront>" + aK.blackIsFront + "</blackIsFront>\n");
			aSB.append("							<depthmapClipMedia>" + (aK.depthmapClipMedia == null ? -1 : aK.depthmapClipMedia.getMedia().UID) + "</depthmapClipMedia>\n");
		}
		if(recolor) {
			aSB.append("							<recolor>true</recolor>\n");
		}
		if(recolorFill) {
			aSB.append("							<recolorFill>true</recolorFill>\n");
		}
		if(showHoles) {
			aSB.append("							<showHoles>true</showHoles>\n");
		}
		if(inpainting.enabled) {
			aSB.append("							<inpaintModes>" + inpainting.modesText() + "</inpaintModes>\n");
		}
		if(computed != null) {
			computed.save(aSB, "							");
		}
		aSB.append("						</DepthmapStereo>\n");
	}

	/**
	 * Depth maps computed for the clip (replace the previous ones)
	 */
	public void setComputed(ComputedDepthmap aCD) {
		if(computed != null) {
			computed.detach();
		}
		computed = aCD;
	}

	@Override
	public void removed() {
		setComputed(null);
	}

	/**
	 * The depth maps computed before for the media of the clip (files next to it), if still there
	 */
	public void attachComputed() {
		try {
			setComputed(ComputedDepthmap.attach(tde, (Clip)targetMedia));
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	@Override
	void setDescr() {
		name = tde.gui.lngs.get("Processor.DepthmapStereo");
		icon = "arrowParallax.gif";
	}

	public boolean isZero() {
		return false;
//		for(Key aK : keys) {
//			if(!(aK.x == 0 && aK.d == 0)) {
//				return false;
//			}
//		}
//		return true; 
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

	public double getP(int aKey) {
		return key(aKey).p;
	}

	public void setP(int aKey,double p) {
		warnNextAlignments();
		key(aKey).p = p;
	}

	public double getD(int aKey) {
		return key(aKey).d;
	}

	public void setD(int aKey,double y) {
		warnNextAlignments();
		key(aKey).d = y;
	}

	public double getM(int aKey) {
		return key(aKey).m;
	}

	public void setM(int aKey,double m) {
		key(aKey).m = m;
	}

	public boolean getBlackIsFront(int aKey) {
		return key(aKey).blackIsFront;
	}

	public void setBlackIsFront(int aKey,boolean aBlackIsFront) {
		warnNextAlignments();
		key(aKey).blackIsFront = aBlackIsFront;
	}
	
	public long getTime(int aKey) {
		return key(aKey).time;
	}

	public void setDepthmapClipMedia(int aKey,String aUID) {
		warnNextAlignments();
		Clip aOld = key(aKey).depthmapClipMedia;
		Media aMedia = aUID.trim().isEmpty() ? null : tde.mediaList.getMediaByUID(Long.parseLong(aUID));
		key(aKey).depthmapClipMedia = aMedia == null ? null : ((Clip)targetMedia).addPairedClip(aMedia, 1);
		//The paired clip of the previous media, unless another key (copied from this one) still uses it
		if(aOld != null) {
			for(Key aK : keys) {
				if(aK.depthmapClipMedia == aOld) {
					return;
				}
			}
			((Clip)targetMedia).removePairedClip(aOld);
		}
	}
	
	/**
	 * True if a key uses aMedia (of the media list) as depth map
	 */
	@Override
	public String usesMediaKind(Media aMedia) {
		return usesDepthMedia(aMedia) ? "DepthMap" : null;
	}

	public boolean usesDepthMedia(Media aMedia) {
		for(Key aK : keys) {
			if(aK.depthmapClipMedia != null && aK.depthmapClipMedia.getMedia() == aMedia) {
				return true;
			}
		}
		return false;
	}

	/**
	 * aMedia leaves the media list: the keys that use it as depth map no longer have their own
	 */
	public void releaseDepthMedia(Media aMedia) {
		for(int k = 0;k < keys.size();k++) {
			Clip aC = keys.elementAt(k).depthmapClipMedia;
			if(aC != null && aC.getMedia() == aMedia) {
				setDepthmapClipMedia(k, "");
			}
		}
	}

	public Clip getDepthmapClipMedia(int aKey) {
		return key(aKey).depthmapClipMedia;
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
						if(tde.gui.processorGUI != null) {
							tde.gui.processorGUI.setProcessors(((Clip)targetMedia).getProcessors());
						}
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
					aInter.d = aKey.d;
					aInter.x = aKey.x;
					aInter.p = aKey.p;
					aInter.m = aKey.m;
					aInter.time = aTime;
					aInter.blackIsFront = aKey.blackIsFront;
					aInter.depthmapClipMedia = aKey.depthmapClipMedia;
					return aInter;
				}
				Key aNext = keys.elementAt(k+1);
				Key aInter = new Key();
				double aFact = (aTime-aKey.time)/(double)(aNext.time-aKey.time);
				aInter.d = aKey.d*(1.0-aFact)+aNext.d*aFact;
				aInter.x = aKey.x*(1.0-aFact)+aNext.x*aFact;
				aInter.p = aKey.p*(1.0-aFact)+aNext.p*aFact;
				aInter.m = aKey.m*(1.0-aFact)+aNext.m*aFact;
				aInter.time = aTime;
				aInter.blackIsFront = aKey.blackIsFront;
				aInter.depthmapClipMedia = aKey.depthmapClipMedia;
				return aInter;
			}
		}
		//??
		Key aKey = keys.firstElement();
		Key aInter = new Key();
		aInter.d = aKey.d;
		aInter.x = aKey.x;
		aInter.p = aKey.p;
		aInter.m = aKey.m;
		aInter.time = aTime;
		aInter.blackIsFront = aKey.blackIsFront;
		aInter.depthmapClipMedia = aKey.depthmapClipMedia;
		return aInter;
	}
	
	@Override
	public void process2Awt(Media aMedia,int aProcessingMode,long aTime) {
		if(isZero()) {
			return;
		}
		try {
			//Inpainting of the holes: what to do, time of the parameters (rounded to the frames on the monitor)
			//Holes left transparent (rendering too): no model, no filling carried from the image before
			final boolean aShowHoles = showHoles;
			Inpainting.Plan aPlan = aShowHoles ? Inpainting.Plan.NONE : inpainting.plan(aProcessingMode);
			long aKT = inpainting.snap(aTime, aProcessingMode);
			long aStartMS = System.currentTimeMillis();
			inpainting.beginFrame();
			Key aKey = getInterKeyGT(aKT);
			//Depth maps of the key, else the computed ones: one per view
			ComputedDepthmap aCD = computed;
			Clip aDC = aKey.depthmapClipMedia != null ? aKey.depthmapClipMedia : (aCD != null ? aCD.clip : null);
			if(aDC == null) {
				return;
			}
			if(aCD != null && aDC == aCD.clip && targetMedia instanceof Clip && !aCD.covers((Clip)targetMedia, aTime)) {
				//Beyond the part computed of an interrupted depth map: not converted
				return;
			}
			BufferedImage aBISrcL = aMedia.getWorkLeft(aProcessingMode,aTime);
			BufferedImage aBISrcR = aMedia.getWorkRight(aProcessingMode,aTime);
			BufferedImage aBIDML = ImageUtils.fitTo(aDC.getWorkLeft(aProcessingMode,aTime), aBISrcL);
			BufferedImage aBIDMR = ImageUtils.fitTo(aDC.getWorkRight(aProcessingMode,aTime), aBISrcR);
			if(showDepth && aProcessingMode != TDConfig.PROCESSING_MODE_RENDER) {
				aMedia.setWorkLeft(aBIDML);
				aMedia.setWorkRight(aBIDMR);
				return;
			}
			//Views recolorized (the layers missing in one view taken from the other by the depth maps)
			if(recolor) {
				BufferedImage[] aRec = recolorizer().recolor(aBISrcL, aBISrcR, aBIDML, aBIDMR, aKey.blackIsFront, aKT);
				if(aRec != null) {
					aBISrcL = aRec[0];
					aBISrcR = aRec[1];
					//Pixels without homologue erased: holes of the conversion (skipped by the depth maps)
					aBIDML = com.cubaix.TDenlive.depth.Recolorizer.maskDepth(aBIDML, aRec[0]);
					aBIDMR = com.cubaix.TDenlive.depth.Recolorizer.maskDepth(aBIDMR, aRec[1]);
				}
			}
			//Depth maps mixed on the sources, then converted
			BufferedImage aBIL = Depthmap.mixDepth(aBISrcL, aBIDML, aKey.m);
			BufferedImage aBIR = Depthmap.mixDepth(aBISrcR, aBIDMR, aKey.m);
			//Anaglyph not recolorized: its holes filled on the recolorized views (the AI and the interpolation see the
			//colors of the scene, not one color layer), then given back with the layers of each view only
			BufferedImage[] aRecPair = null;
			if(!recolor && recolorFill && !showDepth && !aShowHoles) {
				BufferedImage[] aRec = recolorizer().recolor(aBISrcL, aBISrcR, aBIDML, aBIDMR, aKey.blackIsFront, aKT);
				if(aRec != null) {
					aRecPair = new BufferedImage[] {Depthmap.mixDepth(aRec[0], aBIDML, aKey.m), Depthmap.mixDepth(aRec[1], aBIDMR, aKey.m)
							//Their depth maps: the erased pixels are holes there (a superset of the holes of the views)
							, com.cubaix.TDenlive.depth.Recolorizer.maskDepth(aBIDML, aRec[0]), com.cubaix.TDenlive.depth.Recolorizer.maskDepth(aBIDMR, aRec[1])};
				}
			}
			final BufferedImage[] aRP = aRecPair;
			final boolean[] aLayersL = aRP == null ? null : com.cubaix.TDenlive.depth.Recolorizer.layers(aBISrcL);
			final boolean[] aLayersR = aRP == null ? null : com.cubaix.TDenlive.depth.Recolorizer.layers(aBISrcR);
			final BufferedImage aDMLF = aBIDML, aDMRF = aBIDMR;
			Par.Task aThL = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aProcessedBIL = aShowHoles ? withHoles(aBIL, aDMLF, aProcessingMode, aKT, true)
							: aRP != null ? convertRecolorFilled(aBIL, aRP[0], aRP[2], aDMLF, aProcessingMode, aKT, true, aPlan, aLayersL)
							: (tde.config.processingHdr[aProcessingMode]?
							processAwtHdr(aBIL,aDMLF,aProcessingMode,aKT,true,aPlan,null):
								processAwtImage(aBIL,aDMLF,aProcessingMode,aKT,true,aPlan,null));
					aMedia.setWorkLeft(aProcessedBIL);
				}
			});
			aThL.start();
			Par.Task aThR = new Par.Task(new Runnable() {
				@Override
				public void run() {
					BufferedImage aProcessedBIR = aShowHoles ? withHoles(aBIR, aDMRF, aProcessingMode, aKT, false)
							: aRP != null ? convertRecolorFilled(aBIR, aRP[1], aRP[3], aDMRF, aProcessingMode, aKT, false, aPlan, aLayersR)
							: (tde.config.processingHdr[aProcessingMode]?
									processAwtHdr(aBIR,aDMRF,aProcessingMode,aKT,false,aPlan,null):
										processAwtImage(aBIR,aDMRF,aProcessingMode,aKT,false,aPlan,null));
					aMedia.setWorkRight(aProcessedBIR);
				}
			});
			aThR.start();
			aThL.join();
			aThR.join();
			inpainting.endFrame(aProcessingMode, System.currentTimeMillis()-aStartMS);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	/**
	 * Conversion of a view of an anaglyph (aBI: its own color layers aLayers) whose holes are filled on its recolorized
	 * version aRec (same depth map, so the same holes): the recolorized view converted and filled as planned (the
	 * interpolation, or the AI on colors), and its hole pixels given to the conversion of the view with only its own
	 * layers (the others at 0, as in the anaglyph view)
	 */
	BufferedImage convertRecolorFilled(BufferedImage aBI,BufferedImage aRec,BufferedImage aRecDM,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL,Inpainting.Plan aPlan,boolean[] aLayers) {
		boolean aHdr = tde.config.processingHdr[aProcessingMode];
		int aW = aBI.getWidth(), aH = aBI.getHeight();
		boolean[] aHoles = new boolean[aW*aH];
		BufferedImage aOut = aHdr ? processAwtHdr(aBI, aDM, aProcessingMode, aTime, aIsL, Inpainting.Plan.NONE, aHoles, false)
				: processAwtImage(aBI, aDM, aProcessingMode, aTime, aIsL, Inpainting.Plan.NONE, aHoles, false);
		if(!Inpainting.hasHoles(aHoles)) {
			carryOut(aOut, aHdr, aProcessingMode, aTime, aIsL, aHoles);
			return aOut;
		}
		BufferedImage aRecOut = aHdr ? processAwtHdr(aRec, aRecDM, aProcessingMode, aTime, aIsL, aPlan, null, false)
				: processAwtImage(aRec, aRecDM, aProcessingMode, aTime, aIsL, aPlan, null, false);
		if(aRecOut.getWidth() != aW || aRecOut.getHeight() != aH) {
			carryOut(aOut, aHdr, aProcessingMode, aTime, aIsL, aHoles);
			return aOut;
		}
		if(aHdr) {
			float[] aO = ((DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
			float[] aR = ((DataBufferFloat)aRecOut.getRaster().getDataBuffer()).getData();
			for(int p = 0;p < aHoles.length;p++) {
				if(aHoles[p]) {
					for(int c = 0;c < 3;c++) {
						aO[4*p+c] = aLayers[c] ? aR[4*p+c] : 0f;
					}
					aO[4*p+3] = aR[4*p+3];
				}
			}
		}
		else {
			int[] aO = ((DataBufferInt)aOut.getRaster().getDataBuffer()).getData();
			int[] aR = ((DataBufferInt)aRecOut.getRaster().getDataBuffer()).getData();
			int aMask = 0xFF000000|(aLayers[0] ? 0xFF0000 : 0)|(aLayers[1] ? 0xFF00 : 0)|(aLayers[2] ? 0xFF : 0);
			for(int p = 0;p < aHoles.length;p++) {
				if(aHoles[p]) {
					aO[p] = aR[p] & aMask;
				}
			}
		}
		carryOut(aOut, aHdr, aProcessingMode, aTime, aIsL, aHoles);
		return aOut;
	}

	/**
	 * View converted without any filling (interpolation, model, carry), its holes transparent (alpha 0)
	 */
	BufferedImage withHoles(BufferedImage aBI,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL) {
		boolean aHdr = tde.config.processingHdr[aProcessingMode];
		boolean[] aHoles = new boolean[aBI.getWidth()*aBI.getHeight()];
		BufferedImage aOut = aHdr ? processAwtHdr(aBI, aDM, aProcessingMode, aTime, aIsL, Inpainting.Plan.HOLES, aHoles, false)
				: processAwtImage(aBI, aDM, aProcessingMode, aTime, aIsL, Inpainting.Plan.HOLES, aHoles, false);
		if(aOut.getWidth()*aOut.getHeight() != aHoles.length) {
			return aOut;
		}
		if(aHdr) {
			float[] aO = ((DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
			for(int p = 0;p < aHoles.length;p++) {
				if(aHoles[p]) {
					aO[4*p] = aO[4*p+1] = aO[4*p+2] = aO[4*p+3] = 0f;
				}
			}
		}
		else {
			int[] aO = ((DataBufferInt)aOut.getRaster().getDataBuffer()).getData();
			for(int p = 0;p < aHoles.length;p++) {
				if(aHoles[p]) {
					aO[p] = 0;
				}
			}
		}
		return aOut;
	}

	void carryOut(BufferedImage aOut,boolean aHdr,int aProcessingMode,long aTime,boolean aIsL,boolean[] aHoles) {
		inpainting.carry(aProcessingMode, aIsL, aTime, aOut.getWidth(), aOut.getHeight(), aHoles,
				aHdr ? null : ((DataBufferInt)aOut.getRaster().getDataBuffer()).getData(),
				aHdr ? ((DataBufferFloat)aOut.getRaster().getDataBuffer()).getData() : null);
	}

	BufferedImage processAwtImage(BufferedImage aBI,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL,Inpainting.Plan aPlan,boolean[] aHolesOut) {
		return processAwtImage(aBI, aDM, aProcessingMode, aTime, aIsL, aPlan, aHolesOut, true);
	}

	/**
	 * aCarry: the F -> F+1 carry of the filling (Inpainting.carry()) done here (not for the intermediate images of
	 * convertRecolorFilled(), which carries its result)
	 */
	BufferedImage processAwtImage(BufferedImage aBI,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL,Inpainting.Plan aPlan,boolean[] aHolesOut,boolean aCarry) {
		int aWidth = aBI.getWidth();
		int aHeight = aBI.getHeight();
		BufferedImage aFBI = ImageUtils.createImage(aWidth, aHeight);

		Key aKey = getInterKeyGT(aTime);

		int[] aDB = ((DataBufferInt)aBI.getRaster().getDataBuffer()).getData();
		int[] aDMDB = ((DataBufferInt)aDM.getRaster().getDataBuffer()).getData();
		int[] aFDB = ((DataBufferInt)aFBI.getRaster().getDataBuffer()).getData();
		//Pixels filled by the interpolation of the edges of the holes, for the inpainting model
		//(aHolesOut: the caller wants them, the model or not)
		boolean[] aHoles = aHolesOut != null ? aHolesOut : new boolean[aWidth*aHeight];
		//Side of the foreground of the holes (Inpainting.side(), weighted by their lengths)
		long aSide = 0;
		
		int aHoleThX = 10+(int)(3*Math.abs(aKey.x));//(int)Math.sqrt(aWidth/1280.0);
		double aHoleThZ = 0.02/Math.sqrt(aWidth/1280.0);//Remark: 0,007843=2*1/255 = two depthmap layers
		
		//Min/Max
		double aMin = 1.0;
		double aMax = 0.0;
		for(int p = 0;p < aDMDB.length;p++) {
			int aDMPix = aDMDB[p];
			double aDMAlpha = (aDMPix>>24) & 0xFF;//Alpha
			double aDMR = (int)((aDMPix>>16) & 0xFF);//Red
			double aDMG = (int)((aDMPix>>8) & 0xFF);//Green
			double aDMB = (int)(aDMPix & 0xFF);//Blue

			if(aDMAlpha < 255) {
				//Nothing here, not a fully opaque depthmap
				continue;
			}

			double aD = (aDMR+aDMG+aDMB)/(3.0*255);
			if(aD < aMin) {
				aMin = aD;
			}
			if(aD > aMax) {
				aMax = aD;
			}
		}
		for(int y = 0;y<aHeight;y++) {
			//Reverse
			boolean[] aSteep = Depthmap.steep(aDMDB, y, aWidth, aMin, aMax);
			double[] aDLineZ = new double[aWidth];
			double[] aDLineA = new double[aWidth];
			double[] aLineZSrc = new double[aWidth];
			int aLastX = -1;
			int aLastAlpha = 0;
			int aLastR = 0;
			int aLastG = 0;
			int aLastB = 0;
			for(int x = 0;x<aWidth;x++) {
				int aDMPix = aDMDB[y*aWidth+x];
				double aDMA = (aDMPix>>24) & 0xFF;//Alpha
				double aDMR = (int)((aDMPix>>16) & 0xFF);//Red
				double aDMG = (int)((aDMPix>>8) & 0xFF);//Green
				double aDMB = (int)(aDMPix & 0xFF);//Blue

				if(aDMA < 255) {
					//Nothing here, not a fully opaque depthmap
					continue;
				}

				if(aSteep[x]) {
					//Steep horizontal gradient of the depth map (an edge): a hole, nothing moved there
					continue;
				}

				//Z in [0,1]: 0 = the nearest point, at the screen plane (zero parallax), everything else behind
				double aZ = (aKey.blackIsFront?1:-1)*((((aDMR+aDMG+aDMB)/(3.0*255))-aMin)/(aMax-aMin)-0.5)+0.5;
				double aDx = -(int)(((aIsL?-1:+1)*(aKey.d*aZ)/4.0+aKey.x*aZ)
						*aWidth)
						;
				aDx += aKey.p*aZ*(aWidth/2.0 - (x+aDx));
				int aXd = (int)(x+aDx);

				if(aXd < 0 || aXd >= aWidth) {
					//Out
					continue;
				}
				
				double aDMTZ = aDLineZ[aXd];
				double aDMTA = aDLineA[aXd];//Alpha

				if(aDMTA <= 0.0) {
					//Nothing already here, set it
					aDLineZ[aXd] = aZ;
					aDLineA[aXd] = aDMA;
					aFDB[y*aWidth+aXd] = aDB[y*aWidth+x];
				}
				else {
					//Test Z position
					if(aZ < aDMTZ) {
						//Overlap
						aDLineZ[aXd] = aZ;
						aDLineA[aXd] = aDMA;
						aFDB[y*aWidth+aXd] = aDB[y*aWidth+x];
					}
				}

				int aPix = aFDB[y*aWidth+aXd];
				int aAlpha = (aPix>>24) & 0xFF;//Alpha
				int aR = (int)((aPix>>16) & 0xFF);//Red
				int aG = (int)((aPix>>8) & 0xFF);//Green
				int aB = (int)(aPix & 0xFF);//Blue

				//Interpolate small hole
				if(aLastX >= 0 && Math.abs(aLastX-aXd) >= 2 && 
						(Math.abs(aLastX-aXd) <= aHoleThX || Math.abs(aDLineZ[aLastX]-aDLineZ[aXd]) <= aHoleThZ)) {
					int aBegX = Math.min(aLastX,aXd);
					int aEndX = Math.max(aLastX,aXd);
					double aDMBZ = aDLineZ[aBegX];
					double aDMBA = aDLineA[aBegX];//Alpha
					double aDMEZ = aDLineZ[aEndX];
					double aDMBR = aLastX<aXd?aLastR:aR;
					double aDMBG = aLastX<aXd?aLastG:aG;
					double aDMBB = aLastX<aXd?aLastB:aB;

					double aDMEA = aDLineA[aEndX];//Alpha
					double aDMER = aLastX<aXd?aR:aLastR;
					double aDMEG = aLastX<aXd?aG:aLastG;
					double aDMEB = aLastX<aXd?aB:aLastB;

					for(int ix = aBegX+1;ix <= aEndX - 1;ix++) {
						double aDMXZ = aDLineZ[ix];//aDMDB[y*aWidth+x];
						double aDMXA = aDLineA[ix];//Alpha

						double aDMIA = (aDMBA*(aEndX - ix)+aDMEA*(ix - aBegX))/((double)(aEndX - aBegX));
						double aDMIZ = (aDMBZ*(aEndX - ix)+aDMEZ*(ix - aBegX))/((double)(aEndX - aBegX));

						if(aDMXA <= 0 || aDMIZ < aDMXZ) {
							aDLineZ[ix] = aDMIZ;
							aDLineA[ix] = aDMIA;
							
							int aAlphaN = (int)((aDMBA*(aEndX - ix)+aDMEA*(ix - aBegX))/((double)(aEndX - aBegX)));
							int aRN = (int)((aDMBR*(aEndX - ix)+aDMER*(ix - aBegX))/((double)(aEndX - aBegX)));
							int aGN = (int)((aDMBG*(aEndX - ix)+aDMEG*(ix - aBegX))/((double)(aEndX - aBegX)));
							int aBN = (int)((aDMBB*(aEndX - ix)+aDMEB*(ix - aBegX))/((double)(aEndX - aBegX)));
							//With the inpainting model: a hole for it (the depth stays interpolated: nothing behind shows through)
							aFDB[y*aWidth+ix] = aPlan != Inpainting.Plan.NONE ? 0 : (aAlphaN<<24)|(aRN<<16)|(aGN<<8)|aBN;
						}
					}
				}

				aLastX = aXd;
				aLastAlpha = aAlpha;
				aLastR = aR;
				aLastG = aG;
				aLastB = aB;
			}
			//Interpolate large hole
//			aLastX = -1;
//			for(int x = 0;x<aWidth;x++) {
//				double aDMZ = aDLineZ[x];//aDMDB[y*aWidth+x];
//				double aDMA = aDLineA[x];//Alpha
//
//				if(aDMA > 0.0) {
//					//Something here
//					if(aLastX >= 0 && aLastX < x - 1) {
//						//Interpolate
//						for(int ix = aLastX+1;ix < x;ix++) {
//							double aDMLZ = aDLineZ[aLastX];//aDMDB[y*aWidth+x];
//							double aDMLA = aDLineA[aLastX];//Alpha
//
//							double aDMIA = (aDMLA*(x - ix)+aDMA*(ix - aLastX))/((double)(x - aLastX));
//							double aDMIZ = (aDMLZ*(x - ix)+aDMZ*(ix - aLastX))/((double)(x - aLastX));
//							aDLineZ[ix] = aDMIZ;
//							aDLineA[ix] = aDMIA;
//						}
//					}
//					//Store
//					aLastX = x;
//					continue;
//				}
//			}
//
//			//Projection
//			for(int x = 0;x<aWidth;x++) {
//				double aDMZ = aDLineZ[x];//aDMDB[y*aWidth+x];
//				double aDMA = aDLineA[x];//Alpha
//
//				if(aDMA <= 0.0) {
//					//Nothing here
//					aFDB[y*aWidth+x] = 0;
//					continue;
//				}
//
//				double aDx = (int)(((aIsL?-1:+1)*(aKey.d*aDMZ)/4.0+aKey.x*aDMZ)
//						*aWidth)
//						;
//				aDx -= aKey.p*aDMZ*(aWidth/2.0 - x);
//				int aXd = (int)(x+aDx);
//
//				if(aXd < 0 || aXd >= aWidth) {
//					//Out
//					aFDB[y*aWidth+x] = 0;
//					continue;
//				}
//
//				int aPix = aDB[y*aWidth+aXd];
//				aFDB[y*aWidth+x] = aPix;
//			}
			//Interpolate
			aLastX = -1;
			for(int x = 0;x<aWidth;x++) {
				int aPix = aFDB[y*aWidth+x];
				int aAlpha = (aPix>>24) & 0xFF;//Alpha
				int aR = (int)((aPix>>16) & 0xFF);//Red
				int aG = (int)((aPix>>8) & 0xFF);//Green
				int aB = (int)(aPix & 0xFF);//Blue

				if(aAlpha > 0.0) {
					//Something here
					if(aLastX >= 0 && aLastX < x - 1) {
						if(aHoles != null) {
							aSide += (x-aLastX-1)*Inpainting.side(aDLineZ[aLastX], aDLineZ[x]);
						}
						//Interpolate
						for(int ix = aLastX+1;ix < x;ix++) {
							if(aHoles != null) {
								aHoles[y*aWidth+ix] = true;
							}
							int aAlphaN = (int)((aLastAlpha*(x - ix)+aAlpha*(ix - aLastX))/((double)(x - aLastX)));
							int aRN = (int)((aLastR*(x - ix)+aR*(ix - aLastX))/((double)(x - aLastX)));
							int aGN = (int)((aLastG*(x - ix)+aG*(ix - aLastX))/((double)(x - aLastX)));
							int aBN = (int)((aLastB*(x - ix)+aB*(ix - aLastX))/((double)(x - aLastX)));
							aFDB[y*aWidth+ix] = (aAlphaN<<24)|(aRN<<16)|(aGN<<8)|aBN;
						}
					}
					//Store
					aLastX = x;
					aLastAlpha = aAlpha;
					aLastR = aR;
					aLastG = aG;
					aLastB = aB;
					continue;
				}
			}
		}

		if(aPlan != Inpainting.Plan.NONE && aPlan != Inpainting.Plan.HOLES && Inpainting.hasHoles(aHoles)) {
			//Holes filled by the inpainting model instead of the interpolation (see Inpainting); none: the model is
			//neither loaded nor run, nothing cached
			inpainting.fill(aPlan, inpainting.frame(aDB, aDMDB, aWidth, aHeight, aTime, aIsL, aSide < 0, aProcessingMode), aFDB, aWidth, aHeight, aHoles);
		}
		if(aCarry) {
			inpainting.carry(aProcessingMode, aIsL, aTime, aWidth, aHeight, aHoles, aFDB, null);
		}
		return aFBI;
	}

	BufferedImage processAwtHdr(BufferedImage aBI,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL,Inpainting.Plan aPlan,boolean[] aHolesOut) {
		return processAwtHdr(aBI, aDM, aProcessingMode, aTime, aIsL, aPlan, aHolesOut, true);
	}

	BufferedImage processAwtHdr(BufferedImage aBI,BufferedImage aDM,int aProcessingMode,long aTime,boolean aIsL,Inpainting.Plan aPlan,boolean[] aHolesOut,boolean aCarry) {
		int aWidth = aBI.getWidth();
		int aHeight = aBI.getHeight();
		BufferedImage aFBI = ImageUtils.createHdr(aWidth, aHeight);

		Key aKey = getInterKeyGT(aTime);

		float[] aDB = ((DataBufferFloat)aBI.getRaster().getDataBuffer()).getData();
		float[] aDMDB = ((DataBufferFloat)aDM.getRaster().getDataBuffer()).getData();
		float[] aFDB = ((DataBufferFloat)aFBI.getRaster().getDataBuffer()).getData();
		//Pixels filled by the interpolation of the edges of the holes, for the inpainting model
		//(aHolesOut: the caller wants them, the model or not)
		boolean[] aHoles = aHolesOut != null ? aHolesOut : new boolean[aWidth*aHeight];
		//Side of the foreground of the holes (Inpainting.side(), weighted by their lengths)
		long aSide = 0;

		int aHoleThX = 10+(int)(3*Math.abs(aKey.x));//(int)Math.sqrt(aWidth/1280.0);
		double aHoleThZ = 0.02/Math.sqrt(aWidth/1280.0);//Remark: 0,007843=2*1/255 = two depthmap layers

		//Min/Max
		double aMin = 1.0;
		double aMax = 0.0;
		for(int x = 0;x<aWidth;x++) {
			for(int y = 0;y<aHeight;y++) {
				double aDMR = aDMDB[y*aWidth*4+x*4];//Red
				double aDMG = aDMDB[y*aWidth*4+x*4+1];//Green
				double aDMB = aDMDB[y*aWidth*4+x*4+2];//Blue
				double aDMA = aDMDB[y*aWidth*4+x*4+3];//Alpha

				if(aDMA < 1.0) {
					//Nothing here
					continue;
				}

				double aD = (aDMR+aDMG+aDMB)/3.0;
				if(aD < aMin) {
					aMin = aD;
				}
				if(aD > aMax) {
					aMax = aD;
				}
			}
		}
		for(int y = 0;y<aHeight;y++) {
			//Reverse
			boolean[] aSteep = Depthmap.steep(aDMDB, y, aWidth, aMin, aMax);
			double[] aDLineZ = new double[aWidth];
			double[] aDLineA = new double[aWidth];
			int aLastX = -1;
			double aLastAlpha = 0;
			double aLastR = 0;
			double aLastG = 0;
			double aLastB = 0;
			for(int x = 0;x<aWidth;x++) {
				double aDMR = aDMDB[y*aWidth*4+x*4];//Red
				double aDMG = aDMDB[y*aWidth*4+x*4+1];//Green
				double aDMB = aDMDB[y*aWidth*4+x*4+2];//Blue
				double aDMA = aDMDB[y*aWidth*4+x*4+3];//Alpha

				if(aDMA < 1.0) {
					//Nothing here
					continue;
				}

				if(aSteep[x]) {
					//Steep horizontal gradient of the depth map (an edge): a hole, nothing moved there
					continue;
				}

				//Z in [0,1]: 0 = the nearest point, at the screen plane (zero parallax), everything else behind
				double aZ = (aKey.blackIsFront?1:-1)*((((aDMR+aDMG+aDMB)/3.0)-aMin)/(aMax-aMin)-0.5)+0.5;
				double aDx = -(int)(((aIsL?-1:+1)*(aKey.d*aZ)/4.0+aKey.x*aZ)
						*aWidth)
						;
				int aXd = (int)(x+aDx);

				if(aXd < 0 || aXd >= aWidth) {
					//Out
					continue;
				}

				double aDMTZ = aDLineZ[aXd];
				double aDMTA = aDLineA[aXd];//Alpha

				if(aDMTA <= 0.0) {
					//Nothing already here, set it
					aDLineZ[aXd] = aZ;
					aDLineA[aXd] = aDMA;
					aFDB[y*aWidth*4+aXd*4] = aDB[y*aWidth*4+x*4];
					aFDB[y*aWidth*4+aXd*4+1] = aDB[y*aWidth*4+x*4+1];
					aFDB[y*aWidth*4+aXd*4+2] = aDB[y*aWidth*4+x*4+2];
					aFDB[y*aWidth*4+aXd*4+3] = aDB[y*aWidth*4+x*4+3];
				}
				else {
					//Test Z position
					if(aZ < aDMTZ) {
						//Overlap
						aDLineZ[aXd] = aZ;
						aDLineA[aXd] = aDMA;
						aFDB[y*aWidth*4+aXd*4] = aDB[y*aWidth*4+x*4];
						aFDB[y*aWidth*4+aXd*4+1] = aDB[y*aWidth*4+x*4+1];
						aFDB[y*aWidth*4+aXd*4+2] = aDB[y*aWidth*4+x*4+2];
						aFDB[y*aWidth*4+aXd*4+3] = aDB[y*aWidth*4+x*4+3];
					}
				}

				double aR = aFDB[y*aWidth*4+aXd*4];
				double aG = aFDB[y*aWidth*4+aXd*4+1];
				double aB = aFDB[y*aWidth*4+aXd*4+2];
				double aAlpha = aFDB[y*aWidth*4+aXd*4+3];
				
				//Interpolate small hole
				if(aLastX >= 0 && Math.abs(aLastX-aXd) >= 2 && 
						Math.abs(aLastX-aXd) <= aHoleThX
						&& Math.abs(aDLineZ[aLastX]-aDLineZ[aXd]) <= aHoleThZ) {
					int aBegX = aLastX<aXd?aLastX:aXd;
					int aEndX = aLastX<aXd?aXd:aLastX;
					double aDMBZ = aDLineZ[aBegX];
					double aDMBA = aDLineA[aBegX];//Alpha
					double aDMBR = aLastX<aXd?aLastR:aR;
					double aDMBG = aLastX<aXd?aLastG:aG;
					double aDMBB = aLastX<aXd?aLastB:aB;

					double aDMEZ = aDLineZ[aEndX];
					double aDMEA = aDLineA[aEndX];//Alpha
					double aDMER = aLastX<aXd?aR:aLastR;
					double aDMEG = aLastX<aXd?aG:aLastG;
					double aDMEB = aLastX<aXd?aB:aLastB;

					for(int ix = aBegX+1;ix <= aEndX - 1;ix++) {
						double aDMXZ = aDLineZ[ix];//aDMDB[y*aWidth+x];
						double aDMXA = aDLineA[ix];//Alpha

						double aDMIA = (aDMBA*(aEndX - ix)+aDMEA*(ix - aBegX))/((double)(aEndX - aBegX));
						double aDMIZ = (aDMBZ*(aEndX - ix)+aDMEZ*(ix - aBegX))/((double)(aEndX - aBegX));

						if(aDMXA <= 0 || aDMIZ < aDMXZ) {
							aDLineZ[ix] = aDMIZ;
							aDLineA[ix] = aDMIA;
							
							double aAlphaN = ((aDMBA*(aEndX - ix)+aDMEA*(ix - aBegX))/((double)(aEndX - aBegX)));
							double aRN = ((aDMBR*(aEndX - ix)+aDMER*(ix - aBegX))/((double)(aEndX - aBegX)));
							double aGN = ((aDMBG*(aEndX - ix)+aDMEG*(ix - aBegX))/((double)(aEndX - aBegX)));
							double aBN = ((aDMBB*(aEndX - ix)+aDMEB*(ix - aBegX))/((double)(aEndX - aBegX)));
							//With the inpainting model: a hole for it (the depth stays interpolated: nothing behind shows through)
							aFDB[y*aWidth*4+ix*4] = aPlan != Inpainting.Plan.NONE ? 0 : (float)aRN;
							aFDB[y*aWidth*4+ix*4+1] = aPlan != Inpainting.Plan.NONE ? 0 : (float)aGN;
							aFDB[y*aWidth*4+ix*4+2] = aPlan != Inpainting.Plan.NONE ? 0 : (float)aBN;
							aFDB[y*aWidth*4+ix*4+3] = aPlan != Inpainting.Plan.NONE ? 0 : (float)aAlphaN;
						}
					}
				}

				aLastX = aXd;
				aLastAlpha = aAlpha;
				aLastR = aR;
				aLastG = aG;
				aLastB = aB;
			}
			//Interpolate large hole
//			aLastX = -1;
//			for(int x = 0;x<aWidth;x++) {
//				double aDMZ = aDLineZ[x];//aDMDB[y*aWidth+x];
//				double aDMA = aDLineA[x];//Alpha
//
//				if(aDMA > 0.0) {
//					//Something here
//					if(aLastX >= 0 && aLastX < x - 1) {
//						//Interpolate
//						for(int ix = aLastX+1;ix < x;ix++) {
//							double aDMLZ = aDLineZ[aLastX];//aDMDB[y*aWidth+x];
//							double aDMLA = aDLineA[aLastX];//Alpha
//
//							double aDMIA = (aDMLA*(x - ix)+aDMA*(ix - aLastX))/((double)(x - aLastX));
//							double aDMIZ = (aDMLZ*(x - ix)+aDMZ*(ix - aLastX))/((double)(x - aLastX));
//							aDLineZ[ix] = aDMIZ;
//							aDLineA[ix] = aDMIA;
//						}
//					}
//					//Store
//					aLastX = x;
//					continue;
//				}
//			}
//
//			//Projection
//			for(int x = 0;x<aWidth;x++) {
//				double aDMZ = aDLineZ[x];//aDMDB[y*aWidth+x];
//				double aDMA = aDLineA[x];//Alpha
//
//				if(aDMA <= 0.0) {
//					//Nothing here
//					aFDB[y*aWidth*4+x*4] = 0;
//					aFDB[y*aWidth*4+x*4+1] = 0;
//					aFDB[y*aWidth*4+x*4+2] = 0;
//					aFDB[y*aWidth*4+x*4+3] = 0;
//					continue;
//				}
//
//				int aDx = (int)((aIsL?-1+aKey.x:+1+aKey.x)*
//						(aKey.d*aDMZ)
//						*aWidth
//						/4.0)
//						;
//
//				if((x+aDx) < 0 || (x+aDx) >= aWidth) {
//					//Out
//					aFDB[y*aWidth*4+x*4] = 0;
//					aFDB[y*aWidth*4+x*4+1] = 0;
//					aFDB[y*aWidth*4+x*4+2] = 0;
//					aFDB[y*aWidth*4+x*4+3] = 0;
//					continue;
//				}
//
//				aFDB[y*aWidth*4+x*4] = aDB[y*aWidth*4+(x+aDx)*4];
//				aFDB[y*aWidth*4+x*4+1] = aDB[y*aWidth*4+(x+aDx)*4+1];
//				aFDB[y*aWidth*4+x*4+2] = aDB[y*aWidth*4+(x+aDx)*4+2];
//				aFDB[y*aWidth*4+x*4+3] = aDB[y*aWidth*4+(x+aDx)*4+3];
//			}
			//Interpolate
			aLastX = -1;
			for(int x = 0;x<aWidth;x++) {
				double aAlpha = aFDB[y*aWidth*4+x*4+3];//Alpha
				double aR = aFDB[y*aWidth*4+x*4];//Red
				double aG = aFDB[y*aWidth*4+x*4+1];//Green
				double aB = aFDB[y*aWidth*4+x*4+2];//Blue

				if(aAlpha > 0.0) {
					//Something here
					if(aLastX >= 0 && aLastX < x - 1) {
						if(aHoles != null) {
							aSide += (x-aLastX-1)*Inpainting.side(aDLineZ[aLastX], aDLineZ[x]);
						}
						//Interpolate
						for(int ix = aLastX+1;ix < x;ix++) {
							if(aHoles != null) {
								aHoles[y*aWidth+ix] = true;
							}
							double aAlphaN = ((aLastAlpha*(x - ix)+aAlpha*(ix - aLastX))/((double)(x - aLastX)));
							double aRN = ((aLastR*(x - ix)+aR*(ix - aLastX))/((double)(x - aLastX)));
							double aGN = ((aLastG*(x - ix)+aG*(ix - aLastX))/((double)(x - aLastX)));
							double aBN = ((aLastB*(x - ix)+aB*(ix - aLastX))/((double)(x - aLastX)));
							aFDB[y*aWidth*4+ix*4] = (float)aRN;
							aFDB[y*aWidth*4+ix*4+1] = (float)aGN;
							aFDB[y*aWidth*4+ix*4+2] = (float)aBN;
							aFDB[y*aWidth*4+ix*4+3] = (float)aAlphaN;
						}
					}
					//Store
					aLastX = x;
					aLastAlpha = aAlpha;
					aLastR = aR;
					aLastG = aG;
					aLastB = aB;
					continue;
				}
			}
		}

		if(aPlan != Inpainting.Plan.NONE && aPlan != Inpainting.Plan.HOLES && Inpainting.hasHoles(aHoles)) {
			//Holes filled by the inpainting model instead of the interpolation (see Inpainting); none: the model is
			//neither loaded nor run, nothing cached
			inpainting.fill(aPlan, inpainting.frame(aDB, aDMDB, aWidth, aHeight, aTime, aIsL, aSide < 0, aProcessingMode), aFDB, aWidth, aHeight, aHoles);
		}
		if(aCarry) {
			inpainting.carry(aProcessingMode, aIsL, aTime, aWidth, aHeight, aHoles, null, aFDB);
		}
		return aFBI;
	}
}
