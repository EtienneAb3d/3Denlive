package com.cubaix.TDenlive;

import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.util.Vector;

import javax.sound.midi.Patch;

import com.cubaix.TDenlive.xml.XmlMinimalParser;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class TDConfig {
	final public static int PROCESSING_MODE_WORK = 0;
	final public static int PROCESSING_MODE_FULLSCREEN = 1;
	final public static int PROCESSING_MODE_RENDER = 2;
	final public static int PROCESSING_MODE_AUTOALIGN = 3;
	
	final public static int RATIO_FIRSTMEDIA = 0;
	final public static int RATIO_1_1 = 1;
	final public static int RATIO_4_3 = 2;
	final public static int RATIO_16_9 = 3;
	final public static String[] RATIONAMES = new String[] {
			"1M"//1st media
			,"1:1","4:3","16:9"};
	final public static String[] RATIOSHORTNAMES = new String[] {
			"1M"//1st media
			,"1:1","4:3","16:9"};
	final public static double[] RATIOVALUES = new double[] {
			16.0/9.0//1st media
			,1.0,4.0/3.0,16.0/9.0};

	final public static int RES_FIRSTMEDIA = 0;
	final public static int RES_VHS = 1;
	final public static int RES_SD = 2;
	final public static int RES_DVD = 3;
	final public static int RES_HD = 4;
	final public static int RES_FULLHD = 5;
	final public static int RES_QHD = 6;
	final public static int RES_4K = 7;
	final public static int RES_8K = 8;
	final public static String[] RESNAMES = new String[]{
			"1M"//1st media
			,"288 (VHS)","480 (SD)","576 (DVD)","720 (HD)","1080 (FullHD)","1440 (QHD)","2160 (4K)","4320 (8K)"};
	final public static String[] RESSHORTNAMES = new String[]{
			"1M"//1st media
			,"288","480","576","720","1080","1440","2160","4320"};
	final public static int[] RESVALUES = new int[]{
			720//1st media
			,288,480,576,720,1080,1440,2160,4320};
	final public static String[] HDRLIST = new String[]{"SDR","HDR"};
	final public static String[] FPSLIST = new String[] {"25","30","50","60"};
	
	public String lng = "FR";
	//AI panel (GUI/AiClipGUI): kind last chosen (video, music, sfx), and the model of each kind chosen by the user
	//("": the one advised for the hardware, WanGenerator.defaultVariant(), SoundGenerator.defaultModel())
	public String aiKind = "music";
	public String aiVideoModel = "";
	//Colorization model chosen ("": the advised one)
	public String aiColorModel = "";
	//Model of the AI remix (ai.RemixGenerator.Model.id, "": htdemucs)
	public String aiRemixModel = "";
	//Detail of the AI 3D scenes (SceneGenerator.Detail id, "" = advised)
	public String aiSceneDetail = "";
	//Model of the AI 3D scenes (SceneGenerator.Model id, "" = default: Flash3D)
	public String aiSceneModel = "";
	//Model of the AI 3D objects (ObjectGenerator.Model id, "" = default: FLiTo 1 step)
	public String aiObjectModel = "";
	//Model filling the holes of the AI 3D scenes (model3d.SmartFill.Model id, "" = default: the light model)
	public String aiSceneFill = "";
	//Filling model of the AI eraser (SmartFill.Model id, "" = the default one)
	public String aiEraserFill = "";
	//Smart filling of the AI 3D scenes: mesh of the visible Gaussians, cut at the depth edges, then inpainting
	//(model3d.SmartFill)
	public boolean aiSceneSmartFill = true;
	//AI 3D scenes drawn as the mesh of their visible Gaussians (interpolation), else as the Gaussians
	public boolean aiSceneInterp = true;
	//AI 3D scenes shown with their estimated depths in gray
	public boolean aiSceneDepth = false;
	//Thresholding of the AI 3D scenes: the triangles of the mesh whose |cos| with the direction of the depth is below
	//this are holes; shown ("Thresholding") or not
	public double aiSceneCos = com.cubaix.TDenlive.model3d.SmartFill.DEFAULT_COS;
	public boolean aiSceneCut = false;
	//Model of the AI masks (SAM 2.1, "" = the one advised for the hardware)
	public String aiMaskModel = "";
	//Model of the AI assistant (an id of ai.Assistant.MODELS: 4B, 2B-LoRA, 8B, 2B, 8B-4bit...), "" = chosen for the machine
	public String aiAssistantModel = "";
	//NVIDIA cards of the AI assistant at most, 0 = all (Assistant.maxGpus)
	public int aiAssistantGpus = 0;
	//Speech panels (subtitles, voice translation): speech recognition and voice models ("": the advised ones),
	//language spoken ("": recognized), subtitle languages (English names, comma separated; "-": the spoken one),
	//language of the voice translation, original sound kept under the voice
	public String aiAsrModel = "";
	public String aiTtsModel = "";
	public String aiSpokenLang = "";
	public String aiSubLangs = "-";
	public String aiDubLang = "English";
	//Voice of the cascade: "female" / "male" (native, designed), "original" (cloned from the speaker)
	public String aiDubVoice = "speakers";
	public String aiMusicModel = "";
	public String aiSfxModel = "";
	//"No background noise" option of the AI sound effects (SoundGenerator.clean)
	public boolean aiSfxClean = false;
	
	public String renderDir = "";
	
	public int fontSize = 0;//<= 0 : system font size
	public int sashWith = 2;
	public int thumbW = 80;//160/2
	public int thumbH = 45;//90/2

	/**
	 * Width of the heads of the time lines (left of the clips): a thumbnail, the title and the buttons, as the rows
	 * of the lists
	 */
	public int lineHeadW() {
		return thumbW+120;
	}
	
	public boolean fastMode = false;
	
	public boolean[] processingHdr = new boolean[] {
			false//WORK
			,false//FULLSCREEN
			,false//RENDER
			,false//ALIGN
	};
	public String[] processingResNames = new String[] {
			RESSHORTNAMES[RES_DVD]//WORK DVD
			,RESSHORTNAMES[RES_FULLHD]//FULLSCREEN FullHD
			,RESSHORTNAMES[RES_4K]//RENDER 4K
			,"VARIABLE"//ALIGN
	};
	public int[] processingResValues = new int[] {
			//SD=576, HD=720, FullHD=1080, QuadHD=1440, UHD=2160, 8K=4320
			RESVALUES[RES_DVD]//WORK DVD
			,RESVALUES[RES_FULLHD]//FULLSCREEN FullHD
			,RESVALUES[RES_4K]//RENDER 4K
			,RESVALUES[RES_HD]//ALIGN
	};
	public String outRatioName = RATIONAMES[RATIO_16_9];
	public double origRatio = RATIOVALUES[RATIO_16_9];
	public double outRatio = RATIOVALUES[RATIO_16_9];
	public double outFps = 30;
	//Images per second of the monitor (the work copies of the videos read outside RENDER, the images computed while
	//playing): 15 (default), the output rate (outFps) or that of each original video; <monitorFps> of 3De.conf
	public static final int MONITOR_FPS_15 = 0, MONITOR_FPS_OUTPUT = 1, MONITOR_FPS_ORIGINAL = 2;
	public static final String[] MONITOR_FPS_TAGS = {"15", "Output", "Original"};
	//Images computed per second while playing with the original rate of the videos (each video has its own)
	public static final double ORIGINAL_PLAY_FPS = 60;
	public volatile int monitorFps = MONITOR_FPS_15;
	//The configuration of the application (one per session): read by the code without a TDenlive (depth.DepthRanges)
	public static volatile TDConfig current = null;

	{
		current = this;
	}

	/**
	 * Images per second of the work copies of a video of aOrigFps images per second (<= 0: unknown, 15 assumed): 15,
	 * the output rate or its own rate (monitorFps), never more than its own
	 */
	public double workFps(double aOrigFps) {
		double aO = aOrigFps > 0 ? aOrigFps : 15;
		switch(monitorFps) {
		case MONITOR_FPS_OUTPUT:
			return Math.min(outFps, aO);
		case MONITOR_FPS_ORIGINAL:
			return aO;
		default:
			return Math.min(15, aO);
		}
	}

	/** The same for the configuration of the session (15 at most when there is none yet) */
	public static double copyFps(double aOrigFps) {
		TDConfig aC = current;
		return aC == null ? Math.min(15, aOrigFps > 0 ? aOrigFps : 15) : aC.workFps(aOrigFps);
	}

	/** Images computed at most per second by the monitor while playing (MonitorGUI.playFrameMS()) */
	public double monitorPlayFps() {
		switch(monitorFps) {
		case MONITOR_FPS_OUTPUT:
			return outFps;
		case MONITOR_FPS_ORIGINAL:
			return ORIGINAL_PLAY_FPS;
		default:
			return 15;
		}
	}
	//Images of each video decoded ahead while playing (feeding buffer of VideoReader; medias.ClipPrefetcher prepares
	//the clips that long before their start at the 15 fps of the work copies); <videoBufferImages> of 3De.conf
	public static final int VIDEO_BUFFER_DEFAULT = 3, VIDEO_BUFFER_MIN = 1, VIDEO_BUFFER_MAX = 30;
	public int videoBufferImages = VIDEO_BUFFER_DEFAULT;
	//Images per second of the HDR decoding of a work copy measured on this machine (ffmpeg.HdrDecodeBench, once: 
	//<hdrDecodeFps> of 3De.conf, -1 = not measured yet; remove the tag to measure again). Below PLAY_FPS the HDR
	//videos are read outside the rendering from their SDR work copy (VideoReader.hdrFromSdr())
	public double hdrDecodeFps = -1;

	/** videoBufferImages within its limits */
	public int videoBuffer() {
		return Math.max(VIDEO_BUFFER_MIN, Math.min(VIDEO_BUFFER_MAX, videoBufferImages));
	}
	
	public int renderedDefaultRes = 5;//FullHD
	//Dynamic range of the rendered videos (RendererGUI): SDR = H.264 8 bits, HLG / PQ = HDR HEVC 10 bits
	final public static String[] OUTPUT_HDR = new String[]{"SDR","HLG","PQ"};
	public String renderOutputHdr = "SDR";
	
	public void loadGeneral(String aPath) {
		try {
			XmlMinimalParser aXMP = new XmlMinimalParser();
			Vector<XmlObject> aOs = aXMP.parse(aPath);
			for(int o = 0;o < aOs.size();o++) {
				XmlObject aO = aOs.elementAt(o);
				if(aO instanceof XmlTag) {
					XmlTag aT = (XmlTag)aO;
					if("lng".equalsIgnoreCase(aT.tagName)) {
						o++;
						lng = aOs.elementAt(o).text;
						continue;
					}
					if("aiKind".equalsIgnoreCase(aT.tagName)) {
						o++;
						if(!(aOs.elementAt(o) instanceof XmlTag)) {
							aiKind = aOs.elementAt(o).text.trim();
						}
						continue;
					}
					//Empty: automatic (the closing tag is read)
					if("aiVideoModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiVideoModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiMusicModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiMusicModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiAsrModel".equalsIgnoreCase(aT.tagName) || "aiTtsModel".equalsIgnoreCase(aT.tagName)
							|| "aiSpokenLang".equalsIgnoreCase(aT.tagName) || "aiSubLangs".equalsIgnoreCase(aT.tagName)
							|| "aiDubLang".equalsIgnoreCase(aT.tagName) || "aiDubKeep".equalsIgnoreCase(aT.tagName)
							|| "aiDubVoice".equalsIgnoreCase(aT.tagName)) {
						String aTag = aT.tagName.toLowerCase();
						o++;
						String aV = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						switch(aTag) {
						case "aiasrmodel": aiAsrModel = aV; break;
						case "aittsmodel": aiTtsModel = aV; break;
						case "aispokenlang": aiSpokenLang = aV; break;
						case "aisublangs": aiSubLangs = aV; break;
						case "aidublang": aiDubLang = aV.isEmpty() ? "English" : aV; break;
						case "aidubvoice": aiDubVoice = aV.isEmpty() ? "speakers" : aV; break;
						//aiDubKeep of older versions: ignored (no original sound under the voice any more)
						default: break;
						}
						continue;
					}
					if("aiRemixModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiRemixModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
					}
					if("aiColorModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiColorModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("hdrDecodeFps".equalsIgnoreCase(aT.tagName)) {
						o++;
						try {
							hdrDecodeFps = Double.parseDouble(aOs.elementAt(o).text.trim());
						}
						catch(Throwable t) {
							hdrDecodeFps = -1;
						}
						continue;
					}
					if("videoBufferImages".equalsIgnoreCase(aT.tagName)) {
						o++;
						try {
							videoBufferImages = Integer.parseInt(aOs.elementAt(o).text.trim());
						}
						catch(Throwable t) {
							videoBufferImages = VIDEO_BUFFER_DEFAULT;
						}
						continue;
					}
					if("aiSceneCos".equalsIgnoreCase(aT.tagName)) {
						o++;
						try {
							aiSceneCos = Double.parseDouble(aOs.elementAt(o).text.trim());
						}
						catch(Throwable t) {
							aiSceneCos = com.cubaix.TDenlive.model3d.SmartFill.DEFAULT_COS;
						}
						continue;
					}
					if("aiSceneCut".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneCut = !(aOs.elementAt(o) instanceof XmlTag) && "true".equalsIgnoreCase(aOs.elementAt(o).text.trim());
						continue;
					}
					if("aiSceneDepth".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneDepth = !(aOs.elementAt(o) instanceof XmlTag) && "true".equalsIgnoreCase(aOs.elementAt(o).text.trim());
						continue;
					}
					if("aiSceneInterp".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneInterp = aOs.elementAt(o) instanceof XmlTag || !"false".equalsIgnoreCase(aOs.elementAt(o).text.trim());
						continue;
					}
					if("aiSceneSmartFill".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneSmartFill = aOs.elementAt(o) instanceof XmlTag || !"false".equalsIgnoreCase(aOs.elementAt(o).text.trim());
						continue;
					}
					if("aiEraserFill".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiEraserFill = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiSceneFill".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneFill = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiObjectModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiObjectModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiSceneModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiSceneDetail".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSceneDetail = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiAssistantGpus".equalsIgnoreCase(aT.tagName)) {
						o++;
						try {
							aiAssistantGpus = Math.max(0, Integer.parseInt(aOs.elementAt(o).text.trim()));
						}
						catch(Throwable t) {
							aiAssistantGpus = 0;
						}
						continue;
					}
					if("aiAssistantModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiAssistantModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiMaskModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiMaskModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("aiSfxClean".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSfxClean = !(aOs.elementAt(o) instanceof XmlTag) && "true".equalsIgnoreCase(aOs.elementAt(o).text.trim());
						continue;
					}
					if("aiSfxModel".equalsIgnoreCase(aT.tagName)) {
						o++;
						aiSfxModel = aOs.elementAt(o) instanceof XmlTag ? "" : aOs.elementAt(o).text.trim();
						continue;
					}
					if("renderDir".equalsIgnoreCase(aT.tagName)) {
						o++;
						if(!(aOs.elementAt(o) instanceof XmlTag)) {//May be empty
							renderDir = aOs.elementAt(o).text;
						}
						continue;
					}
					if("monitorFps".equalsIgnoreCase(aT.tagName)) {
						o++;
						String aV = aOs.elementAt(o).text.trim();
						monitorFps = MONITOR_FPS_15;
						for(int f = 0;f < MONITOR_FPS_TAGS.length;f++) {
							if(MONITOR_FPS_TAGS[f].equalsIgnoreCase(aV)) {
								monitorFps = f;
							}
						}
						continue;
					}
					if("fastMode".equalsIgnoreCase(aT.tagName)) {
						o++;
						fastMode = "true".equalsIgnoreCase(aOs.elementAt(o).text);
						continue;
					}
					if("processingHdr".equalsIgnoreCase(aT.tagName)) {
						o++;
						String[] aVs = aOs.elementAt(o).text.split("\t");
						processingHdr[0] = "true".equalsIgnoreCase(aVs[0]);
						processingHdr[1] = "true".equalsIgnoreCase(aVs[1]);
						processingHdr[2] = "true".equalsIgnoreCase(aVs[2]);
						continue;
					}
					if("renderOutputHdr".equalsIgnoreCase(aT.tagName)) {
						String aV = aOs.elementAt(++o).text.trim();
						renderOutputHdr = java.util.Arrays.asList(OUTPUT_HDR).contains(aV) ? aV : OUTPUT_HDR[0];
						continue;
					}
					if("processingResNames".equalsIgnoreCase(aT.tagName)) {
						o++;
						String[] aVs = aOs.elementAt(o).text.split("\t");
						processingResNames[0] = aVs[0];
						processingResNames[1] = aVs[1];
						processingResNames[2] = aVs[2];
						continue;
					}
					if("processingResValues".equalsIgnoreCase(aT.tagName)) {
						o++;
						String[] aVs = aOs.elementAt(o).text.split("\t");
						processingResValues[0] = Integer.parseInt(aVs[0]);
						processingResValues[1] = Integer.parseInt(aVs[1]);
						processingResValues[2] = Integer.parseInt(aVs[2]);
						continue;
					}
					if("outRatio".equalsIgnoreCase(aT.tagName)) {
						o++;
						outRatio = Double.parseDouble(aOs.elementAt(o).text);
						continue;
					}
					if("outRatioName".equalsIgnoreCase(aT.tagName)) {
						o++;
						outRatioName = aOs.elementAt(o).text;
						continue;
					}
				}
			}
			//Bug fix
			if(processingResNames[0].matches("[0-9]+")) {
				processingResValues[0] = Integer.parseInt(processingResNames[0]);
			}
			//Bug fix
			if(processingResNames[1].matches("[0-9]+")) {
				processingResValues[1] = Integer.parseInt(processingResNames[1]);
			}
			//Bug fix
			if(processingResNames[2].matches("[0-9]+")) {
				processingResValues[2] = Integer.parseInt(processingResNames[2]);
			}

		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	public void saveGeneral(String aPath) {
		try {
			BufferedWriter aOut = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(aPath), "UTF-8"));
			aOut.write("<lng>"+lng+"</lng>\n");
			aOut.write("<renderDir>"+renderDir+"</renderDir>\n");
			aOut.write("<fastMode>"+fastMode+"</fastMode>\n");
			aOut.write("<monitorFps>"+MONITOR_FPS_TAGS[Math.max(0, Math.min(MONITOR_FPS_TAGS.length-1, monitorFps))]+"</monitorFps>\n");
			aOut.write("<processingHdr>"+processingHdr[0]+"\t"+processingHdr[1]+"\t"+processingHdr[2]+"</processingHdr>\n");
			aOut.write("<renderOutputHdr>"+renderOutputHdr+"</renderOutputHdr>\n");
			aOut.write("<processingResNames>"+processingResNames[0]+"\t"+processingResNames[1]+"\t"+processingResNames[2]+"</processingResNames>\n");
			aOut.write("<processingResValues>"+processingResValues[0]+"\t"+processingResValues[1]+"\t"+processingResValues[2]+"</processingResValues>\n");
			aOut.write("<outRatio>"+outRatio+"</outRatio>\n");
			aOut.write("<outRatioName>"+outRatioName+"</outRatioName>\n");
			aOut.write("<aiKind>"+aiKind+"</aiKind>\n");
			aOut.write("<aiVideoModel>"+aiVideoModel+"</aiVideoModel>\n");
			aOut.write("<aiMusicModel>"+aiMusicModel+"</aiMusicModel>\n");
			aOut.write("<aiSfxModel>"+aiSfxModel+"</aiSfxModel>\n");
			aOut.write("<aiSfxClean>"+aiSfxClean+"</aiSfxClean>\n");
			aOut.write("<aiColorModel>"+aiColorModel+"</aiColorModel>\n");
			aOut.write("<aiRemixModel>"+aiRemixModel+"</aiRemixModel>\n");
			aOut.write("<aiSceneDetail>"+aiSceneDetail+"</aiSceneDetail>\n");
			aOut.write("<aiSceneModel>"+aiSceneModel+"</aiSceneModel>\n");
			aOut.write("<aiObjectModel>"+aiObjectModel+"</aiObjectModel>\n");
			aOut.write("<aiSceneFill>"+aiSceneFill+"</aiSceneFill>\n");
			aOut.write("<aiEraserFill>"+aiEraserFill+"</aiEraserFill>\n");
			aOut.write("<aiSceneSmartFill>"+aiSceneSmartFill+"</aiSceneSmartFill>\n");
			aOut.write("<aiSceneInterp>"+aiSceneInterp+"</aiSceneInterp>\n");
			aOut.write("<aiSceneDepth>"+aiSceneDepth+"</aiSceneDepth>\n");
			aOut.write("<aiSceneCos>"+aiSceneCos+"</aiSceneCos>\n");
			aOut.write("<videoBufferImages>"+videoBuffer()+"</videoBufferImages>\n");
			if(hdrDecodeFps >= 0) {
				aOut.write("<hdrDecodeFps>"+hdrDecodeFps+"</hdrDecodeFps>\n");
			}
			aOut.write("<aiSceneCut>"+aiSceneCut+"</aiSceneCut>\n");
			aOut.write("<aiMaskModel>"+aiMaskModel+"</aiMaskModel>\n");
			aOut.write("<aiAssistantModel>"+aiAssistantModel+"</aiAssistantModel>\n");
			aOut.write("<aiAssistantGpus>"+aiAssistantGpus+"</aiAssistantGpus>\n");
			aOut.write("<aiAsrModel>"+aiAsrModel+"</aiAsrModel>\n");
			aOut.write("<aiTtsModel>"+aiTtsModel+"</aiTtsModel>\n");
			aOut.write("<aiSpokenLang>"+aiSpokenLang+"</aiSpokenLang>\n");
			aOut.write("<aiSubLangs>"+aiSubLangs+"</aiSubLangs>\n");
			aOut.write("<aiDubLang>"+aiDubLang+"</aiDubLang>\n");
			aOut.write("<aiDubVoice>"+aiDubVoice+"</aiDubVoice>\n");
			aOut.flush();
			aOut.close();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
}
