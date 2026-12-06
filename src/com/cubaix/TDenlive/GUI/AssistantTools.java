package com.cubaix.TDenlive.GUI;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.VideoTimeLine;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.Simulable;

/**
 * The application as a server of tools for the AI assistant, in the manner of an MCP server: a catalogue of
 * tools (name, arguments, what they return) and their calls. Phase 2 of a request (AssistantGUI.decide()): the
 * model computes with them what its actions will give (sizes, edges, light...) and decides the values, without
 * images and without changing the project; phase 3 does the gestures with those values.
 * Tools: the inquiries of the application (measure, describe) and the tools of the processors of the clips of the
 * montage edited (processors.Simulable: Objects3D, Placer, the image processors with sliders...).
 */
public class AssistantTools {
	final TDenlive tde;
	final AssistantInquiry inquiry;

	public AssistantTools(TDenlive aTDe,AssistantInquiry aInquiry) {
		tde = aTDe;
		inquiry = aInquiry;
	}

	/** The tools of the application itself (not of a processor): {name, arguments, what it returns} */
	static final String[][] GLOBAL = {
		{"measure", "clip=<media> at=start,middle,end", "where the clip is in the frame at those times (x, y, w, h in %), "
			+"the edges it touches, its depth (parallax), compared with the first time"},
		{"describe", "name=<media>", "every setting of a media and of its clips (processors and their keys)"},
		{"list_folder", "path=<folder>", "the folders and files it holds (~/3Denlive by default)"},
		{"find_files", "name=<part of the name or *.mp4> kind=video|image|sound|project", "the files of that name, most recent first"},
		{"file_info", "path=<file>", "kind, size, date; for a video / image / sound: format, resolution, duration, streams"},
		{"read_text", "path=<file>", "the beginning of a text file (subtitles, script, notes)"},
		{"view_folder", "path=<folder> kind=image|video|all page=1", "the images (or videos) of a folder as numbered "
			+"thumbnails on one sheet (24 a page), given to you with the next turn: to find the one that shows something "
			+"(\"an image with a dog\")"},
		{"view_file", "path=<image>", "the image itself, given to you with the next turn (to see what it shows)"},
		{"sample_video", "path=<video> count=4 (or at=10,50%)", "images of the video at those times in one sheet, given to "
			+"you with the next turn (to see what it shows)"},
		{"project", "name=<project>", "what another project holds (its medias: videos, images, sounds, with their files; the "
			+"media files of its folder), read without opening it: to find \"the video of the project X\""},
	};

	/**
	 * The catalogue for the model: the global tools, then the tools of each processor of each clip of the montage
	 * edited (UI thread)
	 */
	public String catalogue() {
		StringBuilder aSB = new StringBuilder();
		for(String[] aT : GLOBAL) {
			aSB.append(aT[0]).append(" ").append(aT[1]).append(" -> ").append(aT[2]).append("\n");
		}
		Vector<VideoTimeLine> aLines = new Vector<VideoTimeLine>(tde.timeLineStack.videoTimeLineStack);
		java.util.Set<String> aSeen = new java.util.HashSet<String>();
		for(VideoTimeLine aTL : aLines) {
			for(Clip aC : aTL.clipList) {
				String aMedia = aC.getMedia() == null ? "?" : aC.getMedia().displayName();
				for(Processor aP : aC.getProcessors()) {
					if(!(aP instanceof Simulable) || !aSeen.add(aMedia+"|"+aP.getClassName())) {
						continue;
					}
					for(String[] aT : ((Simulable)aP).tools()) {
						aSB.append(aP.getClassName()).append(".").append(aT[0]).append(" clip=").append(aMedia)
							.append(" at=<start|middle|end|25%> ").append(aT[1]).append(" -> ").append(aT[2]).append("\n");
					}
				}
			}
		}
		return aSB.toString();
	}

	static final Pattern KEY = Pattern.compile("(?<=^|\\s)([a-zA-Z_][a-zA-Z0-9_]*)=");

	/** A call line "Tool.name key=value key=value with spaces" -> {tool, args} */
	public static Object[] parse(String aLine) {
		String aL = aLine.trim();
		int aSp = aL.indexOf(' ');
		String aTool = aSp < 0 ? aL : aL.substring(0, aSp);
		String aRest = aSp < 0 ? "" : aL.substring(aSp+1);
		Map<String,String> aArgs = new LinkedHashMap<String,String>();
		Matcher aM = KEY.matcher(aRest);
		List<int[]> aPos = new ArrayList<int[]>();
		while(aM.find()) {
			aPos.add(new int[] {aM.start(1), aM.end()});
		}
		for(int i = 0;i < aPos.size();i++) {
			String aK = aRest.substring(aPos.get(i)[0], aPos.get(i)[1]-1);
			int aEnd = i+1 < aPos.size() ? aPos.get(i+1)[0] : aRest.length();
			aArgs.put(aK.toLowerCase(), aRest.substring(aPos.get(i)[1], aEnd).trim());
		}
		return new Object[] {aTool, aArgs};
	}

	/** Calls a tool (not on the UI thread); its result, or the error, in English for the model */
	public String call(String aTool,Map<String,String> aArgs) {
		try {
			if(aTool.indexOf('.') < 0) {
				Map<String,Object> aStep = new HashMap<String,Object>(aArgs);
				aStep.put("do", aTool);
				if(!AssistantInquiry.STEPS.contains(aTool)) {
					return "no tool "+aTool+" (a gesture such as add_media, edit_3d_clip, add_processor is not a tool: it is "
							+"done at step 3; write it in DECIDED)";
				}
				return inquiry.run(aStep);
			}
			String aClass = aTool.substring(0, aTool.indexOf('.'));
			String aName = aTool.substring(aTool.indexOf('.')+1);
			Object[] aFound = new Object[3];
			tde.gui.display.syncExec(() -> {
				Clip aC = AssistantInquiry.findClip(tde, aArgs.get("clip"));
				aFound[0] = aC;
				if(aC != null) {
					for(Processor aP : aC.getProcessors()) {
						if(aP instanceof Simulable && aP.getClassName().equalsIgnoreCase(aClass)) {
							aFound[1] = aP;
						}
					}
					List<Long> aTs = AssistantInquiry.clipTimes(aC, aArgs.get("at") != null ? aArgs.get("at") : "middle");
					aFound[2] = aTs.isEmpty() ? null : aTs.get(0);
				}
			});
			if(aFound[0] == null) {
				return "no clip "+(aArgs.get("clip") == null ? "selected" : "of \""+aArgs.get("clip")+"\"");
			}
			if(aFound[1] == null) {
				return "the clip has no processor "+aClass+" with tools (add it first, or use another tool)";
			}
			Clip aClip = (Clip)aFound[0];
			Processor aProc = (Processor)aFound[1];
			long aT = aFound[2] == null ? aClip.getStartTimeMS()+aClip.getDurationMS()/2 : (Long)aFound[2];
			String aR = ((Simulable)aProc).callTool(aName, aArgs, aT, () -> inputOf(aClip, aProc, aT));
			return String.format(java.util.Locale.ROOT, "at %.2f s: ", aT/1000.0)+aR;
		}
		catch(Throwable t) {
			return "error: "+(t.getMessage() == null ? t.toString() : t.getMessage());
		}
	}

	/**
	 * The image entering aProc at aT (left view): the montage rebuilt with aProc and the processors after it off,
	 * under the lock of the monitor, the history not recording, then everything as before. Nothing changed.
	 */
	BufferedImage inputOf(Clip aClip,Processor aProc,long aT) {
		MonitorGUI aMon = tde.gui.monitorGUI;
		History aH = tde.gui.history;
		com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
		try {
			synchronized(aMon) {
				boolean aWasLoading = aH != null && aH.loading;
				List<Processor> aOff = new ArrayList<Processor>();
				try {
					if(aH != null) {
						aH.loading = true;
					}
					boolean aAfter = false;
					for(Processor aP : aClip.getProcessors()) {
						aAfter |= aP == aProc;
						if(aAfter && aP.isActive && aP.isDeactivable) {
							aP.isActive = false;
							aOff.add(aP);
						}
					}
					com.cubaix.TDenlive.processors.StereoAligner.hideBox = true;
					tde.timeLineStack.reBuild(aMon.processingMode, aT);
					BufferedImage[] aLR = aClip.lastFinal();
					return aLR == null ? null : aLR[0];
				}
				finally {
					com.cubaix.TDenlive.processors.StereoAligner.hideBox = false;
					for(Processor aP : aOff) {
						aP.isActive = true;
					}
					if(aH != null) {
						aH.loading = aWasLoading;
					}
				}
			}
		}
		finally {
			com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
			tde.gui.display.asyncExec(aMon::redraw);
		}
	}
}
