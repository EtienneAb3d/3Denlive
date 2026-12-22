package com.cubaix.TDenlive.processors;

import java.util.Vector;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

/**
 * Time shift between the left and the right views of a video clip, with key frames: the two views of the media are
 * read at two different times (Clip.reBuild() -> StereoMovie.reBuild(..., aShift)), before all the processors, so
 * that the alignment and the other processors work on the shifted views. With a 2D -> stereo conversion before it
 * (an active depth processor: Depthmap, DepthmapStereo, Scene3D, Clip.convertsBeforeShift()), the shift comes after the
 * conversion: the clip converted at the time of each view, the left view of the conversion at the time of the left
 * view, its right view at the time of the right view (Clip.reBuildConverted()).
 * The value of a key (parameter "shift", ms, -MAX_MS..MAX_MS, linear between the keys) is the time of the right view
 * minus the time of the left one: positive, the right view shows a later image of the video. Which view leaves the
 * time of the clip (and of its sound) is a setting of the clip, not keyed (view): the right one, the left one, or
 * both by half (50 / 50). The shift is applied by whole frames of the file read (StereoMovie.viewTimes()): the
 * final rendering by frames of the video, the monitor by frames of its work copy (1/15 s).
 * Its panel (GUI/processors/ViewTimeShiftGUI) has a logarithmic slider from 1 frame of the video to 1 s, each way.
 * On a 2D video, the right view = the same video a little later: the lateral movements get a relief (Pulfrich effect).
 */
public class ViewTimeShift extends ParamProcessor {
	public static final double MAX_MS = 1000;
	public static final int VIEW_RIGHT = 0;
	public static final int VIEW_LEFT = 1;
	public static final int VIEW_BOTH = 2;
	//Values of the <shiftView> tag, and language keys ViewTimeShift.View_<tag>
	public static final String[] VIEW_TAGS = {"Right", "Left", "Both"};
	static final Param[] PARAMS = {
			Param.range("shift", -MAX_MS, 0, MAX_MS, 1),
	};
	//The view moved away from the time of the clip (VIEW_*), for the whole clip
	volatile int view = VIEW_RIGHT;

	/** The shift at a time: right view minus left view (ms), and the view moved (VIEW_*) */
	public static class At {
		public final double ms;
		public final int view;

		public At(double aMs,int aView) {
			ms = aMs;
			view = aView;
		}

		/** Its text, in the signatures of the images (precomputation of the hole filling) */
		@Override
		public String toString() {
			return Math.round(ms)+VIEW_TAGS[view];
		}
	}

	public ViewTimeShift(TDenlive aTDe, Media aTargetMedia) {
		super(aTDe, aTargetMedia);
		//Right after the speed processor (Clip.placeViewTimeShift()): the views are read shifted before all the others
		isUnmovable = true;
	}

	@Override
	public String getClassName() {return "ViewTimeShift";}

	@Override
	public Param[] params() {return PARAMS;}

	public int getView() {
		return view;
	}

	public void setView(int aView) {
		view = Math.max(0, Math.min(VIEW_TAGS.length-1, aView));
	}

	/** Right view minus left view (ms) at the key aKey (or the display key) */
	public double getShift(int aKey) {
		return get(aKey, 0);
	}

	public void setShift(int aKey,double aMs) {
		set(aKey, 0, aMs);
	}

	/**
	 * How far from the time of the clip its views are read, over all its keys (linear between them: the keys hold the
	 * extremes): {before, after} in ms of the media, plus one frame of 15 images per second for the roundings to the
	 * frames (StereoMovie.viewTimes()); the depth maps of a conversion before the shift are needed that far
	 * (depth.ComputedDepthmap.mediaRange())
	 */
	public double[] reach() {
		double aBefore = 0, aAfter = 0;
		synchronized(keys) {
			for(Key aK : keys) {
				double aMs = aK.v[0];
				double aL = view == VIEW_LEFT ? -aMs : view == VIEW_BOTH ? -aMs/2 : 0;
				double aR = view == VIEW_RIGHT ? aMs : view == VIEW_BOTH ? aMs/2 : 0;
				aBefore = Math.max(aBefore, Math.max(-aL, -aR));
				aAfter = Math.max(aAfter, Math.max(aL, aR));
			}
		}
		double aFrame = 1000/15.0;
		return new double[] {aBefore > 0 ? aBefore+aFrame : 0, aAfter > 0 ? aAfter+aFrame : 0};
	}

	/** The shift at aTimePos (time line), null when it is below half a millisecond (no shift) */
	public At at(long aTimePos) {
		double aMs = valuesAt(aTimePos)[0];
		return Math.abs(aMs) < 0.5 ? null : new At(aMs, view);
	}

	@Override
	public int openProject(Vector<XmlObject> aOs, int o) throws Exception {
		//The view moved: not a key value, read before the keys (which ignore it)
		for(int p = o+1;p < aOs.size();p++) {
			XmlObject aO = aOs.elementAt(p);
			if(!(aO instanceof XmlTag)) {
				continue;
			}
			XmlTag aT = (XmlTag)aO;
			if(("/"+getClassName()).equalsIgnoreCase(aT.tagName)) {
				break;
			}
			if("shiftView".equalsIgnoreCase(aT.tagName) && p+1 < aOs.size()) {
				String aV = aOs.elementAt(p+1).text.trim();
				for(int v = 0;v < VIEW_TAGS.length;v++) {
					if(VIEW_TAGS[v].equalsIgnoreCase(aV)) {
						view = v;
					}
				}
			}
		}
		return super.openProject(aOs, o);
	}

	@Override
	public void saveProject(StringBuffer aSB) throws Exception {
		StringBuffer aKeys = new StringBuffer();
		super.saveProject(aKeys);
		String aClose = "</"+getClassName()+">";
		int aEnd = aKeys.lastIndexOf(aClose);
		aKeys.insert(aEnd, "	<shiftView>"+VIEW_TAGS[view]+"</shiftView>\n						");
		aSB.append(aKeys);
	}

	/** The views are read shifted by the clip (Clip.reBuild()): nothing to do on its images */
	@Override
	public void process2Awt(Media aMedia, int aProcessingMode, long aTime) {
	}
}
