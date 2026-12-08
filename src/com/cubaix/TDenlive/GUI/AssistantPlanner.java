package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.ai.Assistant;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.TimeLineStack;
import com.cubaix.TDenlive.medias.VideoTimeLine;

/**
 * State machine of the AI assistant for the small models (macro mode, 2B): the model never plans a whole answer, it
 * only makes closed decisions (Assistant.decide(): the allowed answers read at the answer cue, Jevify format, about
 * 0.1 s each) and short extractions; the code chains them:
 * 1. the request split into its actions (a generation: one English line per action, the details kept on their line);
 * 2. one action per part (a choice among ACTIONS, the request in context), the actions done once given to one part
 *    only (the most probable assignment among the 3 best of each part);
 * 3. the arguments chosen among what exists (projects, medias, clips, layouts, colors, processors, settings) or
 *    extracted from the request (names, paths, times);
 * 4. a setting: its direction and amplitude (a score of 6 levels), a value from the typical steps of the setting; a
 *    setting the application can simulate (ImageParamProcessor.light): N values simulated, the one whose measure is
 *    the nearest of the change asked;
 * 5. the macros of the driver: every gesture shown to the user (AssistantGUI.doStep());
 * 6. a processor set: its effect checked on the images without / with it (a yes / no and its contrary on the image).
 * The parts that need a free plan (3D modeler, rendering window, questions...) go to the generative rounds of
 * AssistantGUI, one part at a time, with the documentation chosen by decisions (docsFor()).
 * Measured on 20 requests in 6 languages (2B, base model, no adapter: the LoRA of jevify-qwen3-vl-2b-t2 gave nothing
 * more): the actions of 18 requests exact, 0.5 s per request.
 */
class AssistantPlanner {
	//The application (null in the bench: plans only, nothing done)
	final AssistantGUI g;
	//The model: decisions and short generations
	final Brain brain;
	//The project: medias, clips, lines, projects
	final World world;

	/** The decisions and generations of the model (Assistant, or the one of the bench) */
	interface Brain {
		LinkedHashMap<String,Double> decide(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception;
		String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens,List<String> aSteps) throws Exception;
		/** A turn of the executor: ONE line, STEP <tool> ..., DONE, FAIL, ASK or ANSWER (AssistantExecutor) */
		String exec(String aSystem,String aUser,List<String> aImages,List<String> aTools,List<String> aHeads) throws Exception;
	}

	/** A thing of the project the decisions choose among: a media, a clip or a line */
	static class Ent {
		String name;
		//kind(): "3D model, 3D", "video, 2D", "color background"...
		String kind = "";
		//A media: on the time lines; a line: holds clips
		boolean used;
		//A clip: its line; a line: audio or video
		String line;
		boolean audio;
		//A clip: the index of its line in the stack of its kind; a line: its index (0 = V1 / A1)
		int index;
		double start, end;
		//A clip: its fades and its processors ("fade in 1.0 s, effects BrightnessContrast, Speed"), for the
		//verification of a change
		String extra = "";

		Ent(String aName) {
			name = aName;
		}

		/** A clip as an option: "name (kind, line V1, 0.0-5.0 s)" */
		String label() {
			return name+" ("+kind+", line "+line+String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", start, end)+(extra.isEmpty() ? "" : ", "+extra)+")";
		}
	}

	/** The project as the decisions see it (the application, or a project of the bench) */
	interface World {
		/** Name of the project, null when never saved */
		String projectName() throws Exception;
		List<Ent> medias() throws Exception;
		List<Ent> clips() throws Exception;
		/** The video lines (V1 first), then the audio lines */
		List<Ent> lines() throws Exception;
		/** What is selected, where the time cursor is, the effects of the selected clip with their values (one line each); "" none */
		default String details() throws Exception {
			return "";
		}
		/** Projects found: name -> path */
		LinkedHashMap<String,String> projects() throws Exception;
		/** The window as the user sees it now (a PNG file), null: none (the bench: the image of the case, if any) */
		default String screenshot() throws Exception {
			return null;
		}
		/** A path written by the user is a file (the bench: its files are not on the disk: a path with the extension of a file) */
		default boolean isFile(String aPath) {
			return aPath.matches("(?i).*\\.[a-z0-9]{2,5}");
		}
		/** A path written by the user is a folder of the disk: a place to take files from (the bench: none) */
		default boolean isPlace(String aPath) {
			return false;
		}
		/** The media files of the project named aPlace (its medias, then the files of its folder); null: none (the bench) */
		default List<AssistantInquiry.ProjectFile> projectFiles(String aPlace) {
			return null;
		}
	}

	AssistantPlanner(AssistantGUI aG) {
		g = aG;
		brain = new Brain() {
			public LinkedHashMap<String,Double> decide(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception {
				return aG.model.decide(aType, aState, aQuestion, aOptions, aImage);
			}
			public String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens,List<String> aSteps) throws Exception {
				return aG.model.chat(aSystem, aMessages, aImages, aMaxTokens, aSteps);
			}
			public String exec(String aSystem,String aUser,List<String> aImages,List<String> aTools,List<String> aHeads) throws Exception {
				aG.status(aG.tde.gui.lngs.get("Assistant.Thinking"));
				return aG.model.chatExec(aSystem, aUser, aImages, AssistantExecutor.MAX_TOKENS, aTools, aHeads);
			}
		};
		world = new AppWorld(aG);
	}

	/** The bench: the plans of the requests on a project described, nothing done */
	AssistantPlanner(Brain aBrain,World aWorld) {
		g = null;
		brain = aBrain;
		world = aWorld;
	}

	/** The project of the application (read on the UI thread) */
	static class AppWorld implements World {
		final AssistantGUI g;

		AppWorld(AssistantGUI aG) {
			g = aG;
		}

		public boolean isFile(String aPath) {
			java.io.File aF = AppDialog.typedPath(aPath);
			return aF != null && aF.isFile();
		}

		public boolean isPlace(String aPath) {
			java.io.File aF = AppDialog.typedPath(aPath);
			return aF != null && aF.isDirectory();
		}

		public List<AssistantInquiry.ProjectFile> projectFiles(String aPlace) {
			return AssistantInquiry.projectFiles(g.tde, aPlace);
		}

		public String screenshot() throws Exception {
			return AssistantGUI.screenFor("decide") ? g.screenshot() : null;
		}

		public String projectName() throws Exception {
			return g.driver.ui(() -> g.tde.projectName);
		}

		public List<Ent> medias() throws Exception {
			return g.driver.ui(() -> {
				List<Ent> aL = new ArrayList<Ent>();
				for(Media aM : g.tde.mediaList.mediaList) {
					Ent aE = new Ent(aM.displayName());
					aE.kind = kind(aM);
					aE.used = !g.tde.timeLineStack.clipsOf(aM).isEmpty();
					aL.add(aE);
				}
				return aL;
			});
		}

		public List<Ent> clips() throws Exception {
			return g.driver.ui(() -> {
				List<Ent> aL = new ArrayList<Ent>();
				for(int aA = 0;aA < 2;aA++) {
					java.util.Vector<? extends VideoTimeLine> aStack = aA == 0 ? g.tde.timeLineStack.videoTimeLineStack : g.tde.timeLineStack.audioTimeLineStack;
					for(int i = 0;i < aStack.size();i++) {
						VideoTimeLine aTL = aStack.get(i);
						for(Clip aC : aTL.clipList) {
							Ent aE = new Ent(aC.getMedia() != null ? aC.getMedia().displayName() : "?");
							aE.kind = aC.getMedia() != null ? kind(aC.getMedia()) : "?";
							aE.line = aTL.getName();
							aE.audio = aA == 1;
							aE.index = i;
							aE.start = aC.getStartTimeMS()/1000.0;
							aE.end = aC.getMaxTimePosMS()/1000.0;
							StringBuilder aX = new StringBuilder();
							if(aC.getFadeInMS() > 0) {
								aX.append(String.format(java.util.Locale.ROOT, "fade in %.1f s", aC.getFadeInMS()/1000.0));
							}
							if(aC.getFadeOutMS() > 0) {
								aX.append(aX.length() > 0 ? ", " : "").append(String.format(java.util.Locale.ROOT, "fade out %.1f s", aC.getFadeOutMS()/1000.0));
							}
							StringBuilder aPs = new StringBuilder();
							for(com.cubaix.TDenlive.processors.Processor aPr : aC.getProcessors()) {
								String aN = aPr.getClassName();
								if(!"TimeController".equals(aN) && !"StereoAligner".equals(aN) || aC.getProcessors().indexOf(aPr) > 1) {
									aPs.append(aPs.length() > 0 ? " " : "").append(aN).append(aPr.isActive ? "" : " (off)");
								}
							}
							if(aPs.length() > 0) {
								aX.append(aX.length() > 0 ? ", " : "").append("effects ").append(aPs);
							}
							aE.extra = aX.toString();
							aL.add(aE);
						}
					}
				}
				return aL;
			});
		}

		public List<Ent> lines() throws Exception {
			return g.driver.ui(() -> {
				List<Ent> aL = new ArrayList<Ent>();
				for(int aA = 0;aA < 2;aA++) {
					java.util.Vector<? extends VideoTimeLine> aStack = aA == 0 ? g.tde.timeLineStack.videoTimeLineStack : g.tde.timeLineStack.audioTimeLineStack;
					for(int i = 0;i < aStack.size();i++) {
						Ent aE = new Ent(aStack.get(i).getName());
						aE.audio = aA == 1;
						aE.index = i;
						aE.used = !aStack.get(i).clipList.isEmpty();
						aL.add(aE);
					}
				}
				return aL;
			});
		}

		public String details() throws Exception {
			return g.driver.ui(() -> {
				StringBuilder aSB = new StringBuilder();
				TimeLineStack aS = g.tde.timeLineStack;
				aSB.append("TIME CURSOR: ").append(String.format(java.util.Locale.ROOT, "%.1f s", aS.getRequestedTimePosMS()/1000.0))
					.append(String.format(java.util.Locale.ROOT, " (montage duration %.1f s)", aS.getMaxTimePosMS()/1000.0));
				java.util.Vector<VideoTimeLine> aLines = new java.util.Vector<VideoTimeLine>(aS.videoTimeLineStack);
				aLines.addAll(aS.audioTimeLineStack);
				StringBuilder aSel = new StringBuilder();
				for(VideoTimeLine aTL : aLines) {
					if(aTL.selState > 0) {
						aSel.append(aSel.length() > 0 ? ", " : "").append(aTL.getName());
					}
				}
				aSB.append("\nSELECTED LINE: ").append(aSel.length() == 0 ? "none" : aSel);
				StringBuilder aMed = new StringBuilder();
				for(Media aM : g.tde.selected.medias) {
					aMed.append(aMed.length() > 0 ? ", " : "").append(aM.displayName());
				}
				aSB.append("\nSELECTED MEDIA (library): ").append(aMed.length() == 0 ? "none" : aMed);
				if(g.tde.selected.clips.isEmpty()) {
					aSB.append("\nSELECTED CLIP: none");
				}
				for(Clip aC : g.tde.selected.clips) {
					String aLine = "?";
					for(VideoTimeLine aTL : aLines) {
						if(aTL.clipList.contains(aC)) {
							aLine = aTL.getName();
						}
					}
					aSB.append("\nSELECTED CLIP: ").append(aC.getMedia() != null ? aC.getMedia().displayName() : "?").append(" on ").append(aLine)
						.append(String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", aC.getStartTimeMS()/1000.0, aC.getMaxTimePosMS()/1000.0));
					long aT = aS.getRequestedTimePosMS();
					for(com.cubaix.TDenlive.processors.Processor aPr : aC.getProcessors()) {
						String aN = aPr.getClassName();
						if("TimeController".equals(aN)) {
							continue;
						}
						aSB.append("\n  effect ").append(aN).append(aPr.isActive ? "" : " (off)");
						if(aPr instanceof com.cubaix.TDenlive.processors.ParamProcessor) {
							com.cubaix.TDenlive.processors.ParamProcessor aPP = (com.cubaix.TDenlive.processors.ParamProcessor)aPr;
							try {
								double[] aV = aPP.valuesAt(aT);
								com.cubaix.TDenlive.processors.ParamProcessor.Param[] aPs = aPP.params();
								for(int i = 0;i < aPs.length && i < aV.length;i++) {
									aSB.append(i == 0 ? ": " : ", ").append(aPs[i].tag).append("=");
									if(aPs[i].isChoice()) {
										aSB.append(aPs[i].choices[(int)Math.max(0, Math.min(aPs[i].choices.length-1, Math.round(aV[i])))].replaceFirst("^=", ""));
									}
									else {
										aSB.append(Math.round(aV[i]*aPs[i].div));
									}
								}
							}
							catch(Throwable t) {
								//no values for this one
							}
						}
					}
				}
				return aSB.toString();
			});
		}

		public LinkedHashMap<String,String> projects() throws Exception {
			LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
			Matcher aM = Pattern.compile("\"([^\"]+)\" = ([^;]+)").matcher(g.driver.projectsFound());
			while(aM.find() && aL.size() < 60) {
				aL.putIfAbsent(aM.group(1), aM.group(2).trim());
			}
			return aL;
		}
	}

	static final String SPLIT = "Split the request of the user into its separate actions, one short line per action, in English, "
			+"in the order of the request. Keep the details (color, size, duration, name, place, file path) on the line of "
			+"their action. ONE thing described with its materials, colors, texts, parts = ONE line. Keep names and paths exactly. "
			+"Do not add actions that are not asked. Only the lines, nothing else.\n"
			+"Examples:\n'Créer un projet X avec un fond bleu' ->\ncreate a project named X\nadd a blue background\n"
			+"'Crée un titre 3D Bonjour en rouge' ->\ncreate a red 3D title Bonjour\n"
			+"'Ouvre Plage, rends-la plus lumineuse et exporte' ->\nopen the project Plage\nmake the video brighter\nexport the montage to a video\n"
			+"'Créer un clip 3D avec un texte Bonjour en alu brossé sur une planche en bois' ->\ncreate a 3D model: text Bonjour in brushed aluminium on a wooden board\n"
			+"'Mets le clip 3D en V1 au début' ->\nmove the 3D clip to the line V1 at 0 s\n"
			+"'Comment on rend le montage ?' ->\nexplain how to render the montage";

	/** The actions of a part (key -> description for the model) */
	static final LinkedHashMap<String,String> ACTIONS = new LinkedHashMap<String,String>();
	static {
		ACTIONS.put("open_project", "open an existing project");
		ACTIONS.put("save_project", "save the project, or create a new project with a name");
		ACTIONS.put("add_media", "add a media file from the disk to the media list (import a video, photo or sound: a file named or with a path, or taken from a project or a folder)");
		ACTIONS.put("add_background", "a plain color background under everything");
		ACTIONS.put("add_color_clip", "make a NEW plain color clip (a color background) in the media list");
		ACTIONS.put("add_to_timeline", "put a media of the media list (not yet on the time lines) on the time lines, on a line V1, V2...");
		ACTIONS.put("move_clip", "move a clip ALREADY on the time lines to another line (V1, V2...), above / below another clip, or to another start time (also relative to another clip: after it, during its fade out, overlapping its end)");
		ACTIONS.put("delete_clip", "delete or remove a clip");
		ACTIONS.put("clip_time", "change the length of a clip on the time lines or where it ends: shorten it, limit it to N seconds, make it N seconds long, end it at N seconds, skip its beginning (not its start time on the time lines: that is a move)");
		ACTIONS.put("cut_clip", "cut or split a clip at a time");
		ACTIONS.put("fade", "a fade in or a fade out of a clip");
		ACTIONS.put("processor", "change the image or the sound of a clip, add an effect to a clip: brightness, colors, warmer / cooler, black and white, 3D conversion, speed, volume, sharpness, vignette, grain, crop, size and place, subtitles, alignment of the views");
		ACTIONS.put("build_3d_model", "build a NEW 3D object or 3D text from nothing, in the 3D modeler (not a conversion of a video or a photo to 3D)");
		ACTIONS.put("edit_3d", "change or animate an existing 3D object or 3D clip, or a part of it (a board, a text, a shape of the 3D model): its material, wood, metal, color, texture, rotation, turn, spin, size, moving forward toward the viewer, its state at the start / end (not putting it on the time lines)");
		ACTIONS.put("render", "export the whole montage into a video FILE (\"render\" also means \"make\" in some languages: not that)");
		ACTIONS.put("ai_generate", "generate something new with an AI: music, sound effects, a video, an image, a voice, a translation, subtitles of a speech");
		ACTIONS.put("undo", "undo the last change");
		ACTIONS.put("find_files", "find where a file or a project is on the disk");
		ACTIONS.put("question", "a question to answer or something to explain, nothing to change");
		ACTIONS.put("other", "something else");
	}

	//A setting taken to one of its ends only above this probability
	static final double END_P = 0.85;

	//A new 3D model put on the time lines only above this probability (its choice)
	static final double ONLINE_P = 0.6;

	//Below this probability the action of a part is not trusted: the part goes to the generative rounds
	static final double MIN_ACTION_P = 0.35;

	/** Actions given to one part only */
	static final Set<String> ONCE = Set.of("open_project", "save_project", "render", "undo", "find_files", "add_background", "build_3d_model", "delete_clip");

	/** Actions planned freely by the generative rounds (their windows, their many settings) */
	static final Set<String> GENERATIVE = Set.of("render", "ai_generate", "find_files", "question", "other");

	/**
	 * THE PROCEDURE OF A TASK: its action gives, by the code, the tools it may use (the groups of cards), the tools that
	 * end it and the effect that shows it done. The groups were chosen by the model (groupsFor(): 10 decisions, 30 s for an
	 * import) and an import got the group "project", whose save_project_as the executor used after the import had worked:
	 * the project of the user saved under the name of the project the video came from. An action not in this table (other,
	 * a 3D model to build) or not sure (below MIN_ACTION_P) still gets its groups by the model, without the tools of OWNED_TOOLS.
	 */
	static final Map<String,List<String>> ACTION_GROUPS = Map.ofEntries(
			Map.entry("open_project", List.of("project", "files")),
			Map.entry("save_project", List.of("project")),
			Map.entry("add_media", List.of("medias", "files")),
			Map.entry("add_background", List.of("medias")),
			Map.entry("add_color_clip", List.of("medias")),
			Map.entry("add_to_timeline", List.of("medias", "timeline")),
			Map.entry("move_clip", List.of("timeline")),
			Map.entry("delete_clip", List.of("timeline")),
			Map.entry("clip_time", List.of("timeline")),
			Map.entry("cut_clip", List.of("timeline")),
			Map.entry("fade", List.of("timeline")),
			Map.entry("processor", List.of("effects")),
			Map.entry("edit_3d", List.of("model3d")),
			Map.entry("build_3d_model", List.of("model3d")),
			Map.entry("render", List.of("render")),
			Map.entry("ai_generate", List.of("ai")),
			Map.entry("undo", List.of("project")),
			Map.entry("find_files", List.of("files")));

	/**
	 * The tools that change something beyond the task that uses them (the project saved or opened, changes undone, a clip
	 * deleted): only the action that IS them gets them; for any other task their cards are removed and a step of them is
	 * refused by the code (outOfScope()). Never a save, an opening, an undo or a deletion the user did not ask.
	 */
	static final Map<String,Set<String>> OWNED_TOOLS = Map.of(
			"save_project", Set.of("save_project", "save_project_as"),
			"open_project", Set.of("open_project"),
			"undo", Set.of("undo", "redo"),
			"delete_clip", Set.of("delete_clip"));

	/** The buttons (help keys) of the same kind, clicked by click / double_click: the action that may click them */
	static final Map<String,String> GUARDED_KEYS = Map.of("SaveProject", "save_project", "OpenProject", "open_project",
			"PackProject", "save_project", "Render", "render", "TrashClip", "delete_clip", "AddAI", "ai_generate");

	/**
	 * The groups of tools that start long work nobody asked for: only the action that is them gets them, also when the
	 * groups are chosen by the model (a 3D model to build got [model3d, ai, effects]: the executor opened the AI
	 * generators, "Text to 3D", and could not go on)
	 */
	static final Map<String,String> OWNED_GROUPS = Map.of("ai", "ai_generate", "render", "render");

	/** The tools that ARE the action: once one succeeded with its effect seen (goalOf()), the task ends (AssistantExecutor.finished()) */
	static final Map<String,Set<String>> END_TOOLS = Map.of(
			"save_project", Set.of("save_project", "save_project_as"),
			"open_project", Set.of("open_project"),
			"undo", Set.of("undo"),
			"delete_clip", Set.of("delete_clip"),
			"add_media", Set.of("add_media"),
			"add_color_clip", Set.of("add_color_clip"),
			"add_background", Set.of("add_background"),
			"add_to_timeline", Set.of("add_to_timeline"),
			"build_3d_model", Set.of("build_3d_model"));

	/** What the executor is told when it says DONE and the effect of the task is not seen */
	static final Map<String,String> GOAL_TEXT = Map.of(
			"add_media", "the file is not in the LIBRARY yet",
			"build_3d_model", "no new 3D model in the LIBRARY yet",
			"add_color_clip", "no new color clip in the LIBRARY yet",
			"add_background", "no new clip on the TIME LINES yet",
			"add_to_timeline", "no new clip on the TIME LINES yet",
			"cut_clip", "the clip is not cut yet",
			"delete_clip", "the clip is still on the TIME LINES",
			"open_project", "the project is not open yet");

	static final LinkedHashMap<String,String> LAYOUTS = new LinkedHashMap<String,String>();
	static {
		LAYOUTS.put("2d", "flat, ordinary 2D video or photo (also when nothing is said)");
		LAYOUTS.put("parallel", "side by side (SBS), left view on the left");
		LAYOUTS.put("crossed", "side by side, crossed views (right view on the left)");
		LAYOUTS.put("left_right", "two files, one per eye");
		LAYOUTS.put("anaglyph", "red / cyan colored 3D image");
		LAYOUTS.put("sound", "music, voice, sound file");
	}

	static final LinkedHashMap<String,String> PROCESSORS = new LinkedHashMap<String,String>();
	static {
		PROCESSORS.put("BrightnessContrast", "brightness, darker / brighter, contrast");
		PROCESSORS.put("HueSaturation", "saturation of the colors, vivid / dull, black and white, hue");
		PROCESSORS.put("ColorTemperature", "warmer (orange) / cooler (blue) colors");
		PROCESSORS.put("Vibrance", "vibrance: livelier colors keeping the skin tones");
		PROCESSORS.put("Sharpen", "sharpness, sharper / less blurred");
		PROCESSORS.put("Smoothing", "smoothing, softer skin, less noise");
		PROCESSORS.put("Vignette", "dark corners, vignette");
		PROCESSORS.put("Grain", "film grain");
		PROCESSORS.put("Depthmap", "convert a 2D photo or video to 3D (relief, depth)");
		PROCESSORS.put("StereoAligner", "align the left and right views, move the screen plane, image more in front / behind");
		PROCESSORS.put("Placer", "move, resize the image in the frame, picture in picture");
		PROCESSORS.put("Cropper", "crop the edges");
		PROCESSORS.put("Speed", "speed of the clip: slow motion, faster");
		PROCESSORS.put("Volume", "volume of the sound, louder / quieter, mute");
		PROCESSORS.put("Subtitles", "subtitles from a .srt file");
	}

	/**
	 * A setting of a processor the planner sets by itself: help key of its slider, what "more" means, the value that
	 * changes nothing, the steps of a little / clear / much change (in slider units), the sign of "more", the limits,
	 * the tag of the ParamProcessor and the measure of ImageParamProcessor.light (null: not simulated)
	 */
	static class Setting {
		//What its two directions mean for the user ("darker" / "brighter"): "more" = the sign of the steps
		final String key, less, more, tag, measure;
		final double neutral, little, clear, much, sign, min, max;
		Setting(String aKey,String aLess,String aMore,double aNeutral,double aLittle,double aClear,double aMuch,double aSign,double aMin,double aMax,String aTag,String aMeasure) {
			key = aKey; less = aLess; more = aMore; neutral = aNeutral; little = aLittle; clear = aClear; much = aMuch; sign = aSign; min = aMin; max = aMax;
			tag = aTag; measure = aMeasure;
		}
	}

	static final Map<String,List<Setting>> SETTINGS = new HashMap<String,List<Setting>>();
	static {
		SETTINGS.put("BrightnessContrast", List.of(
				new Setting("Brightness", "darker", "brighter, lighter", 0, 1000, 2000, 3500, 1, -10000, 10000, null, null),
				new Setting("Contrast", "less contrast, flatter", "more contrast, more punch", 0, 300, 600, 1200, 1, -10000, 10000, null, null)));
		SETTINGS.put("HueSaturation", List.of(
				new Setting("Saturation", "less saturated, duller colors, toward black and white", "more saturated, more vivid colors", 0, 200, 500, 1000, 1, -10000, 10000, null, null),
				new Setting("HSBrightness", "darker", "brighter", 0, 1000, 2000, 3500, 1, -10000, 10000, null, null)));
		SETTINGS.put("ColorTemperature", List.of(
				new Setting("ColorTemperature_kelvin", "cooler, colder, bluer", "warmer, more orange, more yellow", 6500, 700, 1500, 2500, -1, 1000, 15000, null, null)));
		SETTINGS.put("Vibrance", List.of(
				new Setting("Vibrance_intensity", "duller, calmer colors", "livelier, more vivid colors", 0, 25, 60, 120, 1, -200, 200, "intensity", "saturation")));
		SETTINGS.put("Sharpen", List.of(
				new Setting("Sharpen_amount", "softer, less sharp", "sharper, crisper", 100, 50, 120, 250, 1, 0, 500, null, null)));
		SETTINGS.put("Volume", List.of(
				new Setting("Gain", "quieter, lower volume", "louder, higher volume", 10000, 2500, 5000, 8000, 1, 0, 40000, null, null)));
	}


	//Measured change of the light (relative) for a little / clear / much change asked, for the simulations
	static final double[] TARGET = {0.06, 0.15, 0.30};

	/** A part of the request and its action */
	static class Part {
		String text;
		String action;
		Map<String,Double> probs;
		//The result the code planned, checked on the state of the project after the steps (verify()) instead of asking
		//the model: the clip of that name (expectClip) after them, with each of expectHas in its entry of the state
		//(", line V2,", ", 0.0-"), or gone (expectGone); null: none (asked to the model)
		String expectClip = null;
		//The project the steps open or save: its name (without .3De) is the one of the project in the state afterwards
		String expectProject = null;
		List<String> expectHas = new ArrayList<String>();
		boolean expectGone = false;
		//The steps add a media to the library: one media more in the state afterwards (an import, a 3D model built)
		boolean expectMedia = false;
		//The last verify() was decided by the code (expectMedia, expectProject, expectClip), not by the model: only then a
		//change judged not the task is undone
		boolean byCode = false;
		//The clip the code already knows the task is about (a media put on the time lines by a task before: "overlap the 3D
		//clip with the V2 clip" after "add the 3D clip to V1"), null: chosen by the decisions
		String clipOf = null;
		//The groups of tools the executor got, its attempts, why it is not done (a key of Assistant.Reason_<key> and its
		//detail), the question it asked the user, the answer it gave
		List<String> groups = new ArrayList<String>();
		int attempts = 0;
		String reasonKey = null;
		String reasonText = "";
		String question = null;
		boolean answered = false;
		//The orchestration: what its steps answered (the results judged at the end), and its state
		StringBuilder results = new StringBuilder();
		//Its steps done, with their results (given to the generative rounds that go on with it: not done again)
		java.util.LinkedHashMap<Map<String,Object>,String> stepsDone = new java.util.LinkedHashMap<Map<String,Object>,String>();
		int status = TODO;
		//Its text shown to the user (labels())
		String label = null;
		//A task made of an aspect of a part before it (a 3D change: the move after the turn): that part, whose steps
		//are given to it as done
		Part after = null;
		//Its aspects made tasks of their own (plan()): not asked again in its steps; how many
		//The kind of change of a 3D object (way3D()): rotate_clip, spin, other
		String way = null;
		//What the steps of the code leave of the part (aspects of a 3D change done by the generative rounds after them),
		//null: nothing
		String rest = null;
		public String toString() {
			return text+" -> "+action;
		}
	}

	//The window as the user sees it, given with every decision (null: none); taken again at the start of each task
	String screen = null;

	static final String SCREEN_NOTE = "SCREEN: the image is the application window right now (the media list at the left, the monitor in the middle, "
			+"the time lines at the bottom with the lines V1, V2... and A1 and their clips, the panel of the selected clip at the right, any "
			+"window open). Look at it with the state below: it shows how things are really arranged.\n";

	/** A closed decision (Brain.decide) with the screen when there is one (aImage: an image of its own, else the screen) */
	LinkedHashMap<String,Double> ask(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception {
		if(aImage == null && screen != null) {
			return brain.decide(aType, SCREEN_NOTE+aState, aQuestion, aOptions, screen);
		}
		return brain.decide(aType, aState, aQuestion, aOptions, aImage);
	}

	/** The screen as it is now, for the decisions that follow */
	void lookAtScreen() {
		try {
			screen = world.screenshot();
		}
		catch(Throwable t) {
			screen = null;
		}
	}

	//State of a part: not done yet, done (verified), done but its effect not seen in the state of the project (judged
	//at the end on the results of its steps), not done
	static final int TODO = 0, DONE = 1, UNVERIFIED = 2, NOT_DONE = 3;

	//Last media added by the plan (a later part puts it on the time lines)
	String addedMedia = null;
	//The medias this request put on the time lines (-> their line): a later task that names one again means that clip,
	//not a second one; the clips offered to the later tasks say it (clipsNow(), clip())
	final LinkedHashMap<String,String> placedNow = new LinkedHashMap<String,String>();
	//The parts of the request being done (a creation looks whether a later part puts it on the time lines)
	List<Part> parts = new ArrayList<Part>();
	//The processor set by the plan, to check
	List<String[]> toCheck = new ArrayList<String[]>();

	/**
	 * The request done: ORCHESTRATOR (this class) and EXECUTOR (AssistantExecutor).
	 * 1. Plan: the request cut into tasks (one change each), the action of each by closed decisions, the list shown.
	 * 2. Execute, task by task: a question is answered from the documentation (answer()); a task the code can resolve
	 *    is done by its steps (steps(), doVerified(): the state of the project before / after); any other task is
	 *    given ALONE to the executor (byExecutor(), one tool per turn) under the procedure of its action: the tools of
	 *    its action only (ACTION_GROUPS; a save, an opening, an undo, a deletion only for the action that is it,
	 *    OWNED_TOOLS), ended as soon as the code sees it done (goalOf(), END_TOOLS).
	 * 3. Control: a task whose effect is not in the state is judged on the results of its steps (partDone()) and
	 *    reported when the judge doubts, never done again (its steps worked); a task the code could not do (a step
	 *    failed, its change was not the task: redo()) is tried once by the executor, told what was done.
	 * 4. Report: written by the code, never by the model: "Done", or "Done, except: <task> (<reason>)".
	 * @return true when done (or stopped, or a question asked), false when the planner gives it to the generative
	 * rounds whole (nothing planned)
	 */
	boolean run(String aPrompt) throws Exception {
		addedMedia = null;
		placedNow.clear();
		toCheck.clear();
		lookAtScreen();
		//1. Plan
		g.status(g.tde.gui.lngs.get("Assistant.Planning"));
		List<Part> aParts = plan(aPrompt);
		if(aParts == null || g.stopRequested) {
			return true;
		}
		if(aParts.isEmpty()) {
			Assistant.log("PLAN", "nothing planned: generative rounds");
			return false;
		}
		Assistant.log("PLAN", String.join("\n", aParts.stream().map(Part::toString).toList()));
		parts = aParts;
		labels(aParts);
		tasksMsg = null;
		showTasks(aParts, null);
		List<String> aDone = new ArrayList<String>();
		Set<String> aSeen = new java.util.HashSet<String>();
		//2. Execute
		Part aPrevious = null;
		for(Part aP : aParts) {
			if(g.stopRequested) {
				return true;
			}
			showTasks(aParts, aP);
			execute(aP, aPrevious, aPrompt, aSeen, aDone);
			aPrevious = aP;
			if(aP.question != null) {
				return askUser(aParts, aP);
			}
		}
		//3. Control
		for(Part aP : aParts) {
			if(g.stopRequested) {
				return true;
			}
			if(aP.status == UNVERIFIED || redo(aP)) {
				showTasks(aParts, aP);
			}
			if(aP.status == UNVERIFIED) {
				//Its effect is not in the state of the project (keys of a 3D clip, a setting): judged on its results. Not
				//done again when the judge doubts (its steps worked: doing them again adds the change twice), reported
				g.status(g.tde.gui.lngs.get("Assistant.Checking"));
				aP.status = partDone(aP.text, aP.results.toString()) ? DONE : NOT_DONE;
				if(aP.status == NOT_DONE) {
					aP.reasonKey = "unchecked";
				}
				Assistant.log("CONTROL OF THE PART", aP.text+": "+(aP.status == DONE ? "done" : "NOT DONE (reported, not done again)")+"\n"+aP.results);
			}
			if(redo(aP)) {
				//Done by the code and not done (a step failed, or nothing the task asks happened): once by the executor,
				//told what was done
				Assistant.log("PART DONE AGAIN BY THE EXECUTOR", aP.text);
				aP.status = byExecutor(aP, aPrompt, null) ? DONE : NOT_DONE;
				if(aP.question != null) {
					return askUser(aParts, aP);
				}
			}
		}
		//4. Report
		if(!g.stopRequested) {
			check(aPrompt);
			showTasks(aParts, null);
			report(aParts);
		}
		remember(aDone, null);
		return true;
	}

	/**
	 * A task done by the code is done again by the executor only when the code did not do it: a step failed, or its change
	 * was not the task (undone). Never when its steps worked and only a judge doubts ("unchecked"): the change done twice
	 */
	static boolean redo(Part aP) {
		return aP.status == NOT_DONE && aP.attempts == 0 && ("failed".equals(aP.reasonKey) || "nothing".equals(aP.reasonKey));
	}

	/**
	 * The request to plan when the user answers a question of the executor: the request before, what was done, the
	 * question and the answer; the message alone when it does not answer it (a new request: decided by a yes and its
	 * contrary)
	 */
	String requestAfterQuestion(String aMessage) throws Exception {
		List<String[]> aH = g.history;
		String aQuestion = aH.get(aH.size()-1)[1].replaceFirst("^QUESTION\\s*", "");
		String aPrev = null;
		for(int i = aH.size()-2;i >= 0;i--) {
			if("user".equals(aH.get(i)[0]) && !aH.get(i)[1].startsWith("[")) {
				aPrev = aH.get(i)[1];
				break;
			}
		}
		if(aPrev == null) {
			return aMessage;
		}
		String aState = "Question asked to the user: "+aQuestion+"\nMessage of the user: "+aMessage;
		Map<String,Double> aY = ask("noul", aState, "Does the message answer the question?", null, null);
		Map<String,Double> aN = ask("noul", aState, "Is the message a new request, not an answer to the question?", null, null);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		if((aY.get("1")+1-aN.get("1"))/2 < 0.5) {
			Assistant.log("NEW REQUEST (not the answer to the question)", aMessage);
			return aMessage;
		}
		String aDone = g.carryDone == null || g.carryDone.isEmpty() ? "" : "\n(Already done before the question, never again: "+String.join("; ", g.carryDone)+")";
		return aPrev+aDone+"\n(You asked: "+aQuestion+")\nThe user answers: "+aMessage;
	}

	//A task that points at what the task before found or made ("open it", "lower its volume"): the split writes English
	static final java.util.regex.Pattern REFERS = java.util.regex.Pattern.compile("\\b(it|its|them|their|that one|this one)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

	/** The task points at the result of the task before: the code cannot resolve it, the executor gets what was done before */
	static boolean refersBefore(Part aP,Part aPrevious) {
		return aPrevious != null && aP.after == null && REFERS.matcher(aP.text).find();
	}

	/** One task done, its state set (execute() of the orchestrator) */
	void execute(Part aP,Part aPrevious,String aPrompt,Set<String> aSeen,List<String> aDone) throws Exception {
		//The screen after the tasks before
		lookAtScreen();
		if("question".equals(aP.action)) {
			answer(aP, aPrompt);
			aP.status = DONE;
			return;
		}
		if(refersBefore(aP, aPrevious)) {
			aP.status = byExecutor(aP, aPrompt, "Before (the task says it, its, them for what this found or made): "+aPrevious.text
					+(aPrevious.results.length() > 0 ? ". Steps done: "+aPrevious.results.toString().trim() : "")) ? DONE : NOT_DONE;
			return;
		}
		boolean aScripted = aP.after == null && !GENERATIVE.contains(aP.action) && aP.probs.getOrDefault(aP.action, 0.0) >= MIN_ACTION_P;
		List<Map<String,Object>> aSteps = aScripted ? steps(aP, aPrompt) : null;
		//Nothing to do: done by a task before (a placement said again)
		if(aSteps != null && aSteps.isEmpty()) {
			aP.status = DONE;
			return;
		}
		if(aSteps != null && !aSeen.add(String.valueOf(aSteps))) {
			//The same steps as a task before: said twice by the split (done), or this task asks something its action did
			//not catch: "overlap the 3D clip with the V2 clip during its fade-out" got add_to_timeline, its steps were those of
			//the task before, skipped, and the task was said done with nothing done. Its action decided again on the project
			//of now, without the action that repeated; still nothing new: the executor, told what was done
			if(sameAsBefore(aP, aPrevious, aPrompt)) {
				Assistant.log("SAME TASK AS BEFORE", aP.text+" = "+aPrevious.text+": done by it");
				aP.status = DONE;
				return;
			}
			String aFirst = aP.action;
			//What the steps of the first action expected (the clip, the media) no longer holds
			aP.expectClip = null;
			aP.expectHas.clear();
			aP.expectGone = false;
			aP.expectMedia = false;
			aP.expectProject = null;
			LinkedHashMap<String,String> aPoss = possible(aP.text, aPrompt, true);
			aPoss.remove(aFirst);
			aP.probs = decideBoth(shortState()+"\nRequest of the user: "+aPrompt+"\nTask: "+aP.text+"\nAlready done before for this request: "
					+(aPrevious == null ? "" : aPrevious.results.toString().trim()), "Which action does this Task need (this Task only: what was done before is done)?", aPoss);
			aP.action = top(aP.probs);
			aSteps = aP.probs.getOrDefault(aP.action, 0.0) >= MIN_ACTION_P && !GENERATIVE.contains(aP.action) ? steps(aP, aPrompt) : null;
			Assistant.log("ACTION DECIDED AGAIN", aP.text+": "+aFirst+" repeated the steps of a task before -> "+aP.action
					+(aSteps == null ? " (not resolved: the executor)" : ""));
			if(aSteps != null && !aSeen.add(String.valueOf(aSteps))) {
				aSteps = null;
			}
			if(aSteps == null) {
				aP.status = byExecutor(aP, aPrompt, aPrevious == null || aPrevious.results.length() == 0 ? null
						: "Already done for the task before (not to do again): "+aPrevious.results.toString().trim()) ? DONE : NOT_DONE;
				return;
			}
		}
		if(aSteps == null) {
			//Not a task the code resolves: the executor, alone with it (an aspect of a task before: told what was done)
			aP.status = byExecutor(aP, aPrompt, aP.after == null ? null : "Before: "+aP.after.results.toString().trim()) ? DONE : NOT_DONE;
			return;
		}
		//The task done by its steps and verified; a change that is not the task undone, the second action tried once
		int aV = doVerified(aP, aSteps, aPrompt, aDone);
		if(aV < 0) {
			if(!g.stopRequested) {
				aP.status = NOT_DONE;
				aP.reasonKey = "failed";
			}
			return;
		}
		if(aV == 0) {
			aP.status = NOT_DONE;
			aP.reasonKey = "nothing";
			String aAlt = secondAction(aP);
			if(aAlt != null) {
				String aFirst = aP.action;
				aP.action = aAlt;
				List<Map<String,Object>> aSteps2 = steps(aP, aPrompt);
				Assistant.log("SECOND ACTION", aP.text+": "+aFirst+" -> "+aAlt+(aSteps2 == null ? " (not resolved)" : ""));
				if(aSteps2 != null) {
					doVerified(aP, aSteps2, aPrompt, aDone);
				}
			}
		}
	}

	/** The end of the request, written by the code */
	void report(List<Part> aParts) {
		List<String> aMissing = new ArrayList<String>();
		boolean aOnlyAnswers = true;
		for(Part aP : aParts) {
			aOnlyAnswers &= "question".equals(aP.action) || aP.answered;
			if(aP.status == NOT_DONE) {
				String aKey = aP.reasonKey == null ? "nothing" : aP.reasonKey;
				String aWhy = g.tde.gui.lngs.get("Assistant.Reason_"+aKey)
						+(aP.reasonText == null || aP.reasonText.isEmpty() ? "" : " : "+aP.reasonText);
				aMissing.add("« "+(aP.label == null ? aP.text : aP.label)+" » ("+aWhy+")");
			}
		}
		Assistant.log("ORCHESTRATION", String.join("\n", aParts.stream().map(p -> p.text+": "
				+(p.status == DONE ? "done" : p.status == NOT_DONE ? "NOT DONE ("+p.reasonKey+" "+p.reasonText+")" : "?")).toList()));
		if(!aMissing.isEmpty()) {
			g.say(AssistantOverlay.INFO, g.tde.gui.lngs.get("Assistant.DoneExcept").replace("%PARTS%", String.join(" ; ", aMissing)));
		}
		else if(!aOnlyAnswers) {
			g.sayKey(AssistantOverlay.INFO, "Assistant.Done");
		}
	}

	/**
	 * The executor asked a question: said, kept in the conversation as the last message (the next message of the user
	 * answers it: AssistantGUI.run()), what was done kept
	 */
	boolean askUser(List<Part> aParts,Part aAsking) {
		g.say(AssistantOverlay.ASSISTANT, aAsking.question);
		List<String> aDone = new ArrayList<String>();
		for(Part aP : aParts) {
			if(aP.status == DONE) {
				aDone.add(aP.text);
			}
		}
		g.carryDone = aDone;
		g.carryQuestionedTask = aAsking.text;
		showTasks(aParts, null);
		g.history.add(new String[] {"assistant", "QUESTION "+aAsking.question});
		Assistant.log("QUESTION OF THE EXECUTOR", aAsking.question);
		return true;
	}

	//The message of the list of the tasks in the discussion (replaced at each update)
	volatile AssistantOverlay.Msg tasksMsg = null;

	/**
	 * The texts of the tasks shown to the user, in the language of the user (the parts are in English, the language
	 * of the decisions): one generation for all of them, else the English texts
	 */
	void labels(List<Part> aParts) {
		for(Part aP : aParts) {
			aP.label = aP.text;
		}
		String aLng = g.language();
		if("English".equals(aLng) || aParts.isEmpty()) {
			return;
		}
		try {
			StringBuilder aSB = new StringBuilder();
			for(Part aP : aParts) {
				aSB.append(aP.text).append("\n");
			}
			List<String[]> aMsgs = new ArrayList<String[]>();
			aMsgs.add(new String[] {"user", aSB.toString().trim()});
			String aAns = brain.chat("Translate each line into "+aLng+", short, one line each, in the same order. Keep names, "
					+"numbers and paths exactly. Only the lines, nothing else.", aMsgs, null, 40*aParts.size(), null);
			if(aAns == null) {
				return;
			}
			List<String> aL = new ArrayList<String>();
			for(String aLine : aAns.split("\n")) {
				String aT = aLine.replaceAll("^\\s*(?:[-*•]|\\d+[.)])\\s*", "").trim();
				if(!aT.isEmpty()) {
					aL.add(aT);
				}
			}
			if(aL.size() == aParts.size()) {
				for(int i = 0;i < aL.size();i++) {
					aParts.get(i).label = aL.get(i);
				}
			}
		}
		catch(Throwable t) {
			System.err.println("AI assistant: tasks not translated ("+t.getMessage()+")");
		}
	}

	/**
	 * The list of the tasks in the discussion (one message, updated): ☐ to do, ▸ being done (aNow), ✓ done, ✗ not done
	 */
	void showTasks(List<Part> aParts,Part aNow) {
		if(g.overlay == null) {
			return;
		}
		StringBuilder aSB = new StringBuilder(g.tde.gui.lngs.get("Assistant.Tasks"));
		for(Part aP : aParts) {
			String aMark = aP == aNow ? "▸" : aP.status == DONE ? "✓" : aP.status == NOT_DONE ? "✗" : "☐";
			aSB.append("\n").append(aMark).append(" ").append(aP.label == null ? aP.text : aP.label);
		}
		String aText = aSB.toString();
		g.ui(() -> tasksMsg = g.overlay.update(tasksMsg, AssistantOverlay.STEP, aText));
	}

	/**
	 * The groups of tools a task needs (their cards go to the executor): the first by a choice among the groups
	 * (asked in both orders), then up to two more while a yes and its contrary say the tools are not enough
	 */
	List<String> groupsFor(String aTask,String aPrompt) throws Exception {
		LinkedHashMap<String,String> aLeft = AssistantCards.groups();
		List<String> aChosen = new ArrayList<String>();
		if(aLeft.isEmpty()) {
			return aChosen;
		}
		String aCtx = shortState()+"\nRequest of the user: "+aPrompt+"\nTask: "+aTask;
		for(int i = 0;i < 3 && !aLeft.isEmpty() && !(g != null && g.stopRequested);i++) {
			if(i > 0) {
				String aS = aCtx+"\nGroups of tools already chosen: "+aChosen;
				Map<String,Double> aY = ask("noul", aS, "Does the task also need tools of another group?", null, null);
				Map<String,Double> aN = ask("noul", aS, "Are the tools already chosen enough for the task?", null, null);
				if(aY == null || aN == null || (aY.get("1")+1-aN.get("1"))/2 < 0.5) {
					break;
				}
			}
			String aG = best(aCtx+(i > 0 ? "\nGroups of tools already chosen: "+aChosen : ""),
					"Which group of tools does the task need"+(i > 0 ? " besides those chosen" : "")+"?", aLeft);
			aChosen.add(aG);
			aLeft.remove(aG);
		}
		Assistant.log("GROUPS OF TOOLS", aTask+" -> "+aChosen);
		return aChosen;
	}

	/** The action a task is done under: its action when sure, else "other" (no tool of OWNED_TOOLS) */
	static String scopeOf(Part aP) {
		return aP.action != null && aP.probs != null && aP.probs.getOrDefault(aP.action, 0.0) >= MIN_ACTION_P ? aP.action : "other";
	}

	/** The groups of tools of a task: those of its action (ACTION_GROUPS), else chosen by the model (groupsFor()) */
	List<String> groupsOf(Part aP,String aPrompt) throws Exception {
		String aAction = scopeOf(aP);
		List<String> aG = ACTION_GROUPS.get(aAction);
		if(aG != null) {
			Assistant.log("GROUPS OF TOOLS", aP.text+" -> "+aG+" (action "+aP.action+")");
			return new ArrayList<String>(aG);
		}
		List<String> aL = new ArrayList<String>(groupsFor(aP.text, aPrompt));
		if(aL.removeIf(x -> OWNED_GROUPS.containsKey(x) && !OWNED_GROUPS.get(x).equals(aAction))) {
			Assistant.log("GROUPS OF TOOLS", aP.text+" -> "+aL+" (AI generators / rendering left out: not the action "+aAction+")");
		}
		if(aL.isEmpty()) {
			aL.add("look");
		}
		return aL;
	}

	/** The cards of a task done under aAction: those of the tools of OWNED_TOOLS removed unless the action is theirs */
	static List<AssistantCards.Card> scoped(List<AssistantCards.Card> aCards,String aAction) {
		Set<String> aOwn = OWNED_TOOLS.getOrDefault(aAction, Set.of());
		List<AssistantCards.Card> aL = new ArrayList<AssistantCards.Card>();
		for(AssistantCards.Card aC : aCards) {
			boolean aGuarded = OWNED_TOOLS.values().stream().anyMatch(s -> s.contains(aC.tool));
			if(!aGuarded || aOwn.contains(aC.tool)) {
				aL.add(aC);
			}
		}
		return aL;
	}

	/**
	 * Why a step is outside a task done under aAction (a save, an opening, an undo, a deletion, a rendering it does not
	 * ask), null: allowed
	 * @param aKeyOfId the help key of a control listed by its id (c12), null: not known (the bench)
	 */
	static String outOfScope(String aAction,Map<String,Object> aStep,java.util.function.Function<String,String> aKeyOfId) {
		String aDo = String.valueOf(aStep.get("do"));
		for(Map.Entry<String,Set<String>> aE : OWNED_TOOLS.entrySet()) {
			if(aE.getValue().contains(aDo) && !aE.getKey().equals(aAction)) {
				return "the task does not ask to "+aDo.replace('_', ' ');
			}
		}
		if(aDo.equals("click") || aDo.equals("double_click")) {
			Object aK = aStep.get("key");
			String aKey = aK == null ? null : aK.toString().trim();
			if(aKey == null && aStep.get("id") != null && aKeyOfId != null) {
				aKey = aKeyOfId.apply(aStep.get("id").toString().trim());
			}
			String aOwner = aKey == null ? null : GUARDED_KEYS.get(aKey);
			if(aOwner != null && !aOwner.equals(aAction)) {
				return "the task does not ask for the button "+aKey;
			}
		}
		if(aDo.equals("key") && !"delete_clip".equals(aAction)) {
			String aKey = String.valueOf(aStep.get("key")).trim().toLowerCase();
			Object aOn = aStep.get("on");
			if((aKey.equals("delete") || aKey.equals("backspace")) && aOn != null && !aOn.toString().isBlank()) {
				return "the task does not ask to delete";
			}
		}
		return null;
	}

	/**
	 * The effect that shows a task of aAction done, seen by the code from the state of now (null: none, the executor says
	 * DONE): a media more in the library, a clip more on the time lines, a clip less, another project open
	 */
	java.util.function.BooleanSupplier goalOf(String aAction) throws Exception {
		switch(aAction) {
		case "add_media":
		case "add_color_clip":
		case "build_3d_model": {
			int aN = world.medias().size();
			return () -> count(() -> world.medias().size()) > aN;
		}
		case "add_background":
		case "add_to_timeline":
		case "cut_clip": {
			int aN = world.clips().size();
			return () -> count(() -> world.clips().size()) > aN;
		}
		case "delete_clip": {
			int aN = world.clips().size();
			return () -> {
				int aNow = count(() -> world.clips().size());
				return aNow >= 0 && aNow < aN;
			};
		}
		case "open_project": {
			String aName = world.projectName();
			return () -> {
				try {
					String aNow = world.projectName();
					return aNow != null && !aNow.equals(aName);
				}
				catch(Throwable t) {
					return false;
				}
			};
		}
		}
		return null;
	}

	/** The step of the steps done before (all succeeded) that uses a tool doing the action, null: none */
	static String priorEnd(Map<Map<String,Object>,String> aPrior,Set<String> aEndTools) {
		if(aPrior == null || aEndTools == null || aEndTools.isEmpty()) {
			return null;
		}
		for(Map<String,Object> aStep : aPrior.keySet()) {
			if(aEndTools.contains(String.valueOf(aStep.get("do")))) {
				return AssistantGUI.describe(aStep);
			}
		}
		return null;
	}

	/** A count read from the world, -1 when it cannot be read */
	static int count(java.util.concurrent.Callable<Integer> aC) {
		try {
			return aC.call();
		}
		catch(Throwable t) {
			return -1;
		}
	}

	/** The application as the executor sees it */
	class AppEnv implements AssistantExecutor.Env {
		public String state() throws Exception {
			return executorState();
		}
		public String controls() throws Exception {
			//Only while a window other than the main one is open (the executor works by help keys otherwise)
			return g.driver.ui(() -> g.driver.windows().size() > 1 ? AssistantFormat.controls(g.driver.snapshot(true)) : null);
		}
		public String run(Map<String,Object> aStep) throws Exception {
			return g.runStep(aStep);
		}
		public String screen() {
			return AssistantGUI.screenFor("exec") ? g.screenshot() : null;
		}
		public List<String> takeImages() {
			List<String> aL = new ArrayList<String>(g.pendingImages);
			g.pendingImages.clear();
			return aL;
		}
		public boolean stopped() {
			return g.stopRequested;
		}
		public String language() {
			return g.language();
		}
	}

	/**
	 * The conditional continuations of the cards (their `then` / `when` / `only`): "what does the task ask?" between two
	 * concrete states, a closed choice (asked in both orders). Judging the results or each tool was measured unreliable
	 * on the small models, classifying the request this way 8 / 9 ("add the video X" = the media list only, "add X to the
	 * time lines" = also the time lines).
	 * @return the probability that the task asks for the continuation
	 */
	double continuation(String aTask,AssistantCards.Card aCard) throws Exception {
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		aOpts.put("more", aCard.when);
		aOpts.put("only", aCard.only);
		//The step of the card as done: the model compares the task with it (without it "add the video X" was classified as
		//also asking for the time lines; with it 8 / 9)
		String aLine = aCard.line;
		int k = aLine.indexOf(" — ");
		String aWhat = k < 0 ? aLine : aLine.substring(k+3);
		int aDot = aWhat.indexOf(". ");
		String aState = "Task: "+aTask+"\nStep done: "+aCard.tool+": "+(aDot > 0 ? aWhat.substring(0, aDot) : aWhat);
		Map<String,Double> aP = decideBoth(aState, "What does the task ask?", aOpts);
		return aP.getOrDefault("more", 0.0);
	}

	//(No veto of a judge on a DONE of the executor any more: its second attempt, told "do what is missing", did steps nobody
	//asked, after a first attempt that had worked. The effect of a task is checked by the code when it can be seen, goalOf())

	//A continuation of a card is a goal above this (probed: asked 0.5 to 0.98, not asked 0.00 on 6 of 7 requests)
	static final double CONTINUATION_P = 0.4;

	/** What a task given to the executor ended with, after the control of the code */
	static class Outcome {
		boolean done;
		boolean stopped;
		//The information the executor gave (a read-only task)
		String answer = null;
		//The question for the user (the executor tried and a value is missing)
		String question = null;
		String reasonKey = null;
		String reasonText = "";
		int attempts = 0;
		int gestures = 0;
		//What the executor decided where the task left a choice open ("DONE decided: ..."), said to the user at the end
		String decided = null;
		final StringBuilder results = new StringBuilder();
	}

	/**
	 * The core of a task given to the executor, free of the interface (the executor bench runs it on a simulated
	 * application): the continuations the cards ask for are decided first and become goals of the task; then at most two
	 * attempts, each controlled by the code. The procedure is that of the action of the task (aAction): its tools only
	 * (a save, an opening, an undo, a deletion it does not ask refused by the code), it ends as soon as the code sees its
	 * effect (goalOf(), END_TOOLS). A second attempt only when the first one did not do the task: a step failed, nothing
	 * changed, or the effect of the task not seen; never after a DONE whose effect is seen or cannot be seen (a judge of
	 * the results made it go on "for what is missing" and it did steps nobody asked).
	 * @param aReadOnly the task only reads (the executor may ANSWER, nothing to control)
	 */
	Outcome controlled(String aTask,List<AssistantCards.Card> aCards,boolean aReadOnly,boolean aMayFailAtOnce,boolean aStateVisible,String aHint,AssistantExecutor.Env aEnv) throws Exception {
		return controlled(aTask, null, aCards, aReadOnly, aMayFailAtOnce, aStateVisible, aHint, null, aEnv);
	}

	/** The bench: no action (no scope, no effect checked by the code) */
	Outcome controlled(String aTask,List<AssistantCards.Card> aCards,boolean aReadOnly,boolean aMayFailAtOnce,boolean aStateVisible,String aHint,
			Map<Map<String,Object>,String> aPrior,AssistantExecutor.Env aEnv) throws Exception {
		return controlled(aTask, null, aCards, aReadOnly, aMayFailAtOnce, aStateVisible, aHint, aPrior, aEnv);
	}

	/**
	 * @param aTask the task, with the request it comes from (withRequest()) or alone
	 * @param aAction the action the task is done under (scopeOf()), null: none (the bench)
	 * @param aPrior the steps already done for the task (step -> result), null: none
	 */
	Outcome controlled(String aTask,String aAction,List<AssistantCards.Card> aCards,boolean aReadOnly,boolean aMayFailAtOnce,boolean aStateVisible,String aHint,
			Map<Map<String,Object>,String> aPrior,AssistantExecutor.Env aEnv) throws Exception {
		Outcome aO = new Outcome();
		String aStateBefore = aStateVisible ? aEnv.state() : null;
		AssistantExecutor.Spec aSpec = new AssistantExecutor.Spec();
		aSpec.task = aTask;
		aSpec.cards = aAction == null ? aCards : scoped(aCards, aAction);
		aSpec.readOnly = aReadOnly;
		aSpec.mayFailAtOnce = aMayFailAtOnce;
		if(aAction != null) {
			java.util.function.Function<String,String> aKeyOfId = g == null || g.driver == null ? null : aId -> {
				try {
					return g.driver.ui(() -> {
						Object aC = g.driver.ids.get(aId);
						Object aK = aC instanceof org.eclipse.swt.widgets.Widget && !((org.eclipse.swt.widgets.Widget)aC).isDisposed()
								? ((org.eclipse.swt.widgets.Widget)aC).getData(AssistantDriver.TIP_KEY) : null;
						return aK == null ? null : aK.toString();
					});
				}
				catch(Throwable t) {
					return null;
				}
			};
			aSpec.refuse = aStep -> outOfScope(aAction, aStep, aKeyOfId);
			aSpec.reached = aReadOnly ? null : goalOf(aAction);
			aSpec.endTools = END_TOOLS.getOrDefault(aAction, Set.of());
		}
		if(aPrior != null) {
			for(Map.Entry<Map<String,Object>,String> aE : aPrior.entrySet()) {
				aSpec.prior.add(new String[] {AssistantGUI.describe(aE.getKey()), aE.getValue(), "ok"});
				aSpec.done.put(AssistantExecutor.signature(aE.getKey()), AssistantExecutor.oneLine(aE.getValue(), 200));
				if(!AssistantExecutor.isRead(String.valueOf(aE.getKey().get("do")))) {
					aO.gestures++;
				}
			}
			//Steps were tried: DONE is allowed at the first turn (STEP only forced it to repeat a step done)
			aSpec.tried = aSpec.prior.size();
		}
		if(!aReadOnly) {
			for(AssistantCards.Card aC : aSpec.cards) {
				if(aC.then == null || aC.when == null || aC.only == null) {
					continue;
				}
				double aMore = continuation(bare(aTask), aC);
				if(aMore >= CONTINUATION_P) {
					//A goal of the task, ticked by the code when its tool succeeded (DONE refused until then)
					//In force once the tool of the card was used (its third element)
					aSpec.goals.add(new String[] {aC.when.replaceFirst("^the task also asks to ", ""), aC.then.split("\\s+")[0], aC.tool});
					Assistant.log("CONTINUATION OF A CARD", aC.id+": "+aC.when);
				}
				else if(aMore <= 0.1) {
					//Clearly not asked: said to the executor (it put a media on the time lines nobody asked for)
					aSpec.notAsked.add(aC.then.split("\\s+")[0]+": "+aC.only);
				}
			}
			//The step that does the action already done (by the code, or by the attempt before) and nothing more asked:
			//the task is done, never given again (the project created by save_project_as was saved again)
			String aEndStep = priorEnd(aPrior, aSpec.endTools);
			if(aEndStep != null && aSpec.goals.isEmpty()) {
				Assistant.log("TASK ALREADY DONE", aTask+": "+aEndStep+" done before, nothing more asked: not given to the executor");
				aO.done = true;
				return aO;
			}
			AssistantDossier aDossier = prepare(aTask, aEnv, aSpec.cards);
			aSpec.knowledge = aDossier.knowledge;
			aSpec.facts = aDossier.factsText();
			aSpec.plan = aDossier.planText();
		}
		AssistantExecutor aEx = new AssistantExecutor((s, u, imgs, tools, heads) -> brain.exec(s, u, imgs, tools, heads), aEnv);
		String aH = aHint;
		for(int aTry = 0;aTry < 2;aTry++) {
			aSpec.hint = aH;
			if(aEnv.stopped()) {
				aO.stopped = true;
				return aO;
			}
			AssistantExecutor.Result aR = aEx.run(aSpec);
			aO.attempts++;
			aO.gestures += aR.gestures;
			aO.results.append(aR.observations());
			//The effect of the task seen by the code, its goals ticked: done, whatever the executor ended with (it may have
			//failed on a step it did after the task)
			boolean aSeen = !aReadOnly && aSpec.isReached() && AssistantExecutor.openGoals(aSpec, aR).isEmpty();
			if(aSeen && aR.end != AssistantExecutor.End.STOPPED && aR.end != AssistantExecutor.End.ASK) {
				aO.done = true;
				aO.reasonKey = null;
				aO.decided = aR.end == AssistantExecutor.End.DONE && aR.text != null && !aR.text.isBlank() ? aR.text : null;
				return aO;
			}
			switch(aR.end) {
			case STOPPED:
				aO.stopped = true;
				return aO;
			case ANSWER:
				aO.answer = aR.text;
				aO.done = true;
				return aO;
			case ASK:
				aO.question = aR.text;
				return aO;
			case DONE:
				if(aReadOnly) {
					aO.done = true;
					return aO;
				}
				if(aO.gestures == 0) {
					aO.reasonKey = "nothing";
					aH = "Nothing was changed yet: do the task with the tools.";
				}
				else if(aSpec.reached != null) {
					//Its effect can be seen and is not: not done (told what is not seen yet)
					aO.reasonKey = "nothing";
					aH = "The task is not done: "+GOAL_TEXT.getOrDefault(aAction, "its result is not in STATE yet")+".";
				}
				else if(aTry == 0 && aSpec.prior.isEmpty() && aStateBefore != null && aStateBefore.equals(aEnv.state())) {
					//The task changes the project and the project did not change: a task not done (a move that only
					//selected the clip)
					aO.reasonKey = "unchecked";
					aH = "Nothing changed in the project (STATE is the same as before): the task is not done yet. Use the right tool.";
				}
				else {
					//Its DONE after changes: done (its effect cannot be seen by the code)
					aO.done = true;
					aO.reasonKey = null;
					aO.decided = aR.text == null || aR.text.isBlank() ? null : aR.text;
					return aO;
				}
				break;
			default:
				aO.reasonKey = aR.end == AssistantExecutor.End.EXHAUSTED ? "long" : "failed";
				aO.reasonText = aR.text;
				aH = "It ended with: "+aR.text+". Another way.";
				break;
			}
			Assistant.log("EXECUTOR ATTEMPT "+aO.attempts+" NOT ENOUGH", aTask+": "+aO.reasonKey+" "+aO.reasonText);
			//What this attempt did is the first of STEPS DONE of the next one (not a hint it copies), and DONE is allowed at once
			for(String[] aL : aR.log) {
				if(!"skipped".equals(aL[2])) {
					aSpec.prior.add(aL.clone());
					aSpec.tried++;
				}
			}
		}
		return aO;
	}

	/**
	 * A task done by the EXECUTOR, alone with it: the cards of the groups of tools chosen for it, one tool per turn,
	 * controlled by controlled()
	 * @param aHint what is known of before (a task before, a previous attempt), null: none
	 * @return true when done; false when not (aP.reasonKey / reasonText say why), or when it asks a question (aP.question)
	 */
	static final String ASKED_OPEN = " (the user asked: \"";

	/** The task with the request it comes from (the executor reads both: its names, "it" and "them") */
	static String withRequest(String aTask,String aPrompt) {
		return aTask+ASKED_OPEN+aPrompt+"\")";
	}

	/**
	 * The task alone. The judges read only it: with the request they saw the other tasks ("Create a new project X" done by
	 * the task before) as asked here and shown by no result: a veto, a second attempt that did the steps again
	 */
	static String bare(String aTask) {
		int k = aTask.indexOf(ASKED_OPEN);
		return k < 0 ? aTask : aTask.substring(0, k);
	}


	boolean byExecutor(Part aP,String aPrompt,String aHint) throws Exception {
		aP.groups = groupsOf(aP, aPrompt);
		List<AssistantCards.Card> aCards = AssistantCards.cardsOf(aP.groups);
		if(aCards.isEmpty()) {
			aCards = AssistantCards.cardsOf(List.of("controls", "look"));
		}
		boolean aReadOnly = aP.groups.stream().allMatch(x -> x.equals("files") || x.equals("look"));
		g.pendingImages.clear();
		//The tasks that change what the state of the project shows (medias, clips, lines, fades): no change = not done
		boolean aStateVisible = !aReadOnly && aP.groups.stream().allMatch(x -> x.equals("project") || x.equals("medias") || x.equals("timeline"));
		//The steps the code did for this task are steps done of the executor (STEPS DONE, not done again), not a free hint
		//The request is given with a task only when it is that one task (its own words: the language, the names). With several tasks
		//the executor of the first one "create a project" did the import of the second too, then the control ran it again: the media
		//imported twice. The tasks keep their details on their line (the split), the judges read the task alone (bare())
		String aGiven = parts.size() > 1 ? aP.text : withRequest(aP.text, aPrompt);
		Outcome aO = controlled(aGiven, scopeOf(aP), aCards, aReadOnly, "other".equals(aP.action), aStateVisible, aHint, aP.stepsDone, new AppEnv());
		aP.attempts += aO.attempts;
		aP.results.append(aO.results);
		if(aO.decided != null && g.driver != null) {
			g.driver.addDecision(aO.decided);
		}
		aP.reasonKey = aO.reasonKey;
		aP.reasonText = aO.reasonText;
		if(aO.stopped) {
			return false;
		}
		if(aO.question != null) {
			aP.question = aO.question;
			return false;
		}
		if(aO.answer != null) {
			g.say(AssistantOverlay.ASSISTANT, aO.answer);
			aP.answered = true;
		}
		return aO.done;
	}

	//The answer to a question: the documentation of its topics (by decisions), a short answer
	static final int ANSWER_DOC_MAX = 12000;
	static final int ANSWER_TOKENS = 350;

	/**
	 * A question answered from the documentation chosen by decisions (docsFor()), in a few lines: the model never copies
	 * pages (the token limit), says it does not know when the documentation does not
	 */
	void answer(Part aP,String aPrompt) throws Exception {
		List<String> aDocs = docsFor(aP.text+" (from the request: "+aPrompt+")");
		String aTexts = g.docTexts(aDocs);
		if(aTexts.length() > ANSWER_DOC_MAX) {
			aTexts = aTexts.substring(0, ANSWER_DOC_MAX);
		}
		String aSystem = "You answer the questions of the user of the video editor 3Denlive. Answer in "+g.language()
				+", at most 8 short lines: concrete steps with the buttons and fields as the user sees them. Use only the "
				+"documentation below, never copy it. If it does not say, say you do not know. A greeting: greet back and say in one "
				+"line what you can do. No JSON, no title.\n\n"
				+"=== Documentation ===\n"+aTexts;
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", aPrompt});
		g.status(g.thinking());
		String aAns = brain.chat(aSystem, aMsgs, null, ANSWER_TOKENS, null);
		if(aAns != null && !aAns.isBlank()) {
			g.say(AssistantOverlay.ASSISTANT, aAns.trim());
			g.history.add(new String[] {"assistant", "ANSWER "+aAns.trim()});
		}
		aP.answered = true;
	}

	/**
	 * The bench (tools/assistant_bench): the plan of a request without doing it, as run() would make it on a project
	 * that does not change: one line per step ("do key=value...", the objects of a 3D model as "object ..." lines),
	 * "executor[<groups of tools>]: <task> (<action>)" for a task given to the executor, "answer: <task>" for a question
	 */
	@SuppressWarnings("unchecked")
	List<String> dryRun(String aPrompt) throws Exception {
		addedMedia = null;
		placedNow.clear();
		toCheck.clear();
		List<String> aL = new ArrayList<String>();
		List<Part> aParts = plan(aPrompt);
		if(aParts == null) {
			return aL;
		}
		if(aParts.isEmpty()) {
			aL.add("executor: "+aPrompt);
			return aL;
		}
		Set<String> aSeen = new java.util.HashSet<String>();
		Part aPrevious = null;
		for(Part aP : aParts) {
			Part aBefore = aPrevious;
			aPrevious = aP;
			if("question".equals(aP.action)) {
				aL.add("answer: "+aP.text);
				continue;
			}
			if(refersBefore(aP, aBefore) || aP.after != null || GENERATIVE.contains(aP.action) || aP.probs.getOrDefault(aP.action, 0.0) < MIN_ACTION_P) {
				aL.add("executor["+String.join(",", groupsOf(aP, aPrompt))+"]: "+aP.text+" ("+aP.action+")");
				continue;
			}
			List<Map<String,Object>> aSteps = steps(aP, aPrompt);
			if(aSteps == null) {
				aL.add("executor["+String.join(",", groupsOf(aP, aPrompt))+"]: "+aP.text+" ("+aP.action+", not resolved)");
				continue;
			}
			if(!aSeen.add(String.valueOf(aSteps))) {
				continue;
			}
			for(Map<String,Object> aS : aSteps) {
				StringBuilder aSB = new StringBuilder(String.valueOf(aS.get("do")));
				List<Object> aObjs = null;
				for(Map.Entry<String,Object> aE : aS.entrySet()) {
					if("do".equals(aE.getKey())) {
						continue;
					}
					if("objects".equals(aE.getKey()) && aE.getValue() instanceof List) {
						aObjs = (List<Object>)aE.getValue();
						continue;
					}
					aSB.append(" ").append(aE.getKey()).append("=").append(aE.getValue());
				}
				aL.add(aSB.toString());
				if(aObjs != null) {
					for(Object aO : aObjs) {
						StringBuilder aOB = new StringBuilder("object");
						if(aO instanceof Map) {
							for(Map.Entry<String,Object> aE : ((Map<String,Object>)aO).entrySet()) {
								aOB.append(" ").append(aE.getKey()).append("=").append(aE.getValue());
							}
						}
						aL.add(aOB.toString());
					}
				}
			}
		}
		return aL;
	}

	//Actions whose effect shows in the state of the project (medias, clips, lines, fades, effects of the clips)
	static final Set<String> SEEN_IN_STATE = Set.of("open_project", "save_project", "add_media", "add_background", "add_color_clip",
			"add_to_timeline", "move_clip", "delete_clip", "cut_clip", "fade", "processor", "build_3d_model", "clip_time");

	/** The medias of a state of shortState() */
	static int mediaCount(String aState) {
		java.util.regex.Matcher aM = Pattern.compile("(?m)^Medias:(.*)$").matcher(aState);
		if(!aM.find()) {
			return 0;
		}
		int aN = 0;
		for(String aS : aM.group(1).split(";")) {
			aN += aS.isBlank() ? 0 : 1;
		}
		return aN;
	}

	/** The lines of a state that are not in the other one */
	static List<String> only(String aA,String aB) {
		List<String> aL = new ArrayList<String>();
		java.util.Set<String> aOther = new java.util.HashSet<String>(List.of(aB.split("\n|; ")));
		for(String aS : aA.split("\n|; ")) {
			String aT = aS.trim();
			if(!aT.isEmpty() && !aOther.contains(aS)) {
				aL.add(aT);
			}
		}
		return aL;
	}

	/**
	 * Step 5b: did the part do its task? The changes of the state of the project (shortState() before / after: medias,
	 * clips, lines, fades, effects), a question and its contrary
	 * @return the probability that the change is the task, -1 when its effect does not show in the state (a setting, a
	 * key of a 3D clip: checked on the images by check())
	 */
	double verify(String aAction,String aTask,String aPrompt,String aBefore,String aAfter) throws Exception {
		return verify(null, aAction, aTask, aPrompt, aBefore, aAfter);
	}

	/**
	 * aP not null with a result planned by the code (Part.expectClip): checked on the state, 1 or 0, without the model
	 * (it judged "3Denlive logo: line V1, 5.0-10.0 s -> line V2, 0.0-5.0 s" not to be "move the clip to the beginning of
	 * V2": 0.41, the move undone)
	 */
	double verify(Part aPart,String aAction,String aTask,String aPrompt,String aBefore,String aAfter) throws Exception {
		if(aPart != null) {
			aPart.byCode = true;
		}
		if(aPart != null && aPart.expectMedia) {
			//An import, a 3D model built: one media more in the library (known by the code)
			return mediaCount(aAfter) > mediaCount(aBefore) ? 1 : 0;
		}
		if(aPart != null && aPart.expectProject != null) {
			//The project named by the task is the one of the state: done, known by the code (the model judged "create a new
			//project TestAssistant" 0.49 on "Project: new, never saved" -> "Project: TestAssistant.3De", then the control
			//ran the task again: the executor did the import too). Not the project: left to the model, never a "no"
			//(the name of the file may be changed by the save window)
			java.util.regex.Matcher aM = Pattern.compile("(?m)^Project: (.*)$").matcher(aAfter);
			if(aM.find() && aM.group(1).trim().replaceAll("(?i)\\.3De$", "").equalsIgnoreCase(aPart.expectProject)) {
				return 1;
			}
		}
		if(aPart != null && aPart.expectClip != null) {
			int aI = aAfter.indexOf("Clips:");
			boolean aFound = false;
			for(String aC : (aI < 0 ? "" : aAfter.substring(aI+6)).split(";")) {
				String aT = aC.trim();
				if(!aT.startsWith(aPart.expectClip+" (")) {
					continue;
				}
				boolean aAll = true;
				for(String aH : aPart.expectHas) {
					aAll &= aT.contains(aH);
				}
				aFound |= aAll;
			}
			return aFound != aPart.expectGone ? 1 : 0;
		}
		if(aPart != null) {
			aPart.byCode = false;
		}
		List<String> aGone = only(aBefore, aAfter), aNew = only(aAfter, aBefore);
		if(aGone.isEmpty() && aNew.isEmpty()) {
			return SEEN_IN_STATE.contains(aAction) ? 0 : -1;
		}
		String aState = "Request of the user: "+aPrompt+"\nTask: "+aTask+"\nChanges of the project after the steps:\n"
				+(aGone.isEmpty() ? "" : "BEFORE: "+String.join("; ", aGone)+"\n")+(aNew.isEmpty() ? "" : "AFTER: "+String.join("; ", aNew)+"\n");
		Map<String,Double> aY = ask("noul", aState, "Do these changes do the task?", null, null);
		Map<String,Double> aN = ask("noul", aState, "Are these changes something else than the task (another thing changed, or the wrong one)?", null, null);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		double aP = (aY.get("1")+1-aN.get("1"))/2;
		//The thing the task is about, chosen among all the things of the project by their name and kind only (the
		//changes left out: "Color (..., fade in 2.0 s)" was accepted for "a fade on the beach": a fade was added);
		//not one of the things changed: not the task
		java.util.Set<String> aChanged = new java.util.LinkedHashSet<String>();
		for(String aL : aNew.isEmpty() ? aGone : aNew) {
			String aT = aL.replaceFirst("^(Medias|Clips):\\s*", "").trim();
			if(!aT.startsWith("Project") && aT.indexOf(" (") > 0) {
				aChanged.add(aT.substring(0, aT.indexOf(" (")));
			}
		}
		if(!aChanged.isEmpty()) {
			LinkedHashMap<String,String> aAll = new LinkedHashMap<String,String>();
			for(String aL : (aBefore+"\n"+aAfter).split("\n|; ")) {
				String aT = aL.replaceFirst("^(Medias|Clips):\\s*", "").trim();
				if(!aT.startsWith("Project") && aT.indexOf(" (") > 0) {
					String aKind = aT.substring(aT.indexOf(" (")+2).replaceFirst("[,)].*$", "");
					aAll.putIfAbsent(aT.substring(0, aT.indexOf(" (")), aKind);
				}
			}
			if(aAll.size() > 1) {
				Map<String,Double> aWho = decideBoth("Request of the user: "+aPrompt+"\nTask: "+aTask, "Which thing of the project is the task about?", aAll);
				String aBest = null;
				for(Map.Entry<String,Double> aE : aWho.entrySet()) {
					if(aBest == null || aE.getValue() > aWho.get(aBest)) {
						aBest = aE.getKey();
					}
				}
				if(!aChanged.contains(aBest)) {
					aP = Math.min(aP, 0.3);
				}
			}
		}
		return aP;
	}

	/**
	 * The steps of a part done, then verified on the state of the project (verify()); not the task: undone (as many
	 * changes as the history recorded since the part started)
	 * @return 1 done (or not verifiable), 0 not the task (undone), -1 a step failed or stopped (the plan stops)
	 */
	int doVerified(Part aP,List<Map<String,Object>> aSteps,String aPrompt,List<String> aDone) throws Exception {
		String aBefore = shortState();
		int aH0 = g.driver.ui(() -> g.tde.gui.history.current);
		java.util.Set<org.eclipse.swt.widgets.Shell> aWins = g.driver.ui(g.driver::windows);
		for(Map<String,Object> aS : aSteps) {
			if(g.stopRequested) {
				return -1;
			}
			String aR = g.doStep(aS);
			if(aR == null) {
				//Failed or blocked: said by doStep(); the windows the part opened closed (a file chooser left open
				//held the application), the part not done
				remember(aDone, AssistantGUI.describe(aS)+" FAILED");
				g.driver.ui(() -> {
					for(org.eclipse.swt.widgets.Shell aW : g.driver.windows()) {
						if(!aWins.contains(aW) && !aW.isDisposed()) {
							aW.close();
						}
					}
					return null;
				});
				return -1;
			}
			aDone.add(AssistantGUI.describe(aS));
			aP.results.append(AssistantGUI.describe(aS)).append(": ").append(aR).append("\n");
			aP.stepsDone.put(aS, aR);
		}
		//The history records a change once the interface is idle
		Thread.sleep(1200);
		String aAfter = shortState();
		g.status(g.tde.gui.lngs.get("Assistant.Checking"));
		double aV = verify(aP, aP.action, aP.text, aPrompt, aBefore, aAfter);
		Assistant.log("VERIFICATION OF THE PART", aP+"\np(the changes are the task) = "+(aV < 0 ? "not verifiable" : String.format(java.util.Locale.ROOT, "%.2f", aV))
				+"\nBEFORE:\n"+aBefore+"\nAFTER:\n"+aAfter);
		if(aV < 0 || aV >= 0.5) {
			aP.status = aV < 0 ? UNVERIFIED : DONE;
			return 1;
		}
		//Judged by the model only: never undone, kept and judged at the control on the results of its steps (reported when
		//not confirmed, never done again). A change undone on the model's judgement: "add a 2D to 3D conversion" (0.49, its
		//depth map computed for minutes, undone then done again), "create a 3D clip" (0.30: the 3D model built and saved,
		//undone because "a clip" made the judge expect the time lines; then the executor started an AI generation)
		if(!aP.byCode) {
			aP.status = UNVERIFIED;
			Assistant.log("VERIFICATION OF THE PART", "doubt of the model ("+String.format(java.util.Locale.ROOT, "%.2f", aV)+"): kept (a change is undone only when the code sees it wrong), judged at the control");
			return 1;
		}
		int aN = g.driver.ui(() -> g.tde.gui.history.current)-aH0;
		if(aN > 0) {
			g.doStep(step("undo", "count", ""+aN));
			aDone.add("undo count="+aN+" (not the task)");
			//Undone: no longer done (the executor would not do them again, the control would count their results)
			aP.stepsDone.clear();
			aP.results.setLength(0);
		}
		return 0;
	}

	/** The second most probable action of a part, not a free plan and possible (null: none above 0.1) */
	String secondAction(Part aP) {
		String aBest = null;
		for(Map.Entry<String,Double> aE : aP.probs.entrySet()) {
			if(aE.getKey().equals(aP.action) || GENERATIVE.contains(aE.getKey()) || aE.getValue() < 0.1) {
				continue;
			}
			if(aBest == null || aE.getValue() > aP.probs.get(aBest)) {
				aBest = aE.getKey();
			}
		}
		return aBest;
	}

	/** The most probable key of a distribution */
	static String top(Map<String,Double> aP) {
		String aBest = null;
		for(Map.Entry<String,Double> aE : aP.entrySet()) {
			if(aBest == null || aE.getValue() > aP.get(aBest)) {
				aBest = aE.getKey();
			}
		}
		return aBest;
	}

	/**
	 * A task whose steps repeat those of the task before: the same thing said twice (the same words, or a choice between
	 * "the same thing again" and "something more")
	 */
	boolean sameAsBefore(Part aP,Part aBefore,String aPrompt) throws Exception {
		if(aBefore == null) {
			return false;
		}
		if(sameWords(aP.text, aBefore.text)) {
			return true;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		aOpts.put("same", "the same thing as the task before, said again: nothing more to do");
		aOpts.put("more", "something the task before did not do: another place, a start time, an overlap, a fade, another clip...");
		String aB = best("Request of the user: "+aPrompt+"\nTask before: "+aBefore.text+"\nThis task: "+aP.text,
				"What does this task ask, compared with the task before?", aOpts);
		return "same".equals(aB);
	}

	/** The steps done, kept in the conversation (a next request refers to them) */
	void remember(List<String> aDone,String aFailed) {
		List<String> aL = new ArrayList<String>(aDone);
		if(aFailed != null) {
			aL.add(aFailed);
		}
		g.history.add(new String[] {"assistant", "ACTIONS "+g.tde.gui.lngs.get("Assistant.Done")+"\n"+String.join("\n", aL)+"\n"+(aFailed != null ? "LOOK" : "DONE")});
	}

	/** Steps 1 and 2: the parts and their actions */
	List<Part> plan(String aPrompt) throws Exception {
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", "Request: "+aPrompt});
		String aAns = brain.chat(SPLIT, aMsgs, null, 120, null);
		if(aAns == null) {
			return null;
		}
		List<String> aTexts = new ArrayList<String>();
		for(String aL : aAns.split("\n")) {
			String aT = aL.replaceAll("^\\s*(?:[-*•]|\\d+[.)])\\s*", "").replaceAll("^['\"]|['\"]$", "").trim();
			if(aT.isEmpty() || aT.endsWith("->") || aTexts.size() >= 6) {
				continue;
			}
			//A line repeating another one (the same words) is dropped
			if(aTexts.stream().anyMatch(o -> sameWords(o, aT))) {
				continue;
			}
			aTexts.add(aT);
		}
		if(aTexts.isEmpty()) {
			aTexts.add(aPrompt);
		}
		String aState = shortState();
		List<Part> aParts = new ArrayList<Part>();
		for(String aT : aTexts) {
			Part aP = new Part();
			aP.text = aT;
			if(aT.toLowerCase().startsWith("explain") || (aTexts.size() == 1 && isQuestion(aPrompt))) {
				//A question (the convention of the split "explain ...", or the whole request asks something): answered,
				//never the action it asks about
				aP.probs = new LinkedHashMap<String,Double>(Map.of("question", 1.0));
			}
			else {
				aP.probs = decideBoth(aState+"\nRequest of the user: "+aPrompt+"\nTask: "+aT, "Which action does this Task need (this Task only: the other parts of the request are done apart)?", possible(aT, aPrompt, !aParts.isEmpty()));
			}
			aParts.add(aP);
		}
		assign(aParts);
		//A task that asks a TURN of a 3D object and other aspects besides (coming forward, size, material, place): the turn
		//is done by its steps, the other aspects are a task of their own after it (shown in the list, checked alone). A task
		//without a turn is done whole by its steps or by the executor (the aspects of the whole request were asked for each
		//task, which made them twice, and a task was called done when nothing was done)
		List<Part> aAll = new ArrayList<Part>();
		for(Part aP : aParts) {
			aAll.add(aP);
			if("edit_3d".equals(aP.action) && aP.probs.getOrDefault(aP.action, 0.0) >= MIN_ACTION_P) {
				aP.way = way3D(taskContext(aPrompt, aP.text, aTexts.size()));
				List<String> aAsp = "other".equals(aP.way) ? new ArrayList<String>() : aspects3D(taskContext(aPrompt, aP.text, aTexts.size()));
				if(!aAsp.isEmpty()) {
					//All of them one task (one change of the object, by one plan of the rounds)
					String aA = String.join("; ", aAsp);
					Part aB = new Part();
					aB.text = aA+" (in the task: "+aP.text+")";
					aB.rest = aA;
					aB.action = "other";
					aB.probs = new LinkedHashMap<String,Double>(Map.of("other", 1.0));
					aB.after = aP;
					aAll.add(aB);
				}
			}
		}
		parts = aAll;
		return aAll;
	}

	/**
	 * What the decisions about the aspects of a 3D change read: the request and the task when the request is that one task
	 * (the original words help: its English paraphrase gave the aspect "forward" 0.0055 against 0.96), the task alone when
	 * the request has several (the aspects of the whole request were found for each task, twice). Not used for the action of a
	 * task: tried, the actions of the multi-task requests got worse (1 / 7 on the cases x03 to x18)
	 */
	static String taskContext(String aPrompt,String aTask,int aNbTasks) {
		return aNbTasks <= 1 ? "Request of the user: "+aPrompt+"\nTask: "+aTask : "Task: "+aTask;
	}

	/**
	 * Does the request ask a question about the application (how, why, what, where) instead of asking to do something?
	 * Only a request with a question mark is asked (a yes and its contrary): "How do I make a fade in?" was planned as the
	 * fade itself
	 */
	boolean isQuestion(String aPrompt) throws Exception {
		if(!aPrompt.contains("?") && !aPrompt.contains("？")) {
			return false;
		}
		Map<String,Double> aY = ask("noul", "Request of the user: "+aPrompt, "Does the user ask for an explanation or an information (how, why, what, where), without asking to do the thing?", null, null);
		Map<String,Double> aN = ask("noul", "Request of the user: "+aPrompt, "Does the user ask to do something in the application now?", null, null);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		return (aY.get("1")+1-aN.get("1"))/2 >= 0.7;
	}

	//A file named in a text: a path, or a name with the extension of a media
	static final Pattern FILE_NAMED = Pattern.compile("(?i)(?:[~/\\\\]|\\b[a-z]:)[^\\s]*|\\b[\\w.-]+\\.(?:mp4|m4v|mov|mkv|webm|avi|mpg|ts|mts|m2ts|jpe?g|png|tiff?|webp|heic|heif|avif|mpo|bmp|gif|wav|mp3|m4a|aac|flac|ogg|opus|ply|svg)\\b");

	/**
	 * A file named in a text: a name with the extension of a media, or a path that is a file of the disk ("the
	 * project Demos/Remix", a folder, was taken for a file: add_media failed on Demos/Remix/clip.mp4)
	 */
	boolean fileNamed(String aText) {
		java.util.regex.Matcher aM = FILE_NAMED.matcher(aText);
		while(aM.find()) {
			String aT = aM.group().replaceAll("[.,;:!?)\\]\"']+$", "");
			if(aT.matches("(?i).*\\.[a-z0-9]{2,5}") && !aT.contains("/") && !aT.contains("\\")) {
				//A bare name of a media (found later in the media list or by find_files)
				return true;
			}
			if(world.isFile(aT)) {
				return true;
			}
		}
		return false;
	}

	//A path with a separator in a text ("Demos/Remix", "~/Videos")
	static final Pattern PLACE_NAMED = Pattern.compile("[^\\s\"'«»]*[/\\\\][^\\s\"'«»]*");

	/** A folder (a project folder) of the disk is named in a text */
	boolean placeNamed(String aText) {
		java.util.regex.Matcher aM = PLACE_NAMED.matcher(aText);
		while(aM.find()) {
			String aT = aM.group().replaceAll("[.,;:!?)\\]]+$", "");
			if(!aT.isEmpty() && world.isPlace(aT)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The actions possible for a task in the project of now (their preconditions), with their descriptions: adding a
	 * file needs a file named; a clip to change needs clips; a media to put on the time lines needs medias; a 3D
	 * object to change needs a 3D model; a project to open needs projects. The bench: "add a vignette", "add subtitles",
	 * "fade out the picture" went to add_media with no file named
	 */
	LinkedHashMap<String,String> possible(String aTask,String aPrompt,boolean aLater) throws Exception {
		boolean aFile = fileNamed(aTask) || fileNamed(aPrompt);
		//A folder or a project of the disk named by the task: the file to add is in it (the executor finds it). Without it, "import
		//the video clip from project Demos/Remix" had no import among its choices and was taken for the opening of a project
		boolean aPlace = placeNamed(aTask);
		List<Ent> aClips = world.clips();
		List<Ent> aMedias = world.medias();
		boolean aModel3D = aMedias.stream().anyMatch(m -> m.kind.startsWith("3D model"));
		boolean aProjects = !world.projects().isEmpty();
		LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
		for(Map.Entry<String,String> aE : ACTIONS.entrySet()) {
			String aA = aE.getKey();
			boolean aOk = switch(aA) {
				case "add_media" -> aFile || aPlace;
				//A task after another one of the request: what the first one makes (a clip put on a line, a 3D model) is there when this
				//one runs. "Add the video clip to V1 and limit it to 15 seconds": no clip yet, so no action on a clip was offered to the
				//second task, which took the nearest one, add_to_timeline (0.9999): the clip added twice, no limit
				case "add_to_timeline" -> !aMedias.isEmpty() || aFile || aLater;
				case "move_clip", "delete_clip", "cut_clip", "fade", "processor", "clip_time" -> !aClips.isEmpty() || aLater;
				case "edit_3d" -> aModel3D || aLater;
				case "open_project" -> aProjects;
				default -> true;
			};
			if(aOk) {
				aL.put(aA, aE.getValue());
			}
		}
		return aL;
	}

	static boolean sameWords(String aA,String aB) {
		Set<String> aWa = new java.util.HashSet<String>(List.of(aA.toLowerCase().split("\\W+")));
		Set<String> aWb = new java.util.HashSet<String>(List.of(aB.toLowerCase().split("\\W+")));
		return aWa.equals(aWb);
	}

	//Factor of the probability of an assignment for each action given to a part when another part has it already
	static final double REPEAT_FACTOR = 0.5;

	/**
	 * The most probable actions of the parts, an action of ONCE for one part only, an action given to several parts
	 * counted REPEAT_FACTOR for each repeat (among the 3 best of each)
	 */
	static void assign(List<Part> aParts) {
		List<List<String>> aTops = new ArrayList<List<String>>();
		for(Part aP : aParts) {
			List<String> aT = new ArrayList<String>(aP.probs.keySet());
			aT.sort((a, b) -> Double.compare(aP.probs.get(b), aP.probs.get(a)));
			aTops.add(aT.subList(0, Math.min(3, aT.size())));
		}
		double[] aBest = {Double.NEGATIVE_INFINITY};
		String[] aChoice = new String[aParts.size()];
		String[] aCur = new String[aParts.size()];
		assign(aParts, aTops, 0, 0, aCur, aBest, aChoice);
		for(int i = 0;i < aParts.size();i++) {
			aParts.get(i).action = aChoice[i] != null ? aChoice[i] : aTops.get(i).get(0);
		}
	}

	static void assign(List<Part> aParts,List<List<String>> aTops,int aI,double aScore,String[] aCur,double[] aBest,String[] aChoice) {
		if(aI == aParts.size()) {
			if(aScore > aBest[0]) {
				aBest[0] = aScore;
				System.arraycopy(aCur, 0, aChoice, 0, aCur.length);
			}
			return;
		}
		for(String aA : aTops.get(aI)) {
			boolean aTaken = false;
			boolean aRepeated = false;
			for(int j = 0;j < aI;j++) {
				aTaken |= ONCE.contains(aA) && aA.equals(aCur[j]);
				aRepeated |= aA.equals(aCur[j]);
			}
			if(aTaken) {
				continue;
			}
			aCur[aI] = aA;
			//An action already given to another part: possible (two clips moved), but less likely than a part that has
			//another action (the part "replace the dark board by a light one" took the move of the next part "move the
			//clip to V2", 0.5 against 0.41 for the change of the 3D object)
			assign(aParts, aTops, aI+1, aScore+Math.log(Math.max(1e-9, aParts.get(aI).probs.getOrDefault(aA, 0.0)))
					+(aRepeated ? Math.log(REPEAT_FACTOR) : 0), aCur, aBest, aChoice);
		}
	}

	/** The state given to the decisions: medias and clips (short) */
	String shortState() throws Exception {
		String aName = world.projectName();
		StringBuilder aSB = new StringBuilder("Project: ").append(aName == null ? "new, never saved" : aName).append("\nMedias:");
		for(Ent aM : world.medias()) {
			aSB.append(" ").append(aM.name).append(" (").append(aM.kind).append(aM.used ? "" : ", not on the time lines").append(");");
		}
		aSB.append("\nClips:");
		for(Ent aC : world.clips()) {
			aSB.append(" ").append(aC.label()).append(";");
		}
		return aSB.toString();
	}

	/**
	 * The state as the executor reads it: the LIBRARY (the media list: what the project holds, each media marked when it
	 * is not on the time lines) apart from the TIME LINES (the lines, top of the screen first, each with its clips): the
	 * executor looked for a media of the library on the line V2 that was only the destination of the task.
	 */
	String executorState() throws Exception {
		String aName = world.projectName();
		StringBuilder aSB = new StringBuilder("PROJECT: ").append(aName == null ? "new, never saved" : aName).append("\n");
		aSB.append("LIBRARY (media list, medias only; a media here is a clip only if the time lines show it):");
		List<Ent> aMedias = world.medias();
		if(aMedias.isEmpty()) {
			aSB.append(" empty");
		}
		for(Ent aM : aMedias) {
			aSB.append("\n- ").append(aM.name).append(" (").append(aM.kind).append(")").append(aM.used ? "" : " [not on the time lines]");
		}
		aSB.append("\nTIME LINES (the montage, top of the screen first; a higher line is drawn over the lower ones):");
		//As on the screen: the video lines from the last added to V1, then the audio lines from the last added to A1
		List<Ent> aVideo = new ArrayList<Ent>(), aAudio = new ArrayList<Ent>();
		for(Ent aTL : world.lines()) {
			(aTL.audio ? aAudio : aVideo).add(0, aTL);
		}
		List<Ent> aLines = new ArrayList<Ent>(aVideo);
		aLines.addAll(aAudio);
		boolean aAny = false;
		for(Ent aTL : aLines) {
			aAny = true;
			aSB.append("\n").append(aTL.name).append(":");
			boolean aEmpty = true;
			for(Ent aC : world.clips()) {
				if(aC.line != null && aC.line.equals(aTL.name)) {
					aEmpty = false;
					aSB.append(" ").append(aC.name).append(" (").append(aC.kind).append(String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", aC.start, aC.end))
						.append(aC.extra.isEmpty() ? "" : ", "+aC.extra).append(");");
				}
			}
			if(aEmpty) {
				aSB.append(" empty");
			}
		}
		if(!aAny) {
			aSB.append(" no line");
		}
		String aDetails = world.details();
		if(aDetails != null && !aDetails.isBlank()) {
			aSB.append("\n").append(aDetails);
		}
		return aSB.toString();
	}

	//The modules of the orchestrator, called in turn by prepare()
	static final int ORCHESTRA_CALLS = 6;
	static final int MODULE_MAX = 2;
	static final String MODULE_PROMPT = "prompt", MODULE_DOCS = "docs", MODULE_PLAN = "plan";

	/**
	 * What the orchestrator gathers before it calls the executor for a task: it calls three modules in turn on the
	 * dossier of the task, the prompt analyzer (what the task names, where it is, the destination), the documentation
	 * analyzer (the sections that explain how, from the general to the specific) and the planner (the steps), then
	 * decides whether it has everything: a plan with its values and nothing missing. When something is missing, a closed
	 * choice says which module works again (a module at most MODULE_MAX times, ORCHESTRA_CALLS calls in all); the executor
	 * gets the dossier whatever is left (it may ask the user). -Dtde.assistantOrchestra=off: no dossier.
	 */
	AssistantDossier prepare(String aTask,AssistantExecutor.Env aEnv,List<AssistantCards.Card> aCards) throws Exception {
		AssistantDossier aD = new AssistantDossier(aTask);
		if("off".equals(System.getProperty("tde.assistantOrchestra"))) {
			return aD;
		}
		AssistantPromptAnalyzer aPrompt = new AssistantPromptAnalyzer(this);
		AssistantDocAnalyzer aDocs = new AssistantDocAnalyzer(this);
		AssistantStepPlanner aPlan = new AssistantStepPlanner(this);
		String aState = aEnv.state();
		String aNext = MODULE_PROMPT;
		Map<String,Integer> aCount = new HashMap<String,Integer>();
		for(int aCall = 0;aCall < ORCHESTRA_CALLS && aNext != null;aCall++) {
			aCount.merge(aNext, 1, Integer::sum);
			aD.calls.add(aNext);
			switch(aNext) {
			case MODULE_PROMPT:
				aPrompt.analyze(aD);
				aNext = aCount.containsKey(MODULE_DOCS) ? MODULE_PLAN : MODULE_DOCS;
				break;
			case MODULE_DOCS:
				aDocs.consult(aD);
				aNext = MODULE_PLAN;
				break;
			default:
				//Off by default: measured on the executor bench (4B 4 bits, 19 cases), a plan written before the results made it
				//worse (the tools of the plan followed blindly): 9 / 19 with values, 7 / 19 tools only, 12 / 19 without
				boolean aPlanOn = "on".equals(System.getProperty("tde.assistantPlan"));
				if(aPlanOn) {
					aPlan.write(aD, aCards, aState, aEnv.language());
				}
				aNext = null;
				//(the planner off: no plan is not a problem; it made the modules run again 6 times, about 5 s a task, for nothing)
				String aProblem = aD.plan.isEmpty() && aPlanOn ? "the plan has no step" : aD.missing.isEmpty() ? null : String.join("; ", aD.missing);
				if(aProblem != null) {
					LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
					if(aCount.getOrDefault(MODULE_PROMPT, 0) < MODULE_MAX) {
						aOpts.put(MODULE_PROMPT, "the task or the facts are unclear: a name, a value, where a thing is");
					}
					if(aCount.getOrDefault(MODULE_DOCS, 0) < MODULE_MAX) {
						aOpts.put(MODULE_DOCS, "how to do it is unclear: read more of the documentation");
					}
					if(aCount.getOrDefault(MODULE_PLAN, 0) < MODULE_MAX) {
						aOpts.put(MODULE_PLAN, "the steps are wrong or incomplete: write the plan again");
					}
					if(!aOpts.isEmpty()) {
						aNext = best("Task: "+aD.task+"\nFacts:\n"+aD.factsText()+"\nPlan:\n"+aD.planText()+"\nProblem: "+aProblem,
							"Which module must work again before the task is carried out?", aOpts);
						if(!MODULE_PLAN.equals(aNext)) {
							aD.missing.clear();
							aD.missing.add(aProblem);
						}
					}
				}
				break;
			}
		}
		Assistant.log("ORCHESTRA", aTask+" -> calls "+aD.calls+"; plan "+aD.plan+"; missing "+aD.missing);
		return aD;
	}

	/** Step 3: the macros of a part, null when it cannot be resolved here */
	List<Map<String,Object>> steps(Part aP,String aPrompt) throws Exception {
		//(the other parts of the request are done apart: the project the first one creates was taken for the one to open here)
		String aCtx = "Request of the user (its other parts are done apart): "+aPrompt+"\nTask: "+aP.text;
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		switch(aP.action) {
			case "open_project": {
				LinkedHashMap<String,String> aProjects = world.projects();
				String aName;
				if(aProjects.isEmpty()) {
					aName = extract(aCtx, "the name of the project to open");
				}
				else {
					//"none": the task describes a project that is not in the list (find the project about the sea and open
					//it): the executor looks for it; before, the first of the list was opened
					LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>(aProjects);
					aOpts.put("NONE", "none of these: the task names or describes another project that has to be found");
					aName = best(aCtx, "Which project must be opened?", aOpts);
					if("NONE".equals(aName)) {
						aName = null;
					}
				}
				if(aName == null) {
					return null;
				}
				aL.add(step("open_project", "name", aName));
				String aFile = aProjects.getOrDefault(aName, aName);
				aP.expectProject = new java.io.File(aFile).getName().replaceAll("(?i)\\.3De$", "");
				return aL;
			}
			case "save_project": {
				String aName = extract(aCtx, "the name given to the project (NONE if the task gives no name)");
				aL.add(aName == null ? step("save_project") : step("save_project_as", "name", aName));
				aP.expectProject = aName;
				return aL;
			}
			case "add_media": {
				if(!fileNamed(aP.text) && !fileNamed(aPrompt)) {
					//No file named: a project (or a folder) named, its file chosen by the code; else the executor finds it
					return projectImport(aCtx, aP);
				}
				String aPath = extract(aCtx, "the path or the name of the file, exactly as written");
				if(aPath == null) {
					return null;
				}
				String aLayout = best(aCtx+"\nFile: "+aPath, "Which layout has the file?", LAYOUTS);
				aL.add(step("add_media", "layout", aLayout, "path", aPath));
				addedMedia = new java.io.File(aPath).getName();
				aP.expectMedia = true;
				return aL;
			}
			case "add_background":
			case "add_color_clip": {
				String aColor = best(aCtx, "Which color is asked (black when none is said)?", colors());
				aL.add(step(aP.action, "color", aColor));
				return aL;
			}
			case "add_to_timeline": {
				String aName = addedMedia;
				if(aName == null) {
					LinkedHashMap<String,String> aMs = new LinkedHashMap<String,String>();
					for(Ent aMe : world.medias()) {
						aMs.putIfAbsent(aMe.name, aMe.kind+(aMe.used ? ", already on the time lines" : ""));
					}
					if(aMs.isEmpty()) {
						return null;
					}
					aName = best(aCtx, "Which media must be put on the time lines?", aMs);
				}
				if(placedNow.containsKey(aName)) {
					//Put there by a task before ("Add the 3D clip to V1 with a 1s fade-in" then "overlap the 3D clip with the V2
					//clip during its fade-out", both add_to_timeline): its clip is changed, not added a second time
					Assistant.log("ALREADY PLACED BY THIS REQUEST", aP.text+": "+aName+" was put on the time lines by a task before: its clip is changed (move_clip)");
					aP.probs = new LinkedHashMap<String,Double>(aP.probs);
					aP.probs.put("move_clip", Math.max(aP.probs.getOrDefault("move_clip", 0.0), aP.probs.getOrDefault("add_to_timeline", 1.0)));
					aP.action = "move_clip";
					aP.clipOf = aName;
					List<Map<String,Object>> aMoved = steps(aP, aPrompt);
					//Nothing to move, no start, no fade: the placement said again ("place the Statue on this new line" after
					//"add Statue on a new line below all the others"), done by the task before (empty: nothing to do); a place
					//or a fade not resolved goes to the executor
					String aT = taskOf(aCtx);
					if(aMoved == null && !RELATIVE_WORDS.matcher(aT).find() && !FADE_IN_WORDS.matcher(aT).find() && !FADE_OUT_WORDS.matcher(aT).find()) {
						Assistant.log("ALREADY PLACED BY THIS REQUEST", aP.text+": nothing more than its placement, done by the task before");
						return new ArrayList<Map<String,Object>>();
					}
					return aMoved;
				}
				aL.addAll(onLine(aCtx, aName, aP));
				return aL;
			}
			case "move_clip": {
				//A media not on the time lines named as "the clip": put on the line asked
				LinkedHashMap<String,String> aOff = new LinkedHashMap<String,String>();
				for(Ent aMe : world.medias()) {
					if(!aMe.used && !placedNow.containsKey(aMe.name)) {
						aOff.put(aMe.name, aMe.kind+", in the media list, NOT on the time lines");
					}
				}
				if(!aOff.isEmpty() && aP.clipOf == null) {
					LinkedHashMap<String,String> aAll = new LinkedHashMap<String,String>(aOff);
					for(Ent aX : clipsNow()) {
						aAll.put(aX.label(), placedNow.containsKey(aX.name) ? PLACED_NOTE : "on the time lines");
					}
					String aWho = best(aCtx, "Which clip or media is meant?", aAll);
					if(aOff.containsKey(aWho)) {
						aL.addAll(onLine(aCtx, aWho, aP));
						return aL;
					}
				}
				Ent aC = aP.clipOf != null ? clipNamed(aP.clipOf) : movedClip(aCtx, "Which clip must be moved?");
				if(aC == null) {
					return null;
				}
				LinkedHashMap<String,String> aLines = new LinkedHashMap<String,String>();
				aLines.put("same", "the same line ("+aC.line+")");
				List<Ent> aStack = new ArrayList<Ent>();
				for(Ent aTL : world.lines()) {
					if(aTL.audio == aC.audio) {
						aStack.add(aTL);
						if(!aTL.name.equals(aC.line)) {
							aLines.put(aTL.name, "line "+aTL.name);
						}
					}
				}
				String aTo = best(aCtx+"\nThe clip is now on the line "+aC.line, "On which line must the clip go?", aLines);
				aL.add(step("select_clip", "name", aC.name, "line", aC.line));
				int aDelta = 0;
				for(Ent aTL : aStack) {
					if(aTL.name.equals(aTo)) {
						aDelta = aTL.index-aC.index;
					}
				}
				for(int i = 0;i < Math.abs(aDelta);i++) {
					aL.add(step("click", "key", aDelta > 0 ? "MoveClipUp" : "MoveClipDown"));
				}
				Double aS = relativeStart(aCtx, aC.name);
				if(aS == null) {
					aS = number(aCtx, "the new start time of the clip in seconds (NONE when the task gives no time)");
				}
				if(aS != null && aS >= 0) {
					aL.add(step("type", "key", "ClipStartTime", "text", clock(aS)));
				}
				List<String> aHas = new ArrayList<String>();
				aL.addAll(fadesOf(aCtx, aC.name, aHas));
				aP.expectClip = aC.name;
				aP.expectHas.add(", line "+(aLines.containsKey(aTo) && !"same".equals(aTo) ? aTo : aC.line)+",");
				if(aS != null && aS >= 0) {
					aP.expectHas.add(String.format(java.util.Locale.ROOT, ", %.1f-", aS));
				}
				aP.expectHas.addAll(aHas);
				//Nothing moved (the same line, no time): not a move (another kind of change: the generative rounds)
				return aL.size() > 1 ? aL : null;
			}
			case "delete_clip": {
				Ent aC = clip(aCtx, "Which clip must be deleted?");
				if(aC == null) {
					return null;
				}
				aL.add(step("delete_clip", "clip", aC.name, "line", aC.line));
				aP.expectClip = aC.name;
				aP.expectHas.add(", line "+aC.line+String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", aC.start, aC.end));
				aP.expectGone = true;
				return aL;
			}
			case "cut_clip": {
				Ent aC = clip(aCtx, "Which clip must be cut?");
				Double aS = number(aCtx, "the time of the cut in seconds");
				if(aC == null || aS == null) {
					return null;
				}
				aL.add(step("set_time", "time", clock(aS)));
				aL.add(step("select_clip", "name", aC.name, "line", aC.line));
				aL.add(step("click", "key", "CutAtPos"));
				return aL;
			}
			case "fade": {
				Ent aC = clip(aCtx, "Which clip gets the fade?");
				if(aC == null) {
					return null;
				}
				LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
				aKinds.put("ClipFadeIn", "fade in, at the start (appears)");
				aKinds.put("ClipFadeOut", "fade out, at the end (disappears)");
				String aKind = best(aCtx, "Which fade is asked?", aKinds);
				Double aS = number(aCtx, "the duration of the fade in seconds (1 when none is said)");
				aL.add(step("select_clip", "name", aC.name, "line", aC.line));
				aL.add(step("type", "key", aKind, "text", clock(aS == null || aS <= 0 ? 1 : aS)));
				return aL;
			}
			case "clip_time": {
				Ent aC = movedClip(aCtx, "Which clip must be changed?");
				if(aC == null) {
					return null;
				}
				LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
				aKinds.put("ClipDuration", "the length of the clip: shorten it, limit it to N seconds, make it N seconds long");
				aKinds.put("ClipEndTime", "the time of the montage where the clip ends: end at N seconds");
				aKinds.put("ClipShift", "skip the beginning of the media: the clip starts N seconds inside its media (trim the beginning)");
				//Its start on the time lines (a move: also here, the task "overlap the end of the video by 3 seconds" split from
				//"add the 3D clip to V1" was taken for a change of its end)
				aKinds.put("ClipStartTime", "where the clip starts on the time lines: at N seconds, or relative to another clip (after it, during its fade out, overlapping its end)");
				String aKind = best(aCtx, "What does the task change about the clip?", aKinds);
				Double aS = "ClipStartTime".equals(aKind) ? relativeStart(aCtx, aC.name) : null;
				if(aS == null) {
					aS = number(aCtx, "ClipStartTime".equals(aKind) ? "the new start time of the clip in seconds" : "the value in seconds");
				}
				if(aS == null || aS < 0) {
					return null;
				}
				if("ClipStartTime".equals(aKind)) {
					aP.expectClip = aC.name;
					aP.expectHas.add(", line "+aC.line+String.format(java.util.Locale.ROOT, ", %.1f-", aS));
				}
				aL.add(step("select_clip", "name", aC.name, "line", aC.line));
				aL.add(step("type", "key", aKind, "text", clock(aS)));
				//Its effect shows in the state: the clip with its new times
				if("ClipDuration".equals(aKind) || "ClipEndTime".equals(aKind)) {
					aP.expectClip = aC.name;
					aP.expectHas.add(", line "+aC.line+String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", aC.start, "ClipDuration".equals(aKind) ? aC.start+aS : aS));
				}
				return aL;
			}
			case "processor":
				return processorSteps(aCtx, aP);
			case "edit_3d":
				return edit3DSteps(aCtx, aP);
			case "build_3d_model":
				return build3DSteps(aCtx, aP, aPrompt);
			case "undo":
				aL.add(step("undo", "count", "1"));
				return aL;
		}
		return null;
	}

	//Files of a project offered to the choice of the file to import, at most
	static final int IMPORT_CHOICES = 12;

	/**
	 * The import of a file of another project ("import the main clip of the project Demos/Remix"), resolved by the code:
	 * the project named read without opening it (AssistantInquiry.projectFiles()), the file chosen among its media files
	 * (kind, duration, original or made by the application, used in its montage or not: a closed choice), its layout taken
	 * from the project (else chosen), ONE step add_media, verified by the code (a media more). Before, the executor did it
	 * with the cards of its groups: it imported the file, then saved the project of the user under the name of the other
	 * project (save_project_as name=Demos/Remix). Null: no project named or nothing to import (the executor).
	 */
	List<Map<String,Object>> projectImport(String aCtx,Part aP) throws Exception {
		String aPlace = null;
		java.util.regex.Matcher aM = PLACE_NAMED.matcher(aP.text);
		while(aM.find() && aPlace == null) {
			String aT = aM.group().replaceAll("[.,;:!?)\\]]+$", "");
			if(!aT.isEmpty() && world.isPlace(aT)) {
				aPlace = aT;
			}
		}
		if(aPlace == null) {
			return null;
		}
		List<AssistantInquiry.ProjectFile> aFiles = world.projectFiles(aPlace);
		if(aFiles == null || aFiles.isEmpty()) {
			return null;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		Map<String,AssistantInquiry.ProjectFile> aByPath = new HashMap<String,AssistantInquiry.ProjectFile>();
		for(AssistantInquiry.ProjectFile aF : aFiles) {
			if(aOpts.size() >= IMPORT_CHOICES) {
				break;
			}
			aOpts.putIfAbsent(aF.path, aF.describe());
			aByPath.putIfAbsent(aF.path, aF);
		}
		String aPath = aOpts.size() == 1 ? aOpts.keySet().iterator().next()
				: best(aCtx+"\nThe media files of the project "+aPlace+":", "Which file of the project does the task ask to import?", aOpts);
		AssistantInquiry.ProjectFile aF = aByPath.get(aPath);
		if(aF == null) {
			return null;
		}
		String aLayout = aF.layout;
		if(aLayout == null) {
			aLayout = "sound".equals(aF.kind) ? "sound" : best(aCtx+"\nFile: "+aF.path, "Which layout has the file?", LAYOUTS);
		}
		if("left_right".equals(aLayout)) {
			//Two files, one per eye: the executor (its file chooser)
			return null;
		}
		Assistant.log("IMPORT FROM A PROJECT", aP.text+" -> "+aF.path+" ("+aF.describe()+", layout "+aLayout+")");
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		aL.add(step("add_media", "layout", aLayout, "path", aF.path));
		addedMedia = aF.file.getName();
		aP.expectMedia = true;
		return aL;
	}

	/** A processor: the clip, the processor, then its setting (direction, amplitude, value simulated when possible) */
	List<Map<String,Object>> processorSteps(String aCtx,Part aP) throws Exception {
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		Ent aC = clip(aCtx, "Which clip must be changed?");
		if(aC == null) {
			return null;
		}
		String aProc = best(aCtx, "Which effect (processor) does the task need?", PROCESSORS);
		aL.add(step("add_processor", "name", aProc, "clip", aC.name));
		if("Speed".equals(aProc)) {
			Double aPct = number(aCtx, "the speed in percent of the normal speed (half = 50, twice as fast = 200, slow motion = 50)");
			aL.add(step("type", "key", "SpeedPercent", "text", ""+Math.round(aPct == null ? 50 : Math.max(10, Math.min(800, aPct)))));
			return aL;
		}
		List<Setting> aSets = SETTINGS.get(aProc);
		if(aSets == null) {
			return aL;
		}
		Setting aS = aSets.get(0);
		if(aSets.size() > 1) {
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			for(Setting aX : aSets) {
				aOpts.put(aX.key, aX.less+" / "+aX.more);
			}
			String aK = best(aCtx, "Which setting does the task change?", aOpts);
			for(Setting aX : aSets) {
				if(aX.key.equals(aK)) {
					aS = aX;
				}
			}
		}
		//Partly, or to an end of the setting ("mute", "black and white": the steps of a change gave gain 5000,
		//saturation -500)
		LinkedHashMap<String,String> aHow = new LinkedHashMap<String,String>();
		aHow.put("partly", "changed by some amount, more or less");
		aHow.put("none", "removed completely, to nothing, to zero (mute, silent, black and white, no color at all)");
		String aSet = aCtx+"\nSetting: "+aS.less+" / "+aS.more;
		Map<String,Double> aEnds = decideBoth(aSet, "How far does the task change this setting?", aHow);
		//An end only when sure (the 2B chose an end for "lower the volume": 0)
		//(an option "to the maximum" drew the 4B for "black and white" and "more contrast": removed)
		String aEnd = aEnds.get("none") >= END_P ? "none" : "partly";
		if(!"partly".equals(aEnd)) {
			//"none" = the end of "less", "maximum" = the end of "more"
			boolean aLow = "none".equals(aEnd) == (aS.sign > 0);
			aP.text += " ["+aEnd+"]";
			toCheck.add(new String[] {(String)aC.name, aProc, aP.text});
			aL.add(step("set_value", "key", aS.key, "value", ""+Math.round(aLow ? aS.min : aS.max)));
			return aL;
		}
		//Its direction, between its two meanings described, then how much (a scale of 6 levels around "warmer (cooler =
		//less)" gave "cooler" = warmer)
		LinkedHashMap<String,String> aDirs = new LinkedHashMap<String,String>();
		aDirs.put("less", aS.less);
		aDirs.put("more", aS.more);
		double aDir = "less".equals(best(aSet, "In which direction does the task change it?", aDirs)) ? -1 : 1;
		//How much: an ordered scale read by its expected level (a choice among the three went to "much": "a little
		//brighter" gave the step of "much")
		Map<String,Double> aLv = ask("score", aSet+"\nDirection: "+(aDir < 0 ? aS.less : aS.more), "How much does the task change it?",
				List.of("a little, slightly, a bit", "clearly, noticeably (when nothing is said)", "much, a lot, strongly, very"), null);
		if(aLv == null) {
			throw new Assistant.StoppedException();
		}
		double aExp = 0;
		for(Map.Entry<String,Double> aE : aLv.entrySet()) {
			aExp += Integer.parseInt(aE.getKey())*aE.getValue();
		}
		int aAmp = (int)Math.max(0, Math.min(2, Math.round(aExp)));
		String aA = aAmp == 0 ? "little" : aAmp == 1 ? "clear" : "much";
		double aStep = aAmp == 0 ? aS.little : aAmp == 1 ? aS.clear : aS.much;
		double aValue = aS.neutral+aDir*aS.sign*aStep;
		aP.text += " ["+(aDir < 0 ? "less" : "more")+", "+aA+"]";
		//Simulated: the processor added first (the tool needs it on the clip), then the values measured
		toCheck.add(new String[] {(String)aC.name, aProc, aP.text});
		if(aS.measure != null && aS.tag != null) {
			aL.add(step("simulate", "clip", aC.name, "processor", aProc, "setting", aS.key, "tag", aS.tag, "measure", aS.measure,
					"base", ""+aS.neutral, "step", ""+aDir*aS.sign*aStep, "target", ""+aDir*TARGET[aAmp], "min", ""+aS.min, "max", ""+aS.max));
			return aL;
		}
		aL.add(step("set_value", "key", aS.key, "value", ""+Math.round(Math.max(aS.min, Math.min(aS.max, aValue)))));
		return aL;
	}

	/**
	 * A media put on the time lines: on the line asked (select_line first) when the task names one, on a NEW line when
	 * the task asks for one (between two lines, on top, at the bottom: add_line adds a line just above the selected one),
	 * at the time asked. aP (null: none): the result is expected on that line
	 */
	List<Map<String,Object>> onLine(String aCtx,String aName,Part aP) throws Exception {
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		boolean aSound = false;
		for(Ent aMe : world.medias()) {
			if(aMe.name.equals(aName)) {
				aSound = aMe.kind != null && aMe.kind.startsWith("sound");
			}
		}
		String aPre = aSound ? "A" : "V", aKind = aSound ? "audio" : "video";
		List<Ent> aStack = new ArrayList<Ent>();
		LinkedHashMap<String,String> aLines = new LinkedHashMap<String,String>();
		aLines.put("none", "no line named in the task");
		for(Ent aTL : world.lines()) {
			//A sound goes on an audio line only (the voice was put on V1)
			if(!aSound || aTL.audio) {
				aLines.put(aTL.name, "line "+aTL.name+(aTL.used ? "" : ", empty"));
			}
			if(aTL.audio == aSound) {
				aStack.add(aTL);
			}
		}
		aStack.sort((x, y) -> Integer.compare(x.index, y.index));
		//A NEW line: its place among the lines of the kind of the media (add_line puts it just above the selected line).
		//Offered only when the task (the split writes it in English) speaks of a place or of a new line: among the lines
		//that exist they diluted the choice of the ordinary tasks ("on the audio line", "the voice") and a yes / no
		//"does the task ask for a NEW line?" said no to "between V1 and V2" (0.0005, with or without the screen)
		int aN = aStack.size();
		LinkedHashMap<String,Integer> aNew = new LinkedHashMap<String,Integer>();
		Matcher aTaskM = Pattern.compile("Task: (.*)").matcher(aCtx);
		String aTaskEn = aTaskM.find() ? aTaskM.group(1) : aCtx;
		boolean aPlaced = PLACE_WORDS.matcher(aTaskEn).find();
		if(aN > 0 && (aPlaced || NEW_WORDS.matcher(aTaskEn).find())) {
			//Its place said (between, above, below, on top, at the bottom) or not (a new line: on top, as add_line does)
			for(int k = 1;aPlaced && k < aN;k++) {
				String aKey = "new line between "+aPre+k+" and "+aPre+(k+1);
				aLines.put(aKey, "a NEW line (it does not exist yet) BETWEEN "+aPre+k+" and "+aPre+(k+1)+", above "+aPre+k+" and below "+aPre+(k+1));
				aNew.put(aKey, k);
			}
			aLines.put("new line on top", "a NEW line (it does not exist yet) on TOP of all the lines, above "+aPre+aN+(aPlaced ? "" : " (the place is not said)"));
			aNew.put("new line on top", aN);
			if(aPlaced) {
				aLines.put("new line at the bottom", "a NEW line (it does not exist yet) at the BOTTOM, below "+aPre+"1");
				aNew.put("new line at the bottom", 0);
			}
		}
		String aLine = best(aCtx, "On which line must the media go?", aLines);
		String aOn = null;
		if(aNew.containsKey(aLine)) {
			int k = aNew.get(aLine);
			if(k == 0) {
				//Under all the others: added above the first line, then moved down (swapped with it)
				aL.add(step("select_line", "line", aPre+"1"));
				aL.add(step("add_line", "kind", aKind));
				aL.add(step("move_line", "line", aPre+"2", "direction", "down"));
				aOn = aPre+"1";
			}
			else {
				aL.add(step("select_line", "line", aPre+k));
				aL.add(step("add_line", "kind", aKind));
				aOn = aPre+(k+1);
			}
			//The new line is selected by name: the lines are named again by their place
			aL.add(step("select_line", "line", aOn));
		}
		else if(!"none".equals(aLine)) {
			aL.add(step("select_line", "line", aLine));
			aOn = aLine;
		}
		aL.add(step("add_to_timeline", "name", aName));
		placedNow.put(aName, aOn != null ? aOn : aPre+"1");
		//Its start: relative to another clip (after it, during its fade out...) or a time said; then its fades said in the
		//same task (the new clip is the selected one: its panel shown)
		Double aS = relativeStart(aCtx, aName);
		if(aS == null) {
			aS = number(aCtx, "the start time of the clip in seconds (NONE when the task gives no time)");
		}
		if(aS != null && aS >= 0) {
			aL.add(step("type", "key", "ClipStartTime", "text", clock(aS)));
		}
		List<String> aHas = new ArrayList<String>();
		aL.addAll(fadesOf(aCtx, aName, aHas));
		//Where it must be after the steps (checked on the state by the code)
		if(aP != null && aOn != null && aP.expectClip == null) {
			aP.expectClip = aName;
			aP.expectHas.add(", line "+aOn+",");
			if(aS != null && aS >= 0) {
				aP.expectHas.add(String.format(java.util.Locale.ROOT, ", %.1f-", aS));
			}
			aP.expectHas.addAll(aHas);
		}
		return aL;
	}

	//The words of a task that places a clip relative to another one (the split writes English)
	static final Pattern RELATIVE_WORDS = Pattern.compile("\\b(overlap\\w*|cross-?fad\\w*|after|following|follows?|right after|at the end of|ends?|join\\w*|chain\\w*|transition)\\b", Pattern.CASE_INSENSITIVE);
	static final Pattern FADE_IN_WORDS = Pattern.compile("\\bfade[- ]?in\\b|\\bfades? in\\b|\\bfading in\\b|\\bappears? (gradually|slowly|progressively)", Pattern.CASE_INSENSITIVE);
	static final Pattern FADE_OUT_WORDS = Pattern.compile("\\bfade[- ]?out\\b|\\bfades? out\\b|\\bfading out\\b|\\bdisappears? (gradually|slowly|progressively)", Pattern.CASE_INSENSITIVE);
	//At most this many other clips offered as the reference of a relative start
	static final int RELATIVE_CLIPS = 6;
	//The place chosen by the last relativeStart() ("fade out of <clip>"...), null: none; read by fadesOf(): the fade out
	//of the other clip named as the place is not a fade out of the clip placed
	String relativeKey = null;
	//Below this probability the model rejects the clip placed by the request as the clip a relative place moves
	static final double MOVED_PLACED_P = 0.3;

	/**
	 * The clip a task moves or changes. A task that places a clip relative to another one, after a part of the request
	 * put a media on the time lines: "overlap the 3D clip with V2 clip during V2's fade-out" gave the clip of V2, the
	 * reference, as the clip to move (0.98 / 0.999); the direction is then chosen between the two concrete sentences
	 * (the placed clip relative to the one chosen, or the reverse). That choice follows the order of its options (0.92
	 * / 0.95 for the first one, "overlap the end of the video by 3 seconds" split from "Add the 3D clip to V1"): the clip
	 * the request just placed, the one it describes, is kept unless the model rejects it (below MOVED_PLACED_P)
	 */
	Ent movedClip(String aCtx,String aQuestion) throws Exception {
		Ent aC = clip(aCtx, aQuestion);
		if(aC == null || placedNow.containsKey(aC.name) || !RELATIVE_WORDS.matcher(taskOf(aCtx)).find()) {
			return aC;
		}
		for(Ent aP : clipsNow()) {
			if(!placedNow.containsKey(aP.name) || aP.audio != aC.audio) {
				continue;
			}
			LinkedHashMap<String,String> aDir = new LinkedHashMap<String,String>();
			aDir.put(aP.name, "the task places "+aP.name+" ("+aP.kind+", "+PLACED_NOTE+") relative to "+aC.name+" ("+aC.kind+"): "+aP.name+" is moved");
			aDir.put(aC.name, "the task places "+aC.name+" ("+aC.kind+") relative to "+aP.name+" ("+aP.kind+"): "+aC.name+" is moved");
			Map<String,Double> aPr = decideBoth(aCtx, "Which clip does the task place relative to the other one?", aDir);
			boolean aPlaced = aPr.getOrDefault(aP.name, 0.0) >= MOVED_PLACED_P;
			Assistant.log("CLIP PLACED RELATIVE TO ANOTHER", taskOf(aCtx)+": "+(aPlaced ? aP.name : aC.name)+" is moved "+aPr);
			if(aPlaced) {
				return aP;
			}
		}
		return aC;
	}

	/** The task (its English line) of a context "Request...\nTask: ..." */
	static String taskOf(String aCtx) {
		Matcher aM = Pattern.compile("Task: (.*)").matcher(aCtx);
		return aM.find() ? aM.group(1) : aCtx;
	}

	/** The fade out of a clip, from its entry of the state ("fade out 1.0 s"), 0: none */
	static double fadeOut(Ent aC) {
		Matcher aM = Pattern.compile("fade out ([\\d.]+) s").matcher(aC.extra == null ? "" : aC.extra);
		return aM.find() ? Double.parseDouble(aM.group(1)) : 0;
	}

	/**
	 * The start of the clip aName placed relative to another clip of the time lines, computed by the code: right after it,
	 * during its fade out (a cross-fade: the start of that fade), or overlapping its end by the seconds said. Asked only
	 * when the task has the words of such a place; null: none. "Add the 3D clip to V1 with a 1s fade-in overlapping the
	 * V2 clip on its fade-out" put the clip at 0 s: no step knew a start relative to another clip
	 */
	Double relativeStart(String aCtx,String aName) throws Exception {
		relativeKey = null;
		if(!RELATIVE_WORDS.matcher(taskOf(aCtx)).find()) {
			return null;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		Map<String,Double> aStarts = new HashMap<String,Double>();
		Map<String,Double> aEnds = new HashMap<String,Double>();
		aOpts.put("none", "no place relative to another clip");
		int aN = 0;
		for(Ent aX : world.clips()) {
			if(aX.name.equals(aName) || aX.audio || ++aN > RELATIVE_CLIPS) {
				continue;
			}
			String aWho = aX.name+" (line "+aX.line+String.format(java.util.Locale.ROOT, ", %.1f-%.1f s", aX.start, aX.end)+")";
			String aK = "after "+aX.label();
			aOpts.put(aK, "it starts right after "+aWho+" ends, at "+fmt1(aX.end)+" s");
			aStarts.put(aK, aX.end);
			double aFo = fadeOut(aX);
			if(aFo > 0) {
				aK = "fade out of "+aX.label();
				aOpts.put(aK, "it starts when "+aWho+" begins its fade out, at "+fmt1(aX.end-aFo)+" s: both overlap during that fade (a cross-fade)");
				aStarts.put(aK, aX.end-aFo);
			}
			aK = "overlap of "+aX.label();
			aOpts.put(aK, "it overlaps the end of "+aWho+" by a number of seconds said in the task");
			aEnds.put(aK, aX.end);
		}
		if(aOpts.size() == 1) {
			return null;
		}
		String aB = best(aCtx, "Where does the task put the start of the clip "+aName+"?", aOpts);
		relativeKey = aB;
		Double aS = aStarts.get(aB);
		if(aS == null && aEnds.containsKey(aB)) {
			Double aO = number(aCtx, "how many seconds the clip overlaps the end of the other clip");
			aS = aO == null || aO < 0 ? null : Math.max(0, aEnds.get(aB)-aO);
		}
		Assistant.log("START RELATIVE TO A CLIP", taskOf(aCtx)+": "+aB+" -> "+(aS == null ? "none" : fmt1(aS)+" s"));
		return aS;
	}

	/** Seconds with one decimal, as the state writes the times of the clips ("19.0") */
	static String fmt1(double aS) {
		return String.format(java.util.Locale.ROOT, "%.1f", aS);
	}

	/**
	 * The fades of the clip aName said in the same task as its placement ("add the 3D clip to V1 with a 1s fade-in": the
	 * fade was lost, the task being one action): typed into the clip panel of the clip selected. A fade of ANOTHER clip
	 * named in the task ("overlapping the V2 clip on its fade-out") is not one of its own: the clip of the fade chosen
	 * among the clips (a yes / no "does the task give the clip X ITSELF a fade in?" said no, 0.14, to "Add the 3D clip to
	 * V1 with a 1s fade-in")
	 * @param aHas what the state shows then ("fade in 1.0 s"), added
	 */
	List<Map<String,Object>> fadesOf(String aCtx,String aName,List<String> aHas) throws Exception {
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		String aTask = taskOf(aCtx);
		String[][] aKinds = {{"ClipFadeIn", "fade in", FADE_IN_WORDS.pattern()}, {"ClipFadeOut", "fade out", FADE_OUT_WORDS.pattern()}};
		for(String[] aK : aKinds) {
			Matcher aWords = Pattern.compile(aK[2], Pattern.CASE_INSENSITIVE).matcher(aTask);
			int aCount = 0;
			while(aWords.find()) {
				aCount++;
			}
			if(aCount == 0) {
				continue;
			}
			//The start put on the fade out of another clip: one fade out of the task is that place ("on its fade-out"); a
			//second one is the fade out of the clip placed ("..., and a 1s fade-out"), without a question
			boolean aPlace = "ClipFadeOut".equals(aK[0]) && relativeKey != null && relativeKey.startsWith("fade out of ");
			if(aPlace && aCount == 1) {
				continue;
			}
			LinkedHashMap<String,String> aWhose = new LinkedHashMap<String,String>();
			aWhose.put(aName, "the clip this task puts on the time lines or changes");
			for(Ent aX : clipsNow()) {
				if(!aX.name.equals(aName) && aWhose.size() <= RELATIVE_CLIPS) {
					aWhose.put(aX.label(), "another clip of the time lines");
				}
			}
			if(!aPlace && aWhose.size() > 1 && !aName.equals(best(aCtx, "The task speaks of a "+aK[1]+": the "+aK[1]+" of which clip?", aWhose))) {
				continue;
			}
			Double aD = number(aCtx, "the duration of the "+aK[1]+" of the clip "+aName+" in seconds (1 when none is said)");
			double aV = aD == null || aD <= 0 ? 1 : aD;
			aL.add(step("type", "key", aK[0], "text", clock(aV)));
			aHas.add(aK[1]+" "+fmt1(aV)+" s");
		}
		return aL;
	}

	//The words of a task that places something among the lines or asks for a new one
	static final Pattern PLACE_WORDS = Pattern.compile("\\b(between|above|below|under|beneath|underneath|over|on top|top|bottom)\\b", Pattern.CASE_INSENSITIVE);
	//A new line without a place
	static final Pattern NEW_WORDS = Pattern.compile("\\b(new|another|separate|extra|additional)\\b", Pattern.CASE_INSENSITIVE);

	/**
	 * The kind of change of a 3D object: a turn (over the clip or endless) or something else, chosen among the three
	 * (reliable; a yes / no per aspect gave "turn" 0.50 to "replace the dark board by a light one" and 0.54 to "turn it all
	 * the time")
	 */
	String way3D(String aCtx) throws Exception {
		LinkedHashMap<String,String> aWays = new LinkedHashMap<String,String>();
		aWays.put("rotate_clip", "turn / rotate it over the clip (an animation of the clip: one turn, 360 degrees, during the clip)");
		aWays.put("spin", "make it turn all the time, continuously, without end (auto rotation)");
		aWays.put("other", "something else: texture, size, moving forward or backward, position");
		return best(aCtx, "What change of the 3D object does the task ask?", aWays);
	}

	/**
	 * A change of a 3D object: a rotation over the clip (keys of its processor "3D objects", the way of the time
	 * lines), a rotation that never stops (auto rotation of the model), or something else (the generative rounds)
	 */
	List<Map<String,Object>> edit3DSteps(String aCtx,Part aP) throws Exception {
		Ent aC = clip(aCtx, "Which clip of a 3D model is changed?", "3D model");
		String aWay = aP.way != null ? aP.way : way3D(aCtx);
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		if(aC == null && "spin".equals(aWay)) {
			//The auto rotation is the model's: a model of the media list, on the time lines or not
			LinkedHashMap<String,String> aModels = new LinkedHashMap<String,String>();
			for(Ent aM : world.medias()) {
				if(aM.kind.startsWith("3D model")) {
					aModels.put(aM.name, aM.kind);
				}
			}
			if(aModels.isEmpty()) {
				return null;
			}
			aC = new Ent(best(aCtx, "Which 3D model is changed?", aModels));
		}
		if(aC == null) {
			return null;
		}
		if("rotate_clip".equals(aWay)) {
			Double aDeg = number(aCtx, "the angle of the rotation in degrees (360 for one turn, 720 for two turns)");
			LinkedHashMap<String,String> aAxes = new LinkedHashMap<String,String>();
			aAxes.put("y", "around the vertical axis, turning on itself like on a turntable (the usual rotation)");
			aAxes.put("x", "around the horizontal axis, tilting forward / backward, head over heels");
			aAxes.put("z", "in the plane of the screen, like a wheel or the hands of a clock");
			String aAxis = best(aCtx, "Around which axis does it turn?", aAxes);
			aL.add(step("edit_3d_clip", "clip", aC.name, "rotate", ""+Math.round(aDeg == null || aDeg == 0 ? 360 : aDeg), "axis", aAxis));
			return aL;
		}
		if("spin".equals(aWay)) {
			Double aTurn = number(aCtx, "the duration of one turn in seconds");
			double aS = aTurn == null || aTurn <= 0 ? 10 : aTurn;
			aL.add(step("edit_3d_model", "name", aC.name, "spin", ""+Math.round(360/aS)));
			return aL;
		}
		return null;
	}

	/**
	 * The aspects of a 3D change besides a turn asked by the task (ASPECTS_3D, a yes and its contrary each, kept above
	 * ASPECT_P): a task may ask several ("turn 360 degrees during the clip, come forward without touching the edges, then
	 * back": one aspect chosen among them, the turn alone was done)
	 */
	List<String> aspects3D(String aCtx) throws Exception {
		LinkedHashMap<String,Double> aAsked = new LinkedHashMap<String,Double>();
		List<String> aL = new ArrayList<String>();
		for(Map.Entry<String,String> aE : ASPECTS_3D.entrySet()) {
			Map<String,Double> aY = ask("noul", aCtx, "Does the task ask for "+aE.getValue()+"?", null, null);
			Map<String,Double> aN = ask("noul", aCtx, "Does the task leave out "+aE.getValue()+"?", null, null);
			if(aY == null || aN == null) {
				throw new Assistant.StoppedException();
			}
			double aPr = (aY.get("1")+1-aN.get("1"))/2;
			if(aPr >= ASPECT_P) {
				aAsked.put(aE.getKey(), aPr);
				aL.add(aE.getValue());
			}
		}
		Assistant.log("ASPECTS OF THE 3D CHANGE", String.valueOf(aAsked));
		return aL;
	}

	//An aspect of a 3D change is kept above it (asked: 0.96 to 0.99; not asked: up to 0.65)
	static final double ASPECT_P = 0.7;

	//Aspects of a change of a 3D object besides a turn, each asked to the request (edit3DSteps()): done by the
	//generative rounds after the turn
	static final LinkedHashMap<String,String> ASPECTS_3D = new LinkedHashMap<String,String>();
	static {
		ASPECTS_3D.put("forward", "the 3D object coming forward toward the viewer or going back (filling the screen, out of the screen, back to its place)");
		ASPECTS_3D.put("size", "a change of the size of the 3D object (bigger, smaller)");
		ASPECTS_3D.put("material", "a change of the material, texture, wood, metal or color of the 3D object or of a part of it");
		ASPECTS_3D.put("place", "a change of the place of the 3D object in the image (left, right, up, down)");
	}

	/** The textures of the library: category -> English names */
	static LinkedHashMap<String,List<String>> textureNames() {
		LinkedHashMap<String,List<String>> aM = new LinkedHashMap<String,List<String>>();
		for(String aCat : com.cubaix.TDenlive.medias.ColorBck.Fill.categories()) {
			List<String> aL = new ArrayList<String>();
			for(String aT : com.cubaix.TDenlive.medias.ColorBck.Fill.texturesOf(aCat)) {
				if(com.cubaix.TDenlive.medias.ColorBck.Fill.isFile(aT)) {
					continue;
				}
				String aN = com.cubaix.TDenlive.res.Lngs.text("EN", "ColorBck.Tex_"+com.cubaix.TDenlive.medias.ColorBck.Fill.baseName(aT));
				if(aN != null) {
					aL.add(aN);
				}
			}
			if(!aL.isEmpty()) {
				aM.put(aCat, aL);
			}
		}
		return aM;
	}

	/**
	 * The material of an object: {"texture" | "color", name}. The words written for it by the generation (aHint)
	 * read by the code first: a color of the palette as it is; the textures whose name holds all its words (gold:
	 * Brushed gold, Circular brushed gold...) chosen among them; else two decisions: the kind of surface (a category
	 * of the library or a plain color), then the texture or the color ("Light wood" -> Pale planks; written as a
	 * color, it stopped the modeler: unknown color)
	 */
	String[] material(String aPrompt,String aObj,String aHint,LinkedHashMap<String,List<String>> aTex) throws Exception {
		LinkedHashMap<String,String> aColors = colors();
		String aState0 = "Request of the user: "+aPrompt+"\nObject: "+aObj;
		for(String aC : aColors.keySet()) {
			if(aC.equalsIgnoreCase(aHint) && confirmed(aState0, aC)) {
				return new String[] {"color", aC};
			}
		}
		if(aHint.matches("#?[0-9A-Fa-f]{6}|\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+")) {
			return new String[] {"color", aHint};
		}
		String aState = "Request of the user: "+aPrompt+"\nObject: "+aObj+"\nWords for its material, written for this object: "+aHint;
		String[] aWords = aHint.toLowerCase().split("[^a-z0-9]+");
		LinkedHashMap<String,String> aHolding = new LinkedHashMap<String,String>();
		for(List<String> aL : aTex.values()) {
			for(String aN : aL) {
				String aLow = aN.toLowerCase();
				if(aLow.equals(aHint.toLowerCase()) && confirmed(aState0, aN)) {
					return new String[] {"texture", aN};
				}
				boolean aAll = aWords.length > 0;
				for(String aW : aWords) {
					aAll &= aW.isEmpty() || aLow.contains(aW);
				}
				if(aAll) {
					aHolding.put(aN, "");
				}
			}
		}
		if(!aHolding.isEmpty()) {
			return new String[] {"texture", best(aState, "Which texture does the user ask for this object?", aHolding)};
		}
		LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
		aKinds.put("color", "a plain color, no material");
		for(Map.Entry<String,List<String>> aE : aTex.entrySet()) {
			String aCat = com.cubaix.TDenlive.res.Lngs.text("EN", "ColorBck.Cat_"+aE.getKey());
			aKinds.put(aE.getKey(), (aCat != null ? aCat : aE.getKey())+": "+String.join(", ", aE.getValue().subList(0, Math.min(4, aE.getValue().size())))+"...");
		}
		String aKind = best(aState, "Which material or kind of surface does the user ask for this object?", aKinds);
		if("color".equals(aKind)) {
			return new String[] {"color", best(aState, "Which color does the user ask for this object?", aColors)};
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(String aN : aTex.get(aKind)) {
			aOpts.put(aN, "");
		}
		return new String[] {"texture", best(aState, "Which texture does the user ask for this object?", aOpts)};
	}

	/**
	 * A name written by the generation taken as it is only when a yes and its contrary say the request asks for it (the
	 * 2B copied "Walnut" from the example of the documentation for "light wood")
	 */
	/**
	 * A part given to the generative rounds: done or not, judged on the results of its steps by a yes and its contrary.
	 * Measured on 26 cases (the verifications of the bench, the move undone by mistake, 8 results of 3D tasks) against
	 * a generation (OK / KO with a reason first, or OK / KO alone): 4B 4 bits 24 / 20 / 20, 2B 4 bits 20 / 18 / 20;
	 * the generation said OK for the right change on the wrong clip; these two questions never said "done" for a
	 * work not done (they miss some done: the rounds go on). The wording counts: "the task is done as asked" /
	 * "something still missing" gave 6 / 9 on the 3D results, these 8 / 9.
	 */
	boolean partDone(String aTask,String aResults) throws Exception {
		if(aResults == null || aResults.isBlank()) {
			//Nothing done: never done (the 4B said done with no result at all)
			return false;
		}
		String aState = "Task: "+aTask+"\nResults of the steps done:\n"+aResults;
		Map<String,Double> aY = ask("noul", aState, "Do these changes / results do the task as asked?", null, null);
		Map<String,Double> aN = ask("noul", aState, "Is something of the task missing, wrong, or something else done?", null, null);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		return (aY.get("1")+1-aN.get("1"))/2 >= 0.5;
	}

	boolean confirmed(String aState,String aName) throws Exception {
		Map<String,Double> aY = ask("noul", aState, "Does the user ask for "+aName+" for this object?", null, null);
		Map<String,Double> aN = ask("noul", aState, "Does the user ask for something else than "+aName+" for this object?", null, null);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		return (aY.get("1")+1-aN.get("1"))/2 >= 0.5;
	}

	/**
	 * A new 3D model: its objects written by the model (a generation constrained to build_3d_model / object lines),
	 * then the texture of each object chosen again by a decision among the textures of its category (the words of the
	 * user: "light wood" is not Walnut), and its clip added to the time lines only when the request asks it
	 */
	@SuppressWarnings("unchecked")
	List<Map<String,Object>> build3DSteps(String aCtx,Part aP,String aPrompt) throws Exception {
		LinkedHashMap<String,List<String>> aTex = textureNames();
		StringBuilder aTL = new StringBuilder();
		for(Map.Entry<String,List<String>> aE : aTex.entrySet()) {
			aTL.append("- ").append(aE.getKey()).append(": ").append(String.join(", ", aE.getValue())).append("\n");
		}
		//The knowledge of the documentation (units, sizes of a text, boards, inlaid / on, textures): the rules written
		//here before ("a text is 1 high, its thickness is the z of its size", an example with size=3,1,0.2 for a text)
		//made the texts 3 times wider (the size of a text is its scale) and their boards sticks
		StringBuilder aDoc = new StringBuilder();
		for(AssistantDocs.Section aSec : AssistantDocs.sections()) {
			if(aSec.heading != null && (aSec.heading.startsWith("Create a 3D object") || aSec.heading.startsWith("3D modeler"))) {
				aDoc.append("## ").append(aSec.heading).append("\n").append(aSec.text).append("\n");
			}
		}
		String aSys = "You write the 3D model asked by the user, for the 3D modeler of 3Denlive, as step lines.\n"
				+"FORMAT: first line ACTIONS <short sentence>, then build_3d_model name=<name>, then one object line per object, then DONE.\n"
				+"Only the objects described by the user, nothing more. Follow the documentation below for the sizes and the places.\n"
				+"\n=== Documentation ===\n"+aDoc
				+"\nTextures of the library, by category (write their names exactly):\n"+aTL;
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", "Request of the user: "+aPrompt+"\nModel to make: "+aP.text});
		String aAns = brain.chat(aSys, aMsgs, null, 500, List.of("build_3d_model", "object"));
		if(aAns == null) {
			throw new Assistant.StoppedException();
		}
		Map<String,Object> aJ = AssistantGUI.parse(aAns);
		Object aStepsO = aJ == null ? null : aJ.get("steps");
		if(!(aStepsO instanceof List)) {
			return null;
		}
		Map<String,Object> aBuild = null;
		for(Object aO : (List<Object>)aStepsO) {
			if(aO instanceof Map && "build_3d_model".equals(((Map<String,Object>)aO).get("do"))) {
				aBuild = (Map<String,Object>)aO;
			}
		}
		if(aBuild == null || !(aBuild.get("objects") instanceof List)) {
			return null;
		}
		for(Object aO : (List<Object>)aBuild.get("objects")) {
			if(!(aO instanceof Map)) {
				continue;
			}
			Map<String,Object> aOb = (Map<String,Object>)aO;
			if("text".equalsIgnoreCase(String.valueOf(aOb.get("shape"))) && aOb.get("size") != null) {
				//The size of a text in the modeler is its scale (a line is 1 high, its width follows its letters): a size
				//written as dimensions stretched it; its depth kept as its thickness
				String[] aSz = aOb.remove("size").toString().split("[,; ]+");
				if(aOb.get("thickness") == null && aSz.length == 3) {
					aOb.put("thickness", aSz[2]);
				}
				Assistant.log("SIZE OF A TEXT", "size "+String.join(",", aSz)+" dropped (a scale), thickness "+aOb.get("thickness"));
			}
			Object aHint = aOb.get("texture") != null ? aOb.get("texture") : aOb.get("color");
			if(aHint == null) {
				continue;
			}
			String aObj = aOb.get("text") != null ? "the text \""+aOb.get("text")+"\"" : "the "+aOb.get("shape");
			String[] aMat = material(aPrompt, aObj, aHint.toString().trim(), aTex);
			aOb.remove("texture");
			aOb.remove("color");
			aOb.put(aMat[0], aMat[1]);
			if(!aMat[1].equalsIgnoreCase(aHint.toString().trim())) {
				Assistant.log("MATERIAL CHOSEN", aObj+": written \""+aHint+"\" -> "+aMat[0]+"="+aMat[1]);
			}
		}
		boolean aOnLines = wantsOnLines(aPrompt, "3D model", aP);
		aBuild.put("add_to_timeline", aOnLines ? "true" : "false");
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		aL.add(aBuild);
		//Checked by the code: the new 3D model in the library (the model judged "3Denlive logo (3D model, not on the time
		//lines)" not to be "create a 3D clip" and it was undone)
		aP.expectMedia = true;
		return aL;
	}

	/**
	 * A thing created by a part (a file added, a color clip, a 3D model): does the request also ask to put it on the
	 * time lines? Not when a later part does it. A choice between two described options (a yes / no and its contrary
	 * gave 2 and 3 / 5 on the 2B / 4B, the choice 4 and 5 / 6), above ONLINE_P ("create a 3D clip" alone stays in the
	 * media list)
	 */
	boolean wantsOnLines(String aPrompt,String aWhat,Part aPart) throws Exception {
		int aI = parts.indexOf(aPart);
		for(int i = aI+1;aI >= 0 && i < parts.size();i++) {
			if("add_to_timeline".equals(parts.get(i).action) || "move_clip".equals(parts.get(i).action)) {
				return false;
			}
		}
		LinkedHashMap<String,String> aWhere = new LinkedHashMap<String,String>();
		aWhere.put("create", "only create / add the "+aWhat+": it goes to the media list; nothing said about the time lines");
		aWhere.put("timeline", "create / add it AND put it on the time lines: the words timeline, time lines, line V1 / V2, montage are in the request");
		Map<String,Double> aW = decideBoth("Request of the user: "+aPrompt, "What does the request ask for the new "+aWhat+"?", aWhere);
		return aW.getOrDefault("timeline", 0.0) >= ONLINE_P;
	}

	/**
	 * A simulated setting (step "simulate" of the plan, run by AssistantGUI.doStep() after the processor is added):
	 * values from the step x 0.5 to x 2.5, the light measured for each one (ImageParamProcessor.light), the value whose
	 * relative change of the measure is the nearest of the target
	 * @return the step set_value
	 */
	Map<String,Object> simulate(Map<String,Object> aSim) {
		double aBase = Double.parseDouble(aSim.get("base").toString());
		double aStep = Double.parseDouble(aSim.get("step").toString());
		double aTarget = Double.parseDouble(aSim.get("target").toString());
		double aMin = Double.parseDouble(aSim.get("min").toString()), aMax = Double.parseDouble(aSim.get("max").toString());
		double[] aKs = {0.5, 1, 1.5, 2, 2.5};
		StringBuilder aVals = new StringBuilder();
		List<Double> aVs = new ArrayList<Double>();
		for(double aK : aKs) {
			double aV = Math.max(aMin, Math.min(aMax, Math.round(aBase+aStep*aK)));
			aVs.add(aV);
			aVals.append(aVals.length() > 0 ? "," : "").append((long)aV);
		}
		Map<String,String> aArgs = new HashMap<String,String>();
		aArgs.put("clip", aSim.get("clip").toString());
		aArgs.put(aSim.get("tag").toString(), aVals.toString());
		String aR = g.tools.call(aSim.get("processor")+".light", aArgs);
		Assistant.log("SIMULATION "+aSim.get("processor")+"."+aSim.get("tag"), aR);
		String aMeasure = aSim.get("measure").toString();
		Matcher aM0 = Pattern.compile("without [^:]+: [^;]*?"+aMeasure+" (\\d+) %").matcher(aR);
		double aV0 = aM0.find() ? Double.parseDouble(aM0.group(1)) : -1;
		double aChosen = aBase+aStep;
		double aBestD = Double.MAX_VALUE;
		if(aV0 > 0) {
			Matcher aM = Pattern.compile(Pattern.quote(aSim.get("tag").toString())+"=(-?\\d+): [^;]*?"+aMeasure+" (\\d+) %").matcher(aR);
			while(aM.find()) {
				double aD = Math.abs((Double.parseDouble(aM.group(2))-aV0)/aV0-aTarget);
				if(aD < aBestD) {
					aBestD = aD;
					aChosen = Double.parseDouble(aM.group(1));
				}
			}
		}
		return step("set_value", "key", aSim.get("setting"), "value", ""+Math.round(aChosen));
	}

	/** Step 6: each processor set checked on the images without / with it (a question and its contrary) */
	void check(String aPrompt) {
		if(toCheck.isEmpty() || g.stopRequested) {
			return;
		}
		com.cubaix.TDenlive.processors.Processor aTouched = g.driver.touchedProcessor;
		g.driver.touchedProcessor = null;
		if(aTouched == null) {
			return;
		}
		try {
			g.status(g.tde.gui.lngs.get("Assistant.Checking"));
			java.io.File aOut = new java.io.File(System.getProperty("java.io.tmpdir"), "3De_assistant_plan_check.png");
			String aWhat = g.driver.verifyProcessor(aTouched, aOut);
			if(aWhat == null) {
				return;
			}
			String aTask = toCheck.get(toCheck.size()-1)[2];
			String aState = "Image: the same picture WITHOUT the change (left half) and WITH the change (right half).\nTask asked: "+aTask;
			Map<String,Double> aYes = ask("noul", aState, "Does the right half show the change asked by the task, compared with the left half?", null, aOut.getAbsolutePath());
			Map<String,Double> aNo = ask("noul", aState, "Do both halves look the same, or is the change the opposite of the task?", null, aOut.getAbsolutePath());
			if(aYes == null || aNo == null) {
				return;
			}
			double aP = (aYes.get("1")+1-aNo.get("1"))/2;
			Assistant.log("CHECK OF THE PLAN", aWhat+"\np(change as asked) = "+String.format(java.util.Locale.ROOT, "%.2f", aP));
			if(aP < 0.5) {
				g.sayKey(AssistantOverlay.INFO, "Assistant.CheckDoubt");
			}
		}
		catch(Throwable t) {
			System.err.println("AI assistant: check of the plan failed ("+t.getMessage()+")");
		}
	}

	/**
	 * The documentation of a part chosen by decisions: its topic (a choice among the topics of README.md), then,
	 * while another topic is needed (a yes and its contrary), the next one (at most 2)
	 */
	List<String> docsFor(String aTask) throws Exception {
		List<AssistantDocs.Section> aAll = AssistantDocs.sections();
		List<String> aRead = new ArrayList<String>();
		List<AssistantDocs.Topic> aTopics = AssistantDocs.topics(aAll);
		if(aTopics.isEmpty()) {
			return aRead;
		}
		g.status(g.tde.gui.lngs.get("Assistant.ReadingDocs"));
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(AssistantDocs.Topic aT : aTopics) {
			aOpts.put(aT.id, aT.name.replaceAll("\\*", ""));
		}
		List<String> aChosen = new ArrayList<String>();
		for(int i = 0;i < 2 && !aOpts.isEmpty() && !g.stopRequested;i++) {
			if(i > 0) {
				String aState = "Task: "+aTask+"\nDocumentation already read: "+aChosen;
				Map<String,Double> aY = ask("noul", aState, "Does the task also need documentation about another kind of thing?", null, null);
				Map<String,Double> aN = ask("noul", aState, "Is the documentation already read enough for the task?", null, null);
				if(aY == null || aN == null || (aY.get("1")+1-aN.get("1"))/2 < 0.5) {
					break;
				}
			}
			String aId = best("Task: "+aTask, "Which documentation topic does the task need?", aOpts);
			aChosen.add(aOpts.get(aId));
			aOpts.remove(aId);
			AssistantGUI.addSections(aAll, aRead, " "+aId, 0);
		}
		Assistant.log("DOCUMENTATION CHOSEN BY DECISIONS", aChosen+" -> "+aRead);
		return aRead;
	}

	// ---------------------------------------------------------------- decisions and extractions

	/** The most probable key of a choice */
	String best(String aState,String aQuestion,LinkedHashMap<String,String> aOpts) throws Exception {
		if(aOpts.size() == 1) {
			return aOpts.keySet().iterator().next();
		}
		Map<String,Double> aP = decideBoth(aState, aQuestion, aOpts);
		String aBest = null;
		for(Map.Entry<String,Double> aE : aP.entrySet()) {
			if(aBest == null || aE.getValue() > aP.get(aBest)) {
				aBest = aE.getKey();
			}
		}
		return aBest;
	}

	/**
	 * A choice asked twice, the options in their order and in the reverse order, the probabilities averaged: a small
	 * model prefers the first options (the bench: "the beach" gave the clip Color, the first of the list, 7 times)
	 */
	LinkedHashMap<String,Double> decideBoth(String aState,String aQuestion,LinkedHashMap<String,String> aOpts) throws Exception {
		LinkedHashMap<String,Double> aP = ask("choice", aState, aQuestion, aOpts, null);
		if(aP == null) {
			throw new Assistant.StoppedException();
		}
		List<String> aKeys = new ArrayList<String>(aOpts.keySet());
		java.util.Collections.reverse(aKeys);
		LinkedHashMap<String,String> aRev = new LinkedHashMap<String,String>();
		for(String aK : aKeys) {
			aRev.put(aK, aOpts.get(aK));
		}
		LinkedHashMap<String,Double> aR = ask("choice", aState, aQuestion, aRev, null);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		LinkedHashMap<String,Double> aM = new LinkedHashMap<String,Double>();
		for(String aK : aOpts.keySet()) {
			aM.put(aK, (aP.getOrDefault(aK, 0.0)+aR.getOrDefault(aK, 0.0))/2);
		}
		return aM;
	}

	/** A clip of the montage chosen for the task; null without clip */
	Ent clip(String aCtx,String aQuestion) throws Exception {
		return clip(aCtx, aQuestion, null);
	}

	/** The same among the clips of a kind of media (kind(): "3D model"...; null: all) */
	Ent clip(String aCtx,String aQuestion,String aKind) throws Exception {
		List<Ent> aCs = clipsNow();
		if(aKind != null) {
			aCs.removeIf(c -> c.kind == null || !c.kind.startsWith(aKind));
		}
		if(aCs.isEmpty()) {
			return null;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(Ent aC : aCs) {
			aOpts.put(aC.label(), placedNow.containsKey(aC.name) ? PLACED_NOTE : "");
		}
		String aK = best(aCtx, aQuestion, aOpts);
		for(Ent aC : aCs) {
			if(aC.label().equals(aK)) {
				return aC;
			}
		}
		return aCs.get(0);
	}

	//What the clips put on the time lines by a task before of this request are, in the choices of the later tasks ("add a
	//2-second fade-in at the start" after "add the 3D logo to V1": no clip named, the one just placed)
	static final String PLACED_NOTE = "just put on the time lines by this request";

	/**
	 * The clips of the time lines, with those this request put there and that the world does not show yet (the plan of
	 * the bench, dryRun(), does not change its project: at their line, times unknown)
	 */
	List<Ent> clipsNow() throws Exception {
		List<Ent> aCs = world.clips();
		for(Map.Entry<String,String> aE : placedNow.entrySet()) {
			boolean aSeen = false;
			for(Ent aC : aCs) {
				aSeen |= aC.name.equals(aE.getKey());
			}
			if(aSeen) {
				continue;
			}
			Ent aC = new Ent(aE.getKey());
			for(Ent aMe : world.medias()) {
				if(aMe.name.equals(aC.name)) {
					aC.kind = aMe.kind;
				}
			}
			aC.line = aE.getValue();
			for(Ent aTL : world.lines()) {
				if(aTL.name.equals(aC.line)) {
					aC.audio = aTL.audio;
					aC.index = aTL.index;
				}
			}
			aCs.add(aC);
		}
		return aCs;
	}

	/** The clip of that name among clipsNow(), null: none */
	Ent clipNamed(String aName) throws Exception {
		for(Ent aC : clipsNow()) {
			if(aC.name.equals(aName)) {
				return aC;
			}
		}
		return null;
	}

	/** A short text taken from the task (a generation of a few tokens), null when the model says NONE */
	String extract(String aCtx,String aWhat) throws Exception {
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", aCtx+"\n\nGive "+aWhat+". Answer with it only, exactly as written, or NONE."});
		String aA = brain.chat("You extract a value from a request. Answer with the value only.", aMsgs, null, 40, null);
		if(aA == null) {
			throw new Assistant.StoppedException();
		}
		aA = aA.trim().replaceAll("^[\"'«“]+|[\"'»”.]+$", "").trim();
		Assistant.log("EXTRACTED: "+aWhat, aA);
		return aA.isEmpty() || aA.equalsIgnoreCase("NONE") ? null : aA;
	}

	/** A number taken from the task, null when none */
	//A number written in a text, with its minutes ("1 min 30", "1:30")
	static final Pattern NUMBER = Pattern.compile("(?<![\\w.])(?:(\\d+)\\s*(?:min\\w*|:)\\s*(\\d+(?:[.,]\\d+)?)|-?\\d+(?:[.,]\\d+)?)(?![\\w.]*\\.\\w)");

	/** The numbers of a text: {value, the words around it} */
	static List<Object[]> numbers(String aText) {
		List<Object[]> aL = new ArrayList<Object[]>();
		Matcher aM = NUMBER.matcher(aText);
		while(aM.find()) {
			double aV = aM.group(1) != null ? Double.parseDouble(aM.group(1))*60+Double.parseDouble(aM.group(2).replace(',', '.'))
					: Double.parseDouble(aM.group().replace(',', '.'));
			String aAround = aText.substring(Math.max(0, aM.start()-25), Math.min(aText.length(), aM.end()+20)).replace('\n', ' ');
			aL.add(new Object[] {aV, aAround});
		}
		return aL;
	}

	/**
	 * A number for the task: read in the text of the task (its numbers: one = it, several = a choice among them), else
	 * a short generation (a number said in words: "half", "one second"). The bench: the generation gave 10 for "at 5
	 * seconds"
	 */
	Double number(String aCtx,String aWhat) throws Exception {
		Matcher aTM = Pattern.compile("Task: (.*)").matcher(aCtx);
		String aTask = aTM.find() ? aTM.group(1) : aCtx;
		List<Object[]> aNs = numbers(aTask.replaceAll("\\b\\d+D\\b|\\bV\\d+\\b|\\bA\\d+\\b", ""));
		if(aNs.size() == 1) {
			Map<String,Double> aY = ask("noul", aCtx+"\nNumber: "+aNs.get(0)[0]+" (in \""+aNs.get(0)[1]+"\")", "Is this number "+aWhat+"?", null, null);
			if(aY != null && aY.get("1") >= 0.5) {
				return (Double)aNs.get(0)[0];
			}
		}
		else if(aNs.size() > 1) {
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			aOpts.put("none", "none of these numbers");
			for(Object[] aN : aNs) {
				aOpts.putIfAbsent(fmt((Double)aN[0]), "in \""+aN[1]+"\"");
			}
			String aB = best(aCtx, "Which number is "+aWhat+"?", aOpts);
			if(!"none".equals(aB)) {
				return Double.parseDouble(aB);
			}
		}
		//No digit to read, or none of them is it: does the task say it in words at all? (without this the generation answered 0.0
		//to "the start time of the clip" of a task giving none: a start time typed for nothing; with the 15 of "limit the clip
		//duration to 15 seconds" refused, it answered 0 too: a start time 0 typed, the steps of the task before no longer the same)
		{
			Map<String,Double> aSays = ask("noul", aCtx, "Does the task say "+aWhat.replaceAll("\\s*\\([^)]*\\)", "")
					+"? (in words: at the beginning, half, one second...)", null, null);
			if(aSays == null) {
				throw new Assistant.StoppedException();
			}
			if(aSays.get("1") < 0.5) {
				return null;
			}
		}
		String aA = extract(aCtx, aWhat+" (a number only)");
		if(aA == null) {
			return null;
		}
		Matcher aM = Pattern.compile("-?\\d+(?:[.,]\\d+)?").matcher(aA);
		return aM.find() ? Double.parseDouble(aM.group().replace(',', '.')) : null;
	}

	static String fmt(double aV) {
		return aV == Math.rint(aV) ? ""+(long)aV : ""+aV;
	}

	/** The kind of a media, in words (the decisions tell a 3D model from a color background) */
	static String kind(Media aM) {
		if(aM instanceof com.cubaix.TDenlive.medias.ColorBck) {
			return "color background";
		}
		int aK = com.cubaix.TDenlive.medias.MediaList.kindOf(aM);
		String aS = aK >= 0 && aK < AssistantDriver.KINDS.length ? AssistantDriver.KINDS[aK] : "media";
		return aS+(com.cubaix.TDenlive.medias.MediaList.isStereo(aM) ? ", 3D" : ", 2D");
	}

	static LinkedHashMap<String,String> colors() {
		LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
		for(String[] aC : AppColorDialog.PALETTE) {
			aL.put(aC[0], "");
		}
		return aL;
	}

	static String clock(double aSeconds) {
		long aCs = Math.round(aSeconds*100);
		return String.format("%02d:%02d:%02d:%02d", aCs/360000, aCs/6000%60, aCs/100%60, aCs%100);
	}

	static Map<String,Object> step(String aDo,Object... aKV) {
		Map<String,Object> aS = new LinkedHashMap<String,Object>();
		aS.put("do", aDo);
		for(int i = 0;i+1 < aKV.length;i += 2) {
			aS.put(aKV[i].toString(), aKV[i+1]);
		}
		return aS;
	}
}
