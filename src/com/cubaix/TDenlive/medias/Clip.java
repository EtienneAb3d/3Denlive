package com.cubaix.TDenlive.medias;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Vector;

import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.Drawable;
import com.cubaix.TDenlive.ffmpeg.AudioReader;
import com.cubaix.TDenlive.processors.BrightnessContrast;
import com.cubaix.TDenlive.processors.Chromakey;
import com.cubaix.TDenlive.processors.ColorAdapter;
import com.cubaix.TDenlive.processors.Cropper;
import com.cubaix.TDenlive.processors.Depthmap;
import com.cubaix.TDenlive.processors.DepthmapStereo;
import com.cubaix.TDenlive.processors.Framing;
import com.cubaix.TDenlive.processors.HueSaturation;
import com.cubaix.TDenlive.processors.LensCorrection;
import com.cubaix.TDenlive.processors.Placer;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.Scripter;
import com.cubaix.TDenlive.processors.Shapes;
import com.cubaix.TDenlive.processors.Speed;
import com.cubaix.TDenlive.processors.Subtitles;
import com.cubaix.TDenlive.processors.StereoAligner;
import com.cubaix.TDenlive.processors.TimeController;
import com.cubaix.TDenlive.processors.Transparency;
import com.cubaix.TDenlive.processors.ViewTimeShift;
import com.cubaix.TDenlive.processors.Volume;
import com.cubaix.TDenlive.utils.StringUtils;
import com.cubaix.TDenlive.xml.XmlMinimalParser;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class Clip extends Media {
	protected Media media = null;
	protected Vector<Processor> processors = new Vector<Processor>();
	protected BufferedImage workLeft = null;
	protected BufferedImage workRight = null;
	protected BufferedImage finalLeft = null;
	protected BufferedImage finalRight = null;
	long startTimeMS = 0;
	long shiftTimeMS = 0;
	long fadeInMS = 0;
	long fadeOutMS = 0;

	public long getFadeInMS() {
		return fadeInMS;
	}

	public long getFadeOutMS() {
		return fadeOutMS;
	}
	/** Peak luminance (nits) of the display an HLG source is shown for, in the modes computed in HDR (utils.HlgPeak) */
	public double hlgPeakNits = com.cubaix.TDenlive.utils.HlgPeak.REF_NITS;
	//Last images made for hlgPeakNits per view: {source, nits, result} (the same result for the same source)
	Object[][] hlgCache = new Object[2][];
	//Time of the keys of the processors at the start of the clip (> 0 for the second part of a cut clip):
	//a key at time t is at startTimeMS-keysShiftMS+t on the time line
	long keysShiftMS = 0;
	//Keys of the processors below the speed processor: they are in media time (see keyTimeAt()), their
	//time 0 is at the media time shiftTimeMS-keysShiftMS-keysMediaShiftMS (0 but for a clip cut
	//with a speed processor, whose media time and time line time differ at the cut)
	long keysMediaShiftMS = 0;
	//Sound at another speed with the same pitch (speed processor with keepPitch)
	final com.cubaix.TDenlive.audio.TimeStretch stretch = new com.cubaix.TDenlive.audio.TimeStretch();
	//Grains of the other audio streams (multi-track mixer, TrackMixer), index = stream - 1
	final Vector<com.cubaix.TDenlive.audio.TimeStretch> trackStretch = new Vector<com.cubaix.TDenlive.audio.TimeStretch>();
	Vector<Clip> pairedClips = new Vector<Clip>();
	public int pairedType = -1;//-1 = not a paired, 0 = unknown, 1 = depthmap
	//Paired clip whose media takes the rotation / anamorphosis of the media of its clip (computed depth maps)
	public boolean followsOrientation = false;
	Vector<Clip> twinClips = new Vector<Clip>();
	//Sound of the clip heard (e.g. off for a copy of a clip used as an upper layer)
	public boolean soundOn = true;
	//Sound of the right video of a media of two files, set by the line of the clip (see VideoTimeLine.soundSource)
	public boolean soundRight = false;
	//Processor having the focus (icon of its title in the processors panel: the one the changes are for), and the
	//shapes / subtitles processor edited on the monitor (the last one focused, else the first); session only
	Processor focused = null;
	Shapes focusedShapes = null;
	//Shortest clip left by a trim of its start / end on the time line
	public static final long MIN_DURATION_MS = 40;

	public Clip(TDenlive aTDe,Media aMedia) {
		super(aTDe);
		media = aMedia;
		durationMS = media != null ? media.durationMS : 5*1000;
		fileName = media != null ? media.fileName:"??";
		processors.add(new TimeController(tde,this));
		if(media instanceof ShapesMedia) {
			//Mandatory: draws the shapes of the clip
			processors.add(new Shapes(tde,this));
		}
		if(media instanceof Model3DMedia) {
			//Mandatory: moves the objects of the model, with keys
			processors.add(new com.cubaix.TDenlive.processors.Objects3D(tde,this));
		}
		if(media instanceof SceneMedia) {
			//Mandatory: moves the stereo cameras in the scene, with keys
			processors.add(new com.cubaix.TDenlive.processors.SceneCamera(tde,this));
		}
		if(!(media instanceof AudioMedia)) {
			processors.add(new StereoAligner(tde,this));
		}
	}
	
	/**
	 * For a clip used as sound: no image processor
	 */
	public void keepOnlyTimeController() {
		for(int p = processors.size()-1;p >= 0;p--) {
			if(!(processors.elementAt(p) instanceof TimeController) && !processors.elementAt(p).isAudio()) {
				processors.remove(p);
			}
		}
	}

	@Override
	public int openProject(Vector<XmlObject> aOs,int o) throws Exception{
		for(;o < aOs.size();o++) {
			XmlObject aO = aOs.elementAt(o);
			if(aO instanceof XmlTag) {
				XmlTag aT = (XmlTag)aO;
				if("/Clip".equalsIgnoreCase(aT.tagName)) {
					return o;
				}
				if("UID".equalsIgnoreCase(aT.tagName)) {
					o++;
					UID=Long.parseLong(aOs.elementAt(o).text);
				}
				if("Media".equalsIgnoreCase(aT.tagName)) {
					media = tde.mediaList.getMediaByUID(Long.parseLong(aT.attrs.get("uid")));
					fileName = media.fileName;
				}
				if("startTimeMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					startTimeMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("shiftTimeMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					shiftTimeMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("durationMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					durationMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("keysShiftMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					keysShiftMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("keysMediaShiftMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					keysMediaShiftMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("fadeInMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					fadeInMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("hlgPeakNits".equalsIgnoreCase(aT.tagName)) {
					o++;
					hlgPeakNits = Double.parseDouble(aOs.elementAt(o).text.trim());
				}
				if("fadeOutMS".equalsIgnoreCase(aT.tagName)) {
					o++;
					fadeOutMS = Long.parseLong(aOs.elementAt(o).text);
				}
				if("Processors".equalsIgnoreCase(aT.tagName)) {
					processors.clear();
					processors.add(new TimeController(tde,this));
					o = openProjectProcessors(aOs, o);
				}
				if("soundOn".equalsIgnoreCase(aT.tagName)) {
					o++;
					soundOn = !"false".equalsIgnoreCase(aOs.elementAt(o).text);
				}
				if("TwinClipUID".equalsIgnoreCase(aT.tagName)) {
					o++;
					long aUID = Long.parseLong(aOs.elementAt(o).text);
					Clip aC = tde.timeLineStack.getClipByUID(aUID);
					if(aC != null && aC != this && !twinClips.contains(aC)) {//If not found, will be set when the twin clip will be loaded
						twinClips.add(aC);
						aC.twinClips.add(this);
					}
				}
			}
		}
		return o;
	}

	public int openProjectProcessors(Vector<XmlObject> aOs,int o) throws Exception{
		for(;o < aOs.size();o++) {
			XmlObject aO = aOs.elementAt(o);
			if(aO instanceof XmlTag) {
				XmlTag aT = (XmlTag)aO;
				if("/Processors".equalsIgnoreCase(aT.tagName)) {
					//The speed processor after the head ones and the depth map one (placed again just below)
					Speed aSP = getSpeedProcessor(false);
					if(aSP != null) {
						placeSpeedProcessor(aSP);
					}
					//Projects made before the rule: the depth map processor goes first, before the speed processor
					Processor aDP = getDepthProcessor();
					if(aDP != null) {
						placeDepthProcessor(aDP);
					}
					//The time shift of the views below them (a project edited by hand...)
					ViewTimeShift aVTS = getViewTimeShift(false);
					if(aVTS != null) {
						placeViewTimeShift(aVTS);
					}
					//Clips of 3D scenes: their cameras (a project edited by hand...)
					if(media instanceof SceneMedia) {
						boolean aHas = false;
						for(Processor aP : processors) {
							aHas |= aP instanceof com.cubaix.TDenlive.processors.SceneCamera;
						}
						if(!aHas) {
							int aPos = 0;
							while(aPos < processors.size() && processors.elementAt(aPos) instanceof TimeController) {
								aPos++;
							}
							processors.add(aPos, new com.cubaix.TDenlive.processors.SceneCamera(tde,this));
						}
					}
					//Clips of 3D models made before the processor of their objects
					if(media instanceof Model3DMedia) {
						boolean aHas = false;
						for(Processor aP : processors) {
							aHas |= aP instanceof com.cubaix.TDenlive.processors.Objects3D;
						}
						if(!aHas) {
							int aPos = 0;
							while(aPos < processors.size() && processors.elementAt(aPos) instanceof TimeController) {
								aPos++;
							}
							processors.add(aPos, new com.cubaix.TDenlive.processors.Objects3D(tde,this));
						}
					}
					return o;
				}
				if("ProcAutoKey".equalsIgnoreCase(aT.tagName)) {
					//Former manual key mode (before the key selection): ignored
					o++;
					continue;
				}
				if("ProcSelKeys".equalsIgnoreCase(aT.tagName)) {
					//Selected keys of the processor just read
					o++;
					if(processors.size() > 0) {
						processors.lastElement().selectedKeysFromString(aOs.elementAt(o).text);
					}
					continue;
				}
				if("StereoAligner".equalsIgnoreCase(aT.tagName)) {
					StereoAligner aSA = new StereoAligner(tde,this);
					processors.add(aSA);
					o = aSA.openProject(aOs, o);
				}
				if("Shapes".equalsIgnoreCase(aT.tagName)) {
					Shapes aP = new Shapes(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Objects3D".equalsIgnoreCase(aT.tagName)) {
					com.cubaix.TDenlive.processors.Objects3D aP = new com.cubaix.TDenlive.processors.Objects3D(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("SceneCamera".equalsIgnoreCase(aT.tagName)) {
					com.cubaix.TDenlive.processors.SceneCamera aP = new com.cubaix.TDenlive.processors.SceneCamera(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Scene3D".equalsIgnoreCase(aT.tagName)) {
					com.cubaix.TDenlive.processors.Scene3D aP = new com.cubaix.TDenlive.processors.Scene3D(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Subtitles".equalsIgnoreCase(aT.tagName)) {
					Subtitles aP = new Subtitles(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("ColorAdapter".equalsIgnoreCase(aT.tagName)) {
					ColorAdapter aCA = new ColorAdapter(tde,this);
					processors.add(aCA);
					o = aCA.openProject(aOs, o);
				}
				if("Depthmap".equalsIgnoreCase(aT.tagName)) {
					Depthmap aP = new Depthmap(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("DepthmapStereo".equalsIgnoreCase(aT.tagName)) {
					DepthmapStereo aP = new DepthmapStereo(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Placer".equalsIgnoreCase(aT.tagName)) {
					Placer aP = new Placer(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Scripter".equalsIgnoreCase(aT.tagName)) {
					Scripter aP = new Scripter(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Cropper".equalsIgnoreCase(aT.tagName)) {
					Cropper aP = new Cropper(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Transparency".equalsIgnoreCase(aT.tagName)) {
					Transparency aP = new Transparency(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Chromakey".equalsIgnoreCase(aT.tagName)) {
					Chromakey aP = new Chromakey(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("BrightnessContrast".equalsIgnoreCase(aT.tagName)) {
					BrightnessContrast aP = new BrightnessContrast(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("HueSaturation".equalsIgnoreCase(aT.tagName)) {
					HueSaturation aP = new HueSaturation(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Framing".equalsIgnoreCase(aT.tagName)) {
					Framing aP = new Framing(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("LensCorrection".equalsIgnoreCase(aT.tagName)) {
					LensCorrection aP = new LensCorrection(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Volume".equalsIgnoreCase(aT.tagName)) {
					Volume aP = new Volume(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				if("Speed".equalsIgnoreCase(aT.tagName)) {
					Speed aP = new Speed(tde,this);
					processors.add(aP);
					o = aP.openProject(aOs, o);
				}
				Processor aSimple = newSimpleProcessor(aT.tagName);
				if(aSimple != null) {
					processors.add(aSimple);
					o = aSimple.openProject(aOs, o);
				}
			}
		}
		return o;
	}

	/**
	 * A new processor made only of parameters or of analyses (ParamProcessor, MonitorProcessor),
	 * by its class name (any case: the XML tags are lowered), null for the others
	 */
	Processor newSimpleProcessor(String aName) {
		switch(aName.toLowerCase()) {
		case "curves": return new com.cubaix.TDenlive.processors.Curves(tde, this);
		case "colortemperature": return new com.cubaix.TDenlive.processors.ColorTemperature(tde, this);
		case "colorbalance": return new com.cubaix.TDenlive.processors.ColorBalance(tde, this);
		case "vibrance": return new com.cubaix.TDenlive.processors.Vibrance(tde, this);
		case "hdrcompression": return new com.cubaix.TDenlive.processors.HdrCompression(tde, this);
		case "sharpen": return new com.cubaix.TDenlive.processors.Sharpen(tde, this);
		case "smoothing": return new com.cubaix.TDenlive.processors.Smoothing(tde, this);
		case "vignette": return new com.cubaix.TDenlive.processors.Vignette(tde, this);
		case "grain": return new com.cubaix.TDenlive.processors.Grain(tde, this);
		case "despill": return new com.cubaix.TDenlive.processors.Despill(tde, this);
		case "pixelize": return new com.cubaix.TDenlive.processors.Pixelize(tde, this);
		case "loudness": return new com.cubaix.TDenlive.processors.Loudness(tde, this);
		case "equalizer": return new com.cubaix.TDenlive.processors.Equalizer(tde, this);
		case "deesser": return new com.cubaix.TDenlive.processors.DeEsser(tde, this);
		case "histogram": return new com.cubaix.TDenlive.processors.Histogram(tde, this);
		case "waveform": return new com.cubaix.TDenlive.processors.Waveform(tde, this);
		case "vectorscope": return new com.cubaix.TDenlive.processors.Vectorscope(tde, this);
		case "hdrcurve": return new com.cubaix.TDenlive.processors.HdrCurve(tde, this);
		case "audiometer": return new com.cubaix.TDenlive.processors.AudioMeter(tde, this);
		case "spectrum": return new com.cubaix.TDenlive.processors.Spectrum(tde, this);
		case "trackmixer": return new com.cubaix.TDenlive.processors.TrackMixer(tde, this);
		case "viewtimeshift": return new ViewTimeShift(tde, this);
		default: return null;
		}
	}

	@Override
	public void saveProject(StringBuffer aSB) throws Exception {
		aSB.append("				<Clip>\n");
		aSB.append("					<UID>" + UID + "</UID>\n");
		aSB.append("					<Media UID='" + media.UID + "'>\n");
		aSB.append("						<startTimeMS>" + startTimeMS + "</startTimeMS>\n");
		aSB.append("						<shiftTimeMS>" + shiftTimeMS + "</shiftTimeMS>\n");
		aSB.append("						<durationMS>" + durationMS + "</durationMS>\n");
		aSB.append("						<keysShiftMS>" + keysShiftMS + "</keysShiftMS>\n");
		if(keysMediaShiftMS != 0) {
			aSB.append("						<keysMediaShiftMS>" + keysMediaShiftMS + "</keysMediaShiftMS>\n");
		}
		aSB.append("						<fadeInMS>" + fadeInMS + "</fadeInMS>\n");
		aSB.append("						<fadeOutMS>" + fadeOutMS + "</fadeOutMS>\n");
		if(Math.abs(hlgPeakNits-com.cubaix.TDenlive.utils.HlgPeak.REF_NITS) >= 0.5) {
			aSB.append("						<hlgPeakNits>" + hlgPeakNits + "</hlgPeakNits>\n");
		}
		aSB.append("					</Media>\n");
		aSB.append("					<Processors>\n");
		for(Processor aP : processors) {
			aP.saveProject(aSB);
			String aSel = aP.selectedKeysToString();
			if(aSel.length() > 0) {
				aSB.append("						<ProcSelKeys>" + aSel + "</ProcSelKeys>\n");
			}
		}
		aSB.append("					</Processors>\n");
		aSB.append("					<soundOn>" + soundOn + "</soundOn>\n");
		for(Clip aC : twinClips) {
			aSB.append("					<TwinClipUID>" + aC.UID + "</TwinClipUID>\n");
		}
		aSB.append("				</Clip>\n");
	}

	public Clip duplicate() {
		Clip aClip = null; 
		try {
			StringBuffer aSB = new StringBuffer();
			saveProject(aSB);
			
			XmlMinimalParser aXMP = new XmlMinimalParser();
			Vector<XmlObject> aOs = aXMP.parse(new ByteArrayInputStream(aSB.toString().getBytes("utf-8")));

			aClip = new Clip(tde, null);
			aClip.openProject(aOs, 0);
			//A new clip: its own UID, and not linked to the twins of this one
			aClip.UID = nextUID();
			aClip.unlinkTwins();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return aClip;
	}
	
	/**
	 * Cut the clip at aTimeMS (time line): this clip ends there, and a copy of it (returned, not
	 * added to any time line) starts there. Same images and sound: the copy plays the media from
	 * the cut, and its keys are kept as they are, shifted by keysShiftMS.
	 * null if aTimeMS is not strictly inside the clip.
	 */
	public Clip cutAt(long aTimeMS) {
		long aCut = aTimeMS-startTimeMS;
		if(aCut <= 0 || aCut >= durationMS) {
			return null;
		}
		Clip aSecond = duplicate();
		if(aSecond == null) {
			return null;
		}
		aSecond.startTimeMS = aTimeMS;
		aSecond.durationMS = durationMS-aCut;
		if(getMediaLimitMS() >= 0) {
			//Like trimStart(): the media position only moves for the videos and sounds
			aSecond.shiftTimeMS = Math.max(0, Math.round(mediaTimeD(aTimeMS)));
		}
		aSecond.keysShiftMS = keysShiftMS+aCut;
		//The keys in media time stay on the same images (speed processor: media and time line times differ)
		aSecond.keysMediaShiftMS = keysMediaShiftMS
				+(getMediaLimitMS() >= 0 ? aSecond.shiftTimeMS-shiftTimeMS-aCut : 0);
		//The fade in stays on the first part, the fade out goes to the second one
		aSecond.fadeInMS = 0;
		fadeOutMS = 0;
		durationMS = aCut;
		for(Clip aC : twinClips) {
			aC.durationMS = durationMS;
			aC.fadeOutMS = 0;
		}
		return aSecond;
	}
	
	/**
	 * Active speed processor of the clip, null if none
	 */
	public Speed getSpeedProcessor() {
		return getSpeedProcessor(true);
	}

	/**
	 * Speed processor of the clip (only if active when aActiveOnly), null if none
	 */
	/**
	 * Processor having the focus, null if none
	 */
	public Processor getFocused() {
		Processor aP = focused;
		return aP != null && processors.contains(aP) ? aP : null;
	}

	/**
	 * aP gets the focus (null: none); a shapes / subtitles processor becomes the one edited on the monitor
	 */
	public void setFocused(Processor aP) {
		focused = aP;
		if(aP instanceof Shapes) {
			focusedShapes = (Shapes)aP;
		}
	}

	/**
	 * Shapes (or subtitles) processor edited on the monitor: the last one focused, else the first one
	 */
	public Shapes getEditedShapes() {
		Shapes aF = focusedShapes;
		if(aF != null && processors.contains(aF)) {
			return aF;
		}
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof Shapes) {
				return (Shapes)aP;
			}
		}
		return null;
	}

	/**
	 * The multi-track mixer of the clip (one at most), null if none
	 */
	public com.cubaix.TDenlive.processors.TrackMixer getTrackMixer(boolean aActiveOnly) {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof com.cubaix.TDenlive.processors.TrackMixer && (aP.isActive || !aActiveOnly)) {
				return (com.cubaix.TDenlive.processors.TrackMixer)aP;
			}
		}
		return null;
	}

	/**
	 * Readers of the sound of the clip: its sound, or the streams of its multi-track mixer
	 */
	public Vector<AudioReader> soundReaders(AudioReader aBase) {
		com.cubaix.TDenlive.processors.TrackMixer aTM = getTrackMixer(true);
		if(aBase == null || aTM == null) {
			Vector<AudioReader> aRs = new Vector<AudioReader>();
			if(aBase != null) {
				aRs.add(aBase);
			}
			return aRs;
		}
		return aTM.readers(aBase);
	}

	public Speed getSpeedProcessor(boolean aActiveOnly) {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof Speed && (aP.isActive || !aActiveOnly)) {
				return (Speed)aP;
			}
		}
		return null;
	}

	/** The left / right time shift processor of the clip (only if active when aActiveOnly), null if none */
	public ViewTimeShift getViewTimeShift(boolean aActiveOnly) {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof ViewTimeShift && (aP.isActive || !aActiveOnly)) {
				return (ViewTimeShift)aP;
			}
		}
		return null;
	}

	/**
	 * Shift between the times of the left and right views at aTime (time line) given by the active ViewTimeShift of a
	 * video clip, null when none (or 0)
	 */
	public ViewTimeShift.At viewShiftAt(long aTime) {
		if(!(media instanceof StereoMovie)) {
			return null;
		}
		ViewTimeShift aVTS = getViewTimeShift(true);
		return aVTS == null ? null : aVTS.at(aTime);
	}

	/**
	 * Key time (media time from the origin of the keys, see keyTimeAt()) at the start of the clip
	 */
	double keyTimeAtStart() {
		return keysShiftMS+keysMediaShiftMS;
	}

	/**
	 * Time in the media (ms, not limited) at aTime (time line). With a speed processor, whose speed is
	 * a function of the media time (its keys are in media time): the media time reached after playing
	 * aTime-startTimeMS of time line from the start of the clip (Speed.advance())
	 */
	public double mediaTimeD(double aTime) {
		Speed aS = getSpeedProcessor();
		if(aS == null) {
			return aTime-startTimeMS+shiftTimeMS;
		}
		return shiftTimeMS+aS.advance(keyTimeAtStart(), aTime-startTimeMS)-keyTimeAtStart();
	}

	/**
	 * Time in the media (ms) at aTime (time line). With a speed processor, kept inside the media
	 * (its last image after its end)
	 */
	public long mediaTimeMS(long aTime) {
		if(getSpeedProcessor() == null) {
			return aTime-startTimeMS+shiftTimeMS;
		}
		long aT = Math.round(mediaTimeD(aTime));
		long aLimit = getMediaLimitMS();
		if(aLimit > 0 && aT > aLimit-1) {
			aT = aLimit-1;
		}
		return Math.max(0, aT);
	}

	/**
	 * Time line time at which the media reaches aMediaMS (inverse of mediaTimeD(), exact)
	 */
	public long timeForMediaMS(double aMediaMS) {
		Speed aS = getSpeedProcessor();
		if(aS == null) {
			return Math.round(aMediaMS-shiftTimeMS+startTimeMS);
		}
		return Math.round(startTimeMS+aS.timeSpan(keyTimeAtStart(), aMediaMS-shiftTimeMS+keyTimeAtStart()));
	}

	/**
	 * Time of the keys of the processors below the speed processor (all but TimeController and Speed)
	 * at aTimePos (time line): media time from their origin, so that they stay on the same images
	 * whatever the speed. Without speed processor: aTimePos-getKeysOriginMS() as for the others
	 */
	public long keyTimeAt(long aTimePos) {
		if(getSpeedProcessor() == null) {
			return aTimePos-startTimeMS+keysShiftMS+keysMediaShiftMS;
		}
		return Math.round(mediaTimeD(aTimePos)-shiftTimeMS+keysShiftMS+keysMediaShiftMS);
	}

	/**
	 * Time line position of the key time aKeyTime (inverse of keyTimeAt())
	 */
	public long keyTimePos(long aKeyTime) {
		if(getSpeedProcessor() == null) {
			return aKeyTime+startTimeMS-keysShiftMS-keysMediaShiftMS;
		}
		return timeForMediaMS(aKeyTime+shiftTimeMS-keysShiftMS-keysMediaShiftMS);
	}

	/**
	 * Run aChange (of the speed of the clip) keeping the time in the media at the end of the clip:
	 * the duration of the clip on the time line follows the speed (slower: longer clip)
	 */
	public void keepMediaEnd(Runnable aChange) {
		keepMediaEnd(aChange, timeRef());
	}

	/**
	 * Media times kept by a change of speed: the end of the clip, and the time cursor if it is in the
	 * clip. Taken once at the start of a drag of a speed slider, so that the successive changes don't
	 * accumulate the roundings to the ms of the time line (see keepMediaEnd(Runnable,TimeRef))
	 */
	public static class TimeRef {
		public double mediaEnd = 0;
		public Double mediaCursor = null;//null: cursor out of the clip, not moved
	}

	/** Media times of the end of the clip and of the time cursor now */
	public TimeRef timeRef() {
		TimeRef aRef = new TimeRef();
		aRef.mediaEnd = mediaTimeD(startTimeMS+durationMS);
		long aCursor = tde.timeLineStack.getTimePosMS();
		if(aCursor >= startTimeMS && aCursor <= startTimeMS+durationMS) {
			aRef.mediaCursor = mediaTimeD(aCursor);
		}
		return aRef;
	}

	/**
	 * Run aChange (of the speed of the clip), then put back the end of the clip and the time cursor at
	 * the media times of aRef: the duration of the clip follows the speed (slower: longer clip), and the
	 * cursor stays on the same image of the media
	 */
	public void keepMediaEnd(Runnable aChange,TimeRef aRef) {
		aChange.run();
		//The grains of the sound follow the new speeds
		stretch.reset();
		synchronized (trackStretch) {
			for(com.cubaix.TDenlive.audio.TimeStretch aTS : trackStretch) {
				aTS.reset();
			}
		}
		double aMediaEnd = aRef.mediaEnd;
		long aLimit = getMediaLimitMS();
		if(aLimit >= 0 && aMediaEnd > aLimit) {
			aMediaEnd = aLimit;
		}
		setDurationMS(Math.max(MIN_DURATION_MS, timeForMediaMS(aMediaEnd)-startTimeMS));
		if(aRef.mediaCursor != null) {
			long aCursor = Math.max(startTimeMS, Math.min(startTimeMS+durationMS, timeForMediaMS(aRef.mediaCursor)));
			tde.timeLineStack.setTimePosMS(aCursor);
			tde.timeLineStack.setRequestedTimePosMS(aCursor);
		}
	}

	/**
	 * Clip duration that ends it at the end of its media (videos and sounds), -1 if no limit
	 */
	public long durationToMediaEndMS() {
		long aLimit = getMediaLimitMS();
		if(aLimit < 0) {
			return -1;
		}
		return Math.max(MIN_DURATION_MS, timeForMediaMS(aLimit)-startTimeMS);
	}

	/**
	 * Sound of the clip with a speed processor: aN frames from aFrom (time line frame), read in the media
	 * at the integrated speed and resampled (linear), so the pitch follows the speed
	 */
	void readAtSpeed(AudioReader aAR,Speed aSpeed,long aFrom,float[] aBuf,int aN,double aFrameMS) {
		readAtSpeed(aAR, stretch, aSpeed, aFrom, aBuf, aN, aFrameMS);
	}

	/**
	 * Grains of the stream aTrack of the sound (TimeStretch of the clip for the first one)
	 */
	com.cubaix.TDenlive.audio.TimeStretch stretchOf(int aTrack) {
		if(aTrack <= 0) {
			return stretch;
		}
		synchronized (trackStretch) {
			while(trackStretch.size() < aTrack) {
				trackStretch.add(new com.cubaix.TDenlive.audio.TimeStretch());
			}
			return trackStretch.elementAt(aTrack-1);
		}
	}

	/**
	 * Read aN frames of the sound aAR at the media positions of the clip from the frame aFrom of the time line
	 * (speed included, aStretch: the grains of that stream when the pitch is kept)
	 */
	void readSound(AudioReader aAR,com.cubaix.TDenlive.audio.TimeStretch aStretch,long aFrom,float[] aBuf,int aN,double aFrameMS) {
		long aRate = AudioReader.RATE;
		Speed aSpeed = getSpeedProcessor();
		if(aSpeed == null) {
			aAR.read(aFrom-startTimeMS*aRate/1000+shiftTimeMS*aRate/1000, aBuf, aN);
		}
		else {
			readAtSpeed(aAR, aStretch, aSpeed, aFrom, aBuf, aN, aFrameMS);
		}
	}

	void readAtSpeed(AudioReader aAR,com.cubaix.TDenlive.audio.TimeStretch aStretch,Speed aSpeed,long aFrom,float[] aBuf,int aN,double aFrameMS) {
		long aRate = AudioReader.RATE;
		if(aSpeed.isKeepPitch()) {
			//Same pitch: grains of the source at the speed positions, overlapped (TimeStretch)
			long aClipStartF = startTimeMS*aRate/1000;
			aStretch.render(aAR, aF -> mediaTimeD((aClipStartF+aF)*1000.0/aRate)*aRate/1000.0
					, aFrom-aClipStartF, aBuf, aN);
			return;
		}
		long aLimitF = getMediaLimitMS() >= 0 ? getMediaLimitMS()*aRate/1000 : Long.MAX_VALUE;
		//Position in the media (frames) of each output frame
		double[] aPos = new double[aN+1];
		double aT = aFrom*aFrameMS;
		for(int f = 0;f <= aN;f++) {
			aPos[f] = mediaTimeD(aT+f*aFrameMS)*aRate/1000.0;
		}
		double aMin = Math.min(aPos[0], aPos[aN]);
		double aMax = Math.max(aPos[0], aPos[aN]);
		long aSrcFrom = (long)Math.floor(aMin);
		int aSrcN = (int)Math.min(Integer.MAX_VALUE/4, (long)Math.ceil(aMax)-aSrcFrom+2);
		float[] aSrc = new float[aSrcN*AudioReader.CHANNELS];
		aAR.read(aSrcFrom, aSrc, aSrcN);
		for(int f = 0;f < aN;f++) {
			double aP = aPos[f];
			if(aP < 0 || aP >= aLimitF) {
				aBuf[2*f] = aBuf[2*f+1] = 0;
				continue;
			}
			int aI = (int)(Math.floor(aP)-aSrcFrom);
			double aFr = aP-Math.floor(aP);
			if(aI < 0 || aI+1 >= aSrcN) {
				aBuf[2*f] = aBuf[2*f+1] = 0;
				continue;
			}
			for(int c = 0;c < AudioReader.CHANNELS;c++) {
				aBuf[2*f+c] = (float)(aSrc[2*aI+c]*(1.0-aFr)+aSrc[2*(aI+1)+c]*aFr);
			}
		}
	}

	/**
	 * Time line position of the time 0 of the keys of the processors
	 */
	public long getKeysOriginMS() {
		return startTimeMS-keysShiftMS;
	}
	
	public Media getMedia() {
		return media;
	}
	
	public long getShiftTimeMS() {
		return shiftTimeMS;
	}

	public Vector<Clip> getTwinClips() {
		return twinClips;
	}
	
	public void linkTwin(Clip aClip) {
		if(aClip == this || twinClips.contains(aClip)) {
			return;
		}
		twinClips.add(aClip);
		aClip.twinClips.add(this);
	}
	
	public void unlinkTwins() {
		for(Clip aC : new Vector<Clip>(twinClips)) {
			aC.twinClips.remove(this);
		}
		twinClips.clear();
	}

	public Vector<Processor> getProcessors() {
		return processors;
	}

	public void setProcessors(Vector<Processor> processors) {
		this.processors = processors;
	}

	public long getStartTimeMS() {
		return startTimeMS;
	}

	public void setStartTimeMS(long aStartTimeMS) {
		startTimeMS = aStartTimeMS;
		if(startTimeMS < 0) {
			startTimeMS = 0;
		}
		for(Clip aC : twinClips) {
			aC.startTimeMS = startTimeMS;
		}
	}
	
	@Override
	public long getMaxTimePosMS() {
		return startTimeMS+durationMS;
	}

	public String getStartClock() {
		return StringUtils.time2Clock(startTimeMS);
	}
	
	public long setStartClock(String aClock) {
		long aStartTimeMS = StringUtils.clock2Time(aClock);
		if(aStartTimeMS >= 0) {
			setStartTimeMS(aStartTimeMS);
			return aStartTimeMS;
		}
		return -1;
	}

	public String getShiftClock() {
		return StringUtils.time2Clock(shiftTimeMS);
	}
	
	public long setShiftClock(String aClock) {
		long aShiftTimeMS = StringUtils.clock2Time(aClock);
		if(aShiftTimeMS >= 0 && aShiftTimeMS-shiftTimeMS < durationMS) {
			durationMS -= aShiftTimeMS-shiftTimeMS;
			shiftTimeMS = aShiftTimeMS;
			for(Clip aC : twinClips) {
				aC.durationMS = durationMS;
				aC.shiftTimeMS = shiftTimeMS;
			}
			return aShiftTimeMS;
		}
		return -1;
	}

	
	
	@Override
	public void setDurationMS(long aDurationMS) {
		super.setDurationMS(aDurationMS);
		for(Clip aC : twinClips) {
			aC.durationMS = durationMS;
		}
	}

	/**
	 * Duration of the media when it limits the clip (video, sound), -1 when it has no limit (still image, color...)
	 */
	public long getMediaLimitMS() {
		if((media instanceof StereoMovie || media instanceof AudioMedia) && media.getDurationMS() > 0) {
			return media.getDurationMS();
		}
		return -1;
	}

	/**
	 * Move the start of the clip on the time line, keeping its end: the play position in the media
	 * moves with it (not before the beginning of the media)
	 */
	public void trimStart(long aStartTimeMS) {
		long aDelta = aStartTimeMS-startTimeMS;
		boolean aLimited = getMediaLimitMS() >= 0;
		if(aLimited && shiftTimeMS+aDelta < 0) {
			aDelta = -shiftTimeMS;
		}
		if(startTimeMS+aDelta < 0) {
			aDelta = -startTimeMS;
		}
		if(durationMS-aDelta < MIN_DURATION_MS) {
			aDelta = durationMS-MIN_DURATION_MS;
		}
		if(aDelta == 0) {
			return;
		}
		//Media time at the new start (speed processor: not aDelta)
		long aNewShift = Math.max(0, Math.round(mediaTimeD(startTimeMS+aDelta)));
		startTimeMS += aDelta;
		durationMS -= aDelta;
		if(aLimited) {
			shiftTimeMS = aNewShift;
		}
		for(Clip aC : twinClips) {
			aC.startTimeMS = startTimeMS;
			aC.durationMS = durationMS;
			aC.shiftTimeMS = shiftTimeMS;
		}
	}

	/**
	 * Move the end of the clip on the time line, keeping its start (not after the end of the media)
	 */
	public void trimEnd(long aEndTimeMS) {
		long aDuration = aEndTimeMS-startTimeMS;
		long aLimit = getMediaLimitMS();
		if(aLimit >= 0 && mediaTimeD(startTimeMS+aDuration) > aLimit) {
			aDuration = timeForMediaMS(aLimit)-startTimeMS;
		}
		if(aDuration < MIN_DURATION_MS) {
			aDuration = MIN_DURATION_MS;
		}
		setDurationMS(aDuration);
	}

	public String getEndClock() {
		return StringUtils.time2Clock(startTimeMS+durationMS);
	}
	
	public long setEndClock(String aClock) {
		long aEndTimeMS = StringUtils.clock2Time(aClock);
		if(aEndTimeMS >= 0 && aEndTimeMS > startTimeMS) {
			setDurationMS(aEndTimeMS - startTimeMS);
			return durationMS;
		}
		return -1;
	}

	public String getFadeInClock() {
		return StringUtils.time2Clock(fadeInMS);
	}
	
	public long setFadeInClock(String aClock) {
		long aFadeInTimeMS = StringUtils.clock2Time(aClock);
		if(aFadeInTimeMS >= 0) {
			fadeInMS = aFadeInTimeMS;
			for(Clip aC : twinClips) {
				aC.fadeInMS = fadeInMS;
			}
			return fadeInMS;
		}
		return -1;
	}

	public String getFadeOutClock() {
		return StringUtils.time2Clock(fadeOutMS);
	}
	
	public long setFadeOutClock(String aClock) {
		long aFadeOutTimeMS = StringUtils.clock2Time(aClock);
		if(aFadeOutTimeMS >= 0) {
			fadeOutMS = aFadeOutTimeMS;
			for(Clip aC : twinClips) {
				aC.fadeOutMS = fadeOutMS;
			}
			return fadeOutMS;
		}
		return -1;
	}

	public Clip addPairedClip(Media aMedia,int aPairedType) {
		Clip aC = new Clip(tde, aMedia);
		aC.pairedType = aPairedType;
		pairedClips.add(aC);
		return aC;
	}
	
	public void removePairedClip(Clip aClip) {
		pairedClips.remove(aClip);
	}

	/**
	 * Same rotation and anamorphosis as aSource for the media of this (paired) clip
	 */
	void followOrientation(Media aSource) {
		if(media == null || aSource == null) {
			return;
		}
		if(!media.rotateL.equals(aSource.rotateL) || !media.rotateR.equals(aSource.rotateR) || !media.anamorphW.equals(aSource.anamorphW)) {
			media.rotateL = aSource.rotateL;
			media.rotateR = aSource.rotateR;
			media.anamorphW = aSource.anamorphW;
			media.rotate();
		}
	}

	public void removePairedClip(Media aMedia,int aPairedType) {
		for(Clip aC : pairedClips) {
			if(aC.media == aMedia && aC.pairedType == aPairedType) {
				//Suppose to be only once in the list
				pairedClips.remove(aC);
				return;
			}
		}
	}
	
	public StereoAligner getFinalAligner() {
		for(int p = processors.size()-1;p>=0;p--) {
			Processor aP = processors.elementAt(p);
			if(aP instanceof Placer && !((Placer)aP).isZero()
					|| aP instanceof Scripter && !((Scripter)aP).isZero()) {
				//Need a new aligner
				StereoAligner aSA = new StereoAligner(tde,this);
				processors.add(aSA);
				return aSA;
			}
			if(aP instanceof StereoAligner) {
				return (StereoAligner)aP;
			}
		}
		//Need a new aligner
		StereoAligner aSA = new StereoAligner(tde,this);
		processors.add(aSA);
		return aSA;
	}
	
	//Times of the steps of reBuild() appended when set for the thread (MonitorGUI.traceSlow(): the slow images explained)
	public static final ThreadLocal<StringBuilder> PROFILE = new ThreadLocal<StringBuilder>();

	@Override
	public void reBuild(int aProcessingMode,long aTime) {
		if(aTime < startTimeMS || aTime >= startTimeMS+durationMS) {
			//Nothing to do
			return;
		}
		workLeft = workRight = finalLeft = finalRight = null;
		StringBuilder aProf = PROFILE.get();
		long aT0 = System.currentTimeMillis();
		long aMediaTime = mediaTimeMS(aTime);
		//The views of a video read at two times (ViewTimeShift), before all the processors
		ViewTimeShift.At aShift = viewShiftAt(aTime);
		//Converted before the shift (2D -> stereo): the clip converted at the time of each view, the shift after
		if(aShift != null && media instanceof StereoMovie && !rendersOwnImage(aTime) && convertsBeforeShift()) {
			long[] aVT;
			synchronized(media) {
				aVT = ((StereoMovie)media).viewTimes(aProcessingMode, aMediaTime, aShift);
			}
			if(aVT != null) {
				reBuildConverted(aProcessingMode, aTime, aVT, aProf);
				return;
			}
		}
		if(!rendersOwnImage(aTime)) {
			if(aShift != null && media instanceof StereoMovie) {
				((StereoMovie)media).reBuild(aProcessingMode, aMediaTime, aShift);
			}
			else {
				media.reBuild(aProcessingMode, aMediaTime);
			}
		}
		if(aProf != null) {
			aProf.append(" [").append(media.displayName()).append(": media ").append(System.currentTimeMillis()-aT0);
			aT0 = System.currentTimeMillis();
		}
		//Copies: the GUI thread may change the lists meanwhile (precomputation, monitor)
		Vector<Clip> aPaired = new Vector<Clip>(pairedClips);
		for(Clip aC : aPaired) {
			if(aC.pairedType == 1) {
				if(aC.followsOrientation) {
					aC.followOrientation(media);
				}
				aC.workLeft = aC.workRight = aC.finalLeft = aC.finalRight = null;
				//Its views at the times of those of the clip (depth maps of the shifted views)
				if(aShift != null && aC.media instanceof StereoMovie) {
					((StereoMovie)aC.media).reBuild(aProcessingMode, aMediaTime, aShift);
				}
				else {
					aC.media.reBuild(aProcessingMode, aMediaTime);
				}
			}
		}
		if(aProf != null && !aPaired.isEmpty()) {
			aProf.append(", paired ").append(System.currentTimeMillis()-aT0);
			aT0 = System.currentTimeMillis();
		}
		applyHlgPeak(aProcessingMode, aTime);
		//Same input images and same state of all the processors as the last image: the same images, without
		//running the processors (a still clip between equal keys)
		String aSig = staticSignature(aProcessingMode, aTime);
		BufferedImage aInL = null, aInR = null;
		if(aSig != null) {
			aInL = getWorkLeft(aProcessingMode, aTime);
			aInR = getWorkRight(aProcessingMode, aTime);
			Object[] aC = lastStatic;
			if(aC != null && aSig.equals(aC[0]) && aC[1] == aInL && aC[2] == aInR && aC[3] != null && aC[4] != null) {
				workLeft = finalLeft = (BufferedImage)aC[3];
				workRight = finalRight = (BufferedImage)aC[4];
				if(aProf != null) {
					aProf.append(", same as before]");
				}
				return;
			}
		}
		lastStatic = null;
		Vector<Processor> aProcs = new Vector<Processor>(processors);
		runProcessors(aProcs, 0, aProcs.size(), aPaired, aProcessingMode, aTime, true, aProf);
		long aTC = System.currentTimeMillis();
		defaultCompression(aProcessingMode, aTime);
		if(aProf != null) {
			aProf.append(", compression ").append(System.currentTimeMillis()-aTC).append("]");
		}
		finalLeft = getWorkLeft(aProcessingMode, aTime);
		finalRight = getWorkRight(aProcessingMode, aTime);
		if(aSig != null) {
			lastStatic = new Object[] {aSig, aInL, aInR, finalLeft, finalRight};
		}
	}

	/**
	 * The processors aFrom (included) to aTo (excluded) of aProcs at aTime, on the work images of the clip, and those
	 * that move the image (Placer, StereoAligner) on its paired clips too. aAnalyse: the inactive ones analyse their
	 * input (Processor.analyseInactive())
	 */
	void runProcessors(Vector<Processor> aProcs,int aFrom,int aTo,Vector<Clip> aPaired,int aProcessingMode,long aTime,boolean aAnalyse,StringBuilder aProf) {
		for(int p = aFrom;p < aTo;p++) {
			Processor aP = aProcs.elementAt(p);
			if(!aP.isActive) {
				if(aAnalyse) {
					aP.analyseInactive(this, aProcessingMode, aTime);
				}
				continue;
			}
			long aTP = System.currentTimeMillis();
			aP.process2Awt(this,aProcessingMode,aTime);
			//Also process paired clips
			for(Clip aC : aPaired) {
				if(aC.pairedType == 1) {
					//Depthmap
					if(";Placer;StereoAligner;".indexOf(";"+aP.getClassName()+";") >= 0) {
						aP.process2Awt(aC,aProcessingMode,aTime);
					}
				}
			}
			if(aProf != null) {
				aProf.append(", ").append(aP.getClassName()).append(" ").append(System.currentTimeMillis()-aTP);
			}
		}
	}

	/**
	 * True when an active processor before the active ViewTimeShift makes the views (a depth processor: 2D -> stereo
	 * conversion, Depthmap, DepthmapStereo, Scene3D): the shift then comes after the conversion (reBuildConverted())
	 */
	public boolean convertsBeforeShift() {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof ViewTimeShift) {
				return false;
			}
			if(aP.isActive && isDepthProcessor(aP)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The images of the clip at aTime when its views are converted before its ViewTimeShift (convertsBeforeShift()):
	 * the media (and its paired depth map clips) at the media time of each view, aVT = {left, right}
	 * (StereoMovie.viewTimes(): whole frames of the file read), both views read (StereoMovie.reBuildAt(): the readers
	 * of each time read forward), the processors before the shift run at the time line time of that view
	 * (timeForMediaMS()), its view kept: the left view of the conversion at the time of the left view, the right one at
	 * the time of the right view; then the processors after the shift at aTime on that pair. The memories of the
	 * images before (carry-over of the filling, recolorization) are per pass (Processor.passKey)
	 */
	void reBuildConverted(int aProcessingMode,long aTime,long[] aVT,StringBuilder aProf) {
		StereoMovie aSM = (StereoMovie)media;
		Vector<Clip> aPaired = new Vector<Clip>(pairedClips);
		Vector<Processor> aProcs = new Vector<Processor>(processors);
		int aCut = 0;
		while(aCut < aProcs.size() && !(aProcs.elementAt(aCut) instanceof ViewTimeShift)) {
			aCut++;
		}
		BufferedImage[] aOut = new BufferedImage[2];
		BufferedImage[][] aPairedOut = new BufferedImage[aPaired.size()][2];
		for(int v = 0;v < 2;v++) {
			long aT0 = System.currentTimeMillis();
			long aM = aVT[v];
			long aT = timeForMediaMS(aM);
			boolean aRight = v == 1;
			workLeft = workRight = finalLeft = finalRight = null;
			aSM.reBuildAt(aProcessingMode, aM, aRight);
			for(Clip aC : aPaired) {
				if(aC.pairedType == 1) {
					if(aC.followsOrientation) {
						aC.followOrientation(media);
					}
					aC.workLeft = aC.workRight = aC.finalLeft = aC.finalRight = null;
					if(aC.media instanceof StereoMovie) {
						((StereoMovie)aC.media).reBuildAt(aProcessingMode, aM, aRight);
					}
					else {
						aC.media.reBuild(aProcessingMode, aM);
					}
				}
			}
			if(aProf != null) {
				aProf.append(v == 0 ? " [" : ", ").append(media.displayName()).append(aRight ? " right view at " : " left view at ")
					.append(aM).append(" ms: media ").append(System.currentTimeMillis()-aT0);
			}
			applyHlgPeak(aProcessingMode, aT);
			for(int p = 0;p < aCut;p++) {
				aProcs.elementAt(p).passKey = aRight ? Processor.PASS_RIGHT : Processor.PASS_LEFT;
			}
			try {
				runProcessors(aProcs, 0, aCut, aPaired, aProcessingMode, aT, !aRight, aProf);
			}
			finally {
				for(int p = 0;p < aCut;p++) {
					aProcs.elementAt(p).passKey = "";
				}
			}
			aOut[v] = aRight ? getWorkRight(aProcessingMode, aT) : getWorkLeft(aProcessingMode, aT);
			for(int c = 0;c < aPaired.size();c++) {
				Clip aC = aPaired.elementAt(c);
				if(aC.pairedType == 1) {
					aPairedOut[c][v] = aRight ? aC.getWorkRight(aProcessingMode, aT) : aC.getWorkLeft(aProcessingMode, aT);
				}
			}
		}
		//The shift taken: each view at its time, then the processors after it
		workLeft = aOut[0];
		workRight = aOut[1];
		for(int c = 0;c < aPaired.size();c++) {
			Clip aC = aPaired.elementAt(c);
			if(aC.pairedType == 1) {
				aC.workLeft = aPairedOut[c][0];
				aC.workRight = aPairedOut[c][1];
			}
		}
		lastStatic = null;
		runProcessors(aProcs, aCut, aProcs.size(), aPaired, aProcessingMode, aTime, true, aProf);
		long aTC = System.currentTimeMillis();
		defaultCompression(aProcessingMode, aTime);
		if(aProf != null) {
			aProf.append(", compression ").append(System.currentTimeMillis()-aTC).append("]");
		}
		finalLeft = getWorkLeft(aProcessingMode, aTime);
		finalRight = getWorkRight(aProcessingMode, aTime);
	}

	/**
	 * At the end of the processors, in a mode computed in HDR whose images go to an SDR output
	 * (HdrCompression.sdrOutput(): the monitor, an SDR rendering), an HDR clip (isHdrClip()) without an active
	 * compression gets the default one (HdrCompression.compressDefault(): the sigmoid of the HDR videos read in SDR),
	 * on its own (not on the montage: an SDR clip is not changed, a clip with its compression not compressed twice).
	 * An HDR output keeps the values (only the compression the user put in the stack)
	 */
	void defaultCompression(int aProcessingMode,long aTime) {
		if(aProcessingMode < 0 || aProcessingMode >= tde.config.processingHdr.length || !tde.config.processingHdr[aProcessingMode]
				|| !com.cubaix.TDenlive.processors.HdrCompression.sdrOutput(aProcessingMode) || !isHdrClip()) {
			return;
		}
		if(hasActiveCompression()) {
			return;
		}
		BufferedImage aL = getWorkLeft(aProcessingMode, aTime);
		BufferedImage aR = getWorkRight(aProcessingMode, aTime);
		BufferedImage aCL = com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aL);
		setWorkLeft(aCL);
		//The same image for both views (2D): compressed once
		setWorkRight(aR == aL ? aCL : com.cubaix.TDenlive.processors.HdrCompression.compressDefault(aR));
	}

	/** True when the clip has an active HDR compression (no default one for it) */
	public boolean hasActiveCompression() {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP.isActive && aP instanceof com.cubaix.TDenlive.processors.HdrCompression) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True for an HDR clip: an HDR source (Media.isHdrSource()), or an active processor that can bring the image above
	 * the SDR white (Processor.canExceedSdrWhite()): the same for all its images (no change from one image to the next)
	 */
	public boolean isHdrClip() {
		if(media != null && media.isHdrSource()) {
			return true;
		}
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP.isActive && aP.canExceedSdrWhite()) {
				return true;
			}
		}
		return false;
	}

	/** True when an active processor wants the HDR values of the source video (Processor.needsHdrSource()) */
	public boolean needsHdrSource() {
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP.isActive && aP.needsHdrSource()) {
				return true;
			}
		}
		return false;
	}

	//Last images made from a known state: {staticSignature(), input left, input right, final left, final right}
	volatile Object[] lastStatic = null;

	/**
	 * Everything the images of the clip at aTime depend on, besides the images of its media (compared by identity):
	 * the processing settings, the selection (crop box of StereoAligner) and the state of each active processor
	 * (Processor.stateAt()); null when not known (a processor without state, a video, a 3D scene, a paired depth
	 * map clip...): never reused
	 */
	/**
	 * In a mode computed in HDR, an HLG source shown for a display of hlgPeakNits instead of the 1000 nits of its
	 * decoding (utils.HlgPeak): the work images of the clip replaced, before its processors
	 */
	void applyHlgPeak(int aProcessingMode,long aTime) {
		if(Math.abs(hlgPeakNits-com.cubaix.TDenlive.utils.HlgPeak.REF_NITS) < 0.5 || aProcessingMode < 0
				|| aProcessingMode >= tde.config.processingHdr.length || !tde.config.processingHdr[aProcessingMode]
				|| media == null || !media.isHlgSource()) {
			return;
		}
		BufferedImage aL = getWorkLeft(aProcessingMode, aTime);
		BufferedImage aR = getWorkRight(aProcessingMode, aTime);
		BufferedImage aCL = hlgOf(0, aL);
		workLeft = aCL;
		workRight = aR == aL ? aCL : hlgOf(1, aR);
	}

	BufferedImage hlgOf(int aView,BufferedImage aSrc) {
		Object[] aC = hlgCache[aView];
		if(aC != null && aC[0] == aSrc && ((Double)aC[1]) == hlgPeakNits) {
			return (BufferedImage)aC[2];
		}
		BufferedImage aOut = com.cubaix.TDenlive.utils.HlgPeak.apply(aSrc, hlgPeakNits);
		hlgCache[aView] = new Object[] {aSrc, hlgPeakNits, aOut};
		return aOut;
	}

	String staticSignature(int aProcessingMode,long aTime) {
		if(!pairedClips.isEmpty() || !(media instanceof StereoImage) || media instanceof StereoMovie
				|| media instanceof SceneMedia) {
			return null;
		}
		StringBuilder aSB = new StringBuilder();
		aSB.append(aProcessingMode).append(';').append(tde.config.processingResValues[aProcessingMode])
			.append(';').append(tde.config.processingHdr[aProcessingMode]).append(';').append(tde.config.outRatio)
			.append(';').append(tde.config.fastMode).append(';').append(selState)
			//The default compression depends on the output (Clip.defaultCompression())
			.append(';').append(com.cubaix.TDenlive.processors.HdrCompression.sdrOutput(aProcessingMode))
			.append(';').append(hlgPeakNits);
		for(Processor aP : new Vector<Processor>(processors)) {
			if(!aP.isActive) {
				continue;
			}
			String aS = aP.stateAt(aProcessingMode, aTime);
			if(aS == null) {
				return null;
			}
			aSB.append('|').append(aP.getClassName()).append(':').append(aS);
		}
		return aSB.toString();
	}

	/**
	 * True if a processor of the clip makes its whole image at aTime (Objects3D animating the 3D model): the
	 * image of the media, replaced, is not rendered
	 */
	boolean rendersOwnImage(long aTime) {
		if(!(media instanceof Model3DMedia)) {
			return false;
		}
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP instanceof com.cubaix.TDenlive.processors.Objects3D) {
				return ((com.cubaix.TDenlive.processors.Objects3D)aP).rendersAt(aTime);
			}
		}
		return false;
	}

	@Override
	public void setWorkLeft(BufferedImage aBI) {
		workLeft = aBI;
	}

	@Override
	public void setWorkRight(BufferedImage aBI) {
		workRight = aBI;
	}

	@Override
	public BufferedImage getWorkLeft(int aProcessingMode,long aTime) {
		if(workLeft != null) {
			return workLeft;
		}
		return workLeft = media.getWorkLeft(aProcessingMode,aTime);
	}

	@Override
	public BufferedImage getWorkRight(int aProcessingMode,long aTime) {
		if(workRight != null) {
			return workRight;
		}
		return workRight = media.getWorkRight(aProcessingMode,aTime);
	}

	/**
	 * The images of the last reBuild() ({left, right}, null if none), without waiting
	 */
	public BufferedImage[] lastFinal() {
		BufferedImage aL = finalLeft;
		BufferedImage aR = finalRight;
		return aL == null || aR == null ? null : new BufferedImage[] {aL, aR};
	}

	@Override
	public BufferedImage getFinalLeft(int aProcessingMode,long aTime) {
		if(aTime < startTimeMS || aTime >= startTimeMS+durationMS) {
			//Nothing to do
			return null;
		}
		while(finalLeft == null) {
			try {
				Thread.sleep(10);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return finalLeft;
	}

	@Override
	public BufferedImage getFinalRight(int aProcessingMode,long aTime) {
		if(aTime < startTimeMS || aTime >= startTimeMS+durationMS) {
			//Nothing to do
			return null;
		}
		while(finalRight == null) {
			try {
				Thread.sleep(10);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return finalRight;
	}

	@Override
	public float getAlpha(long aTime) {
		if(aTime < startTimeMS || aTime >= startTimeMS+durationMS) {
			//Not in the scope
			return -1.0f;
		}
		float aFadeIn = 1.0f;
		if(fadeInMS > 0 && aTime-startTimeMS < fadeInMS) {
			aFadeIn = (aTime-startTimeMS)/(float)fadeInMS;
		}
		float aFadeOut = 1.0f;
		if(fadeOutMS > 0 && startTimeMS+durationMS-aTime < fadeOutMS) {
			aFadeOut = (startTimeMS+durationMS-aTime)/(float)fadeOutMS;
		}
		return Math.min(aFadeIn, aFadeOut);
	}

	@Override
	public Rectangle drawSwt(GC aGC, int aX, int aY, Rectangle aClippingR) {
		int aStartPos = (int)(aX+startTimeMS * tde.timeLineStack.pixPerMS);
		int aDurationWidth = (int)(durationMS * tde.timeLineStack.pixPerMS);
		bounds = new Rectangle(aStartPos, aY, aDurationWidth, tde.config.thumbH);
		Rectangle aClippingNew = new Rectangle(Math.max(aClippingR.x, bounds.x), aClippingR.y
				, bounds.width-(Math.max(aClippingR.x, bounds.x) - bounds.x), bounds.height);
		if(aClippingNew.width < 0) {
			aClippingNew.width = 0;
		}
		aGC.setClipping(aClippingNew);

		aGC.setBackground(selState == 0 ? tde.gui.colorsSwt.WHITE : tde.gui.colorsSwt.BLUE_L60);
		aGC.setForeground(selState == 0 ? tde.gui.colorsSwt.CUBAIX_BLUE : tde.gui.colorsSwt.CUBAIX_PINK);
		aGC.fillRectangle(bounds);

		int aW = 0;
		while(aW < aDurationWidth) {
			if(aStartPos+aW < aClippingR.x+aClippingR.width) {
				aGC.drawImage(media.getThumbSwt(), aStartPos+aW, aY);
			}
			aW+=media.getThumbSwt().getBounds().width;
		}
		
		if(fadeInMS > 0) {
			aGC.setForeground(tde.gui.colorsSwt.PINK_L92);
			aGC.setLineWidth(2);
			aGC.drawLine(bounds.x, bounds.y+bounds.height
					, (int)(bounds.x+fadeInMS*tde.timeLineStack.pixPerMS), bounds.y);
		}
		if(fadeOutMS > 0) {
			aGC.setForeground(tde.gui.colorsSwt.PINK_L92);
			aGC.setLineWidth(2);
			aGC.drawLine(bounds.x+bounds.width, bounds.y+bounds.height
					, (int)(bounds.x+bounds.width-fadeOutMS*tde.timeLineStack.pixPerMS), bounds.y);
		}
		
		aGC.setForeground(selState == 0 ? tde.gui.colorsSwt.GRAY : tde.gui.colorsSwt.BLUE_L60);
		aGC.setLineWidth(selState == 0 ? 1 : 3);
		aGC.drawRectangle(bounds.x+(selState == 0 ? 0 : 2)-1,bounds.y+(selState == 0 ? 0 : 2)-1
				,bounds.width-(selState == 0 ? 1 : 4)+1,bounds.height-(selState == 0 ? 1 : 4)+1);
		aGC.setLineWidth(1);

		return bounds;
	}

	@Override
	public Rectangle drawAwt(Graphics2D aGC, int aX, int aY, Rectangle aClippingR) {
		return drawAwt(aGC, aX, aY, aClippingR, 0, false);
	}
	
	/**
	 * Clip of a video time line: film strip, and its sound below (aSoundBarH > 0)
	 */
	public Rectangle drawAwt(Graphics2D aGC, int aX, int aY, Rectangle aClippingR,int aSoundBarH,boolean aLineMuted) {
		int aStartPos = (int)(aX+startTimeMS * tde.timeLineStack.pixPerMS);
		int aDurationWidth = (int)(durationMS * tde.timeLineStack.pixPerMS);
		bounds = new Rectangle(aStartPos, aY, aDurationWidth, tde.config.thumbH+aSoundBarH);
		Rectangle aClippingNew = new Rectangle(Math.max(aClippingR.x, bounds.x)
				, aClippingR.y
				, bounds.width-(Math.max(aClippingR.x, bounds.x) - bounds.x)
				, bounds.height);
		if(aClippingNew.width < 0) {
			aClippingNew.width = 0;
		}
		aGC.setClip(aClippingNew.x,aClippingNew.y,aClippingNew.width,aClippingNew.height);

		aGC.setBackground(selState == 0 ? tde.gui.colorsAwt.WHITE : tde.gui.colorsAwt.BLUE_L60);
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.CUBAIX_BLUE : tde.gui.colorsAwt.CUBAIX_PINK);
		aGC.fillRect(bounds.x,bounds.y,bounds.width,bounds.height);

		//Film strip: each image shows the frame at its own position
		int aW = 0;
		int aRight = Math.min(aStartPos+aDurationWidth, aClippingR.x+aClippingR.width);
		while(aStartPos+aW < aRight) {
			BufferedImage aTile = media.getThumbAwt();
			int aTileW = aTile == null ? tde.config.thumbW : Math.max(1, aTile.getWidth());
			if(aStartPos+aW+aTileW >= aClippingR.x) {
				//Time in the media at the middle of the tile
				long aMediaTime = mediaTimeMS(startTimeMS+(long)((aW+aTileW/2)/tde.timeLineStack.pixPerMS));
				BufferedImage aBI = media.getThumbAwtAt(aMediaTime);
				if(aBI != null) {
					aGC.drawImage(aBI, aStartPos+aW, aY,null);
				}
			}
			aW += aTileW;
		}
		
		if(aSoundBarH > 0) {
			//Sound of the clip, below the images
			Rectangle aBar = new Rectangle(bounds.x, aY+tde.config.thumbH, bounds.width, aSoundBarH);
			aGC.setColor(selState == 0 ? tde.gui.colorsAwt.PINK_L92 : tde.gui.colorsAwt.BLUE_L60);
			aGC.fillRect(aBar.x, aBar.y, aBar.width, aBar.height);
			boolean aHeard = soundOn && !aLineMuted;
			aGC.setColor(aHeard ? (selState == 0 ? tde.gui.colorsAwt.CUBAIX_BLUE : tde.gui.colorsAwt.WHITE) : tde.gui.colorsAwt.GRAY);
			drawWave(aGC, aStartPos, aBar, aClippingR);
		}
		
		if(fadeInMS > 0) {
			aGC.setColor(tde.gui.colorsAwt.PINK_L92);
			aGC.setStroke(new BasicStroke(2));
			aGC.drawLine(bounds.x, bounds.y+bounds.height
					, (int)(bounds.x+fadeInMS*tde.timeLineStack.pixPerMS), bounds.y);
		}
		if(fadeOutMS > 0) {
			aGC.setColor(tde.gui.colorsAwt.PINK_L92);
			aGC.setStroke(new BasicStroke(2));
			aGC.drawLine(bounds.x+bounds.width, bounds.y+bounds.height
					, (int)(bounds.x+bounds.width-fadeOutMS*tde.timeLineStack.pixPerMS), bounds.y);
		}
		
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.GRAY : tde.gui.colorsAwt.BLUE_L60);
		aGC.setStroke(new BasicStroke(selState == 0 ? 1 : 3));
		aGC.drawRect(bounds.x+(selState == 0 ? 0 : 2)-1,bounds.y+(selState == 0 ? 0 : 2)-1
				,bounds.width-(selState == 0 ? 1 : 4)+1,bounds.height-(selState == 0 ? 1 : 4)+1);
		aGC.setStroke(new BasicStroke(1));

		return bounds;
	}

	@Override
	public boolean selectWidget(int aX, int aY) {
		return false;
	}

	@Override
	public void select(int aX, int aY, boolean aOutUnselect) {
		if(aX > 0 && aY > 0 //Negative values are used to unselect all (can't click outside the panel)
				&& bounds != null && bounds.contains(aX, aY)) {
			selState = Drawable.THUMBSELSTATE_SELECTED;
			tde.selected.clips.add(this);
		}
		else if(aOutUnselect) {
			selState = Drawable.THUMBSELSTATE_NONE;
		}
	}
	
	/**
	 * Fade in/out level (0..1) at a time on the time line, 1 outside the fades
	 */
	double getFade(double aTime) {
		double aFade = 1.0;
		if(fadeInMS > 0 && aTime-startTimeMS < fadeInMS) {
			aFade = Math.max(0.0, (aTime-startTimeMS)/fadeInMS);
		}
		if(fadeOutMS > 0 && startTimeMS+durationMS-aTime < fadeOutMS) {
			aFade = Math.min(aFade, Math.max(0.0, (startTimeMS+durationMS-aTime)/fadeOutMS));
		}
		return aFade;
	}
	
	/**
	 * Add the sound of this clip to aOut (aNbFrames interleaved stereo samples,
	 * the first one at frame aStartFrame of the time line), with its processors and fades
	 */
	public void mixAudio(long aStartFrame,float[] aOut,int aNbFrames) {
		if(media == null) {
			return;
		}
		AudioReader aAR = getSoundReader();
		if(aAR == null) {
			return;
		}
		long aRate = AudioReader.RATE;
		long aClipStartF = startTimeMS*aRate/1000;
		long aClipEndF = (startTimeMS+durationMS)*aRate/1000;
		long aFrom = Math.max(aStartFrame, aClipStartF);
		long aTo = Math.min(aStartFrame+aNbFrames, aClipEndF);
		if(aTo <= aFrom) {
			return;
		}
		int aN = (int)(aTo-aFrom);
		float[] aBuf = new float[aN*AudioReader.CHANNELS];
		double aFrameMS = 1000.0/aRate;
		long aTimeMS = aFrom*1000/aRate;
		com.cubaix.TDenlive.processors.TrackMixer aTM = getTrackMixer(true);
		if(aTM == null) {
			readSound(aAR, stretch, aFrom, aBuf, aN, aFrameMS);
		}
		else {
			//Several streams at their volumes
			final long aF = aFrom;
			aTM.mix(aAR, aTimeMS, aN, aFrameMS, aBuf, (aR, aK, aTrackBuf) -> readSound(aR, stretchOf(aK), aF, aTrackBuf, aN, aFrameMS));
		}
		for(Processor aP : new Vector<Processor>(processors)) {
			if(aP.isActive) {
				aP.processAudio(this, aBuf, aN, aTimeMS, aFrameMS);
			}
		}
		int aOff = (int)(aFrom-aStartFrame)*AudioReader.CHANNELS;
		for(int f = 0;f < aN;f++) {
			float aFade = (float)getFade((aFrom+f)*aFrameMS);
			aOut[aOff+2*f] += aBuf[2*f]*aFade;
			aOut[aOff+2*f+1] += aBuf[2*f+1]*aFade;
		}
	}
	
	/**
	 * Waveform of the sound of the clip in aArea (current color), with the fades
	 */
	void drawWave(Graphics2D aGC,int aStartPos,Rectangle aArea,Rectangle aClippingR) {
		AudioReader aAR = getSoundReader();
		int aMid = aArea.y+aArea.height/2;
		if(aAR != null) {
			int aXFrom = Math.max(aArea.x, aClippingR.x);
			int aXTo = Math.min(aArea.x+aArea.width, aClippingR.x+aClippingR.width);
			for(int x = aXFrom;x < aXTo;x++) {
				double aT0 = startTimeMS+(x-aStartPos)/tde.timeLineStack.pixPerMS;
				double aT1 = startTimeMS+(x+1-aStartPos)/tde.timeLineStack.pixPerMS;
				float aPeak = aAR.getPeak((long)mediaTimeD(aT0), (long)mediaTimeD(aT1));
				if(aPeak <= 0) {
					continue;
				}
				//Square root: quiet sounds stay visible
				aPeak = (float)(Math.sqrt(aPeak)*getFade(aT0));
				int aPH = (int)(aPeak*(aArea.height/2-1));
				aGC.drawLine(x, aMid-aPH, x, aMid+aPH);
			}
		}
		aGC.drawLine(aArea.x, aMid, aArea.x+aArea.width, aMid);
	}
	
	/**
	 * True if the media of the clip has a sound track (as far as known now)
	 */
	public boolean hasSound() {
		AudioReader aAR = getSoundReader();
		return aAR != null && aAR.hasAudio(0);
	}

	/**
	 * Sound of the clip: its media's, from the right video if soundRight (see Media.getAudioReader(boolean))
	 */
	public AudioReader getSoundReader() {
		return media == null ? null : media.getAudioReader(soundRight);
	}
	
	/**
	 * Draw the clip as a sound (waveform), for the audio time lines
	 */
	public Rectangle drawAudioAwt(Graphics2D aGC, int aX, int aY, Rectangle aClippingR) {
		int aStartPos = (int)(aX+startTimeMS * tde.timeLineStack.pixPerMS);
		int aDurationWidth = (int)(durationMS * tde.timeLineStack.pixPerMS);
		bounds = new Rectangle(aStartPos, aY, aDurationWidth, tde.config.thumbH);
		Rectangle aClippingNew = new Rectangle(Math.max(aClippingR.x, bounds.x)
				, aClippingR.y
				, bounds.width-(Math.max(aClippingR.x, bounds.x) - bounds.x)
				, bounds.height);
		if(aClippingNew.width < 0) {
			aClippingNew.width = 0;
		}
		aGC.setClip(aClippingNew.x,aClippingNew.y,aClippingNew.width,aClippingNew.height);

		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.PINK_L92 : tde.gui.colorsAwt.BLUE_L60);
		aGC.fillRect(bounds.x,bounds.y,bounds.width,bounds.height);

		//Waveform
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.CUBAIX_BLUE : tde.gui.colorsAwt.WHITE);
		drawWave(aGC, aStartPos, bounds, aClippingR);
		
		aGC.setFont(tde.gui.fontsAwt.roboto);
		String aName = media != null && media.displayName() != null ? media.displayName() : fileName;
		aGC.drawString(aName == null ? "" : aName, bounds.x+3, bounds.y+aGC.getFontMetrics().getAscent());
		
		if(fadeInMS > 0) {
			aGC.setColor(tde.gui.colorsAwt.CUBAIX_PINK);
			aGC.setStroke(new BasicStroke(2));
			aGC.drawLine(bounds.x, bounds.y+bounds.height
					, (int)(bounds.x+fadeInMS*tde.timeLineStack.pixPerMS), bounds.y);
		}
		if(fadeOutMS > 0) {
			aGC.setColor(tde.gui.colorsAwt.CUBAIX_PINK);
			aGC.setStroke(new BasicStroke(2));
			aGC.drawLine(bounds.x+bounds.width, bounds.y+bounds.height
					, (int)(bounds.x+bounds.width-fadeOutMS*tde.timeLineStack.pixPerMS), bounds.y);
		}

		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.GRAY : tde.gui.colorsAwt.BLUE_L60);
		aGC.setStroke(new BasicStroke(selState == 0 ? 1 : 3));
		aGC.drawRect(bounds.x+(selState == 0 ? 0 : 2)-1,bounds.y+(selState == 0 ? 0 : 2)-1
				,bounds.width-(selState == 0 ? 1 : 4)+1,bounds.height-(selState == 0 ? 1 : 4)+1);
		aGC.setStroke(new BasicStroke(1));

		return bounds;
	}
	
	public static boolean isDepthProcessorName(String aName) {
		return "Depthmap".equalsIgnoreCase(aName) || "DepthmapStereo".equalsIgnoreCase(aName) || "Scene3D".equalsIgnoreCase(aName);
	}

	public static boolean isDepthProcessor(Processor aP) {
		return aP instanceof Depthmap || aP instanceof DepthmapStereo || aP instanceof com.cubaix.TDenlive.processors.Scene3D;
	}

	/**
	 * The depth map processor of the clip (Depthmap or DepthmapStereo), null if none
	 */
	public Processor getDepthProcessor() {
		for(Processor aP : processors) {
			if(isDepthProcessor(aP)) {
				return aP;
			}
		}
		return null;
	}

	/**
	 * The speed processor: right after the mandatory head processors (isHeadProcessor()) and the depth map
	 * processor, and unmovable, so all the others are below it. Its position does not change the time of the
	 * keys (keyTimeAt(): media time for all), only the chain of the images
	 */
	void placeSpeedProcessor(Processor aP) {
		processors.remove(aP);
		int aPos = 0;
		while(aPos < processors.size()
				&& (isHeadProcessor(processors.elementAt(aPos)) || isDepthProcessor(processors.elementAt(aPos)))) {
			aPos++;
		}
		processors.add(aPos, aP);
	}

	/**
	 * The left / right time shift: right after the mandatory head processors, the depth map processor and the speed
	 * processor, and unmovable: its views are read shifted (reBuild()) before all the other processors, or, with an
	 * active depth processor before it (a 2D -> stereo conversion), converted at the time of each view and taken
	 * after the conversion (reBuildConverted()), as its place says
	 */
	void placeViewTimeShift(Processor aP) {
		processors.remove(aP);
		int aPos = 0;
		while(aPos < processors.size() && (isHeadProcessor(processors.elementAt(aPos))
				|| isDepthProcessor(processors.elementAt(aPos)) || processors.elementAt(aPos) instanceof Speed)) {
			aPos++;
		}
		processors.add(aPos, aP);
	}

	/**
	 * The depth map processor builds the views from the media: always the first one after the mandatory
	 * head processors (isHeadProcessor()), before the speed processor (the signatures of the inpainting
	 * precomputation, made of the processors before it, don't depend on the speed), and unmovable
	 * (see Processor.isUnmovable)
	 */
	void placeDepthProcessor(Processor aP) {
		processors.remove(aP);
		int aPos = 0;
		while(aPos < processors.size() && isHeadProcessor(processors.elementAt(aPos))) {
			aPos++;
		}
		processors.add(aPos, aP);
	}

	/**
	 * The mandatory processors at the head of the list: TimeController, Shapes (not Subtitles), Objects3D
	 */
	static boolean isHeadProcessor(Processor aP) {
		return aP instanceof TimeController
				|| aP instanceof com.cubaix.TDenlive.processors.Objects3D
				|| aP instanceof com.cubaix.TDenlive.processors.SceneCamera
				|| (aP instanceof Shapes && !(aP instanceof Subtitles));
	}

	/**
	 * @return the processor added, null if none (unknown name, or a second depth map processor)
	 */
	public Processor addProcessor(String aProcessorName) {
		boolean aIsDepth = isDepthProcessorName(aProcessorName);
		if(aIsDepth && getDepthProcessor() != null) {
			//Only one, it can't be replaced
			return null;
		}
		int aNb = processors.size();
		if("StereoAligner".equals(aProcessorName)) {
			processors.add(new StereoAligner(tde, this));
		}
		if("ColorAdapter".equals(aProcessorName)) {
			processors.add(new ColorAdapter(tde, this));
		}
		if("HueSaturation".equals(aProcessorName)) {
//			processors.add(new HueSaturation(tde, this));
		}
		if("BrightnessContrast".equals(aProcessorName)) {
			processors.add(new BrightnessContrast(tde, this));
		}
		if("HueSaturation".equals(aProcessorName)) {
			processors.add(new HueSaturation(tde, this));
		}
		if("Depthmap".equalsIgnoreCase(aProcessorName)) {
			processors.add(new Depthmap(tde,this));
		}
		if("DepthmapStereo".equalsIgnoreCase(aProcessorName)) {
			processors.add(new DepthmapStereo(tde,this));
		}
		if("Scene3D".equalsIgnoreCase(aProcessorName)) {
			processors.add(new com.cubaix.TDenlive.processors.Scene3D(tde,this));
		}
		if("Placer".equals(aProcessorName)) {
			processors.add(new Placer(tde, this));
		}
		if("Scripter".equals(aProcessorName)) {
			processors.add(new Scripter(tde, this));
		}
		if("Cropper".equals(aProcessorName)) {
			processors.add(new Cropper(tde, this));
		}
		if("Transparency".equals(aProcessorName)) {
			processors.add(new Transparency(tde, this));
		}
		if("Chromakey".equals(aProcessorName)) {
			processors.add(new Chromakey(tde, this));
		}
		if("Framing".equals(aProcessorName)) {
			processors.add(new Framing(tde, this));
		}
		if("LensCorrection".equals(aProcessorName)) {
			processors.add(new LensCorrection(tde, this));
		}
		if("Volume".equals(aProcessorName)) {
			processors.add(new Volume(tde, this));
		}
		if("Subtitles".equals(aProcessorName)) {
			processors.add(new Subtitles(tde, this));
		}
		if("Speed".equals(aProcessorName) && getSpeedProcessor(false) == null) {
			processors.add(new Speed(tde, this));
		}
		Processor aSimple = ("TrackMixer".equals(aProcessorName) && getTrackMixer(false) != null)
				|| ("ViewTimeShift".equals(aProcessorName) && getViewTimeShift(false) != null) ? null
				: newSimpleProcessor(aProcessorName);
		if(aSimple != null) {
			processors.add(aSimple);
		}
		Processor aAdded = processors.size() > aNb ? processors.lastElement() : null;
		if(aAdded != null && aIsDepth) {
			placeDepthProcessor(aAdded);
		}
		if(aAdded instanceof Speed) {
			placeSpeedProcessor(aAdded);
		}
		//A speed or a depth map processor goes above the time shift of the views
		ViewTimeShift aVTS = getViewTimeShift(false);
		if(aAdded != null && aVTS != null && (aAdded == aVTS || aAdded instanceof Speed || aIsDepth)) {
			placeViewTimeShift(aVTS);
		}
		if(aAdded != null) {
			//The processor just added gets the focus (the changes are for it)
			setFocused(aAdded);
		}
		//No processors panel (a clip changed from another window while the main window is rebuilt...)
		if(tde.gui.processorGUI != null) {
			tde.gui.processorGUI.setProcessors(processors);
		}
		return aAdded;
	}

	public void upProcessor(Processor aP) {
		for(int p = 0;p < processors.size();p++) {
			if(processors.elementAt(p) == aP) {
				if(p <= 1 || processors.elementAt(p-1).isUnmovable){
					return;
				}
				processors.remove(p);
				processors.add(p-1, aP);
				return;
			}
		}
	}

	public void downProcessor(Processor aP) {
		for(int p = 0;p < processors.size();p++) {
			if(processors.elementAt(p) == aP) {
				if(p >= processors.size()-1) {
					return;
				}
				processors.remove(p);
				processors.add(p+1, aP);
				return;
			}
		}
	}

	public void removeProcessor(Processor aP) {
		for(int p = 0;p < processors.size();p++) {
			if(processors.elementAt(p) == aP) {
				final int aPos = p;
				if(aP instanceof Speed) {
					//The clip keeps the same part of its media: its duration changes
					keepMediaEnd(() -> processors.remove(aPos));
				}
				else {
					processors.remove(p);
				}
				aP.removed();
				return;
			}
		}
	}
}
