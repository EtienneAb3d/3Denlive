package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
		/** Several decisions and generations read in one pass (Assistant.batch()); null: stopped */
		default List<Object> batch(List<Map<String,Object>> aItems) throws Exception {
			throw new UnsupportedOperationException("no batch");
		}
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
		/**
		 * The objects of the 3D model aMedia (not its groups): {name in the tree of the modeler, the object as the user may
		 * say it (objectText()), its texture (English name, "plain color")}; null: not a 3D model (the bench: none)
		 */
		default List<String[]> modelObjects(String aMedia) throws Exception {
			return null;
		}
		/**
		 * The 2D shapes of the shapes clip aMedia as the user may name them, with their place at the start of its first clip
		 * ("1 star, its middle at x 0.20 y 0.50; 2 text \"Bonjour\" ..."); null: not a shapes clip (the bench: none)
		 */
		default String shapesOf(String aMedia) throws Exception {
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
			public List<Object> batch(List<Map<String,Object>> aItems) throws Exception {
				return aG.model.batch(aItems);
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

		public String shapesOf(String aMedia) throws Exception {
			return g.driver.ui(() -> {
				for(Media aM : g.tde.mediaList.mediaList) {
					if(aM instanceof com.cubaix.TDenlive.medias.ShapesMedia aSM && aSM.displayName().equals(aMedia)) {
						java.util.Vector<com.cubaix.TDenlive.shapes.Shape> aShapes = aSM.getShapes();
						//The shapes of its first clip at its start, when it has one (moved by its keys)
						for(com.cubaix.TDenlive.medias.Clip aC : g.tde.timeLineStack.clipsOf(aSM)) {
							for(com.cubaix.TDenlive.processors.Processor aP : aC.getProcessors()) {
								if(aP.getClass() == com.cubaix.TDenlive.processors.Shapes.class) {
									aShapes = ((com.cubaix.TDenlive.processors.Shapes)aP).getShapesAt(aC.getStartTimeMS());
								}
							}
							break;
						}
						StringBuilder aSB = new StringBuilder();
						int aN = 0;
						for(com.cubaix.TDenlive.shapes.Shape aS : aShapes) {
							if(aS.hidden) {
								continue;
							}
							aN++;
							double[] aB = aS.getBox();
							aSB.append(aSB.length() == 0 ? "" : "; ").append(aN).append(" ")
									.append(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES[Math.max(0, Math.min(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES.length-1, aS.type))].toLowerCase(java.util.Locale.ROOT));
							if(aS.isText() && aS.text != null) {
								aSB.append(" \"").append(aS.text.replace("\n", " ")).append("\"");
							}
							aSB.append(String.format(java.util.Locale.ROOT, ", its middle at x %.2f y %.2f, depth %.1f %%", (aB[0]+aB[2])/2, (aB[1]+aB[3])/2, aS.depth*100));
						}
						return aSB.toString();
					}
				}
				return null;
			});
		}

		public List<String[]> modelObjects(String aMedia) throws Exception {
			return g.driver.ui(() -> {
				for(Media aM : g.tde.mediaList.mediaList) {
					if(aM instanceof com.cubaix.TDenlive.medias.Model3DMedia aMM && aMM.displayName().equals(aMedia) && aMM.getModel() != null) {
						List<String[]> aL = new ArrayList<String[]>();
						for(com.cubaix.TDenlive.model3d.Object3D aO : aMM.getModel().objects) {
							if(aO.type == com.cubaix.TDenlive.model3d.Object3D.GROUP) {
								continue;
							}
							Map<String,Object> aOb = new HashMap<String,Object>();
							if(aO.type == com.cubaix.TDenlive.model3d.Object3D.TEXT) {
								aOb.put("text", aO.text);
							}
							else {
								aOb.put("shape", com.cubaix.TDenlive.model3d.Object3D.TYPE_NAMES[aO.type].toLowerCase());
								aOb.put("size", aO.sx+","+aO.sy+","+aO.sz);
							}
							//A media of the media list as texture: its name
							String aTexN = textureName(aO.texture);
							if(aO.texture != null && aO.texture.startsWith(com.cubaix.TDenlive.model3d.Texture3D.MEDIA)) {
								for(com.cubaix.TDenlive.medias.Media aTM : g.tde.mediaList.mediaList) {
									if(aO.texture.equals(com.cubaix.TDenlive.model3d.Texture3D.MEDIA+aTM.UID)) {
										aTexN = aTM.displayName();
									}
								}
							}
							aL.add(new String[] {Model3DGUI.nodeLabel(g.tde, aMM.getModel(), aO), objectText(aOb), aTexN});
						}
						return aL;
					}
				}
				return null;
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
								//Its setting of the clip (not keyed): the view moved
								if(aPP instanceof com.cubaix.TDenlive.processors.ViewTimeShift) {
									aSB.append(", view=").append(com.cubaix.TDenlive.processors.ViewTimeShift.VIEW_TAGS[
											((com.cubaix.TDenlive.processors.ViewTimeShift)aPP).getView()]);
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
			+"'Ouvre Demo7, rends-la plus lumineuse et exporte' ->\nopen the project Demo7\nmake the video brighter\nexport the montage to a video\n"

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
		ACTIONS.put("clip_time", "change the length of a clip on the time lines or where it ends, the clip staying ONE clip: shorten it, limit it to N seconds, make it N seconds long, end it at N seconds, skip its beginning (not its start time on the time lines: that is a move)");
		//"cut X at N seconds" read as its end by Gemma 4 E4B (t04, x07, h14: clip_time 0.99 even in the duel); measured on the
		//CPU on 6 cuts and 6 changes of length in 5 languages (both orders): Gemma 7 -> 9 / 12 (the cuts 1 -> 3 / 6), the 4B 12 / 12
		ACTIONS.put("cut_clip", "cut or split a clip in two at a time (\"cut X at N seconds\"): both parts stay on the time lines");
		ACTIONS.put("fade", "a fade in or a fade out of a clip");
		ACTIONS.put("processor", "change the image or the sound of a clip, add an effect to a clip: brightness, colors, warmer / cooler, black and white, 3D conversion, speed, volume, sharpness, vignette, grain, crop, size and place, subtitles, alignment of the views");
		ACTIONS.put("build_3d_model", "build a NEW 3D object or 3D text from nothing, in the 3D modeler (not a conversion of a video or a photo to 3D)");
		ACTIONS.put("shapes_2d", "create or animate FLAT 2D shapes drawn over the image (rectangle, circle, star, arrow, line, a 2D text or title): their place, color, their moves across the image and toward / away from the viewer (depth), their transparency over time (not a 3D object of the modeler)");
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
			Map.entry("shapes_2d", List.of("shapes")),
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
			"shapes_2d", "no key of the shapes set yet",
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
	//A corner of the frame and its sides in the task (written in English by the split) and in the request
	//Words of a place or a move in the image (besides the sides and corners), in the 6 languages
	static final Pattern PLACE_ASPECT_WORDS = Pattern.compile("\\b(move\\w*|plac\\w*|position\\w*|cent(er|re)\\w*|middle|up|upward\\w*|down|downward\\w*"
			+"|déplac\\w*|bouge\\w*|milieu|monte\\w*|descend\\w*|verschieb\\w*|beweg\\w*|mitte\\w*|hoch|runter|nach oben|nach unten"
			+"|mueve\\w*|mover|desplaz\\w*|coloca\\w*|sube\\w*|baja\\w*|sposta\\w*|muovi\\w*|sali\\w*|scend\\w*|centr\\w*"
			+"|mexe\\w*|sobe\\w*|desce\\w*|meio)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
	static final Pattern CORNER_WORDS = Pattern.compile("\\b(corners?|coins?|ecke\\w*|esquinas?|angol\\w*|cantos?)\\b", Pattern.CASE_INSENSITIVE);
	static final Pattern LEFT_WORDS = Pattern.compile("\\b(left|gauche|links|linke\\w*|izquierd\\w*|sinistr\\w*|esquerd\\w*)\\b");
	static final Pattern RIGHT_WORDS = Pattern.compile("\\b(right|droite|rechts|rechte\\w*|derech\\w*|destr\\w*|direit\\w*)\\b");
	static final Pattern TOP_WORDS = Pattern.compile("\\b(top|upper|haut|oben|obere\\w*|arriba|superior\\w*|alto|alta|cima)\\b");
	static final Pattern BOTTOM_WORDS = Pattern.compile("\\b(bottom|lower|bas|unten|untere\\w*|abajo|inferior\\w*|basso|bassa|baixo)\\b");
	//The place of a corner (Placer, -10000..10000)
	static final int CORNER_VALUE = 5000;
	//The part of each edge "crop the edges" cuts (Cropper, sliders 0..10000)
	static final int CROP_MARGIN = 500;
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
		//Grain: at its default (25 %, grains of 1.5 px of a 1080p image) hardly seen on the monitor reduced (i4 of the
		//tutorials); "strong, well visible" sets its strength
		SETTINGS.put("Grain", List.of(
				new Setting("Grain_strength", "finer, lighter, more discreet grain", "stronger, strong, more visible grain", 25, 15, 35, 60, 1, 0, 100, null, null)));
		SETTINGS.put("Volume", List.of(
				new Setting("Gain", "quieter, lower volume", "louder, higher volume", 10000, 2500, 5000, 8000, 1, 0, 40000, null, null)));
		//The X of StereoAligner shifts the left view: more = the whole image more in front, out of the screen (p4 of the
		//tutorials: "the photo comes out of the screen too much": a second StereoAligner added, nothing set)
		SETTINGS.put("StereoAligner", List.of(
				new Setting("AlignX", "the whole image further back, behind the screen (screen plane pushed back)", "the whole image further forward, nearer the viewer", 0, 50, 150, 300, 1, -3000, 3000, null, null)));
		//Placer: the size and the place of the image in the frame (a3: "smaller, in the top left corner": added, nothing set)
		SETTINGS.put("Placer", List.of(
				new Setting("PlaceS", "smaller", "bigger, larger", 0, 1500, 3000, 5000, 1, -10000, 10000, null, null),
				new Setting("PlaceX", "toward the left side of the frame, a left corner", "toward the right side of the frame, a right corner", 0, 1500, 3000, 5000, 1, -10000, 10000, null, null),
				new Setting("PlaceY", "toward the bottom of the frame, a bottom corner", "toward the top of the frame, a top corner", 0, 1500, 3000, 5000, 1, -10000, 10000, null, null)));
	}


	//Measured change of the light (relative) for a little / clear / much change asked, for the simulations
	static final double[] TARGET = {0.06, 0.15, 0.30};

	/** A part of the request and its action */
	static class Part {
		String text;
		//Its first line when the split gave several lines joined into it (joinReferring()): the pronoun of a joined line
		//points into the task itself, not at the task before (refersBefore())
		String firstText = null;
		String action;
		Map<String,Double> probs;
		//The words of the task name the creation of a project (the graph: fn:new_project, "create a project X"): its
		//save_project is another use than a later "save" of the same request (ONCE, onceKey())
		boolean createsProject = false;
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
		//The steps change a media: {its name, a text of its entry in the state afterwards} (the auto rotation of a 3D
		//model); found: done, known by the code; not found: left to the model, never a "no"
		String[] expectMediaHas = null;
		//The steps give an object of a 3D model a texture: {its model, its name in the tree, the texture}; found in the
		//model afterwards: done, known by the code; not found: left to the model, never a "no"
		String[] expectTexture = null;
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

	/**
	 * Several closed decisions read in one pass ({type, state, question, options, image} each; Brain.batch(): the start
	 * they share, the screen and the state, read once, and kept for the decisions that follow): the same prompts and
	 * probabilities as ask() one by one (measured within 0.001), about a third of the time for 8. One by one when the
	 * brain has no batch. Null: stopped
	 */
	@SuppressWarnings("unchecked")
	List<LinkedHashMap<String,Double>> askAll(List<Object[]> aQs) throws Exception {
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		for(Object[] aQ : aQs) {
			Map<String,Object> aD = new LinkedHashMap<String,Object>();
			boolean aScreen = aQ[4] == null && screen != null;
			aD.put("type", aQ[0]);
			aD.put("state", (aScreen ? SCREEN_NOTE : "")+aQ[1]);
			aD.put("question", aQ[2]);
			if(aQ[3] != null) {
				aD.put("options", aQ[3]);
			}
			if(aQ[4] != null || aScreen) {
				aD.put("image", aQ[4] != null ? aQ[4] : screen);
			}
			aItems.add(Map.of("decide", aD));
		}
		List<Object> aR;
		try {
			aR = brain.batch(aItems);
		}
		catch(UnsupportedOperationException e) {
			List<LinkedHashMap<String,Double>> aL = new ArrayList<LinkedHashMap<String,Double>>();
			for(Object[] aQ : aQs) {
				LinkedHashMap<String,Double> aP = ask((String)aQ[0], (String)aQ[1], (String)aQ[2], aQ[3], (String)aQ[4]);
				if(aP == null) {
					return null;
				}
				aL.add(aP);
			}
			return aL;
		}
		if(aR == null) {
			return null;
		}
		List<LinkedHashMap<String,Double>> aL = new ArrayList<LinkedHashMap<String,Double>>();
		for(Object aO : aR) {
			LinkedHashMap<String,Double> aP = new LinkedHashMap<String,Double>();
			if(aO instanceof Map) {
				for(Map.Entry<String,Object> aE : ((Map<String,Object>)aO).entrySet()) {
					aP.put(aE.getKey(), ((Number)aE.getValue()).doubleValue());
				}
			}
			aL.add(aP);
		}
		return aL;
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
	/** The request of the user being done */
	String lastPrompt = null;
	//The files this request imported (their names): a later task that imports one again is done by it ("Add the two
	//videos left.mp4 and right.mp4, one per eye" was split into one task per eye: the pair imported by the first)
	final java.util.Set<String> addedFiles = new java.util.HashSet<String>();
	//The medias this request put on the time lines (-> their line): a later task that names one again means that clip,
	//not a second one; the clips offered to the later tasks say it (clipsNow(), clip())
	final LinkedHashMap<String,String> placedNow = new LinkedHashMap<String,String>();
	//The lines this request made (their names once made): a later task that speaks of "the new line" means it (Bonsai,
	//n03: "add Statue on the new line", cut apart from its placement on the new bottom line V1, moved it to V3, the line
	//options not saying which one was new)
	final java.util.Set<String> newLinesNow = new java.util.HashSet<String>();
	//The effects this request added ("<clip>|<line>|<processor>" -> the settings its steps set, as madeNodes(): "setting:K+",
	//"setting:K-", "setting:K0"): a later task on the same effect of the same clip changes that effect, never adds a second
	//one, and a setting already set in the same direction is the same change said again (processorSteps())
	final Map<String,Set<String>> effectsNow = new java.util.HashMap<String,Set<String>>();
	//The parts of the request being done (a creation looks whether a later part puts it on the time lines)
	List<Part> parts = new ArrayList<Part>();
	//The processor set by the plan, to check
	List<String[]> toCheck = new ArrayList<String[]>();
	//The bench on the real application (tools/assistant_bench, RealBench): what run() did, in the lines of dryRun() (the
	//steps of the code, "executor[<groups>]: <task> (<action>)", "answer: <task>"), so that a real run is compared with
	//the plans expected; traceExtra: what was done after the first pass (a second action, the control stage). Null
	//outside the bench
	List<String> trace = null, traceExtra = null;
	boolean tracingExtra = false;
	//The sections of the documentation the last answer was written from (the bench of the help on the real application)
	List<String> lastHelpDocs = null;

	void traced(List<String> aLines) {
		List<String> aL = tracingExtra ? traceExtra : trace;
		if(aL != null) {
			aL.addAll(aLines);
		}
	}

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
	//German separable / compound prefixes: the end of a word after one of them is its head ("Aus|blendung")
	static final Pattern GERMAN_PREFIX = Pattern.compile("^(?i)(aus|ein|auf|ab|an|vor|nach|hinter|vorder|über|unter|zu|mit|weg|zurück|heraus|hinein|hoch|runter|links|rechts|innen|außen|ober|unter)");
	static final Pattern GERMAN_HEAD = Pattern.compile("(?i)(spur|spuren|ebene|ebenen|grund|bild|bilder|ton|text|linie|clip|clips|video|videos|musik|effekt|effekte|farbe|farben|schnitt|übergang|titel|datei|dateien|projekt|ordner|blende|blendung|kamera|ansicht|seite|rand|bereich)$");
	static final Pattern SUSPENDED = Pattern.compile("(?<![\\p{L}])(\\p{L}{2,})-\\s+(und|oder|bzw\\.?|sowie|e|et|y|ou|o|and|or)\\s+(\\p{L}{4,})");

	/**
	 * A suspended hyphen developed: "Ein- und Ausblendung" = "Einblendung und Ausblendung" (the first word takes the head
	 * of the second one); the graph and the split read the words whole. "Füge dem Video eine Ein- und Ausblendung von einer
	 * Sekunde hinzu" was read as a fade out only (f3 of the tutorials: "Ein-" is no word)
	 */
	//The ellipsis of the Romance languages: one noun for both kinds ("un fundido de entrada y de salida", "una dissolvenza
	//in entrata e in uscita", "un fondu d'entrée et de sortie": the fade in was lost, f3 of the tutorials in ES / IT / PT)
	static final Pattern ROMANCE_ELLIPSIS = Pattern.compile("(?iu)(?<![\\p{L}])(\\p{L}{4,})\\s+(de\\s+|d'|d’|in\\s+|di\\s+|da\\s+)"
			+"(entrada|entrée|entree|entrata|salida|sortie|uscita|saída|saida)\\s+(y|e|et)\\s+(de\\s+|d'|d’|in\\s+|di\\s+|da\\s+)?"
			+"(entrada|entrée|entree|entrata|salida|sortie|uscita|saída|saida)(?![\\p{L}])");

	static String expandSuspended(String aText) {
		if(aText == null) {
			return null;
		}
		Matcher aR = ROMANCE_ELLIPSIS.matcher(aText);
		StringBuilder aRB = new StringBuilder();
		boolean aRChanged = false;
		while(aR.find()) {
			String aOf2 = aR.group(5) != null ? aR.group(5) : aR.group(2);
			aR.appendReplacement(aRB, Matcher.quoteReplacement(aR.group(1)+" "+aR.group(2)+aR.group(3)+" "+aR.group(4)+" "+aR.group(1)+" "+aOf2+aR.group(6)));
			aRChanged = true;
		}
		aR.appendTail(aRB);
		if(aRChanged) {
			Assistant.log("PLAN", "ELLIPSIS DEVELOPED: "+aText+" -> "+aRB);
			aText = aRB.toString();
		}
		Matcher aM = SUSPENDED.matcher(aText);
		StringBuilder aSB = new StringBuilder();
		boolean aChanged = false;
		while(aM.find()) {
			String aFirst = aM.group(1), aSecond = aM.group(3);
			Matcher aP = GERMAN_PREFIX.matcher(aSecond);
			int aK = aP.find() && aP.end() < aSecond.length()-2 ? aP.end() : -1;
			if(aK < 0) {
				//Else a usual head of a compound at its end ("Video|spur"); none: left as it is
				Matcher aH = GERMAN_HEAD.matcher(aSecond);
				aK = aH.find() && aH.start() >= 2 ? aH.start() : -1;
			}
			if(aK < 0) {
				aM.appendReplacement(aSB, Matcher.quoteReplacement(aM.group()));
				continue;
			}
			String aHead = aSecond.substring(aK);
			aM.appendReplacement(aSB, Matcher.quoteReplacement(aFirst+aHead.toLowerCase()+" "+aM.group(2)+" "+aSecond));
			aChanged = true;
		}
		aM.appendTail(aSB);
		if(aChanged) {
			Assistant.log("PLAN", "SUSPENDED HYPHEN DEVELOPED: "+aText+" -> "+aSB);
		}
		return aSB.toString();
	}

	boolean run(String aPrompt) throws Exception {
		aPrompt = expandSuspended(aPrompt);
		addedMedia = null;
		lastPrompt = aPrompt;
		addedFiles.clear();
		placedNow.clear();
		newLinesNow.clear();
		effectsNow.clear();
		toCheck.clear();
		tracingExtra = false;
		lookAtScreen();
		//1. Plan
		g.status(g.tde.gui.lngs.get("Assistant.Planning"));
		List<Part> aParts = plan(aPrompt);
		if(aParts == null || g.stopRequested) {
			return true;
		}
		if(aParts.isEmpty()) {
			Assistant.log("PLAN", "nothing planned: generative rounds");
			traced(List.of("executor: "+aPrompt));
			return false;
		}
		Assistant.log("PLAN", String.join("\n", aParts.stream().map(Part::toString).toList()));
		parts = aParts;
		labels(aParts);
		tasksMsg = null;
		showTasks(aParts, null);
		List<String> aDone = new ArrayList<String>();
		Set<String> aSeen = new java.util.HashSet<String>();
		//2. Execute. A question of the executor for a task waits for the end: the other tasks go on, only those that depend
		//on the task asking (a pronoun for it, an aspect of its 3D change) wait for the answer ("Remplace par une planche en
		//bois clair. Déplace le clip au début de V2": the executor asked which texture, the move was never done; x13 of the
		//4B on 2.0.159)
		Part aPrevious = null;
		Part aAsking = null;
		Set<Part> aWaiting = new java.util.HashSet<Part>();
		for(Part aP : aParts) {
			if(g.stopRequested) {
				return true;
			}
			if(aAsking != null && ((aPrevious != null && aWaiting.contains(aPrevious) && refersBefore(aP, aPrevious)) || (aP.after != null && aWaiting.contains(aP.after)))) {
				aWaiting.add(aP);
				Assistant.log("PLAN", "WAITS FOR THE ANSWER OF THE USER: "+aP.text+" (depends on: "+aAsking.text+")");
				aPrevious = aP;
				continue;
			}
			showTasks(aParts, aP);
			execute(aP, aPrevious, aPrompt, aSeen, aDone);
			aPrevious = aP;
			if(aP.question != null && aAsking == null) {
				aAsking = aP;
				aWaiting.add(aP);
				if(aParts.indexOf(aP) < aParts.size()-1) {
					Assistant.log("PLAN", "QUESTION KEPT FOR THE END, THE OTHER TASKS GO ON: "+aP.question);
				}
			}
		}
		//3. Control
		tracingExtra = true;
		for(Part aP : aParts) {
			if(g.stopRequested) {
				return true;
			}
			if(aWaiting.contains(aP)) {
				continue;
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
				if(aP.question != null && aAsking == null) {
					aAsking = aP;
				}
			}
		}
		if(aAsking != null) {
			//The question asked once the other tasks are done: the next message of the user answers it
			if(!g.stopRequested) {
				check(aPrompt);
			}
			return askUser(aParts, aAsking);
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
		//The question and its contrary in one pass
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Does the message answer the question?", null, null}, new Object[] {"noul", aState, "Is the message a new request, not an answer to the question?", null, null}));
		Map<String,Double> aY = aYN == null ? null : aYN.get(0);
		Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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

	/**
	 * The task points at the result of the task before: the code cannot resolve it, the executor gets what was done before.
	 * Only a pronoun with no thing named before it in the task: "add a 1s fade-in overlapping the V2 clip on its fade-out"
	 * (its = the V2 clip) went to the executor, which never typed the fade (j01 of the real benches); "lower its volume",
	 * "put it in the timeline" still point at the task before
	 */
	static boolean refersBefore(Part aP,Part aPrevious) {
		if(aPrevious == null || aP.after != null) {
			return false;
		}
		String aT = aP.firstText != null ? aP.firstText : aP.text;
		Matcher aM = REFERS.matcher(aT);
		while(aM.find()) {
			if(!THING_NAMED.matcher(aT.substring(0, aM.start())).find()) {
				return true;
			}
		}
		return false;
	}
	//A thing of the project named in a task (the split writes English): what a pronoun after it may point at
	static final Pattern THING_NAMED = Pattern.compile("\\b(clips?|videos?|images?|photos?|pictures?|sounds?|music|songs?|voices?|logos?|titles?"
			+"|texts?|objects?|models?|projects?|files?|medias?|lines?|tracks?|[VA]\\d+)\\b", Pattern.CASE_INSENSITIVE);

	/** One task done, its state set (execute() of the orchestrator) */
	void execute(Part aP,Part aPrevious,String aPrompt,Set<String> aSeen,List<String> aDone) throws Exception {
		//The screen after the tasks before
		lookAtScreen();
		if("question".equals(aP.action)) {
			traced(List.of("answer: "+aP.text));
			answer(aP, aPrompt);
			aP.status = DONE;
			return;
		}
		//Done by the tasks before: a split that cut one change into several tasks ("Crea una sfera d'oro su una colonna di
		//marmo": the first task built both, the third added a Placer, refused on a 3D model; "Put Forest.mp4 on a new line
		//above everything": the second task, the clip already there, moved it under the others)
		if(aP.after == null) {
			String aBefore = resultsBefore(aP);
			boolean aOperation = aBefore.isEmpty() || stepsOfActionBefore(aP, aBefore);
			if(!aOperation) {
				Assistant.log("PLAN", "NOT DONE BEFORE: no step of "+aP.action+" in the tasks before ("+aP.text+")");
			}
			if(aOperation && !aBefore.isEmpty() && doneBefore(aP.text, aBefore)) {
				Assistant.log("TASK ALREADY DONE BY THE TASKS BEFORE", aP.text);
				aP.status = DONE;
				return;
			}
		}
		//"it" = the media the task before imported: known by the code (addedMedia), its placement planned by the code
		//("Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline" split into "add the video ..." / "put it in the
		//timeline": the second went to the executor)
		boolean aItImported = "add_to_timeline".equals(aP.action) && addedMedia != null && aPrevious != null && aPrevious.expectMedia
				&& (aPrevious.status == DONE || aPrevious.status == UNVERIFIED);
		if(aItImported && refersBefore(aP, aPrevious)) {
			Assistant.log("PLAN", "THE PRONOUN IS THE MEDIA THE TASK BEFORE IMPORTED: "+aP.text+" -> "+addedMedia);
		}
		if(!aItImported && refersBefore(aP, aPrevious)) {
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
			aP.expectMediaHas = null;
			aP.expectTexture = null;
			LinkedHashMap<String,String> aPoss = possible(aP.text, aPrompt, true);
			aPoss.remove(aFirst);
			//Never an action that removes work unless the words of the task name it: "make the beach bluer" after "make the
			//beach colder" (the same setting) was decided again as an undo (0.93), which removed the effect of the task before
			Set<String> aNamed = graphActions(aP.text);
			for(String aA : UNDOING) {
				if(!aNamed.contains(aA)) {
					aPoss.remove(aA);
				}
			}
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
		//The changes planned checked against the task before they are made: a plan judged sure to be wrong is planned again
		//with another action, at most PRECHECK_TRIES times, then the executor
		if(PRECHECK) {
			aSteps = prechecked(aP, aSteps, aPrompt, aSeen);
			if(aSteps == null) {
				aP.status = byExecutor(aP, aPrompt, null) ? DONE : NOT_DONE;
				return;
			}
		}
		//The task done by its steps and verified; a change that is not the task undone, the second action tried once
		traced(stepLines(aSteps));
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
					boolean aWas = tracingExtra;
					tracingExtra = true;
					traced(stepLines(aSteps2));
					tracingExtra = aWas;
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
				//The question and its contrary in one pass
				List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aS, "Does the task also need tools of another group?", null, null}, new Object[] {"noul", aS, "Are the tools already chosen enough for the task?", null, null}));
				Map<String,Double> aY = aYN == null ? null : aYN.get(0);
				Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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
		traced(List.of("executor["+String.join(",", aP.groups)+"]: "+aP.text+" ("+aP.action+")"));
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
		List<String> aDocs = helpDocs(aP.text, aPrompt);
		lastHelpDocs = aDocs;
		g.status(g.thinking());
		//In the language of the question (a question in French got its answer in English, the language of the interface)
		String aLang = g.language();
		String aCode = AssistantGraph.languageOf(aPrompt);
		for(String[] aL : AssistantGUI.LANGUAGE_NAMES) {
			if(aL[0].equalsIgnoreCase(aCode)) {
				aLang = aL[1];
			}
		}
		String aAns = answerText(aPrompt, aDocs, aLang);
		if(aAns != null && !aAns.isBlank()) {
			g.say(AssistantOverlay.ASSISTANT, aAns.trim());
			g.history.add(new String[] {"assistant", "ANSWER "+aAns.trim()});
		}
		aP.answered = true;
	}

	/** Steps as lines: "do key=value...", the objects of a 3D model as "object ..." lines (dryRun(), the trace of run()) */
	@SuppressWarnings("unchecked")
	static List<String> stepLines(List<Map<String,Object>> aSteps) {
		List<String> aL = new ArrayList<String>();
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
		return aL;
	}

	/**
	 * The bench (tools/assistant_bench): the plan of a request without doing it, as run() would make it on a project
	 * that does not change: one line per step ("do key=value...", the objects of a 3D model as "object ..." lines),
	 * "executor[<groups of tools>]: <task> (<action>)" for a task given to the executor, "answer: <task>" for a question
	 */
	@SuppressWarnings("unchecked")
	List<String> dryRun(String aPrompt) throws Exception {
		aPrompt = expandSuspended(aPrompt);
		addedMedia = null;
		lastPrompt = aPrompt;
		addedFiles.clear();
		placedNow.clear();
		newLinesNow.clear();
		effectsNow.clear();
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
			aL.addAll(stepLines(aSteps));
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
	/**
	 * The steps of the code reached what they planned, read from their results: every slider of a set_value at its value
	 * (within 1.5 % of the range of its setting: a drag lands to a pixel of the bar), every turn of an edit_3d_clip made
	 * ("turned N degrees around the X axis"). The model judged such changes from the screenshot and doubted ("the result
	 * is not confirmed" for a contrast set to 618 for 600, a screen plane moved, a flip made: i2, p4, a1 of the tutorials)
	 */
	boolean reachedByCode(Part aPart) {
		int aChecked = 0;
		for(Map.Entry<Map<String,Object>,String> aE : aPart.stepsDone.entrySet()) {
			Map<String,Object> aS = aE.getKey();
			String aR = aE.getValue() == null ? "" : aE.getValue();
			if("set_value".equals(aS.get("do")) && aS.get("value") != null && aS.get("key") != null) {
				Matcher aM = Pattern.compile("dragged the slider \\S+ to (-?[0-9.]+)").matcher(aR);
				if(!aM.find()) {
					return false;
				}
				double aRange = 0;
				for(List<Setting> aL : SETTINGS.values()) {
					for(Setting aX : aL) {
						if(aX.key.equals(aS.get("key"))) {
							aRange = aX.max-aX.min;
						}
					}
				}
				if(aRange <= 0 && aS.get("key").toString().startsWith("Crop")) {
					//The sliders of Cropper (0..10000)
					aRange = 10000;
				}
				if(aRange <= 0 || Math.abs(Double.parseDouble(aM.group(1))-Double.parseDouble(aS.get("value").toString())) > 0.015*aRange) {
					return false;
				}
				aChecked++;
			}
			else if("animate_shapes".equals(aS.get("do"))) {
				//The key of the shapes read back by the driver at that time
				if(!aR.contains("KEY SET")) {
					return false;
				}
				aChecked++;
			}
			else if("edit_3d_clip".equals(aS.get("do")) && aS.get("rotate") != null) {
				if(!aR.contains("turned "+aS.get("rotate")+" degrees around the "+String.valueOf(aS.get("axis")).toUpperCase()+" axis")) {
					return false;
				}
				aChecked++;
			}
		}
		if(aChecked > 0) {
			Assistant.log("PLAN", "REACHED, SEEN BY THE CODE IN THE RESULTS OF THE STEPS: "+aPart.text);
		}
		return aChecked > 0;
	}

	double verify(Part aPart,String aAction,String aTask,String aPrompt,String aBefore,String aAfter) throws Exception {
		if(aPart != null) {
			aPart.byCode = true;
		}
		if(aPart != null && aPart.expectMedia) {
			//An import, a 3D model built: one media more in the library (known by the code); also put on the time lines by
			//the same task (alsoOnLines()): its clip checked below
			if(mediaCount(aAfter) <= mediaCount(aBefore)) {
				return 0;
			}
			if(aPart.expectClip == null) {
				return 1;
			}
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
		if(aPart != null && aPart.expectMediaHas != null) {
			int aI = aAfter.indexOf("Medias:"), aJ = aAfter.indexOf("\nClips:");
			for(String aE : (aI < 0 ? "" : aAfter.substring(aI+7, aJ > aI ? aJ : aAfter.length())).split(";")) {
				if(aE.trim().startsWith(aPart.expectMediaHas[0]+" (") && aE.contains(aPart.expectMediaHas[1])) {
					return 1;
				}
			}
		}
		if(aPart != null && aPart.expectTexture != null) {
			List<String[]> aObjs = world.modelObjects(aPart.expectTexture[0]);
			for(String[] aO : aObjs == null ? List.<String[]>of() : aObjs) {
				if(aO[0].equals(aPart.expectTexture[1]) && aO[2].equalsIgnoreCase(aPart.expectTexture[2])) {
					return 1;
				}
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
		if(aPart != null && reachedByCode(aPart)) {
			return 1;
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
		//The question and its contrary in one pass
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Do these changes do the task?", null, null}, new Object[] {"noul", aState, "Are these changes something else than the task (another thing changed, or the wrong one)?", null, null}));
		Map<String,Double> aY = aYN == null ? null : aYN.get(0);
		Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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
	//The changes planned for a task judged before they are made (-Dtde.assistantPrecheck=on): a plan the model is sure does
	//not do the task (below PRECHECK_P) is planned again with another action, the rejected ones left out
	static final boolean PRECHECK = "on".equals(System.getProperty("tde.assistantPrecheck", "off"));
	static final double PRECHECK_P = Double.parseDouble(System.getProperty("tde.assistantPrecheckP", "0.2"));
	static final int PRECHECK_TRIES = 2;

	/** The steps of the task once judged right (the same, or those of another action), null: none (the executor) */
	List<Map<String,Object>> prechecked(Part aP,List<Map<String,Object>> aSteps,String aPrompt,Set<String> aSeen) throws Exception {
		Set<String> aRejected = new LinkedHashSet<String>();
		for(int aTry = 0;aSteps != null;aTry++) {
			double aOk = plannedOk(aP.text, aPrompt, aSteps);
			Assistant.log("PRECHECK", String.format(java.util.Locale.ROOT, "%s (%s): %.3f%s", aP.text, aP.action, aOk,
					aOk >= PRECHECK_P ? " kept" : " REJECTED")+"\n"+String.join("\n", stepLines(aSteps)));
			if(aOk >= PRECHECK_P) {
				return aSteps;
			}
			aRejected.add(aP.action);
			if(aTry+1 >= PRECHECK_TRIES) {
				return null;
			}
			LinkedHashMap<String,String> aPoss = possible(aP.text, aPrompt, taskCount > 1);
			for(String aR : aRejected) {
				aPoss.remove(aR);
			}
			Set<String> aNamed = graphActions(aP.text);
			for(String aA : UNDOING) {
				if(!aNamed.contains(aA)) {
					aPoss.remove(aA);
				}
			}
			if(aPoss.isEmpty()) {
				return null;
			}
			clearExpected(aP);
			String aCtx = shortState()+"\nRequest of the user: "+aPrompt+"\nTask: "+aP.text+knowledge(aP.text, aPrompt)+"\nNot this way (its changes do not do the task): "
					+String.join(", ", aRejected);
			aP.probs = decideBoth(aCtx, ACTION_QUESTION, aPoss);
			aP.action = top(aP.probs);
			if(aP.probs.getOrDefault(aP.action, 0.0) < MIN_ACTION_P || GENERATIVE.contains(aP.action)) {
				Assistant.log("PRECHECK", "planned again: "+aP.action+" (not resolved: the executor)");
				return null;
			}
			aSteps = steps(aP, aPrompt);
			Assistant.log("PRECHECK", "planned again: "+aP.action+(aSteps == null ? " (not resolved: the executor)" : ""));
			if(aSteps != null && aSteps.isEmpty()) {
				return null;
			}
		}
		return null;
	}

	/** What the code expected of the steps of a part, cleared before it is planned again */
	static void clearExpected(Part aP) {
		aP.expectClip = null;
		aP.expectHas.clear();
		aP.expectGone = false;
		aP.expectMedia = false;
		aP.expectProject = null;
		aP.expectMediaHas = null;
		aP.expectTexture = null;
	}

	/**
	 * How sure the model is that the planned steps do the task (a yes and its contrary, between the project of now and the
	 * changes planned, each step said with what its control does)
	 */
	double plannedOk(String aTask,String aPrompt,List<Map<String,Object>> aSteps) throws Exception {
		StringBuilder aSB = new StringBuilder();
		for(String aL : stepLines(aSteps)) {
			aSB.append("- ").append(aL);
			java.util.regex.Matcher aK = java.util.regex.Pattern.compile("\\bkey=(\\w+)").matcher(aL);
			if(aK.find() && !GRAPH.equals("off")) {
				String aMeans = AssistantGraph.get().controlMeaning(aK.group(1));
				if(aMeans != null) {
					aSB.append(" (").append(aMeans).append(")");
				}
			}
			aSB.append("\n");
		}
		String aState = shortState()+"\n"+(taskCount > 1 ? "Request of the user: "+aPrompt+"\n" : "")+"Task: "+aTask
				+"\nChanges planned for the task:\n"+aSB;
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Do the planned changes do this task as asked?", null, null},
				new Object[] {"noul", aState, "Do the planned changes miss something of this task, or change something the task does not ask?", null, null}));
		if(aYN == null) {
			throw new Assistant.StoppedException();
		}
		return (aYN.get(0).getOrDefault("1", 0.0)+1-aYN.get(1).getOrDefault("1", 0.0))/2;
	}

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
		//The same steps and the same things that act for the graph (the same setting in the same direction, the same effect,
		//the same control): the same thing said with other words ("colder" then "bluer": both less ColorTemperature_kelvin;
		//the choice below said "more" at 0.99, and the task was decided again as an undo)
		Set<String> aActs = actingNodes(aP.text), aActsBefore = actingNodes(aBefore.text);
		if(!aActs.isEmpty() && aActs.equals(aActsBefore)) {
			Assistant.log("PLAN", "SAME THINGS FOR THE GRAPH: "+aActs);
			return true;
		}
		//A task that only gives values the task before already used (its steps the same): nothing that acts beyond what the
		//task before names, and each of its numbers in the results of the steps of the task before. "Lass das Logo ständig
		//drehen, eine Umdrehung in 5 Sekunden" was split into "rotate the logo continuously" (auto rotation 72 degrees per
		//second, "a turn in 5.0 s") and "one full rotation every 5 seconds", which names nothing that acts: "more" 0.9998
		//below, decided again as a Speed effect on the 3D model, refused by the application (d04 of the 4B on 2.0.157)
		//(the things of the action of the task only: Bonsai wrote "set the rotation duration to 5 seconds per turn", whose
		//"duration" is the duration of a clip for the graph, while its action was edit_3d)
		Set<String> aOwn = new java.util.TreeSet<String>();
		try {
			AssistantGraph aG = AssistantGraph.get();
			for(String aId : aActs) {
				AssistantGraph.Node aN = aG.nodes.get(aId);
				if(aN == null || aP.action == null || aP.action.equals(aG.actionOf(aN))) {
					aOwn.add(aId);
				}
			}
		}
		catch(Throwable t) {
			aOwn = aActs;
		}
		//What it names that acts was made by the steps of the task before (the same effect, the same setting in the same
		//direction), whatever that task said: "Mach das Strandvideo heller und füge eine Einblendung hinzu" was split by the
		//4B into "open the beach video" (its steps: BrightnessContrast, Brightness 2000 on Beach.mp4) and "make the video
		//brighter", whose steps were the same: "more" below, decided again as add_to_timeline, the video put a second
		//time on the time lines (x03 of the 4B 4 bits on 2.0.159)
		//(the words of the task without the setting decided appended, " [more, clear]": "clear" is the amount of a change)
		Set<String> aMade = madeNodes(aBefore);
		Set<String> aOwnBare = new java.util.TreeSet<String>();
		try {
			AssistantGraph aG = AssistantGraph.get();
			for(String aId : actingNodes(aP.text.replaceAll("\\s*\\[[^\\]]*\\]\\s*$", ""))) {
				AssistantGraph.Node aN = aG.nodes.get(aId);
				if(aN != null && (aP.action == null || aP.action.equals(aG.actionOf(aN)))) {
					aOwnBare.add(aId);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		if(!aOwnBare.isEmpty() && aMade.containsAll(aOwnBare)) {
			Assistant.log("PLAN", "MADE BY THE STEPS OF THE TASK BEFORE: "+aP.text+" "+aOwnBare);
			return true;
		}
		if(aActsBefore.containsAll(aOwn) && valuesUsedBefore(aP.text, aBefore.results.toString())) {
			Assistant.log("PLAN", "ONLY VALUES THE TASK BEFORE USED: "+aP.text+" (results before: "+aBefore.results.toString().trim()+")");
			return true;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		aOpts.put("same", "the same thing as the task before, said again: nothing more to do");
		aOpts.put("more", "something the task before did not do: another place, a start time, an overlap, a fade, another clip...");
		String aB = best("Request of the user: "+aPrompt+"\nTask before: "+aBefore.text+"\nThis task: "+aP.text,
				"What does this task ask, compared with the task before?", aOpts);
		return "same".equals(aB);
	}

	/**
	 * The nodes of the graph the steps of aP made: the effects added (proc:X) and the settings set, with their direction
	 * (setting:K+ / K-, and K0 at a limit: muted, black and white)
	 */
	static Set<String> madeNodes(Part aP) {
		Set<String> aS = new java.util.TreeSet<String>();
		for(Map<String,Object> aSt : aP.stepsDone.keySet()) {
			String aDo = String.valueOf(aSt.get("do"));
			if(aDo.equals("add_processor") && aSt.get("name") != null) {
				aS.add("proc:"+aSt.get("name"));
			}
			else if(aDo.equals("set_value") && aSt.get("key") != null) {
				String aK = String.valueOf(aSt.get("key"));
				for(List<Setting> aL : SETTINGS.values()) {
					for(Setting aSe : aL) {
						if(!aSe.key.equals(aK)) {
							continue;
						}
						try {
							double aV = Double.parseDouble(String.valueOf(aSt.get("value")).trim());
							double aD = (aV-aSe.neutral)*aSe.sign;
							if(aD > 0) {
								aS.add("setting:"+aK+"+");
							}
							else if(aD < 0) {
								aS.add("setting:"+aK+"-");
							}
							if(aV <= aSe.min || aV >= aSe.max) {
								aS.add("setting:"+aK+"0");
							}
						}
						catch(Throwable t) {
						}
					}
				}
			}
		}
		return aS;
	}

	/** aTask has numbers (written in digits), each of them among the numbers of aResults ("5" in "a turn in 5.0 s") */
	static boolean valuesUsedBefore(String aTask,String aResults) {
		Set<Double> aUsed = new java.util.HashSet<Double>();
		//Numbers as words, as in the task (not the 1 of "V1", the 3 of "Logo3D")
		Matcher aM = NUMBER.matcher(aResults);
		while(aM.find()) {
			if(aM.group(1) == null) {
				aUsed.add(Double.parseDouble(aM.group().replace(',', '.')));
			}
		}
		int aN = 0;
		aM = NUMBER.matcher(aTask);
		while(aM.find()) {
			//A time in minutes and seconds: not compared
			if(aM.group(1) != null) {
				return false;
			}
			if(!aUsed.contains(Double.parseDouble(aM.group().replace(',', '.')))) {
				return false;
			}
			aN++;
		}
		return aN > 0;
	}

	//The actions that remove work: decided again for a task only when its words name them
	static final Set<String> UNDOING = Set.of("undo", "delete_clip");

	/** The nodes of the graph that act (a setting and its direction, an effect, a control...) named by the words of aText */
	Set<String> actingNodes(String aText) {
		Set<String> aS = new java.util.TreeSet<String>();
		if(GRAPH.equals("off")) {
			return aS;
		}
		try {
			AssistantGraph aG = AssistantGraph.get();
			for(AssistantGraph.Mention aM : aG.qualify(aText, null, world).mentions) {
				if(aG.acts(aM.label.node)) {
					aS.add(aM.label.node.id);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return aS;
	}

	/** The words of aText (a task, in English) name the node aId of the graph */
	boolean namesNode(String aText,String aId) {
		if(GRAPH.equals("off")) {
			return false;
		}
		try {
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
				if(aM.label.node.id.equals(aId)) {
					return true;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return false;
	}

	/** The actions the words of aText point to for the graph (empty: none, or the graph off) */
	Set<String> graphActions(String aText) {
		if(GRAPH.equals("off")) {
			return Set.of();
		}
		try {
			return new java.util.HashSet<String>(AssistantGraph.get().qualify(aText, null, world).actions.keySet());
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return Set.of();
		}
	}

	/**
	 * The actions the words of the user point to, read as a request (the labels of its languages): read as a task, a text
	 * whose languages include English ("Taglia la musica a 6 secondi": EN, FR, ES, IT, PT) is read with the English
	 * labels only, and "Taglia" was no cut
	 */
	Set<String> userActions(String aPrompt) {
		if(GRAPH.equals("off")) {
			return Set.of();
		}
		try {
			return new java.util.HashSet<String>(AssistantGraph.get().qualify(null, aPrompt, world).actions.keySet());
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return Set.of();
		}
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
	/** aText names a media of the project other than aName (its name, or the words of its file name without extension) */
	boolean namesOtherMedia(String aText,String aName) {
		String aLow = " "+aText.toLowerCase()+" ";
		try {
			for(Ent aMe : world.medias()) {
				if(aMe.name == null || aMe.name.equalsIgnoreCase(aName)) {
					continue;
				}
				String aN = aMe.name.toLowerCase(), aBase = aN.replaceAll("\\.[a-z0-9]{2,5}$", "");
				if(aLow.contains(aN) || (aBase.length() >= 3 && aLow.matches("(?s).*[^\\p{L}\\p{N}]"+java.util.regex.Pattern.quote(aBase)+"[^\\p{L}\\p{N}].*"))) {
					return true;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return false;
	}

	/** The medias of the project aText names (by the graph: their names, the words of their names) */
	Set<String> mediasNamedIn(String aText) {
		Set<String> aS = new java.util.HashSet<String>();
		try {
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
				if(aM.label.node.type.equals("media")) {
					aS.add(aM.label.node.name);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return aS;
	}

	/** A file named in aText that is not a media of the project (a file to import) */
	/**
	 * A task that names a file of the disk not in the media list can only be done by importing it (add_media, which also puts
	 * it on the time lines when the words ask it, alsoOnLines()): putting it on the time lines (add_to_timeline) works only
	 * on a media of the list. The model answered by the place of the option: add_media 0.997 in one order, add_to_timeline
	 * 1.0 in the other (p6 / k2 of the tutorials: the gnome put again on the time lines instead of the MPO / the photo)
	 */
	void importNamedFile(Part aP,String aTask) {
		Double aOn = aP.probs.get("add_to_timeline");
		if(aOn == null || aOn <= 0 || !aP.probs.containsKey("add_media") || !newFileNamed(aTask)) {
			return;
		}
		aP.probs.put("add_media", aP.probs.get("add_media")+aOn);
		aP.probs.put("add_to_timeline", 0.0);
		Assistant.log("PLAN", "A FILE OF THE DISK NAMED, NOT IN THE MEDIA LIST: IMPORTED (add_to_timeline "+String.format(java.util.Locale.ROOT, "%.3f", aOn)
				+" given to add_media): "+aTask);
	}

	boolean newFileNamed(String aText) {
		if(!fileNamed(aText)) {
			return false;
		}
		Matcher aM = FILE_NAMED.matcher(aText);
		while(aM.find()) {
			String aT = aM.group().replaceAll("[.,;:!?)\\]\"']+$", "");
			String aName = new java.io.File(aT).getName();
			boolean aKnown = false;
			try {
				for(Ent aMe : world.medias()) {
					aKnown |= aMe.name != null && (aMe.name.equalsIgnoreCase(aName) || aMe.name.toLowerCase().contains(aName.toLowerCase()));
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			if(!aKnown) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A line that points back by a pronoun at the thing of the line before, both a change of a 3D object: ONE change said
	 * in two lines, joined (its aspects are then found together: the turn, coming forward...). "Animer le logo 3D en
	 * faisant une rotation 360° sur la durée du clip" -> "Animate the 3D logo Logo3D" / "rotate it 360° over the duration
	 * of the clip": the first line went to the executor (d02 of the 4B on 2.0.173). Not for effects: two settings said
	 * apart are two changes ("make the beach warmer" / "make it brighter")
	 */
	void join3D(List<String> aTexts,Map<String,String> aFirsts) {
		if(GRAPH.equals("off")) {
			return;
		}
		for(int i = 1;i < aTexts.size();) {
			String aA = aTexts.get(i-1), aB = aTexts.get(i);
			boolean aRefers = false;
			Matcher aM = REFERS.matcher(aB);
			while(aM.find()) {
				if(!THING_NAMED.matcher(aB.substring(0, aM.start())).find()) {
					aRefers = true;
					break;
				}
			}
			if(!aRefers || !actionsSaid(aA).contains("edit_3d") || !actionsSaid(aB).contains("edit_3d")) {
				i++;
				continue;
			}
			String aJ = aA+", "+aB;
			Assistant.log("PLAN", "ONE CHANGE OF A 3D OBJECT SAID IN TWO LINES, JOINED: "+aA+" + "+aB);
			aFirsts.put(aJ, aFirsts.getOrDefault(aA, aA));
			aFirsts.remove(aA);
			aTexts.set(i-1, aJ);
			aTexts.remove(i);
		}
	}

	/** The actions the words of aText lead to (the graph: its things that act, and its units, kinds... "rotate it 360 degrees") */
	Set<String> actionsSaid(String aText) {
		try {
			return AssistantGraph.get().qualify(aText, null, world).actions.keySet();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return Set.of();
	}

	/** The actions the things that act of aText lead to (the graph) */
	Set<String> actionsOf(String aText) {
		Set<String> aS = new java.util.HashSet<String>();
		try {
			AssistantGraph aG = AssistantGraph.get();
			for(String aId : actingNodes(aText)) {
				AssistantGraph.Node aN = aG.nodes.get(aId);
				String aA = aN == null ? null : aG.actionOf(aN);
				if(aA != null) {
					aS.add(aA);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return aS;
	}

	/**
	 * A line that changes two settings (of one effect or of two) cut into one line per setting: a task gets one effect and
	 * one setting. "Make the beach warmer and a bit brighter" left on one line by the 2B: the warmth done, "brighter" lost
	 * (x10 of the real benches of 2.0.173). Cut at the "and" / comma between them; the second line gets the words before
	 * the first setting ("make the beach ") unless it starts with a verb of its own. The same setting said twice ("colder,
	 * bluer") stays one change
	 */
	void splitSettings(List<String> aTexts) {
		if(GRAPH.equals("off")) {
			return;
		}
		try {
			AssistantGraph aG = AssistantGraph.get();
			for(int i = 0;i < aTexts.size();i++) {
				String aT = aTexts.get(i);
				if(aT.toLowerCase().startsWith("explain")) {
					continue;
				}
				List<AssistantGraph.Tok> aToks = AssistantGraph.tokens(aT);
				List<AssistantGraph.Mention> aSets = new ArrayList<AssistantGraph.Mention>();
				for(AssistantGraph.Mention aM : aG.qualify(aT, null, world).mentions) {
					if(aM.label.node.id.startsWith("setting:")) {
						aSets.add(aM);
					}
				}
				aSets.sort((x, y) -> Integer.compare(x.at[0], y.at[0]));
				for(int k = 1;k < aSets.size();k++) {
					String aK1 = settingKey(aSets.get(k-1).label.node.id), aK2 = settingKey(aSets.get(k).label.node.id);
					if(aK1.equals(aK2)) {
						continue;
					}
					int aFrom = aSets.get(k-1).end, aTo = aToks.get(aSets.get(k).at[0]).from();
					if(aFrom >= aTo) {
						continue;
					}
					Matcher aC = SETTINGS_JOINT.matcher(aT.substring(aFrom, aTo));
					if(!aC.find()) {
						continue;
					}
					String aFirst = aT.substring(0, aFrom+aC.start()).trim();
					String aRest = aT.substring(aFrom+aC.end()).trim();
					String aSecond = aRest;
					if(!VERB_START.matcher(aRest).find()) {
						String aPrefix = aT.substring(0, aToks.get(aSets.get(0).at[0]).from()).replaceAll("(?i)\\b(a bit|a little|slightly|much|a lot|very|really|somewhat|far)\\s*$", "");
						aSecond = (aPrefix.trim()+" "+aRest).trim();
					}
					if(aFirst.isEmpty() || aSecond.isEmpty() || aTexts.size() >= 6) {
						break;
					}
					Assistant.log("PLAN", "TWO SETTINGS IN ONE LINE, CUT: "+aT+" -> "+aFirst+" / "+aSecond);
					aTexts.set(i, aFirst);
					aTexts.add(i+1, aSecond);
					break;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	//The words between two settings of a line where it is cut
	static final Pattern SETTINGS_JOINT = Pattern.compile("(?i)\\s*(?:,\\s*and\\b|,\\s*then\\b|\\band then\\b|\\band\\b|\\bas well as\\b|\\bplus\\b|,|;)\\s*");
	//A line starting with a verb of its own (English: the split writes English)
	static final Pattern VERB_START = Pattern.compile("(?i)^(?:make|set|increase|decrease|raise|lower|reduce|boost|add|apply|turn|give|adjust|change"
			+"|put|remove|mute|cut|move|rotate|speed|slow|fade|warm|cool|brighten|darken|sharpen|blur|desaturate|saturate)\\b");

	/** The setting of a node "setting:<key>+" / "-" / "0" */
	static String settingKey(String aId) {
		return aId.substring("setting:".length()).replaceAll("[+\\-0]$", "");
	}

	/**
	 * A color the split wrote in a task when the request says no color at all is not asked: copied from an example of
	 * the split ("Crée un titre 3D Bonjour en rouge" -> "create a red 3D title Bonjour"): "Crée un titre 3D Vacances et
	 * mets-le dans la timeline" became "create a red 3D title Vacances", the title made red (d08 of the 2B on 2.0.173).
	 * Its words taken out of the task. The colors of the request are read from its words (the names of the palette in
	 * the 6 languages and other color words, inflected: "rotem", "gelben", "rossa"), not from the graph, which missed
	 * "verde" read as French, "rotem", "morado" (measured on the 2216 splits of the real benches of 2.0.173)
	 */
	void dropInventedColors(List<String> aTexts,String aPrompt) {
		if(GRAPH.equals("off") || requestHasColor(aPrompt)) {
			return;
		}
		//The colors of the task by their English names (the task is in English): its words, not the mentions of the graph,
		//where "red 3D title" is one mention of the creation of a 3D model
		List<String> aNames = new ArrayList<String>();
		for(String[] aC : AppColorDialog.PALETTE) {
			aNames.add(aC[0].toLowerCase(java.util.Locale.ROOT));
		}
		aNames.addAll(List.of("grey", "silver", "golden", "lilac", "mauve", "maroon", "fuchsia", "khaki"));
		aNames.sort((x, y) -> y.length()-x.length());
		Pattern aColor = Pattern.compile("(?i)\\b(?:"+String.join("|", aNames.stream().map(Pattern::quote).toList())+")(?:\\s+colou?r(?:ed)?)?\\b");
		for(int i = 0;i < aTexts.size();i++) {
			String aT = aTexts.get(i);
			String aNew = aColor.matcher(aT).replaceAll("");
			//Only in a task that makes something (the examples of the split that are copied): a color said of a change of
			//the image ("warmer, more orange") is the change itself
			if(aNew.equals(aT) || java.util.Collections.disjoint(actionsOf(aT), CREATING)) {
				continue;
			}
			aNew = aNew.replaceAll("(?i)\\s+\\b(?:in|with|colou?red)\\s*(?=$|[,.;])", "").replaceAll("\\s{2,}", " ").replaceAll("\\s+,", ",").trim();
			if(!aNew.isEmpty()) {
				Assistant.log("PLAN", "COLOR NOT IN THE REQUEST, DROPPED FROM THE TASK: "+aT+" -> "+aNew);
				aTexts.set(i, aNew);
			}
		}
	}

	/** The request names a color: a word of a name of the palette in one of the 6 languages, or another color word, inflected */
	static boolean requestHasColor(String aPrompt) {
		Set<String> aColors = colorWords();
		String aLow = java.text.Normalizer.normalize(aPrompt.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFC);
		for(String aW : aLow.split("[^\\p{L}]+")) {
			if(aW.length() < 2) {
				continue;
			}
			for(String aC : aColors) {
				if(aW.equals(aC)) {
					return true;
				}
				//Inflected: the color (without its last vowel from 4 letters: rosso -> ross-a) followed by at most 3 letters
				String aStem = aC.length() >= 4 && "aeiou".indexOf(aC.charAt(aC.length()-1)) >= 0 ? aC.substring(0, aC.length()-1) : aC;
				if(aStem.length() >= 3 && aW.startsWith(aStem) && aW.length()-aStem.length() <= 3) {
					return true;
				}
			}
		}
		return false;
	}

	static Set<String> COLOR_WORDS = null;
	//The actions that make a thing a color may be invented for
	static final Set<String> CREATING = Set.of("build_3d_model", "add_background", "add_color_clip");

	/** The words of the colors: the names of the palette in the 6 languages (their words) and other color words */
	static synchronized Set<String> colorWords() {
		if(COLOR_WORDS == null) {
			Set<String> aS = new java.util.HashSet<String>(List.of("grey", "silver", "golden", "lilac", "mauve", "maroon", "fuchsia", "khaki",
					"doré", "argent", "argenté", "lilas", "brun", "bordeaux", "kaki", "silber", "golden", "lila", "morado", "rosado", "dorado",
					"plateado", "celeste", "dorato", "argento", "argentato", "lilla", "fucsia", "roxo", "dourado", "prateado", "lilás", "marrom", "cinza",
					"schwarzweiß", "schwarzweiss", "grayscale", "greyscale", "monochrome", "monochrom", "sépia", "sepia"));
			for(String[] aL : com.cubaix.TDenlive.res.Lngs.LANGUAGES) {
				for(String[] aC : AppColorDialog.PALETTE) {
					String aN = com.cubaix.TDenlive.res.Lngs.text(aL[0], "Dialog.Color_"+aC[0].replace(" ", ""));
					if(aN == null) {
						continue;
					}
					for(String aW : aN.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}]+")) {
						//"foncé", "clair", "dark"... alone are not colors
						if(aW.length() >= 2 && !SHADE_WORDS.contains(aW)) {
							aS.add(aW);
						}
					}
				}
			}
			COLOR_WORDS = aS;
		}
		return COLOR_WORDS;
	}
	static final Set<String> SHADE_WORDS = Set.of("dark", "light", "sky", "foncé", "clair", "citron", "canard", "marine", "ciel", "dunkel", "hell",
			"oscuro", "claro", "azulado", "cielo", "scuro", "chiaro", "acqua", "marino", "escuro", "celeste", "petróleo", "marinho");

	/**
	 * A line (V1, A2...) the split wrote in a task that the request never names is not asked: taken from an example of
	 * the split ("Fais commencer le logo à 0 seconde" -> "Move the logo to the line V1 at 0 s", the example "move the 3D
	 * clip to the line V1 at 0 s" copied: the logo moved from V3 to V1); the words of that place are taken out of the task
	 */
	static void dropInventedLines(List<String> aTexts,String aPrompt) {
		for(int i = 0;i < aTexts.size();i++) {
			String aT = aTexts.get(i);
			java.util.regex.Matcher aM = java.util.regex.Pattern.compile("\\b([VvAa]\\d{1,2})\\b").matcher(aT);
			Set<String> aLines = new LinkedHashSet<String>();
			while(aM.find()) {
				aLines.add(aM.group(1).toUpperCase(java.util.Locale.ROOT));
			}
			String aNew = aT;
			for(String aL : aLines) {
				if(java.util.regex.Pattern.compile("(?i)\\b"+aL+"\\b").matcher(aPrompt).find()) {
					continue;
				}
				aNew = aNew.replaceAll("(?i)\\s*\\b(?:to|on|onto|in|into|at)\\s+(?:the\\s+)?(?:(?:video|audio)\\s+)?(?:line|track|layer)?\\s*"+aL+"\\b", "")
						.replaceAll("(?i)\\s*\\b(?:the\\s+)?(?:line|track|layer)\\s+"+aL+"\\b", "").replaceAll("\\s{2,}", " ").trim();
			}
			if(!aNew.equals(aT) && !aNew.isEmpty()) {
				Assistant.log("PLAN", "LINE NOT IN THE REQUEST, DROPPED FROM THE TASK: "+aT+" -> "+aNew);
				aTexts.set(i, aNew);
			}
		}
	}

	/**
	 * The request split into its tasks by the model (aMeanings: the meanings of its words given with it, "" none), then
	 * set right by the code: the lines pointing back joined, the details joined into their change, two settings of a line
	 * cut apart, the lines and colors the request never says taken out. aFirsts gets the first line of each joined task;
	 * null: stopped
	 */
	List<String> split(String aPrompt,String aGlossed,String aMeanings,Map<String,String> aFirsts) throws Exception {
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", "Request: "+aGlossed+(aMeanings.isEmpty() ? "" : "\n(Meaning of its words in the application, not tasks: "+aMeanings+")")});
		String aAns = brain.chat(SPLIT, aMsgs, null, 120, null);
		if(aAns == null) {
			return null;
		}
		List<String> aTexts = new ArrayList<String>();
		for(String aL : aAns.split("\n")) {
			String aLine = aL.replaceAll("^\\s*(?:[-*•]|\\d+[.)])\\s*", "").replaceAll("^['\"]|['\"]$", "").trim();
			//The English words given in brackets after the words of the request, copied by the split: not part of the task
			String aT = !aGlossed.equals(aPrompt) && !aPrompt.contains("[") ? aLine.replaceAll("\\s*\\[[^\\]]*\\]", "").trim() : aLine;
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
		aFirsts.putAll(joinReferring(aTexts));
		joinNewLine(aTexts, aFirsts);
		join3D(aTexts, aFirsts);
		joinDetails(aTexts, aPrompt, aFirsts);
		splitSettings(aTexts);
		dropInventedLines(aTexts, aPrompt);
		dropInventedColors(aTexts, aPrompt);
		return aTexts;
	}

	/**
	 * What the request says that no task says: its kinds of thing to make (a 3D model, a color clip: "Crée un projet Test
	 * avec un fond rouge et un titre 3D Bonjour" split without the 3D title) and its colors; key -> how many are missing,
	 * empty: all said. A kind said of a media of the project ("la photo de la montagne") is said by that media. Not the
	 * things that act: each node is linked once in a text (two fades out are one mention), and their words in the
	 * language of the user have no English twin in the graph ("Anaglyphenbild" against "anaglyph image"): measured on the
	 * 2216 splits of the real benches of 2.0.173, they flagged 12 % of the requests, nearly all wrongly
	 */
	static Map<String,Integer> lostUses(String aPrompt,List<String> aTexts,World aWorld) {
		Map<String,Integer> aLost = new java.util.TreeMap<String,Integer>();
		try {
			AssistantGraph aG = AssistantGraph.get();
			Map<String,Integer> aReq = new java.util.HashMap<String,Integer>();
			for(AssistantGraph.Mention aM : aG.qualify(null, aPrompt, aWorld).mentions) {
				String aK = aM.namedToo ? null : coverKey(aG, aM.label.node);
				if(aK != null) {
					aReq.merge(aK, 1, Integer::sum);
				}
			}
			Map<String,Integer> aTasks = new java.util.HashMap<String,Integer>();
			for(String aT : aTexts) {
				//With the labels of the languages of the request too (the words the split copied), its own words only
				for(AssistantGraph.Mention aM : aG.qualify(aT, aPrompt, aWorld).mentions) {
					String aK = aM.ofRequest ? null : coverKey(aG, aM.label.node);
					if(aK != null) {
						aTasks.merge(aK, 1, Integer::sum);
					}
					//A media of the project says its kind ("add the image Mountain.jpg" for "la photo de la montagne")
					if(!aM.ofRequest && aM.label.node.type.equals("media")) {
						String aKind = aM.label.node.props.getOrDefault("kind", "");
						for(String aR : aReq.keySet()) {
							if(aR.startsWith("kind:") && !aKind.isEmpty() && aKind.startsWith(aR.substring(5))) {
								aTasks.merge(aR, 1, Integer::sum);
							}
						}
					}
				}
			}
			//A kind or a color said inside a longer mention of a task ("red 3D title" = the creation of a 3D model, "the beach
			//colors to more" = a saturation): its English names, plural too
			Set<String> aTaskWords = new java.util.HashSet<String>();
			for(String aT : aTexts) {
				for(AssistantGraph.Tok aW : AssistantGraph.tokens(aT)) {
					aTaskWords.add(aW.t());
				}
			}
			for(String aK : aReq.keySet()) {
				AssistantGraph.Node aN = aG.nodes.get(aK);
				int aSaid = 0;
				for(AssistantGraph.Label aL : aN == null ? List.<AssistantGraph.Label>of() : aN.labels) {
					if(!"EN".equals(aL.lng) || aL.text == null || aL.text.isBlank()) {
						continue;
					}
					boolean aAll = true;
					for(AssistantGraph.Tok aW : AssistantGraph.tokens(aL.text)) {
						aAll &= aTaskWords.contains(aW.t()) || aTaskWords.contains(aW.t()+"s") || aTaskWords.contains(aW.t()+"es");
					}
					if(aAll) {
						aSaid++;
					}
				}
				if(aSaid > aTasks.getOrDefault(aK, 0)) {
					aTasks.put(aK, aSaid);
				}
			}
			for(Map.Entry<String,Integer> aE : aReq.entrySet()) {
				int aMissing = aE.getValue()-aTasks.getOrDefault(aE.getKey(), 0);
				if(aMissing > 0) {
					aLost.put(aE.getKey(), aMissing);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return aLost;
	}

	/** The key a mention counts for in lostUses(): a kind of thing, a color; null: not counted */
	static String coverKey(AssistantGraph aG,AssistantGraph.Node aN) {
		return "kind".equals(aN.type) || "color".equals(aN.type) ? aN.id : null;
	}

	List<Part> plan(String aPrompt) throws Exception {
		//A request for help (how, what, why...: an explanation, nothing to do) is ONE question, never split: "Comment je
		//commence avec 3Denlive ? Quelles sont les étapes de base ?" was split into 7 imagined actions, a 3D model built
		if(isQuestion(aPrompt)) {
			Part aQ = new Part();
			aQ.text = inEnglish(aPrompt);
			aQ.probs = new LinkedHashMap<String,Double>(Map.of("question", 1.0));
			aQ.action = "question";
			taskCount = 1;
			Assistant.log("PLAN", "a request for help: "+aQ.text);
			return new ArrayList<Part>(List.of(aQ));
		}
		glossMedias(aPrompt);
		senses(aPrompt);
		String aGlossed = glossed(aPrompt);
		//No list of the medias here: given after the request ("Medias of the project: ..."), the 2B and the 4B made a task of
		//each of them ("add Beach.mp4, Forest.mp4..."): 87 -> 54 / 117 and 106 -> 90. The example of the split names a
		//project Demo7, not "Plage": the 2B kept "Plage" as a name ("make the Plage project slightly brighter")
		//The meanings of its words in the application, in English (the knowledge graph and the glossaries), after the request
		String aMeanings = "";
		if(SPLIT_MEANINGS && !GRAPH.equals("off") && aGlossed.equals(aPrompt)) {
			try {
				aMeanings = AssistantGraph.get().meaningsForSplit(aPrompt, world);
				if(!aMeanings.isEmpty()) {
					Assistant.log("PLAN", "MEANINGS GIVEN TO THE SPLIT: "+aMeanings);
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		Map<String,String> aFirsts = new java.util.HashMap<String,String>();
		List<String> aTexts = split(aPrompt, aGlossed, aMeanings, aFirsts);
		if(aTexts == null) {
			return null;
		}
		//A part of the request no task says (its things that act, its kinds of thing, its colors, counted): the meanings given
		//to the split cover some of its words, and the model wrote the tasks of those words only ("Crée un projet Test avec un
		//fond rouge et un titre 3D Bonjour": the meanings of "Crée un projet", "fond", "rouge" given, no task for the 3D title,
		//x04 of the 4B on 2.0.173, done right on 2.0.172 without them); split again without the meanings, the split that says
		//more of the request kept (the first one when equal)
		if(!aMeanings.isEmpty() && !GRAPH.equals("off")) {
			Map<String,Integer> aLost = lostUses(aPrompt, aTexts, world);
			if(!aLost.isEmpty()) {
				Assistant.log("PLAN", "PART OF THE REQUEST IN NO TASK: "+aLost+" ("+String.join(" / ", aTexts)+"): split again without the meanings");
				Map<String,String> aFirsts2 = new java.util.HashMap<String,String>();
				List<String> aTexts2 = split(aPrompt, aGlossed, "", aFirsts2);
				if(aTexts2 != null) {
					Map<String,Integer> aLost2 = lostUses(aPrompt, aTexts2, world);
					int aN1 = aLost.values().stream().mapToInt(Integer::intValue).sum(), aN2 = aLost2.values().stream().mapToInt(Integer::intValue).sum();
					Assistant.log("PLAN", "SPLIT WITHOUT THE MEANINGS: "+String.join(" / ", aTexts2)+" (lost "+aLost2+")"+(aN2 < aN1 ? ": kept" : ": the first split kept"));
					if(aN2 < aN1) {
						aTexts = aTexts2;
						aFirsts = aFirsts2;
					}
				}
			}
		}
		//A request of one task whose English says another thing than the words of the user ("Ausblendung" = fade out,
		//translated "fade-in"): the word of the user wins (AssistantGraph.corrected())
		if(aTexts.size() == 1 && !GRAPH.equals("off")) {
			try {
				String aC = AssistantGraph.get().corrected(aTexts.get(0), aPrompt, world);
				if(aC != null) {
					Assistant.log("PLAN", "TRANSLATION CORRECTED BY THE WORDS OF THE USER: "+aTexts.get(0)+" -> "+aC);
					aTexts.set(0, aC);
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		taskCount = aTexts.size();
		coveredNodes = new java.util.HashSet<String>();
		if(taskCount > 1 && !GRAPH.equals("off")) {
			try {
				for(String aT : aTexts) {
					for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aT, null, world).mentions) {
						coveredNodes.add(aM.label.node.id);
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		String aState = shortState();
		List<Part> aParts = new ArrayList<Part>();
		for(String aT : aTexts) {
			Part aP = new Part();
			aP.text = aT;
			aP.firstText = aFirsts.get(aT);
			if(aT.toLowerCase().startsWith("explain")) {
				//A question (the convention of the split "explain ...", or the whole request asks something): answered,
				//never the action it asks about
				aP.probs = new LinkedHashMap<String,Double>(Map.of("question", 1.0));
			}
			else {
				String aCtx = aState+"\nRequest of the user: "+aPrompt+"\nTask: "+aT+knowledge(aT, aPrompt);
				LinkedHashMap<String,String> aPoss = possible(aT, aPrompt, !aParts.isEmpty());
				aP.probs = decideBoth(aCtx, ACTION_QUESTION, aPoss);
				duelWithGraph(aP, aCtx, aPoss, aPrompt);
				shapeNamedAction(aP, aT);
				existingModelAction(aP, aT, aPrompt);
				importNamedFile(aP, aT);
				aP.createsProject = namesNode(aT, "fn:new_project");
			}
			aParts.add(aP);
		}
		joinParts3D(aParts);
		taskCount = aParts.size();
		assign(aParts);
		//A task that asks a TURN of a 3D object and other aspects besides (coming forward, size, material, place): the turn
		//is done by its steps, the other aspects are a task of their own after it (shown in the list, checked alone). A task
		//without a turn is done whole by its steps or by the executor (the aspects of the whole request were asked for each
		//task, which made them twice, and a task was called done when nothing was done)
		List<Part> aAll = new ArrayList<Part>();
		for(Part aP : aParts) {
			aAll.add(aP);
			if("edit_3d".equals(aP.action) && aP.probs.getOrDefault(aP.action, 0.0) >= MIN_ACTION_P) {
				//With the facts of its words, as every decision of its steps: "Fai fare una capriola al logo" (capriola = a
				//somersault, a turn over the clip around X) was a tie by position between the turn and "something else",
				//then "something else" when asked per option (h10 of the 4B on the real benches)
				aP.way = way3D(taskContext(aPrompt, aP.text, aTexts.size())+knowledge(aP.text, aPrompt));
				List<String> aAsp = "other".equals(aP.way) ? new ArrayList<String>()
						: aspects3D(taskContext(aPrompt, aP.text, aTexts.size()), aP.text, aTexts.size() <= 1 ? aPrompt : null);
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

	static final String ACTION_QUESTION = "Which action does this Task need (this Task only: the other parts of the request are done apart)?";
	//The meanings of the words of a request not in English given to its split (-Dtde.assistantSplitMeanings=off: not given)
	static final boolean SPLIT_MEANINGS = !"off".equals(System.getProperty("tde.assistantSplitMeanings", "on"));
	//The words of a request with several meanings chosen by the model with the request, the state and the screen, before
	//the split (-Dtde.assistantSenses=off: the meaning of the graph alone, by its context words)
	static final boolean SENSES = !"off".equals(System.getProperty("tde.assistantSenses", "on"));
	//The meaning chosen when the model is sure enough, else the meaning of the graph is kept
	static final double SENSE_P = 0.9;
	//A meaning the model gives less than this is left out of the other meanings said with the words
	static final double SENSE_DROP = 0.02;
	//At most this many words asked a request
	static final int SENSES_MAX = 4;

	/**
	 * The meaning of each word of the request that has several in the application ("monter": edit a film / move the clip
	 * up / louder; "fondu": a fade in / a cross-fade; a word that is only a name or a text to write: none), chosen by the
	 * model among the meanings of the glossaries (AssistantGraph.ambiguities()), with the state and the screen, in both
	 * orders and in one pass; kept for the request (AssistantGraph.SENSES): the split, the facts of every decision and of
	 * the steps then read the words with that meaning
	 */
	void senses(String aPrompt) throws Exception {
		AssistantGraph.SENSES.get().clear();
		if(!SENSES || GRAPH.equals("off")) {
			return;
		}
		List<AssistantGraph.Ambiguity> aAs;
		try {
			aAs = AssistantGraph.get().ambiguities(aPrompt, world);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return;
		}
		if(aAs.isEmpty()) {
			return;
		}
		if(aAs.size() > SENSES_MAX) {
			aAs = aAs.subList(0, SENSES_MAX);
		}
		String aState = shortState()+"\nRequest of the user: "+aPrompt;
		List<Object[]> aQs = new ArrayList<Object[]>();
		//Per word: what each option says -> the id of its meaning ("" = none)
		List<LinkedHashMap<String,String>> aIdsOf = new ArrayList<LinkedHashMap<String,String>>();
		for(AssistantGraph.Ambiguity aA : aAs) {
			LinkedHashMap<String,String> aIds = new LinkedHashMap<String,String>();
			for(Map.Entry<String,String> aE : aA.meanings().entrySet()) {
				aIds.putIfAbsent(aE.getValue(), aE.getKey());
			}
			aIds.put(NO_SENSE, "");
			aIdsOf.add(aIds);
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			for(String aK : aIds.keySet()) {
				aOpts.put(aK, "");
			}
			List<String> aKeys = new ArrayList<String>(aOpts.keySet());
			java.util.Collections.reverse(aKeys);
			LinkedHashMap<String,String> aRev = new LinkedHashMap<String,String>();
			for(String aK : aKeys) {
				aRev.put(aK, "");
			}
			String aQ = "In this request, what does \""+aA.surface()+"\" mean?";
			aQs.add(new Object[] {"choice", aState, aQ, aOpts, null});
			aQs.add(new Object[] {"choice", aState, aQ, aRev, null});
		}
		List<LinkedHashMap<String,Double>> aR = askAll(aQs);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		for(int i = 0;i < aAs.size();i++) {
			AssistantGraph.Ambiguity aA = aAs.get(i);
			LinkedHashMap<String,String> aIds = aIdsOf.get(i);
			String aBest = null;
			double aBestP = -1;
			StringBuilder aLog = new StringBuilder();
			for(String aK : aIds.keySet()) {
				double aP = (aR.get(2*i).getOrDefault(aK, 0.0)+aR.get(2*i+1).getOrDefault(aK, 0.0))/2;
				aLog.append(String.format(java.util.Locale.ROOT, " %.3f %s;", aP, aK.length() > 60 ? aK.substring(0, 60) : aK));
				if(aP > aBestP) {
					aBestP = aP;
					aBest = aK;
				}
			}
			//The usual meaning of the glossaries changes only for a meaning whose context words are in the request and that the
			//model is sure of (on the bench, without context words, the 4B read "Coupe le clip ... à 5 secondes" as a trim and
			//"Einblendung" as a title, against the conventions of the documentation), or for none (a name, a text) it is sure
			//of; the meanings it rules out are no longer said as other meanings. A media of the project is its own context: its
			//name ("put the video of the lake as the texture of the cube" with a 3D model "Cube": "cube" kept as "create a 3D
			//model", 1.000 for the media, the cube built again, t3 of the tutorials)
			String aId = aIds.get(aBest);
			boolean aTaken = aBestP >= SENSE_P && aId != null && !aId.equals(aA.current())
					&& (aId.isEmpty() || aA.cued().contains(aId) || aId.startsWith("media:"));
			Set<String> aDrop = new java.util.HashSet<String>();
			for(Map.Entry<String,String> aE : aIds.entrySet()) {
				double aP = (aR.get(2*i).getOrDefault(aE.getKey(), 0.0)+aR.get(2*i+1).getOrDefault(aE.getKey(), 0.0))/2;
				if(aP < SENSE_DROP && !aE.getValue().isEmpty()) {
					aDrop.add(aE.getValue());
				}
			}
			String aChosen = aTaken ? aId : null;
			if(aChosen != null || !aDrop.isEmpty()) {
				aDrop.remove(aTaken ? aId : aA.current());
				AssistantGraph.SENSES.get().put(aA.key(), new AssistantGraph.SenseChoice(aChosen, aDrop));
			}
			Assistant.log("PLAN", "WORD SENSE \""+aA.surface()+"\": "+(aTaken ? (aId.isEmpty() ? "none" : aId)+" CHOSEN instead of "+aA.current()
					: "kept "+aA.current()+(aId != null && !aId.equals(aA.current()) ? " (the model: "+(aId.isEmpty() ? "none" : aId)+")" : ""))
					+(aDrop.isEmpty() ? "" : ", left out "+aDrop)+" |"+aLog);
		}
	}
	static final String NO_SENSE = "none of these: a name, a text to write, or a word without meaning in the application";

	/**
	 * A line of the split that only points back at the line before by a pronoun ("apply it to the clip named plage", "place
	 * it on a marble column": "it" with no thing named before it), the line before naming no thing of the project (THING_NAMED:
	 * a clip, a video, a logo, a line...), is a detail of that line: joined into it (the task "<line>, <line after>").
	 * Mistral Small 4 cut "Fais un fondu en entrée de 2 secondes sur la plage" into "add a 2-second fade-in effect" / "apply
	 * it to the clip named plage": the fade of the first task went to the color background (its clip chosen without the
	 * beach), the second was said done before (t05 of the real benches). Neither the model that split nor the graph tells a
	 * detail line from a change of its own (measured on the 298 pairs of lines of the splits of the real benches, 6 models:
	 * Mistral 88 / 188 details found and 17 / 110 changes merged by mistake, the graph 94 / 188 and 27 / 110); this rule
	 * joins 6 pairs, all of them details (t05, t08, d11 of three models, x14), no change of its own.
	 * @return the joined texts -> their first line (refersBefore() reads it)
	 */
	//A line of the split that only asks a new line of the time lines (nothing to put on it)
	static final Pattern ONLY_NEW_LINE = Pattern.compile("^(please\\s+)?(add|create|make|insert|open)\\s+(a\\s+|an\\s+|one\\s+)?(new|another|separate|extra|additional)\\s+"
			+"((video|audio|sound|image)\\s+)?(line|track|layer)s?(\\s+(on top|at the top|at the bottom|above everything|below everything|(above|below|over|under)\\s+[\\w .-]+))?\\s*\\.?$", Pattern.CASE_INSENSITIVE);

	/**
	 * A line of the split that only asks a NEW line, joined into the line that puts a media there (the next one, else the
	 * one before): the new line is the destination of that placement, not a task of its own. "Aggiungi la foto ... su una
	 * nuova traccia sopra lo gnomo" -> "add a new line" / "place the photo ... above the gnome": the first task, add_to_timeline,
	 * put the gnome itself on the new line (k2 of the tutorials)
	 */
	static void joinNewLine(List<String> aTexts,Map<String,String> aFirsts) {
		for(int i = 0;i < aTexts.size() && aTexts.size() > 1;i++) {
			String aA = aTexts.get(i);
			if(!ONLY_NEW_LINE.matcher(aA.trim()).matches()) {
				continue;
			}
			int aTo = i+1 < aTexts.size() ? i+1 : i-1;
			String aB = aTexts.get(aTo);
			String aJ = aB.replaceAll("[.\\s]+$", "")+", "+aA.replaceAll("^(?i)(please\\s+)?(add|create|make|insert|open)\\s+", "on ").replaceAll("[.\\s]+$", "");
			Assistant.log("PLAN", "LINE ASKING ONLY A NEW LINE JOINED TO THE PLACEMENT: "+aA+" + "+aB);
			aFirsts.put(aJ, aFirsts.getOrDefault(aB, aB));
			aFirsts.remove(aB);
			aTexts.set(aTo, aJ);
			aTexts.remove(i);
			i = -1;
		}
	}

	static Map<String,String> joinReferring(List<String> aTexts) {
		Map<String,String> aFirsts = new java.util.HashMap<String,String>();
		for(int i = 1;i < aTexts.size();) {
			String aA = aTexts.get(i-1), aB = aTexts.get(i);
			boolean aRefers = false;
			Matcher aM = REFERS.matcher(aB);
			while(aM.find()) {
				if(!THING_NAMED.matcher(aB.substring(0, aM.start())).find()) {
					aRefers = true;
					break;
				}
			}
			if(!aRefers || THING_NAMED.matcher(aA).find() || aA.toLowerCase().startsWith("explain") || aB.toLowerCase().startsWith("explain")) {
				i++;
				continue;
			}
			String aJ = aA+", "+aB;
			Assistant.log("PLAN", "LINE POINTING BACK JOINED TO THE LINE BEFORE: "+aA+" + "+aB);
			aFirsts.put(aJ, aFirsts.getOrDefault(aA, aA));
			aFirsts.remove(aA);
			aTexts.set(i-1, aJ);
			aTexts.remove(i);
		}
		return aFirsts;
	}

	/**
	 * The lines of the split that are details of a change, not a change of their own, joined into the line they belong to
	 * (Qwen3-VL-4B in full precision, Q8_0 or bf16, cut "Fais un fondu en entrée de 2 secondes sur la plage" into "create a
	 * dissolve transition / set duration to 2 seconds / apply to the scene range": the second line made the clip 2 s long,
	 * t05; "Faz um fundido de entrada de 1 segundo no logo" -> "... / duration: 1 second", the logo cut to 1 s, h13;
	 * "Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage" -> "... / ... / on the beach scene",
	 * an end at 0 s typed, x08):
	 * - a line that names nothing that acts (no action, control, setting, effect: the graph) and no number: a complement
	 *   (a clip, a place, a color), joined into the line before;
	 * - a line whose things that act are none of those the words of the user name, and whose numbers all sit, in the
	 *   request, next to the words of ANOTHER thing that acts ("fondu en entrée de 2 secondes": the 2 is the fade's): the
	 *   number of that change written as a line of its own, joined into the line naming that thing, else the line before.
	 * The words of the user are read by the graph in their languages: a line whose own action the user said with words it
	 * does not know keeps its place unless its numbers belong to another change.
	 */
	void joinDetails(List<String> aTexts,String aPrompt,Map<String,String> aFirsts) {
		if(GRAPH.equals("off") || aTexts.size() < 2) {
			return;
		}
		try {
			AssistantGraph aG = AssistantGraph.get();
			//The things that act the words of the user name, with their places in the request (word indexes)
			List<AssistantGraph.Mention> aUser = new ArrayList<AssistantGraph.Mention>();
			for(AssistantGraph.Mention aM : aG.qualify(null, aPrompt, world).mentions) {
				if(aG.acts(aM.label.node)) {
					aUser.add(aM);
				}
			}
			Set<String> aUserIds = new java.util.HashSet<String>();
			Set<String> aUserUses = new java.util.HashSet<String>();
			for(AssistantGraph.Mention aM : aUser) {
				aUserIds.add(aM.label.node.id);
				aUserUses.add(aG.useOf(aM.label.node));
			}
			List<AssistantGraph.Tok> aReqToks = AssistantGraph.tokens(aPrompt);
			for(int i = 1;i < aTexts.size();) {
				String aB = aTexts.get(i);
				//A file to import is a task of its own; a media of the project named is a complement ("on the media file
				//Beach.mp4", a line of its own after the two fades: the executor was given it, x08 of the 2B on 2.0.173)
				if(aB.toLowerCase().startsWith("explain") || aTexts.get(i-1).toLowerCase().startsWith("explain") || newFileNamed(aB)) {
					i++;
					continue;
				}
				//Other medias of the project than those of the line before: another thing, a change of its own ("Transform
				//the photo Lake.jpg into a 3D model" / "Heat the colors of the video Forest.mp4", the split writing "heat" for
				//"warm", a word of nothing that acts)
				Set<String> aMedB = mediasNamedIn(aB), aMedA = mediasNamedIn(aTexts.get(i-1));
				if(!aMedB.isEmpty() && !aMedA.isEmpty() && java.util.Collections.disjoint(aMedA, aMedB)) {
					i++;
					continue;
				}
				Set<String> aActs = actingNodes(aB);
				List<Object[]> aNums = numbers(aB.replaceAll("\\b\\d+D\\b|\\bV\\d+\\b|\\bA\\d+\\b", ""));
				int aInto = -1;
				String aWhy = null;
				if(aActs.isEmpty() && aNums.isEmpty()) {
					aInto = i-1;
					aWhy = "names nothing that acts and no number";
				}
				else if(aActs.isEmpty()) {
					//Only values (a number with its unit) of the change of the line before: "rotate the 3D model Logo3D
					//continuously" / "complete one full rotation in 5 seconds" (d04 of the 4B on 2.0.173: the second line taken
					//for a turn over the clip of 5 degrees)
					Set<String> aOwnActions = actionsSaid(aB);
					Set<String> aBefore = new java.util.HashSet<String>();
					for(String aId : actingNodes(aTexts.get(i-1))) {
						AssistantGraph.Node aN = aG.nodes.get(aId);
						String aA = aN == null ? null : aG.actionOf(aN);
						if(aA != null) {
							aBefore.add(aA);
						}
					}
					if(!aOwnActions.isEmpty() && aBefore.containsAll(aOwnActions)) {
						aInto = i-1;
						aWhy = "only values of the change "+aOwnActions+" of the line before";
					}
				}
				else if(!aNums.isEmpty() && !aActs.isEmpty() && aActs.stream().noneMatch(aUserIds::contains)) {
					boolean aOwned = true;
					Set<String> aOwners = new java.util.LinkedHashSet<String>();
					for(Object[] aN : aNums) {
						AssistantGraph.Mention aOwner = ownerOf((Double)aN[0], aPrompt, aReqToks, aUser);
						if(aOwner == null || aActs.contains(aOwner.label.node.id)) {
							aOwned = false;
							break;
						}
						aOwners.add(aOwner.label.node.id);
					}
					//Its own action said by the user with other words (a use the user names): a change of its own
					boolean aOwnUse = false;
					for(String aId : aActs) {
						AssistantGraph.Node aN = aG.nodes.get(aId);
						aOwnUse |= aN != null && aUserUses.contains(aG.useOf(aN)) && !aOwners.contains(aId);
					}
					if(aOwned && !aOwnUse) {
						aInto = i-1;
						for(int j = 0;j < aTexts.size();j++) {
							if(j != i && actingNodes(aTexts.get(j)).stream().anyMatch(aOwners::contains)) {
								aInto = j;
								break;
							}
						}
						aWhy = "its numbers belong to "+aOwners+" in the words of the user, it names "+aActs+" they do not say";
					}
				}
				if(aInto < 0) {
					i++;
					continue;
				}
				String aA = aTexts.get(aInto);
				String aJ = aA+", "+aB;
				Assistant.log("PLAN", "DETAIL LINE JOINED: \""+aB+"\" into \""+aA+"\" ("+aWhy+")");
				aFirsts.put(aJ, aFirsts.getOrDefault(aA, aA));
				aFirsts.remove(aA);
				aFirsts.remove(aB);
				aTexts.set(aInto, aJ);
				aTexts.remove(i);
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	/**
	 * The mention of a thing that acts that the value aV belongs to in the words of the user: the number written (digits, a
	 * number in words, "one second" for 1) within OWNER_WORDS words after or before the mention; null: none
	 */
	static AssistantGraph.Mention ownerOf(double aV,String aPrompt,List<AssistantGraph.Tok> aToks,List<AssistantGraph.Mention> aUser) {
		List<Integer> aAt = new ArrayList<Integer>();
		for(int k = 0;k < aToks.size();k++) {
			String aT = aToks.get(k).t();
			if(aT.matches("\\d+") && Math.abs(Double.parseDouble(aT)-aV) < 1e-6) {
				aAt.add(k);
			}
		}
		Matcher aOne = ONE_WORDS.matcher(aPrompt);
		while(aV == 1 && aOne.find()) {
			for(int k = 0;k < aToks.size();k++) {
				if(aToks.get(k).from() == aOne.start()) {
					aAt.add(k);
				}
			}
		}
		try {
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(null, aPrompt, null).mentions) {
				String aId = aM.label.node.id;
				if((aId.startsWith("number:") || aId.startsWith("times:")) && Math.abs(Double.parseDouble(aId.substring(aId.indexOf(':')+1))-aV) < 1e-6) {
					aAt.add(aM.a);
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		AssistantGraph.Mention aBest = null;
		int aBestD = Integer.MAX_VALUE;
		for(int aK : aAt) {
			for(AssistantGraph.Mention aM : aUser) {
				int aD = aK > aM.b ? aK-aM.b : aM.a > aK ? aM.a-aK : 0;
				if(aD <= OWNER_WORDS && aD < aBestD) {
					aBestD = aD;
					aBest = aM;
				}
			}
		}
		return aBest;
	}
	//A number belongs to the words of a thing that acts within this many words of them ("fondu en entrée de 2 secondes")
	static final int OWNER_WORDS = 3;

	/**
	 * The tasks whose most probable action is to build a 3D model are the parts of ONE model, joined into the first of
	 * them: build_3d_model is given to one task only (ONCE), so the split that cut one object described with its parts
	 * into several tasks ("Crea una sfera d'oro su una colonna di marmo" -> "create a gold sphere" / "create a marble
	 * column" / "place the gold sphere on the marble column": build_3d_model 0.98, 0.97, 0.90 for Bonsai, d11) gave the
	 * others their second choice ("other": the executor imported invented files; "processor")
	 */
	static void joinParts3D(List<Part> aParts) {
		Part aFirst = null;
		Part aShapes = null;
		for(java.util.Iterator<Part> aI = aParts.iterator();aI.hasNext();) {
			Part aP = aI.next();
			//The same for the 2D shapes: their creation and their animation are ONE procedure (one shapes clip, its keys), and a
			//task pointing back at them ("make it cross the image") is about them
			boolean aIs2D = aP.probs != null && "shapes_2d".equals(top(aP.probs)) && aP.probs.get("shapes_2d") >= MIN_ACTION_P;
			if(aShapes != null && (aIs2D || refersBefore(aP, aShapes))) {
				Assistant.log("PLAN", "PARTS OF ONE SHAPES CLIP JOINED: "+aShapes.text+" + "+aP.text);
				aShapes.text = aShapes.text+"; "+aP.text;
				aI.remove();
				continue;
			}
			if(aIs2D) {
				aShapes = aP;
				continue;
			}
			aShapes = null;
			if(aP.probs == null || !"build_3d_model".equals(top(aP.probs)) || aP.probs.get("build_3d_model") < MIN_ACTION_P) {
				continue;
			}
			if(aFirst == null) {
				aFirst = aP;
				continue;
			}
			Assistant.log("PLAN", "PARTS OF ONE 3D MODEL JOINED: "+aFirst.text+" + "+aP.text);
			aFirst.text = aFirst.text+"; "+aP.text;
			aI.remove();
		}
	}

	/**
	 * The words of the task name ONE action for the graph (AssistantGraph: "cut" = Cut at position = cut_clip, "create a project"
	 * = new_project = save_project) and the model chose another one among all the actions: a duel between the two, both
	 * orders, the same context, and its probabilities replace theirs (assign() then decides with them). Measured on the real
	 * benches (2.0.148): Gemma 4 E4B chose clip_time 0.995 for "cut the clip from the beach at 5 seconds" while its facts said
	 * cut_clip (t03, t04, x07), Bonsai the same for t04, three models add_color_clip or "other" for "create a project named
	 * Praia" (x09). The graph alone is not followed: of 31 disagreements of four models (words of the task itself), its
	 * action right in 11, the model's in 18 ("move the logo towards the viewer" = move_clip, the edit_3d of the model
	 * right; "place the voice" = the Placer), neither in 2. An experiment, judged on the logs of the real benches.
	 * Only when the words of the user (aPrompt, in their language) name that action too (2.0.152): the English of the split
	 * may hold an action the user never said ("Torna o vídeo da praia mais vivo" written "open the beach video", the words
	 * open_project, the duel 0.518 / 0.482 then gave that task the opening: e24 of the 4B); of the 12 duels of the 4B and
	 * Bonsai on 2.0.151, the 3 kept are those whose action the user named (the fades of j01 / j02, "nouveau projet" of p01)
	 */
	void duelWithGraph(Part aP,String aCtx,LinkedHashMap<String,String> aPoss,String aPrompt) throws Exception {
		if(aP.probs == null || aP.probs.isEmpty()) {
			return;
		}
		Set<String> aG = graphActions(aP.text);
		if(aG.size() != 1) {
			return;
		}
		String aGraph = aG.iterator().next();
		String aTop = null;
		for(Map.Entry<String,Double> aE : aP.probs.entrySet()) {
			if(aTop == null || aE.getValue() > aP.probs.get(aTop)) {
				aTop = aE.getKey();
			}
		}
		if(aTop == null || aTop.equals(aGraph) || !aPoss.containsKey(aGraph) || !aPoss.containsKey(aTop)) {
			return;
		}
		if(aPrompt != null && !userActions(aPrompt).contains(aGraph)) {
			Assistant.log("PLAN", "NO DUEL: the words of the task name "+aGraph+", not those of the user: "+aP.text);
			return;
		}
		if(COVERS.getOrDefault(aTop, Set.of()).contains(aGraph)) {
			//The steps of the action of the model do that too: a placement types the fades the task names (onLine(),
			//fadesOf()). "Ajoute le clip 3D en V1 avec un fondu d'entrée ... et un fondu de sortie" (j02 of the 4B on 2.0.153):
			//add_to_timeline 0.534, the words fade, the duel tied, the fades given to the clip already there and the logo
			//never placed
			Assistant.log("PLAN", "NO DUEL: "+aTop+" also does "+aGraph+": "+aP.text);
			return;
		}
		LinkedHashMap<String,String> aTwo = new LinkedHashMap<String,String>();
		aTwo.put(aTop, aPoss.get(aTop));
		aTwo.put(aGraph, aPoss.get(aGraph));
		Map<String,Double> aD = decideBoth(aCtx, ACTION_QUESTION, aTwo);
		double aSum = aP.probs.getOrDefault(aTop, 0.0)+aP.probs.getOrDefault(aGraph, 0.0);
		Assistant.log("PLAN", "ACTION DUEL WITH THE GRAPH: "+aP.text+": the model "+aTop+" "+String.format(java.util.Locale.ROOT, "%.3f", aP.probs.get(aTop))
				+", the words "+aGraph+" "+String.format(java.util.Locale.ROOT, "%.3f", aP.probs.getOrDefault(aGraph, 0.0))
				+" -> duel "+aTop+" "+String.format(java.util.Locale.ROOT, "%.3f", aD.getOrDefault(aTop, 0.0))
				+" / "+aGraph+" "+String.format(java.util.Locale.ROOT, "%.3f", aD.getOrDefault(aGraph, 0.0)));
		double aDTop = aD.getOrDefault(aTop, 0.0), aDGraph = aD.getOrDefault(aGraph, 0.0);
		if(Math.abs(aDTop-aDGraph) < DUEL_TIE) {
			//A tie (the model answers the letter of a position whatever the options, both orders averaged give 0.5 / 0.5):
			//the words of the user decide. "Crea una sfera d'oro su una colonna di marmo": ai_generate 0.953 listed after
			//build_3d_model, build_3d_model 0.953 listed after ai_generate (d11 of Gemma 4)
			Assistant.log("PLAN", "DUEL TIED, THE WORDS OF THE USER DECIDE: "+aGraph+" ("+aP.text+")");
			double aMax = Math.max(aDTop, aDGraph);
			aDTop = Math.min(aDTop, aDGraph)*0.99;
			aDGraph = aMax;
		}
		aP.probs.put(aTop, aSum*aDTop);
		aP.probs.put(aGraph, aSum*aDGraph);
	}
	//A duel whose two probabilities differ by less: a tie
	static final double DUEL_TIE = 0.2;
	//Action -> the actions its steps do too (no duel between them): a placement or a move types the start and the fades the
	//task names (onLine(), fadesOf()), an import puts the file on the time lines when the task says so (alsoOnLines())
	static final Map<String,Set<String>> COVERS = Map.of(
			"add_to_timeline", Set.of("fade"),
			"move_clip", Set.of("fade"),
			"add_media", Set.of("add_to_timeline", "fade"));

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
		//A request asked politely ("Can you add a fade in to the logo?", "Peux-tu ...?") with no word of an explanation after
		//it (how, what, why, explain...): something to do, decided by the code. The 2B, with or without its adapter, took
		//"Can you add a fade in to the logo?" for a question and explained it (d02 of the help bench on 2.0.173)
		Matcher aPolite = POLITE_REQUEST.matcher(aPrompt);
		if(aPolite.find() && !EXPLAIN_WORDS.matcher(aPrompt.substring(aPolite.end())).find()) {
			Assistant.log("PLAN", "A REQUEST ASKED POLITELY: DONE, NOT EXPLAINED ("+aPolite.group().trim()+")");
			return false;
		}
		//A choice between the two readings, written as the user writes them (a yes / no "does the user ask for an
		//explanation" took 10 of 24 questions of the help bench for things to do: "¿Cómo pongo un vídeo en la línea de
		//tiempo?" put a video on the time lines)
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		aOpts.put("help", "asks for HELP on using the application: how to do something, what something is or does, where it is in "
				+"the interface, why (how do I...?, how can I...?, what is...?, comment on fait...?, comment je...?, wie mache "
				+"ich...?, ¿cómo...?, come si...?, como faço...?)");
		aOpts.put("do", "asks the assistant to DO something now in the project, or to find a file or a project (can you...?, "
				+"could you...?, peux-tu...?, tu peux...?, kannst du...?, ¿puedes...?, puoi...?, podes...?, where is the "
				+"project X?)");
		Map<String,Double> aP = decideBoth("Request of the user: "+aPrompt, "What does the user ask?", aOpts);
		return aP.getOrDefault("help", 0.0) >= 0.5;
	}

	//The start of a request asked politely to the assistant, in the 6 languages (after a greeting)
	static final Pattern POLITE_REQUEST = Pattern.compile("(?iu)^\\s*[¿¡]?\\s*(?:(?:hi|hello|bonjour|salut|hallo|hola|ciao|olá|ola)[,!.]?\\s+)?"
			+"(?:can you|could you|would you|will you|peux[- ]tu|pourrais[- ]tu|tu peux|tu pourrais|pouvez[- ]vous|pourriez[- ]vous|vous pouvez"
			+"|kannst du|könntest du|können sie|könnten sie|würdest du|würden sie|puedes|podrías|podria|puede usted|podría usted|me puedes"
			+"|puoi|potresti|può|potrebbe|mi puoi|podes|poderias|você pode|voce pode|pode|poderia)\\b");
	//The words of a request for an explanation after a polite start ("Can you tell me how...?", "Peux-tu m'expliquer...?")
	static final Pattern EXPLAIN_WORDS = Pattern.compile("(?iu)\\b(?:how|what|why|where|which|when|explain|tell me|show me|describe"
			+"|comment|quoi|pourquoi|où|quel|quelle|quels|quelles|expliquer|explique|dire|montrer|décrire"
			+"|wie|was|warum|wo|welche|welcher|welches|wann|erklären|erkläre|sagen|zeigen"
			+"|cómo|como|qué|que es|por qué|porque|dónde|cuál|cuándo|explicar|explícame|decir|mostrar"
			+"|come|cosa|perché|dove|quale|quando|spiegare|spiegami|dire|mostrare"
			+"|o que|por que|onde|qual|quando|explicar|explica|dizer|mostrar)\\b");

	//A file named in a text: a path, or a name with the extension of a media
	static final Pattern FILE_NAMED = Pattern.compile("(?i)(?:[~/\\\\]|\\b[a-z]:)[^\\s]*|\\b[\\w.-]+\\.(?:mp4|m4v|mov|mkv|webm|avi|mpg|ts|mts|m2ts|jpe?g|png|tiff?|webp|heic|heif|avif|mpo|jps|bmp|gif|wav|mp3|m4a|aac|flac|ogg|opus|ply|svg)\\b");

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

	//A word of a file name that says the right eye ("right.mp4", "beach_R.jpg", "droite"...), in the 6 languages
	static final Pattern RIGHT_EYE = Pattern.compile("(?i)(?:^|[^a-z])(?:right|droite?|rechts?|derech[ao]|destr[ao]|direit[ao]|r)(?:[^a-z]|$)");

	/**
	 * The two files of a media of one file per eye, {left, right}: the files named in aText (aFound among them), in their
	 * order, unless the names say which eye (a word of the right eye); null when it does not name two
	 */
	String[] leftRight(String aText,String aFound) {
		//By file name (the task and its request may write the same file with or without its folder): the path with a folder kept
		LinkedHashMap<String,String> aByName = new LinkedHashMap<String,String>();
		List<String> aAll = new ArrayList<String>();
		java.util.regex.Matcher aM = FILE_NAMED.matcher(aText);
		while(aM.find()) {
			aAll.add(aM.group().replaceAll("[.,;:!?)\\]\"']+$", ""));
		}
		aAll.add(aFound);
		for(String aT : aAll) {
			if(!aT.matches("(?i).*\\.[a-z0-9]{2,5}")) {
				continue;
			}
			String aN = new java.io.File(aT).getName();
			String aOld = aByName.get(aN);
			if(aOld == null || (!aOld.contains("/") && !aOld.contains("\\") && (aT.contains("/") || aT.contains("\\")))) {
				aByName.put(aN, aT);
			}
		}
		List<String> aFs = new ArrayList<String>(aByName.values());
		if(aFs.size() != 2) {
			return null;
		}
		String aBase0 = new java.io.File(aFs.get(0)).getName().replaceAll("\\.[^.]*$", "");
		String aBase1 = new java.io.File(aFs.get(1)).getName().replaceAll("\\.[^.]*$", "");
		if(RIGHT_EYE.matcher(aBase0).find() && !RIGHT_EYE.matcher(aBase1).find()) {
			return new String[] {aFs.get(1), aFs.get(0)};
		}
		return new String[] {aFs.get(0), aFs.get(1)};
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
	/**
	 * The knowledge graph (AssistantGraph) in the decisions: -Dtde.assistantGraph=on (default) | off | split (also the
	 * English words of the request inside it for its split: "Fondu d'entrée [fade in] de 2 secondes"; measured on the real
	 * application, they made the split cut a task in two, "duration: 2 seconds" a task of its own)
	 */
	static final String GRAPH = System.getProperty("tde.assistantGraph", "on");

	//The things the English tasks of the request name (a request of several tasks: the words of the request that none of
	//them names are given to each task, "Einblendung" translated "overlay text")
	Set<String> coveredNodes = new java.util.HashSet<String>();

	//The number of tasks of the request being planned: a task of several gets the facts of its own words only (the words
	//of the whole request were said to each task: "enregistre le projet" to the deletion of a clip, "warmer" to "a bit
	//brighter", whose steps then repeated those of the task before)
	int taskCount = 1;

	/** The facts the graph knows of the words of a task and of its request, as lines after the task ("" none) */
	String knowledge(String aTask,String aPrompt) {
		if(GRAPH.equals("off")) {
			return "";
		}
		try {
			AssistantGraph.Qualification aQ = AssistantGraph.get().qualify(aTask, aPrompt, world, taskCount > 1 ? coveredNodes : null);
			String aT = aQ.text();
			if(aT.isEmpty()) {
				return "";
			}
			Assistant.log("KNOWLEDGE", "Task: "+aTask+"\n"+aT+"\nactions: "+aQ.actions);
			return "\n"+aT;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return "";
		}
	}

	/**
	 * The words of the names of the medias in the language of a request not in English, and in English
	 * (AssistantGraph.NAME_GLOSS: one generation per language, its words only, kept for the session): the graph links a
	 * media by the words of its name, so a request in another language than the names gave no fact of its media, and the
	 * split, keeping names, copied the word of the user ("Rends la plage un peu plus lumineuse" -> "make the plage
	 * brighter", Beach.mp4 and the color background then tied by position: e01 of the 4B 4 bits, 0.488 / 0.512 on
	 * 2.0.157) or translated it otherwise ("set the range to black and white", e06, t13)
	 */
	void glossMedias(String aPrompt) {
		if(GRAPH.equals("off") || world == null) {
			return;
		}
		try {
			Set<String> aLngs = AssistantGraph.languagesOf(AssistantGraph.tokens(aPrompt));
			//English, or no language found (all the languages given): nothing to translate
			if(aLngs.contains("EN") || aLngs.size() > 2) {
				return;
			}
			//The words of letters only ("3denlive" is a name)
			Set<String> aWords = new LinkedHashSet<String>();
			for(Ent aM : world.medias()) {
				for(String aW : AssistantGraph.nameWords(aM.name)) {
					if(aW.matches("\\p{L}+") && aWords.size() < GLOSS_MAX) {
						aWords.add(aW);
					}
				}
			}
			List<String> aTargets = new ArrayList<String>(aLngs);
			aTargets.add("EN");
			//One item per word and language: a list of words holding a name ("jasmine") was copied whole by the 4B, its common
			//words too ("forest" stayed "forest" in French); "Translate the word below into Portuguese": beach = praia, forest =
			//floresta, voice = Stimme in German (said "Give the word below in Portuguese": beach copied, forest the Italian
			//"foresta", voice copied; 4B on the CPU, 12 words of the names of the bench x 6 languages)
			List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
			List<String[]> aKeys = new ArrayList<String[]>();
			for(String aLng : aTargets) {
				String aName = null;
				for(String[] aN : AssistantGUI.LANGUAGE_NAMES) {
					if(aN[0].equals(aLng)) {
						aName = aN[1];
					}
				}
				for(String aW : aWords) {
					if(aName == null || AssistantGraph.NAME_GLOSS.containsKey(aW+"|"+aLng)) {
						continue;
					}
					Map<String,Object> aI = new LinkedHashMap<String,Object>();
					aI.put("system", "Translate the word below into "+aName+" (a common word, a word of a name of a file). Only the translated word, nothing else.");
					aI.put("messages", List.of(Map.of("role", "user", "text", aW)));
					aI.put("max_tokens", 8);
					aItems.add(aI);
					aKeys.add(new String[] {aW, aLng});
				}
			}
			if(aItems.isEmpty()) {
				return;
			}
			List<Object> aR;
			try {
				aR = brain.batch(aItems);
			}
			catch(UnsupportedOperationException e) {
				aR = new ArrayList<Object>();
				for(Map<String,Object> aI : aItems) {
					List<String[]> aMsgs = new ArrayList<String[]>();
					aMsgs.add(new String[] {"user", (String)((List<Map<String,String>>)aI.get("messages")).get(0).get("text")});
					aR.add(brain.chat((String)aI.get("system"), aMsgs, null, 8, null));
				}
			}
			if(aR == null || aR.size() != aItems.size()) {
				return;
			}
			StringBuilder aSB = new StringBuilder();
			for(int i = 0;i < aKeys.size();i++) {
				if(!(aR.get(i) instanceof String aA)) {
					continue;
				}
				//Its first line, without a list mark or "word ->"
				String aT = aA.trim().split("\n")[0].replaceAll("^\\s*(?:[-*•]|\\d+[.)])\\s*", "").replaceAll("^.*?(?:->|=|:)\\s*", "").trim();
				Set<String> aG = AssistantGraph.nameWords(aT);
				aG.remove(aKeys.get(i)[0]);
				AssistantGraph.NAME_GLOSS.put(aKeys.get(i)[0]+"|"+aKeys.get(i)[1], aG);
				if(!aG.isEmpty()) {
					aSB.append(aSB.length() == 0 ? "" : ", ").append(aKeys.get(i)[0]).append(" = ").append(String.join(" ", aG))
						.append(" (").append(aKeys.get(i)[1]).append(")");
				}
			}
			Assistant.log("PLAN", "MEDIA NAMES IN THE LANGUAGES OF THE REQUEST: "+(aSB.length() == 0 ? "the same words" : aSB));
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	//At most this many words of the names of the medias translated (one item per word and language)
	static final int GLOSS_MAX = 24;

	/**
	 * The request with the English words of its words not in English after them, for its split ("Blende das Seebild am
	 * Ende aus [fade out]": the split wrote "blend the sea scene"); the request as it is when there are none
	 */
	String glossed(String aPrompt) {
		if(!GRAPH.equals("split")) {
			return aPrompt;
		}
		try {
			String aT = AssistantGraph.get().annotated(aPrompt, world);
			if(aT == null) {
				return aPrompt;
			}
			Assistant.log("KNOWLEDGE (split)", aT);
			return aT;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return aPrompt;
		}
	}

	//The actions that change the look, the place or the depth of what a task names: for a shape of a shapes clip, done in its keys
	static final Set<String> CONTENT_ACTIONS = Set.of("processor", "move_clip", "edit_3d", "other");

	/**
	 * A word of the task is the text of a shape of a shapes clip ("le texte Bienvenue"): the shape itself is what changes; its
	 * look, its place and its depth are changed in the keys of its clip (shapes_2d), not by an effect on the whole clip nor
	 * by a move of the clip on the time lines ("Haz que el texto Bienvenue venga hacia el espectador": move_clip 0.9996;
	 * "Fai diventare rosso il testo Bienvenue": processor, h3 / h4 of the tutorials)
	 */
	/** The audio line / track in the 6 languages */
	static final Pattern AUDIO_LINE_WORDS = Pattern.compile("(?i)\\b(audio (line|track)|sound (line|track)|piste (audio|son)|ligne (audio|son)|ton ?spur|audio ?spur|"
			+ "pista de (audio|sonido)|línea de (audio|sonido)|traccia (audio|sonora)|linea (audio|sonora)|faixa de (á|a)udio|linha de (á|a)udio|pista de (á|a)udio)\\b",
			Pattern.UNICODE_CASE);

	/** The name written right after the word project / named / called (the split writes English) */
	static final Pattern PROJECT_NAMED = Pattern.compile("\\b(?:project|named|called|projet|nommé|appelé|projekt|namens|proyecto|llamado|progetto|chiamato|projeto|chamado)\\s+[\"«“']?([\\p{Lu}\\p{N}][\\p{L}\\p{N}_\\-]*)", Pattern.UNICODE_CASE);
	/** Words after "project" that are no name */
	static final Pattern PROJECT_NAME_NOT = Pattern.compile("(?i)(named|called|file|folder|as|with|and|the|a|an|now|again)");

	/** The words of a creation in the 6 languages (a request that makes a NEW thing; not the verbs of any change: make, fais, haz...) */
	static final Pattern CREATE_WORDS = Pattern.compile("\\b(create|build|new|another|crée|créer|construis|nouveau|nouvelle|autre|"
			+ "erstelle\\w*|baue?|neue?[nmrs]?|weitere\\w*|crea|crear|construye|nuevo|nueva|otro|otra|"
			+ "costruisci|nuovo|nuova|altro|altra|cria|criar|constrói|novo|nova|outro|outra)\\b",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/**
	 * A 3D model of the project named by the words of the user, nothing new asked: a change of it (edit_3d), not a new
	 * model. "Lege das Video des Sees als Textur auf den Würfel" (the media Cube) was split by the 2B into "Create a video
	 * with the texture of the lake on the cube", whose action was a new 3D model (t3 of the tutorials, 4 models): the word
	 * "Würfel" chosen as the media Cube (0.97, WORD SENSE), the split wrote "create"
	 */
	void existingModelAction(Part aP,String aTask,String aPrompt) {
		if(aP.probs == null || aP.probs.isEmpty() || !"build_3d_model".equals(top(aP.probs)) || aPrompt == null || CREATE_WORDS.matcher(aPrompt).find()) {
			return;
		}
		try {
			for(String aText : new String[] {aPrompt, aTask}) {
				for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
					if(aM.label.node.type.equals("media") && aM.label.node.props.getOrDefault("kind", "").startsWith("3D model")) {
						Assistant.log("PLAN", "AN EXISTING 3D MODEL NAMED, NOTHING NEW ASKED: build_3d_model -> edit_3d ("+aM.label.node.name+": "+aTask+")");
						aP.probs = new LinkedHashMap<String,Double>(Map.of("edit_3d", 1.0));
						return;
					}
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	void shapeNamedAction(Part aP,String aTask) {
		if(aP.probs == null || aP.probs.isEmpty() || !CONTENT_ACTIONS.contains(top(aP.probs))) {
			return;
		}
		try {
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aTask, null, world).mentions) {
				if("shape-text".equals(aM.label.source)) {
					Assistant.log("PLAN", "A SHAPE OF A SHAPES CLIP NAMED BY ITS TEXT: "+top(aP.probs)+" -> shapes_2d ("+aTask+")");
					aP.probs = new LinkedHashMap<String,Double>(Map.of("shapes_2d", 1.0));
					return;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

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
		//The thing the task names is a shapes clip (its text, its name) and no 3D model: not a change of a 3D object ("Haz que el
		//texto Bienvenue venga hacia el espectador": edit_3d chosen for the 2D text, h3 of the tutorials)
		if(aL.containsKey("edit_3d")) {
			Set<String> aNamed = mediasNamedIn(aTask);
			boolean aShapesNamed = false, aModelNamed = false;
			for(Ent aM : aMedias) {
				if(aNamed.contains(aM.name)) {
					aShapesNamed |= aM.kind.startsWith("shapes");
					aModelNamed |= aM.kind.startsWith("3D model");
				}
			}
			if(aShapesNamed && !aModelNamed) {
				Assistant.log("PLAN", "A SHAPES CLIP NAMED, NO 3D MODEL: edit_3d not offered ("+aTask+")");
				aL.remove("edit_3d");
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

	/**
	 * What ONCE and the repeats compare: the action, but the creation of a project and a save are two uses of save_project
	 * ("Cria o projeto Praia com fundo azul e guarda": the save at the end took save_project, the creation went to the
	 * executor as "other" or "add_color_clip" for the four models, the 4B then saved the project under the name "guarda")
	 */
	static String onceKey(Part aP,String aAction) {
		return "save_project".equals(aAction) && aP.createsProject ? "new_project" : aAction;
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
			String aKey = onceKey(aParts.get(aI), aA);
			for(int j = 0;j < aI;j++) {
				boolean aSame = aKey.equals(onceKey(aParts.get(j), aCur[j]));
				aTaken |= ONCE.contains(aA) && aSame;
				aRepeated |= aSame;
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
		String aCtx = "Request of the user (its other parts are done apart): "+aPrompt+"\nTask: "+aP.text+knowledge(aP.text, aPrompt);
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
				if(aName != null && !aP.text.toLowerCase().contains(aName.toLowerCase())) {
					//A name only from the words of the task (the split keeps names as written): the save at the end of
					//"Cria o projeto Praia com fundo azul e guarda" was saved under the name "guarda", a word of the request
					Assistant.log("PLAN", "NAME NOT IN THE TASK, NOT USED: "+aName+" ("+aP.text+")");
					aName = null;
				}
				if(aName == null) {
					//The name right after "project" / "named" in the words of the task ("create a new project named Montagne":
					//the 2B answered NONE, the project saved without its name, f1 of the tutorials)
					Matcher aPm = PROJECT_NAMED.matcher(aP.text);
					if(aPm.find() && !PROJECT_NAME_NOT.matcher(aPm.group(1)).matches()) {
						aName = aPm.group(1);
						Assistant.log("PLAN", "NAME OF THE PROJECT AFTER ITS WORD: "+aName+" ("+aP.text+")");
					}
				}
				aL.add(aName == null ? step("save_project") : step("save_project_as", "name", aName));
				aP.expectProject = aName;
				return aL;
			}
			case "add_media": {
				//A file whose name is that of a media of the library: it is there, nothing to import. Mistral Small 4 cut "Mets
				//Forest.mp4 dans la timeline" (Forest.mp4 in the library) into "open the project containing Forest.mp4" (decided
				//add_media) / "add the file Forest.mp4 to the timeline": the first went to the executor, two attempts for
				//nothing (m08 of the real benches)
				for(Ent aMe : world.medias()) {
					if(aMe.name.matches(".+\\.[A-Za-z0-9]{2,5}") && Pattern.compile("(?<![\\w.])"+Pattern.quote(aMe.name)+"(?![\\w.])").matcher(aP.text).find()
							&& !Pattern.compile("[/\\\\~]").matcher(aP.text).find()) {
						if(timeLinesNamed(aP.text) || lineNamed(aP.text)) {
							//The task also puts it on the time lines: that is what is left to do
							Assistant.log("PLAN", "FILE ALREADY IN THE LIBRARY: "+aMe.name+" ("+aP.text+"): put on the time lines, nothing to import");
							aP.probs = new LinkedHashMap<String,Double>(aP.probs);
							aP.probs.put("add_to_timeline", Math.max(aP.probs.getOrDefault("add_to_timeline", 0.0), aP.probs.getOrDefault("add_media", 1.0)));
							aP.action = "add_to_timeline";
							addedMedia = aMe.name;
							return steps(aP, aPrompt);
						}
						Assistant.log("PLAN", "FILE ALREADY IN THE LIBRARY: "+aMe.name+" ("+aP.text+"): nothing to import");
						return aL;
					}
				}
				if(!fileNamed(aP.text) && !fileNamed(aPrompt)) {
					//No file named: a project (or a folder) named, its file chosen by the code; else the executor finds it
					return projectImport(aCtx, aP, aPrompt);
				}
				String aPath = extract(aCtx, "the path or the name of the file, exactly as written");
				if(aPath == null) {
					return null;
				}
				//Words before the path taken with it ("MPO ~/Photos/....mpo": the file not found, p6 of the tutorials for two models)
				if(aPath.matches("(?s)\\S.*?\\s+(~|/)\\S.*")) {
					String aCut = aPath.replaceFirst("(?s)^.*?\\s+(?=(~|/)\\S)", "");
					Assistant.log("PLAN", "WORDS BEFORE THE PATH DROPPED: "+aPath+" -> "+aCut);
					aPath = aCut;
				}
				if(addedFiles.contains(new java.io.File(aPath).getName())) {
					//Imported by a task before of this request (the other eye of a pair, the same file named again): done
					Assistant.log("PLAN", "FILE ALREADY IMPORTED BY THIS REQUEST: "+aPath);
					return aL;
				}
				String aLayout = layoutNamed(aP.text, aPrompt);
				//An MPO or a JPS has its own layout (read so whatever the layout given): not asked ("the photo MPO" took the
				//anaglyph, p6 of the tutorials)
				if(aPath.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(mpo|jps)\\s*$")) {
					aLayout = "parallel";
					Assistant.log("PLAN", "FILE OF ITS OWN STEREO LAYOUT (MPO / JPS): "+aPath);
				}
				LinkedHashMap<String,String> aLs0 = layoutsFor(aPath, aP.text+"\n"+aPrompt);
				if(aLayout == null && aLs0.containsKey("2d") && !STEREO_WORDS.matcher(aP.text+"\n"+aPrompt).find()) {
					//No word of a stereo layout: an ordinary 2D file (t2 of the tutorials: "add the video ~/Videos/Lac miroir alpin_2.mp4
					//to the media list" imported as an anaglyph, 0.98 in one order of the options, 0.28 in the other)
					aLayout = "2d";
					Assistant.log("PLAN", "NO WORD OF A STEREO LAYOUT: 2d ("+aPath+")");
				}
				if(aLayout == null) {
					LinkedHashMap<String,String> aLs = aLs0;
					aLayout = aLs.size() == 1 ? aLs.keySet().iterator().next() : best(aCtx+"\nFile: "+aPath, "Which layout has the file?", aLs);
				}
				if("left_right".equals(aLayout)) {
					//Two files, one per eye: both given to the step (the chooser of the right view opens after the left one)
					String[] aLR = leftRight(aP.text+"\n"+aPrompt, aPath);
					if(aLR == null) {
						return null;
					}
					aL.add(step("add_media", "layout", aLayout, "path", aLR[0], "right", aLR[1]));
					addedMedia = new java.io.File(aLR[0]).getName()+" / "+new java.io.File(aLR[1]).getName();
					addedFiles.add(new java.io.File(aLR[0]).getName());
					addedFiles.add(new java.io.File(aLR[1]).getName());
					aP.expectMedia = true;
					aL.addAll(alsoOnLines(aCtx, aPrompt, aP, addedMedia, false));
					return aL;
				}
				aL.add(step("add_media", "layout", aLayout, "path", aPath));
				addedMedia = new java.io.File(aPath).getName();
				addedFiles.add(addedMedia);
				aP.expectMedia = true;
				aL.addAll(alsoOnLines(aCtx, aPrompt, aP, addedMedia, "sound".equals(aLayout)));
				return aL;
			}
			case "add_background":
			case "add_color_clip": {
				//The color named by the words (the palette in the 6 languages, AssistantGraph): the 2B chose Black for "a white
				//background"; else a choice
				String aColor = colorNamed(aCtx, aP.text);
				if(aColor == null) {
					aColor = best(aCtx, "Which color is asked (black when none is said)?", colors());
				}
				aL.add(step(aP.action, "color", aColor));
				return aL;
			}
			case "add_to_timeline": {
				String aName = addedMedia;
				if(aName != null && namesOtherMedia(aP.text, aName)) {
					//The task names another media of the project than the one a task before imported or made
					aName = null;
				}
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
				//Each line by its name and its place, the line of the clip too: offered as "the same line (V4)" without its
				//name, the clip already on the new line on top (n02 / n03 of the real benches, a request cut finer) was
				//moved to V1 for "put Forest.mp4 on the new line above everything"
				LinkedHashMap<String,String> aLines = new LinkedHashMap<String,String>();
				List<Ent> aStack = new ArrayList<Ent>();
				for(Ent aTL : world.lines()) {
					if(aTL.audio == aC.audio) {
						aStack.add(aTL);
					}
				}
				int aMin = Integer.MAX_VALUE, aMax = Integer.MIN_VALUE;
				for(Ent aTL : aStack) {
					aMin = Math.min(aMin, aTL.index);
					aMax = Math.max(aMax, aTL.index);
				}
				//and the clips it holds: "Mets la plage sur la même ligne que la couleur" (t13), the lines without their clips,
				//V3 0.654 against V1 0.544 asked line by line (the 4B 4 bits on 2.0.159)
				List<Ent> aAllClips = world.clips();
				for(Ent aTL : aStack) {
					List<String> aHeld = new ArrayList<String>();
					for(Ent aCl : aAllClips) {
						if(aTL.name.equals(aCl.line) && !aCl.name.equals(aC.name)) {
							aHeld.add(aCl.name);
						}
					}
					aLines.put(aTL.name, "line "+aTL.name+(aStack.size() > 1 && aTL.index == aMax ? ", the top one, above all the others" : "")
							+(aStack.size() > 1 && aTL.index == aMin ? ", the bottom one" : "")+(newLinesNow.contains(aTL.name) ? ", the NEW line made by this request" : "")
							+(aTL.name.equals(aC.line) ? ", where the clip is now" : "")
							+(aHeld.isEmpty() ? (aTL.name.equals(aC.line) ? "" : ", empty") : ", the line of "+String.join(", ", aHeld)));
				}
				String aTo;
				if(aP.clipOf != null) {
					//A clip this request just put on a line (ALREADY PLACED BY THIS REQUEST): its line was chosen by that task from the
					//words of the user; a later task only places it in time or gives it its fades. "Add the 3D clip to V1 with a 1s
					//fade-in overlapping the V2 clip on its fade-out": the line of the clip of reference, V2, was taken for its
					//destination (0.89), the logo moved from V1 to V2 (j01 of Qwen3-VL-4B Q8_0 and bf16)
					Assistant.log("PLAN", "LINE KEPT: the clip was put on "+aC.line+" by this request ("+aP.text+")");
					aTo = aC.line;
				}
				else if(!lineNamed(aPrompt) && !USER_PLACE_WORDS.matcher(aPrompt).find()) {
					//No line nor place in the words of the user: the line of the English task was written by the split. "Fais
					//commencer le logo à 0 seconde" split "Move the logo to the line V1 at 0 s" (its example "move the 3D clip to the
					//line V1 at 0 s" copied): the logo moved under the video, invisible (t10)
					Assistant.log("PLAN", "NO LINE NAMED BY THE WORDS OF THE USER: the clip stays on "+aC.line+" ("+aP.text+")");
					aTo = aC.line;
				}
				else {
					aTo = best(aCtx+"\nThe clip is now on the line "+aC.line, "On which line must the clip go?", aLines);
				}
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
				aP.expectHas.add(", line "+(aLines.containsKey(aTo) ? aTo : aC.line)+",");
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
				//A cross-fade between two clips: the later one on a line above the other, starting before its end by the
				//duration, with a fade in as long (k3 of the tutorials: "a cross-fade of one second between the gnome photo
				//and the clown photo" gave the clown, on the same line right after the gnome, a fade in from black)
				if(namesNode(aP.text, "concept:cross_fade") || namesNode(aPrompt, "concept:cross_fade")) {
					List<Map<String,Object>> aX = crossFadeSteps(aCtx, aP);
					if(aX != null) {
						return aX;
					}
				}
				Ent aC = clip(aCtx, "Which clip gets the fade?");
				if(aC == null) {
					return null;
				}
				LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
				aKinds.put("ClipFadeIn", "fade in, at the start (appears)");
				aKinds.put("ClipFadeOut", "fade out, at the end (disappears)");
				String aKind = best(aCtx, "Which fade is asked?", aKinds);
				//The fade named ("the duration of the fade in seconds" was read "of the fade in": the 2 s of a fade out
				//refused, 1 s typed)
				Double aS = number(aCtx, "the duration of the "+("ClipFadeIn".equals(aKind) ? "fade in" : "fade out")+", in seconds (1 when none is said)");
				aL.add(step("select_clip", "name", aC.name, "line", aC.line));
				//A fade that overlaps another clip is a cross-fade: its clip starts where the task places it ("add a 1s fade-in
				//overlapping the V2 clip on its fade-out", split from the placement of the clip: the clip stayed at 0 s)
				Double aStart = OVERLAP_WORDS.matcher(aP.text).find() ? relativeStart(aCtx, aC.name) : null;
				if(aStart != null) {
					aL.add(step("type", "key", "ClipStartTime", "text", clock(aStart)));
				}
				double aFd = aS == null || aS <= 0 ? 1 : aS;
				aL.add(step("type", "key", aKind, "text", clock(aFd)));
				//Checked by the code on the state (d02 of the help bench: a fade in typed, "not confirmed" by the model)
				aP.expectClip = aC.name;
				aP.expectHas.add(("ClipFadeIn".equals(aKind) ? "fade in " : "fade out ")+fmt1(aFd)+" s");
				if(aStart != null) {
					aP.expectHas.add(String.format(java.util.Locale.ROOT, ", %.1f-", aStart));
				}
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
				return edit3DSteps(aCtx, aP, aPrompt);
			case "build_3d_model":
				return build3DSteps(aCtx, aP, aPrompt);
			case "shapes_2d":
				return shapes2DSteps(aCtx, aP, aPrompt);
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
		return projectImport(aCtx, aP, null);
	}

	/** aPrompt: the request, to put the file on the time lines too when it asks it (null: the import only, the coder) */
	List<Map<String,Object>> projectImport(String aCtx,Part aP,String aPrompt) throws Exception {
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
		aL.addAll(alsoOnLines(aCtx, aPrompt, aP, addedMedia, "sound".equals(aLayout)));
		return aL;
	}

	/** The colors the reds of an anaglyph may take (ColorAdapter): value of the list, its words in the 6 languages */
	static final String[][] ADAPT_PRESETS = {
			{"Brown", "brown|brun|brune|marron|braun\\w*|marr[oó]n|marrone|castanh\\w*"},
			{"Orange", "orange|naranja|arancion\\w*|laranja"},
			{"Yellow", "yellow|jaune|gelb\\w*|amarill\\w*|giall\\w*|amarel\\w*"},
			{"Purple", "purple|violet|violett\\w*|morad\\w*|viola|roxo|roxa"},
			{"Magenta", "magenta"},
			{"LightGray", "light gr[ae]y|gris clair|hellgrau\\w*|gris claro|grigio chiaro|cinzento claro"},
			{"DarkGray", "dark gr[ae]y|gris (sombre|foncé)|dunkelgrau\\w*|gris oscuro|grigio scuro|cinzento escuro"},
			{"Gray", "gr[ae]y|gris|grau\\w*|grigio|cinzent\\w*"},
	};

	/**
	 * Whether the words of the user for a part name a node: its task, and for a request of ONE task the request itself (the
	 * split rewrites the words: "Rimpicciolisci il video..." became "place the trimmed video in the top-left corner", the
	 * size lost, a3 of the tutorials for 5 models)
	 */
	boolean userNames(Part aP,String aNode) {
		return namesNode(aP.text, aNode) || taskCount <= 1 && lastPrompt != null && !lastPrompt.equals(aP.text) && namesNode(lastPrompt, aNode);
	}

	/** The task, and the request of the user when it is the only task (see userNames()) */
	String userText(Part aP) {
		return taskCount <= 1 && lastPrompt != null && !lastPrompt.equals(aP.text) ? aP.text+"\n"+lastPrompt : aP.text;
	}

	/** The one effect (proc:X of the graph) the words of aText name, else null (none, several, or a setting of the code named) */
	String effectNamed(String aText) {
		if(GRAPH.equals("off") || aText == null) {
			return null;
		}
		try {
			Set<String> aS = new java.util.LinkedHashSet<String>();
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
				if(aM.label.node.id.startsWith("proc:")) {
					aS.add(aM.label.node.id.substring(5));
				}
				else if(aM.label.node.id.startsWith("setting:")) {
					//A setting the code sets is named ("colder" = ColorTemperature, whatever effect is linked besides)
					return null;
				}
			}
			return aS.size() == 1 ? aS.iterator().next() : null;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	/** A processor: the clip, the processor, then its setting (direction, amplitude, value simulated when possible) */
	List<Map<String,Object>> processorSteps(String aCtx,Part aP) throws Exception {
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		//The one effect the words of the task name (graph: "frame around" = Framing, "green background" = Chromakey): not
		//one the code sets, the executor does it (k1 / k2 of the tutorials: chosen among the effects the code knows, the
		//nearest was taken, an alignment for a frame, a saturation for a green screen); one the code sets stays the choice of the model
		//(the words linked to it may be wrong: "más nítida" = Volume)
		String aNamed = effectNamed(aP.text);
		//A request of one task: the words of the user too (the split rewrote "Adapt the reds of the sweater to brown for the
		//anaglyph" as "Adjust the red channel...": the ColorAdapter its words name lost, HueSaturation taken by 6 models of
		//the tutorials, i0)
		if(aNamed == null && taskCount <= 1 && lastPrompt != null) {
			aNamed = effectNamed(lastPrompt);
		}
		if(aNamed != null && !PROCESSORS.containsKey(aNamed)) {
			//Added by the code with its default settings (a frame, a green key): the executor, whose card lists the effects
			//the code knows, selected the clip, then asked how (k1 / k2 of the tutorials)
			Ent aC0 = clip(aCtx, "Which clip must be changed?");
			if(aC0 == null) {
				Assistant.log("PLAN", "EFFECT NAMED BY THE WORDS, NOT SET BY THE CODE: "+aNamed+" -> executor: "+aP.text);
				return null;
			}
			Assistant.log("PLAN", "EFFECT NAMED BY THE WORDS, ADDED WITH ITS DEFAULT SETTINGS: "+aNamed+" on "+aC0.name+" ("+aP.text+")");
			aL.add(step("add_processor", "name", aNamed, "clip", aC0.name));
			if("ColorAdapter".equals(aNamed)) {
				//The color the reds (and the cyans) of the anaglyph take, when the words name one ("the reds in brown"):
				//chosen in its list by its value (Brown...), its texts being translated
				String aWords = aP.text+" "+(lastPrompt == null ? "" : lastPrompt);
				for(String[] aPr : ADAPT_PRESETS) {
					if(Pattern.compile("\\b("+aPr[1]+")\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(aWords).find()) {
						aL.add(step("select", "key", "AdaptRedPreset", "item", aPr[0]));
						Assistant.log("PLAN", "COLOR OF THE REDS OF THE ANAGLYPH NAMED BY THE WORDS: "+aPr[0]);
						break;
					}
				}
			}
			aP.expectClip = aC0.name;
			aP.expectHas.add(aNamed);
			return aL;
		}
		Ent aC = clip(aCtx, "Which clip must be changed?");
		if(aC == null) {
			return null;
		}
		String aProc = best(aCtx, "Which effect (processor) does the task need?", PROCESSORS);
		//An effect a task before of this request added to this clip: changed, never a second one. Mistral Small 4 cut "Rendi
		//la spiaggia più fredda, più blu" into "make the beach colder" / "add a blue tint to the beach": a second
		//ColorTemperature was added on the beach (8000 K, then 9000 K over it; e09 of the real benches); the same for two
		//settings of one effect said apart ("make the photo smaller" / "put it in a corner": two Placers)
		String aEff = aC.name+"|"+aC.line+"|"+aProc;
		Set<String> aMadeHere = effectsNow.get(aEff);
		//An effect the clip already has (a project saved with it, a request before): changed, never a second one (s4 of the
		//tutorials: "mute the music" after "lower the music" added a second Volume on it)
		//(StereoAligner is on every clip: never added, its own changed)
		boolean aHasIt = "StereoAligner".equals(aProc) || aC.extra != null && java.util.Arrays.asList(aC.extra.replaceAll(".*effects ", "").split("[ ,]+")).contains(aProc);
		if(aMadeHere == null && aHasIt) {
			effectsNow.put(aEff, aMadeHere = new java.util.HashSet<String>());
			Assistant.log("PLAN", "EFFECT ALREADY ON THE CLIP: "+aProc+" of "+aC.name+", changed, no second one ("+aP.text+")");
			aL.add(step("select_clip", "name", aC.name, "line", aC.line));
		}
		else if(aMadeHere == null) {
			effectsNow.put(aEff, aMadeHere = new java.util.HashSet<String>());
			aL.add(step("add_processor", "name", aProc, "clip", aC.name));
		}
		else {
			Assistant.log("PLAN", "EFFECT ADDED BY A TASK BEFORE OF THIS REQUEST: "+aProc+" of "+aC.name+", changed, no second one ("+aP.text+")");
			aL.add(step("select_clip", "name", aC.name, "line", aC.line));
		}
		if("Speed".equals(aProc)) {
			Double aPct = number(aCtx, "the speed in percent of the normal speed (half = 50, twice as fast = 200, slow motion = 50)");
			aL.add(step("type", "key", "SpeedPercent", "text", ""+Math.round(aPct == null ? 50 : Math.max(10, Math.min(800, aPct))), "processor", aProc));
			return aL;
		}
		if("Cropper".equals(aProc)) {
			//Its default crops nothing (p3 of the tutorials: "crop the edges of the photo" added it, nothing changed): a margin
			//of CROP_MARGIN cut on each edge of both views (the sliders: left / right of each view, top, bottom)
			int m = CROP_MARGIN;
			for(String[] aKV : new String[][] {{"CropLeftL", ""+m}, {"CropLeftR", ""+m}, {"CropRightL", ""+(10000-m)}, {"CropRightR", ""+(10000-m)},
					{"CropTop", ""+(10000-m)}, {"CropBottom", ""+m}}) {
				aL.add(step("set_value", "key", aKV[0], "value", aKV[1], "processor", aProc));
			}
			aP.expectClip = aC.name;
			aP.expectHas.add(aProc);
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
			//The one setting the words of the task name (a direction or an end of it): taken without asking (a3 of the
			//tutorials: "reduce the video size" got PlaceY, 0.78 asked per option, the corner of the request in its context)
			List<String> aNamedK = new ArrayList<String>();
			for(Setting aX : aSets) {
				if(userNames(aP, "setting:"+aX.key+"-") || userNames(aP, "setting:"+aX.key+"+") || userNames(aP, "setting:"+aX.key+"0")) {
					aNamedK.add(aX.key);
				}
			}
			//A size and a corner said together (a3: "Rimpicciolisci il video e mettilo nell'angolo in alto a sinistra"): the
			//size is the setting, the corner is set below with it
			if("Placer".equals(aProc) && aNamedK.contains("PlaceS") && CORNER_WORDS.matcher(userText(aP)).find()) {
				aNamedK.retainAll(List.of("PlaceS"));
			}
			String aK;
			if(aNamedK.size() == 1) {
				aK = aNamedK.get(0);
				Assistant.log("PLAN", "SETTING NAMED BY THE WORDS: "+aK+" ("+aP.text+")");
			}
			else {
				aK = best(aCtx, "Which setting does the task change?", aOpts);
			}
			for(Setting aX : aSets) {
				if(aX.key.equals(aK)) {
					aS = aX;
				}
			}
		}
		//A corner of the frame (Placer): its two settings at once, their signs from the words (a3 of the tutorials: "in the
		//top left corner" set PlaceY 3000 only, the place on X lost: one setting per task)
		if("Placer".equals(aProc) && CORNER_WORDS.matcher(userText(aP)).find()) {
			String aT = CORNER_WORDS.matcher(aP.text).find() ? aP.text.toLowerCase() : userText(aP).toLowerCase();
			boolean aLeft = LEFT_WORDS.matcher(aT).find(), aRight = RIGHT_WORDS.matcher(aT).find();
			boolean aTop = TOP_WORDS.matcher(aT).find(), aBottom = BOTTOM_WORDS.matcher(aT).find();
			int aX = aLeft && !aRight ? -CORNER_VALUE : CORNER_VALUE, aY = aBottom && !aTop ? -CORNER_VALUE : CORNER_VALUE;
			Assistant.log("PLAN", "CORNER OF THE FRAME NAMED BY THE WORDS: PlaceX "+aX+", PlaceY "+aY+" ("+aP.text+")");
			toCheck.add(new String[] {(String)aC.name, aProc, aP.text});
			aMadeHere.add("setting:PlaceX"+(aX < 0 ? "-" : "+"));
			aMadeHere.add("setting:PlaceY"+(aY < 0 ? "-" : "+"));
			aL.add(step("set_value", "key", "PlaceX", "value", ""+aX, "processor", aProc));
			aL.add(step("set_value", "key", "PlaceY", "value", ""+aY, "processor", aProc));
			if(!"PlaceS".equals(aS.key)) {
				return aL;
			}
		}
		//Partly, or to an end of the setting ("mute", "black and white": the steps of a change gave gain 5000,
		//saturation -500)
		LinkedHashMap<String,String> aHow = new LinkedHashMap<String,String>();
		aHow.put("partly", "changed by some amount, more or less");
		aHow.put("none", "removed completely, to nothing, to zero (mute, silent, black and white, no color at all)");
		String aSet = aCtx+"\nSetting: "+aS.less+" / "+aS.more;
		String aEnd;
		if(userNames(aP, "setting:"+aS.key+"0")) {
			//The words of the task name the end of that setting ("mute", "black and white", vocabulary.md): decided by
			//the code. "Mute the music" (e14 of the 4B on 2.0.154): "removed completely" 0.99998 in one order, 0.5 / 0.5 in
			//the other, 0.75 on average under END_P, and the gain set to 20 %
			Assistant.log("PLAN", "END OF THE SETTING NAMED BY THE WORDS: "+aS.key+" ("+aP.text+")");
			aEnd = "none";
		}
		else {
			Map<String,Double> aEnds = decideBoth(aSet, "How far does the task change this setting?", aHow);
			//An end only when sure (the 2B chose an end for "lower the volume": 0)
			//(an option "to the maximum" drew the 4B for "black and white" and "more contrast": removed)
			aEnd = aEnds.get("none") >= END_P ? "none" : "partly";
		}
		if(!"partly".equals(aEnd)) {
			//"none" = the end of "less", "maximum" = the end of "more"
			boolean aLow = "none".equals(aEnd) == (aS.sign > 0);
			if(sameChangeHere(aMadeHere, "setting:"+aS.key+"0", aP)) {
				return new ArrayList<Map<String,Object>>();
			}
			aP.text += " ["+aEnd+"]";
			toCheck.add(new String[] {(String)aC.name, aProc, aP.text});
			aL.add(step("set_value", "key", aS.key, "value", ""+Math.round(aLow ? aS.min : aS.max), "processor", aProc));
			return aL;
		}
		//Its direction, between its two meanings described, then how much (a scale of 6 levels around "warmer (cooler =
		//less)" gave "cooler" = warmer)
		LinkedHashMap<String,String> aDirs = new LinkedHashMap<String,String>();
		aDirs.put("less", aS.less);
		aDirs.put("more", aS.more);
		double aDir = "less".equals(best(aSet, "In which direction does the task change it?", aDirs)) ? -1 : 1;
		if(sameChangeHere(aMadeHere, "setting:"+aS.key+(aDir < 0 ? "-" : "+"), aP)) {
			return new ArrayList<Map<String,Object>>();
		}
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
		aL.add(step("set_value", "key", aS.key, "value", ""+Math.round(Math.max(aS.min, Math.min(aS.max, aValue))), "processor", aProc));
		return aL;
	}

	/**
	 * The setting aNode ("setting:K+" / "K-" / "K0") of an effect is already set that way by a task before of this request
	 * (aMadeHere, effectsNow): the same change said again ("colder" then "bluer"), nothing to do; else noted
	 */
	boolean sameChangeHere(Set<String> aMadeHere,String aNode,Part aP) {
		if(aMadeHere.contains(aNode)) {
			Assistant.log("PLAN", "THE SAME SETTING CHANGED THE SAME WAY BY A TASK BEFORE: "+aNode+" ("+aP.text+"): done by it");
			return true;
		}
		aMadeHere.add(aNode);
		return false;
	}

	/**
	 * A media put on the time lines: on the line asked (select_line first) when the task names one, on a NEW line when
	 * the task asks for one (between two lines, on top, at the bottom: add_line adds a line just above the selected one),
	 * at the time asked. aP (null: none): the result is expected on that line
	 */
	List<Map<String,Object>> onLine(String aCtx,String aName,Part aP) throws Exception {
		boolean aSound = false;
		for(Ent aMe : world.medias()) {
			if(aMe.name.equals(aName)) {
				aSound = aMe.kind != null && aMe.kind.startsWith("sound");
			}
		}
		return onLine(aCtx, aName, aP, aSound);
	}

	/**
	 * A file imported by a task (add_media): does the request also put it on the time lines in the same task? The split
	 * often writes one line for both ("Aggiungi il video X e mettilo nella timeline" -> "add the video X to the timeline":
	 * the import alone was done by the four models measured on the real benches, m06); asked by wantsOnLines() (a choice
	 * between the two readings, none when a later task places it), then the steps of onLine() (line, start, fades)
	 */
	List<Map<String,Object>> alsoOnLines(String aCtx,String aPrompt,Part aP,String aName,boolean aSound) throws Exception {
		if(aPrompt == null || !wantsOnLines(aPrompt, "media", aP)) {
			return new ArrayList<Map<String,Object>>();
		}
		Assistant.log("PLAN", "IMPORTED AND PUT ON THE TIME LINES: "+aName);
		return onLine(aCtx, aName, aP, aSound);
	}

	/** onLine() with the kind of the media known (a file not imported yet is not in the world) */
	List<Map<String,Object>> onLine(String aCtx,String aName,Part aP,boolean aSound) throws Exception {
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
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
		Matcher aReqM = Pattern.compile("Request of the user[^:\\n]*: (.*)").matcher(aCtx);
		String aLine;
		if(!aPlaced && !lineNamed(aTaskEn) && !(aReqM.find() && lineNamed(aReqM.group(1)))) {
			//No line in the words (V1, the audio line, a track, a new line, above...): the line is not chosen. Asked, the
			//model took one anyway ("mettilo nella timeline": V2 0.71, "none" 0.0003)
			Assistant.log("PLAN", "NO LINE NAMED BY THE WORDS: "+aTaskEn);
			aLine = "none";
		}
		else if(aSound && !aPlaced && aN == 1 && AUDIO_LINE_WORDS.matcher(aTaskEn+"\n"+aCtx).find() && !Pattern.compile("\\b[VA]\\d+\\b").matcher(aTaskEn).find()) {
			//A sound "on the audio line / track" and only one audio line: that one, not asked (s1 of the tutorials: "en la pista de
			//audio", the 2B answered by the place of its option, none 0.94 / A1 0.71)
			aLine = aStack.get(0).name;
			Assistant.log("PLAN", "THE ONLY AUDIO LINE, NAMED BY ITS KIND: "+aLine);
		}
		else {
			aLine = best(aCtx, "On which line must the media go?", aLines);
		}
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
			newLinesNow.add(aOn);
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
		else if(aP != null && aOn == null && aP.expectClip == null && world.clips().stream().noneMatch(c -> c.name.equals(aName))) {
			//No line said, the media without clip before: its clip after the steps is the change (p2 of the tutorials: "put
			//the stereo photo in the timeline" done, judged 0.48 by the model and reported "not confirmed")
			aP.expectClip = aName;
			if(aS != null && aS >= 0) {
				aP.expectHas.add(String.format(java.util.Locale.ROOT, ", %.1f-", aS));
			}
			aP.expectHas.addAll(aHas);
		}
		return aL;
	}

	//The words of a task that places a clip relative to another one (the split writes English)
	//A fade that overlaps another clip (a cross-fade): a place of its clip, not only a fade ("at the end" is not one)
	static final Pattern OVERLAP_WORDS = Pattern.compile("\\b(overlap\\w*|cross-?fad\\w*)\\b", Pattern.CASE_INSENSITIVE);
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

	/**
	 * The steps of a cross-fade: the two clips chosen (the earlier A, the later B), B starting at the end of A minus the
	 * duration, on a line above A (the line just above when it is free then, else a new line added above A), with a fade in
	 * as long; B on a line below A: A fades out over it. Checked by the code on B. null: fewer than two video clips
	 */
	List<Map<String,Object>> crossFadeSteps(String aCtx,Part aP) throws Exception {
		List<Ent> aClips = new ArrayList<Ent>();
		for(Ent aX : world.clips()) {
			if(!aX.audio) {
				aClips.add(aX);
			}
		}
		if(aClips.size() < 2) {
			return null;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		Map<String,Ent[]> aPairs = new HashMap<String,Ent[]>();
		for(Ent aA : aClips) {
			for(Ent aB : aClips) {
				if(aA == aB || aB.start < aA.start || aB.start == aA.start && aClips.indexOf(aB) < aClips.indexOf(aA) || aPairs.size() >= 12) {
					continue;
				}
				String aK = aA.name+" -> "+aB.name+" ("+aA.line+" "+fmt1(aA.start)+"-"+fmt1(aA.end)+" s, "+aB.line+" "+fmt1(aB.start)+"-"+fmt1(aB.end)+" s)";
				aOpts.put(aK, "from "+aA.label()+" into "+aB.label());
				aPairs.put(aK, new Ent[] {aA, aB});
			}
		}
		Ent[] aAB = aPairs.size() == 1 ? aPairs.values().iterator().next() : aPairs.get(best(aCtx, "Between which two clips is the cross-fade?", aOpts));
		if(aAB == null) {
			return null;
		}
		Ent aA = aAB[0], aB = aAB[1];
		Double aD = number(aCtx, "the duration of the cross-fade, in seconds (1 when none is said)");
		double aDur = aD == null || aD <= 0 ? 1 : aD;
		double aStart = Math.max(0, aA.end-aDur);
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		String aLine = aB.line;
		if(aB.index < aA.index) {
			//The later clip below: the earlier one fades out over it
			aL.add(step("select_clip", "name", aB.name, "line", aB.line));
			aL.add(step("type", "key", "ClipStartTime", "text", clock(aStart)));
			aL.add(step("select_clip", "name", aA.name, "line", aA.line));
			aL.add(step("type", "key", "ClipFadeOut", "text", clock(aDur)));
			aP.expectClip = aA.name;
			aP.expectHas.add("fade out "+fmt1(aDur)+" s");
			Assistant.log("CROSS-FADE", aP.text+": "+aB.name+" at "+fmt1(aStart)+" s below, "+aA.name+" fades out "+fmt1(aDur)+" s");
			return aL;
		}
		if(aB.index == aA.index) {
			//The line just above A, free during the new place of B; else a new line above A
			String aAbove = null;
			for(Ent aTL : world.lines()) {
				if(!aTL.audio && aTL.index == aA.index+1) {
					aAbove = aTL.name;
				}
			}
			double aEnd = aStart+(aB.end-aB.start);
			boolean aFree = aAbove != null;
			for(Ent aX : aClips) {
				if(aAbove != null && aAbove.equals(aX.line) && aX.start < aEnd && aX.end > aStart) {
					aFree = false;
				}
			}
			if(!aFree) {
				aL.add(step("select_line", "line", aA.line));
				aL.add(step("add_line", "kind", "video"));
				aAbove = "V"+(aA.index+2);
				newLinesNow.add(aAbove);
			}
			aL.add(step("select_clip", "name", aB.name, "line", aB.line));
			aL.add(step("click", "key", "MoveClipUp"));
			aLine = aAbove;
		}
		else {
			aL.add(step("select_clip", "name", aB.name, "line", aB.line));
		}
		aL.add(step("type", "key", "ClipStartTime", "text", clock(aStart)));
		aL.add(step("type", "key", "ClipFadeIn", "text", clock(aDur)));
		aP.expectClip = aB.name;
		aP.expectHas.add(", line "+aLine+",");
		aP.expectHas.add(String.format(java.util.Locale.ROOT, ", %.1f-", aStart));
		aP.expectHas.add("fade in "+fmt1(aDur)+" s");
		Assistant.log("CROSS-FADE", aP.text+": "+aB.name+" on "+aLine+" at "+fmt1(aStart)+" s, fade in "+fmt1(aDur)+" s over "+aA.name);
		return aL;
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
	//The words of a place among the lines in the 6 languages, in the words of the user (a move chooses a line only when they
	//say one)
	static final Pattern USER_PLACE_WORDS = Pattern.compile("(?<![\\p{L}-])(between|above|below|under|beneath|underneath|over|on top|top|bottom"
			+"|entre|au-dessus|au dessus|en dessous|au-dessous|dessous|dessus|sous|en haut|en bas|par-dessus|par dessus"
			+"|zwischen|über|ueber|unter|oberhalb|unterhalb|ganz oben|ganz unten|oben|unten"
			+"|encima|debajo|arriba|abajo|sobre|tra|fra|sopra|sotto|in alto|in basso|acima|abaixo|em cima|por cima|por baixo|no topo)(?![\\p{L}-])",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	//A new line without a place
	/**
	 * The words that name a line of the time lines, in the 6 languages: V1 / A2, a line, a track, a layer (the time lines
	 * themselves taken out first: "put it on the time lines", "nella timeline", "na linha do tempo" name none). On the bench
	 * cases, every request whose expected plan selects a line names one, and none of the others does
	 */
	static boolean lineNamed(String aText) {
		return aText != null && LINE_WORDS.matcher(TIME_LINES_WORDS.matcher(aText).replaceAll(" ")).find();
	}
	/** The words that name the time lines, a line of them or the montage, in the 6 languages (wantsOnLines()) */
	static boolean timeLinesNamed(String aText) {
		return aText != null && (TIME_LINES_WORDS.matcher(aText).find() || lineNamed(aText) || MONTAGE_WORDS.matcher(aText).find()
				|| TIME_PLACE_WORDS.matcher(aText).find());
	}
	/** A place in the time of the montage, relative to another thing, in the 6 languages: "dopo la foto dello gnomo" puts the
	 *  photo on the time lines without naming them (p5 of the tutorials: it stayed in the media list) */
	static final Pattern TIME_PLACE_WORDS = Pattern.compile("(?<![\\p{L}-])(after|before|right after|at the end|at the start|at the beginning"
			+"|après|avant|à la suite|à la fin|au début|nach|vor|hinter|danach|am ende|am anfang"
			+"|después|despues|antes|tras|al final|al principio|al inicio|dopo|prima|alla fine|all'inizio|all'inizio"
			+"|depois|no final|no início|no inicio)(?![\\p{L}-])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern MONTAGE_WORDS = Pattern.compile("\\b(montages?|montaje|montagem|montaggio)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern TIME_LINES_WORDS = Pattern.compile("\\b(time ?lines?|timelines?|lignes? de temps|lignes? temporelles?|l[ií]neas? de tiempo"
			+"|linea (?:temporale|del tempo)|linhas? do tempo|zeitleisten?|zeitachsen?)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern LINE_WORDS = Pattern.compile("(?<![\\p{L}\\p{N}])([va]\\d+|lines?|tracks?|layers?|lignes?|pistes?|calques?|spuren?|zeilen?|ebenen?"
			//A German compound of a line: Audiospur, Tonspur, Videospur, Videoebene (s1 of the tutorials: not seen)
			+"|\\p{L}+(?:spur|spuren|ebene|ebenen)"
			+"|l[ií]neas?|pistas?|capas?|linee|linea|tracce|traccia|livell[oi]|linhas?|faixas?|camadas?)(?![\\p{L}\\p{N}])",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern NEW_WORDS =Pattern.compile("\\b(new|another|separate|extra|additional)\\b", Pattern.CASE_INSENSITIVE);

	/**
	 * The kind of change of a 3D object: a turn (over the clip or endless) or something else, chosen among the three
	 * (reliable; a yes / no per aspect gave "turn" 0.50 to "replace the dark board by a light one" and 0.54 to "turn it all
	 * the time")
	 */
	String way3D(String aCtx) throws Exception {
		LinkedHashMap<String,String> aWays = new LinkedHashMap<String,String>();
		aWays.put("rotate_clip", "turn / rotate it over the clip, around any axis (an animation of the clip: one turn, 360 degrees, during the clip; a somersault / flip, a turn on itself, a roll)");
		//"at a speed: one turn every N seconds": "Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden" split into a spin and
		//"one full rotation every 5 seconds", taken for a turn over the clip (rotate_clip 0.72, d04)
		aWays.put("spin", "make it turn all the time, continuously, without end (auto rotation, at a speed: one turn every N seconds)");
		aWays.put("other", "something else: texture, size, moving forward or backward, position");
		return best(aCtx, "What change of the 3D object does the task ask?", aWays);
	}

	/**
	 * A change of a 3D object: a rotation over the clip (keys of its processor "3D objects", the way of the time
	 * lines), a rotation that never stops (auto rotation of the model), or something else (the generative rounds)
	 */
	List<Map<String,Object>> edit3DSteps(String aCtx,Part aP,String aPrompt) throws Exception {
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
			long aSpin = Math.round(360/aS);
			aL.add(step("edit_3d_model", "name", aC.name, "spin", ""+aSpin));
			aP.expectMediaHas = new String[] {aC.name, spinText(aSpin)};
			return aL;
		}
		return materialSteps(aCtx, aC, aP, aPrompt);
	}

	/**
	 * Another change of a 3D object: the texture of one of its objects ("Remplace la planche sombre par une planche
	 * claire": the executor asked the user the name of the texture, x13 of the 4B on 2.0.159), done by the code: the change
	 * asked (the material, else the executor), the object of the model (its objects described as the user may say them,
	 * with their texture of now), its texture (material(): the kind of surface, then the texture), one step
	 * edit_3d_model target=... texture=...; a plain color: the executor (the gesture sets textures)
	 */
	List<Map<String,Object>> materialSteps(String aCtx,Ent aC,Part aP,String aPrompt) throws Exception {
		List<String[]> aObjs = world.modelObjects(aC.name);
		if(aObjs == null || aObjs.isEmpty()) {
			return null;
		}
		LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
		aKinds.put("material", ASPECTS_3D.get("material"));
		aKinds.put("other", "something else: its size, its place, coming forward or going back");
		if(!"material".equals(best(aCtx, "What change of the 3D object does the task ask?", aKinds))) {
			return null;
		}
		String[] aObj = aObjs.get(0);
		if(aObjs.size() > 1) {
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			for(String[] aO : aObjs) {
				aOpts.put(aO[0], aO[1]+", texture of now: "+aO[2]);
			}
			String aName = best(aCtx, "Which object of the 3D model \""+aC.name+"\" does the task change?", aOpts);
			for(String[] aO : aObjs) {
				if(aO[0].equals(aName)) {
					aObj = aO;
				}
			}
		}
		StringBuilder aOthers = new StringBuilder();
		for(String[] aO : aObjs) {
			if(aO != aObj) {
				aOthers.append(aOthers.length() == 0 ? "" : ", ").append(aO[1]).append(" (").append(aO[2]).append(")");
			}
		}
		String aDesc = aObj[1]+", texture of now: "+aObj[2]+(aOthers.length() == 0 ? "" : "\nOther objects of the model: "+aOthers);
		//A change of material gives another one: the texture of now is not among the choices unless the words name it. "Tu
		//as mis une planche en bois foncé. Remplace par une planche en bois clair": the 2B kept Walnut, the dark wood of now
		//(Walnut 0.73 / Pale planks 0.53 asked per texture, x13 of the real benches of 2.0.173)
		LinkedHashMap<String,List<String>> aTex = textureNames();
		String aText = (taskCount <= 1 ? aPrompt+" " : "")+aP.text;
		final String aNow = aObj[2];
		if(!aText.toLowerCase().contains(aNow.toLowerCase())) {
			for(Map.Entry<String,List<String>> aE : aTex.entrySet()) {
				List<String> aOthersOf = new ArrayList<String>(aE.getValue());
				if(aOthersOf.removeIf(n -> n.equalsIgnoreCase(aNow)) && !aOthersOf.isEmpty()) {
					aE.setValue(aOthersOf);
					Assistant.log("PLAN", "TEXTURE OF NOW LEFT OUT OF THE CHOICES: "+aNow+" ("+aP.text+")");
				}
			}
		}
		//An image or a video of the media list named by the task (DemoLogo, ModeleurTexture: "the video of the lake as the
		//texture of the board"): that media is the texture
		String aMediaTex = null;
		Set<String> aNamedM = mediasNamedIn(aText);
		for(Ent aM : world.medias()) {
			//Named by the graph, or by its whole name written in the text ("the photo 20240111_103226.jpg": a name of digits
			//has no word the graph links)
			boolean aWritten = aM.name.length() >= 4 && aText.toLowerCase().contains(aM.name.toLowerCase());
			if((aNamedM.contains(aM.name) || aWritten) && !aM.name.equals(aC.name) && (aM.kind.startsWith("video") || aM.kind.startsWith("image"))) {
				aMediaTex = aM.name;
			}
		}
		if(aMediaTex == null) {
			//"the video ..." / "the photo ..." as the texture, its name not linked ("das Video des Sees": the lake of "Lac miroir
			//alpin_2.mp4" not translated): the one media of that kind, else the one chosen among them
			String aKind = VIDEO_WORDS.matcher(aText).find() ? "video" : PHOTO_WORDS.matcher(aText).find() ? "image" : null;
			if(aKind != null) {
				LinkedHashMap<String,String> aCands = new LinkedHashMap<String,String>();
				for(Ent aM : world.medias()) {
					if(!aM.name.equals(aC.name) && aM.kind.startsWith(aKind)) {
						aCands.put(aM.name, aM.kind);
					}
				}
				if(aCands.size() == 1) {
					aMediaTex = aCands.keySet().iterator().next();
				}
				else if(aCands.size() > 1) {
					aMediaTex = best(aCtx, "Which "+aKind+" of the media list must be the texture?", aCands);
				}
				if(aMediaTex != null) {
					Assistant.log("PLAN", "THE "+aKind.toUpperCase()+" OF THE LIBRARY THE TASK NAMES AS TEXTURE: "+aMediaTex);
				}
			}
		}
		if(aMediaTex != null) {
			Assistant.log("PLAN", "MEDIA OF THE LIBRARY AS TEXTURE, NAMED BY THE WORDS: "+aMediaTex+" on "+aC.name+" / "+aObj[0]);
			List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
			aL.add(step("edit_3d_model", "name", aC.name, "target", aObj[0], "texture", aMediaTex));
			aP.expectTexture = new String[] {aC.name, aObj[0], aMediaTex};
			return aL;
		}
		String[] aMat = material(taskCount <= 1 ? "Request of the user: "+aPrompt+"\nTask: "+aP.text : "Task: "+aP.text, aDesc, aP.text, aTex);
		Assistant.log("PLAN", "MATERIAL OF AN OBJECT OF THE 3D MODEL: "+aC.name+" / "+aObj[0]+" ("+aObj[2]+") -> "+aMat[0]+"="+aMat[1]);
		if(!"texture".equals(aMat[0])) {
			return null;
		}
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		aL.add(step("edit_3d_model", "name", aC.name, "target", aObj[0], "texture", aMat[1]));
		aP.expectTexture = new String[] {aC.name, aObj[0], aMat[1]};
		return aL;
	}

	/**
	 * The aspects of a 3D change besides a turn asked by the task (ASPECTS_3D, a yes and its contrary each, kept above
	 * ASPECT_P): a task may ask several ("turn 360 degrees during the clip, come forward without touching the edges, then
	 * back": one aspect chosen among them, the turn alone was done)
	 */
	List<String> aspects3D(String aCtx,String... aWords) throws Exception {
		LinkedHashMap<String,Double> aAsked = new LinkedHashMap<String,Double>();
		List<String> aL = new ArrayList<String>();
		for(Map.Entry<String,String> aE : ASPECTS_3D.entrySet()) {
			//An aspect the words name (the graph, the glossaries): kept without asking. "Il vient vers l'avant sans toucher les
			//bords avant de reprendre sa position initiale": 0.45 for the 2B with its adapter, under ASPECT_P, the coming
			//forward was not done (x14 of the real benches of 2.0.173)
			String aNode = ASPECT_NODES.get(aE.getKey());
			boolean aNamed = false;
			for(String aW : aWords) {
				aNamed |= aNode != null && aW != null && namesNode(aW, aNode);
			}
			if(aNamed) {
				Assistant.log("PLAN", "ASPECT OF THE 3D CHANGE NAMED BY THE WORDS: "+aE.getKey());
				aAsked.put(aE.getKey(), 1.0);
				aL.add(aE.getValue());
				continue;
			}
			//A change of place in the image only when the words say a place or a move: "Make the logo do a somersault during its
			//clip" got the place 0.81 (yes 0.77, leaves it out 0.15), its executor task moved nothing and failed (a1 of the tutorials)
			if("place".equals(aE.getKey())) {
				boolean aSaid = false;
				for(String aW : aWords) {
					aSaid |= aW != null && (LEFT_WORDS.matcher(aW.toLowerCase()).find() || RIGHT_WORDS.matcher(aW.toLowerCase()).find()
							|| TOP_WORDS.matcher(aW.toLowerCase()).find() || BOTTOM_WORDS.matcher(aW.toLowerCase()).find()
							|| CORNER_WORDS.matcher(aW).find() || PLACE_ASPECT_WORDS.matcher(aW).find());
				}
				if(!aSaid) {
					Assistant.log("PLAN", "NO WORD OF A PLACE IN THE IMAGE, ASPECT \"place\" NOT ASKED");
					continue;
				}
			}
			//The question and its contrary in one pass
			List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aCtx, "Does the task ask for "+aE.getValue()+"?", null, null}, new Object[] {"noul", aCtx, "Does the task leave out "+aE.getValue()+"?", null, null}));
			Map<String,Double> aY = aYN == null ? null : aYN.get(0);
			Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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
	//The node of the graph whose words name an aspect (glossaries: "come forward", "vers l'avant", "nach vorne"...)
	static final Map<String,String> ASPECT_NODES = Map.of("forward", "concept:forward_3d");

	//Aspects of a change of a 3D object besides a turn, each asked to the request (edit3DSteps()): done by the
	//generative rounds after the turn
	static final LinkedHashMap<String,String> ASPECTS_3D = new LinkedHashMap<String,String>();
	static {
		ASPECTS_3D.put("forward", "the 3D object coming forward toward the viewer or going back (filling the screen, out of the screen, back to its place)");
		ASPECTS_3D.put("size", "a change of the size of the 3D object (bigger, smaller)");
		ASPECTS_3D.put("material", "a change of the material, texture, wood, metal or color of the 3D object or of a part of it");
		ASPECTS_3D.put("place", "a change of the place of the 3D object in the image (left, right, up, down)");
	}

	/** The English name of a texture id of the library, "plain color" for none */
	static String textureName(String aId) {
		if(aId == null || com.cubaix.TDenlive.medias.ColorBck.Fill.PLAIN.equals(aId)) {
			return "plain color";
		}
		String aN = com.cubaix.TDenlive.res.Lngs.text("EN", "ColorBck.Tex_"+com.cubaix.TDenlive.medias.ColorBck.Fill.baseName(aId));
		return aN != null ? aN : com.cubaix.TDenlive.medias.ColorBck.Fill.baseName(aId);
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
	String[] material(String aCtx,String aObj,String aHint,LinkedHashMap<String,List<String>> aTex) throws Exception {
		LinkedHashMap<String,String> aColors = colors();
		String aState0 = aCtx+"\nObject: "+aObj;
		for(String aC : aColors.keySet()) {
			if(aC.equalsIgnoreCase(aHint) && confirmed(aState0, aC)) {
				return new String[] {"color", aC};
			}
		}
		if(aHint.matches("#?[0-9A-Fa-f]{6}|\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+")) {
			//A color of the palette written in hexadecimal: by its name (the same color, said as the user says it; the 4B wrote
			//#FF0000 for "un titre 3D Bonjour en rouge" once the examples of the recipe had no color, d06 on 2.0.162)
			for(String[] aC : AppColorDialog.PALETTE) {
				if(aHint.replace("#", "").equalsIgnoreCase(aC[1])) {
					return new String[] {"color", aC[0]};
				}
			}
			return new String[] {"color", aHint};
		}
		String aState = aCtx+"\nObject: "+aObj+"\nWords for its material, written for this object: "+aHint;
		String[] aWords = java.util.Arrays.stream(aHint.toLowerCase().split("[^a-z0-9]+")).filter(w -> !w.isEmpty()).toArray(String[]::new);
		//A texture named exactly: kept when the request asks it; refused, its words do not bring it back ("bois clair"
		//written "Walnut", refused 0.001, then Walnut again as the only texture holding the word "walnut": d10 of the 4B):
		//the kind of surface then the texture chosen from the request alone
		for(List<String> aL : aTex.values()) {
			for(String aN : aL) {
				if(aN.equalsIgnoreCase(aHint)) {
					if(confirmed(aState0, aN)) {
						return new String[] {"texture", aN};
					}
					Assistant.log("PLAN", "TEXTURE WRITTEN NOT ASKED: "+aObj+": "+aHint+", the material chosen from the request");
					aState = aState0;
					aWords = new String[0];
				}
			}
		}
		LinkedHashMap<String,String> aHolding = new LinkedHashMap<String,String>();
		for(List<String> aL : aTex.values()) {
			for(String aN : aL) {
				String aLow = aN.toLowerCase();
				boolean aAll = aWords.length > 0;
				for(String aW : aWords) {
					aAll &= aW.isEmpty() || hasWord(aLow, aW);
				}
				if(aAll) {
					aHolding.put(aN, "");
				}
			}
		}
		if(!aHolding.isEmpty()) {
			return new String[] {"texture", best(aState, "Which texture does the user ask for this object?", aHolding)};
		}
		//A color of the palette among the words written ("color,red", "red color"): that color, when the request asks it
		//(Gemma 4 wrote "texture=color,red" for "un titre 3D Bonjour en rouge": the texture Colored terrazzo was taken)
		String aNamed = null;
		int aNbNamed = 0;
		for(String aC : aColors.keySet()) {
			for(String aW : aWords) {
				if(aW.equalsIgnoreCase(aC)) {
					aNamed = aC;
					aNbNamed++;
				}
			}
		}
		if(aNbNamed == 1 && confirmed(aState0, aNamed)) {
			Assistant.log("PLAN", "COLOR AMONG THE WORDS OF THE MATERIAL: "+aHint+" -> "+aNamed);
			return new String[] {"color", aNamed};
		}
		LinkedHashMap<String,String> aKinds = new LinkedHashMap<String,String>();
		aKinds.put("color", "a plain color, no material");
		for(Map.Entry<String,List<String>> aE : aTex.entrySet()) {
			String aCat = com.cubaix.TDenlive.res.Lngs.text("EN", "ColorBck.Cat_"+aE.getKey());
			aKinds.put(aE.getKey(), (aCat != null ? aCat : aE.getKey())+": "+String.join(", ", aE.getValue().subList(0, Math.min(4, aE.getValue().size())))+"...");
		}
		//With other objects: the material of THIS object, said so. Gemma 4 E4B gave the board of d10 ("texte en alu brossé
		//incrusté dans une planche en bois clair") the brushed aluminum of the text (0.91); measured on the CPU on 8 objects
		//of models of several objects or one (both orders): Gemma 4 -> 7 / 8, the 4B 5 -> 6 / 8; the materials written for
		//the other objects given with them: 3 / 8 for both
		String aKind = best(aState, aObj.contains("\nOther objects of the model: ")
				? "Which material or kind of surface does the user ask for THIS object (not the material of the other objects)?"
				: "Which material or kind of surface does the user ask for this object?", aKinds);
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
	 * Is aWord a word of aName (lower case)? The same word, or one the start of the other when the shorter has 4 letters
	 * at least (wood / wooden, marble / marbled, plank / planks): never a part inside a word ("red" is in "colored": the
	 * texture Colored terrazzo was taken for a red text)
	 */
	static boolean hasWord(String aName,String aWord) {
		for(String aN : aName.split("[^a-z0-9]+")) {
			if(aN.equals(aWord)) {
				return true;
			}
			String aShort = aN.length() < aWord.length() ? aN : aWord, aLong = aN.length() < aWord.length() ? aWord : aN;
			if(aShort.length() >= 4 && aLong.startsWith(aShort)) {
				return true;
			}
		}
		return false;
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
		//The question and its contrary in one pass
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Do these changes / results do the task as asked?", null, null}, new Object[] {"noul", aState, "Is something of the task missing, wrong, or something else done?", null, null}));
		Map<String,Double> aY = aYN == null ? null : aYN.get(0);
		Map<String,Double> aN = aYN == null ? null : aYN.get(1);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		return (aY.get("1")+1-aN.get("1"))/2 >= 0.5;
	}

	//A later task is done by the steps of the tasks before when a yes and its contrary say so at least this much (the
	//partDone() judge, measured: never "done" for a work not done, it misses some done ones)
	static final double DONE_BEFORE_P = 0.75;

	/**
	 * The steps (lines of the results: "<step>: <result>") that do the actions whose effect is an operation of its own: a
	 * task of one of these actions (sure, MIN_ACTION_P) is never done by the tasks before when none of their steps is of
	 * that operation, whatever the judge says (stepsOfActionBefore()). The judge of doneBefore() reads only the task and the
	 * results: Mistral Small 4 said "save the project" done by a deletion (0.875), "add a fade-in" by a brightness (0.75),
	 * "create a 3D title" by a background (0.775), "place the video on the timeline" by its import (0.797): x01 x02 x03 x04
	 * m06 of the real benches, the save, the fade, the title, the placement never done. On every log of the real benches
	 * (four models), every task said done before rightly had a step of its action before, or an action left to the judge
	 * (processor, edit_3d, clip_time: a detail of the task before, "duration: 1 second", "set playback speed to 2x")
	 */
	static final Map<String,Pattern> ACTION_STEPS = Map.ofEntries(
			Map.entry("save_project", Pattern.compile("^(save_project|save_project_as)\\b")),
			Map.entry("open_project", Pattern.compile("^open_project\\b")),
			Map.entry("add_media", Pattern.compile("^add_media\\b")),
			Map.entry("add_color_clip", Pattern.compile("^(add_color_clip|add_background)\\b")),
			Map.entry("add_background", Pattern.compile("^add_background\\b")),
			Map.entry("add_to_timeline", Pattern.compile("^(add_to_timeline|add_background)\\b|^build_3d_model\\b.*add_to_timeline=true")),
			Map.entry("delete_clip", Pattern.compile("^delete_clip\\b|TrashClip|deleted the clip")),
			Map.entry("build_3d_model", Pattern.compile("^build_3d_model\\b")),
			Map.entry("undo", Pattern.compile("^(undo|redo)\\b")),
			Map.entry("cut_clip", Pattern.compile("CutAtPos|cut the clip")),
			Map.entry("fade", Pattern.compile("ClipFade(In|Out)")));

	//The steps that change nothing in the project (a selection, the time cursor, a look, an inquiry)
	static final Pattern NOT_A_CHANGE = Pattern.compile("^(select_\\w+|set_time|go_to|capture|measure|try_3d|find_files|list_folder|file_info|read_text"
			+"|view_file|view_folder|sample_video|project|describe|simulate)\\b");

	/**
	 * A step of the results aResults (lines "<step>: <result>", not failed) does the operation of the action of aP; true
	 * when aP is not such an action. A save counts only when no change came after it
	 */
	static boolean stepsOfActionBefore(Part aP,String aResults) {
		Pattern aPat = aP.action == null ? null : ACTION_STEPS.get(aP.action);
		if(aPat == null || aP.probs == null || aP.probs.getOrDefault(aP.action, 0.0) < MIN_ACTION_P) {
			return true;
		}
		boolean aFound = false;
		for(String aL : aResults.split("\n")) {
			if(aL.contains(": FAILED, ")) {
				continue;
			}
			if(aPat.matcher(aL.trim()).find()) {
				aFound = true;
			}
			else if(aFound && "save_project".equals(aP.action) && !NOT_A_CHANGE.matcher(aL.trim()).find()) {
				//A save is done only by the last change: "Cria o projeto Praia com fundo azul e guarda" (x09 of the 4B on
				//2.0.173): the project saved by its creation, the background added after it, the save at the end judged done
				//before (0.93): the project left with changes not saved
				aFound = false;
			}
		}
		return aFound;
	}

	/** The results of the steps of the tasks of the request done before aP ("" none) */
	String resultsBefore(Part aP) {
		StringBuilder aB = new StringBuilder();
		for(Part aO : parts) {
			if(aO == aP) {
				break;
			}
			if((aO.status == DONE || aO.status == UNVERIFIED) && aO.results.length() > 0) {
				aB.append(aO.results.toString().trim()).append("\n");
			}
		}
		return aB.toString().trim();
	}

	/** The steps done by the tasks before (aResults) already do the task aTask */
	boolean doneBefore(String aTask,String aResults) throws Exception {
		String aState = "Task: "+aTask+"\nSteps already done for this request, by the tasks before:\n"+aResults;
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Do the steps already done do this task as asked?", null, null},
				new Object[] {"noul", aState, "Is something of this task not done yet by these steps?", null, null}));
		Map<String,Double> aY = aYN == null ? null : aYN.get(0);
		Map<String,Double> aN = aYN == null ? null : aYN.get(1);
		if(aY == null || aN == null) {
			throw new Assistant.StoppedException();
		}
		double aP = (aY.get("1")+1-aN.get("1"))/2;
		Assistant.log("DONE BY THE TASKS BEFORE?", aTask+": "+String.format(java.util.Locale.ROOT, "%.3f", aP));
		return aP >= DONE_BEFORE_P;
	}

	/**
	 * An object of a 3D model as the request may say it: a text by its text, a shape by its name and its proportions
	 * (one side under a quarter of the largest: flat, a board, a plate; two: long and thin, a bar, a column)
	 */
	static String objectText(Map<String,Object> aOb) {
		if(aOb.get("text") != null) {
			return "the text \""+aOb.get("text")+"\"";
		}
		String aS = "the "+aOb.get("shape");
		try {
			String[] aSz = String.valueOf(aOb.get("size")).split("[,; ]+");
			if(aOb.get("size") != null && aSz.length == 3) {
				double[] aD = {Math.abs(Double.parseDouble(aSz[0])), Math.abs(Double.parseDouble(aSz[1])), Math.abs(Double.parseDouble(aSz[2]))};
				java.util.Arrays.sort(aD);
				if(aD[1] <= aD[2]/4) {
					aS += " (long and thin: a bar, a stick, a column or a beam)";
				}
				else if(aD[0] <= aD[2]/4) {
					aS += " (flat: a board, a plate or a panel)";
				}
			}
		}
		catch(NumberFormatException e) {
		}
		return aS;
	}

	boolean confirmed(String aState,String aName) throws Exception {
		//The question and its contrary in one pass
		List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Does the user ask for "+aName+" for this object?", null, null}, new Object[] {"noul", aState, "Does the user ask for something else than "+aName+" for this object?", null, null}));
		Map<String,Double> aY = aYN == null ? null : aYN.get(0);
		Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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
				//The text of a section starts with its heading
				aDoc.append(aSec.text.startsWith("## ") ? "" : "## "+aSec.heading+"\n").append(aSec.text).append("\n");
			}
		}
		String aSys = "You write the 3D model asked by the user, for the 3D modeler of 3Denlive, as step lines.\n"
				+"FORMAT: first line ACTIONS <short sentence>, then build_3d_model name=<name>, then one object line per object, then DONE.\n"
				+"Only the objects described by the user, nothing more. Follow the documentation below for the sizes and the places.\n"
				+"\n=== Documentation ===\n"+aDoc
				+"\nTextures of the library, by category (write their names exactly):\n"+aTL;
		List<String[]> aMsgs = new ArrayList<String[]>();
		//A request of several tasks: the model alone, as taskContext() (the other parts are done apart): "Crée un projet Test
		//avec un fond rouge et un titre 3D Bonjour" made a red plane in the 3D title (x04 of Gemma 4 E4B and Bonsai)
		aMsgs.add(new String[] {"user", (taskCount <= 1 ? "Request of the user: "+aPrompt+"\n" : "")+"Model to make: "+aP.text});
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
			//The object as the request may say it (its shape and proportions: "the cube (flat: a board...)") and the other
			//objects of the model: "the cube" alone named nothing of "un texte en alu brossé incrusté dans une planche en bois
			//clair", the kind of its surface was the brushed metal of the text (Bonsai 0.81; the 4B on the CPU wood 0.62,
			//described wood 1.00: d10)
			StringBuilder aOthers = new StringBuilder();
			for(Object aO2 : (List<Object>)aBuild.get("objects")) {
				if(aO2 != aO && aO2 instanceof Map) {
					aOthers.append(aOthers.length() == 0 ? "" : ", ").append(objectText((Map<String,Object>)aO2));
				}
			}
			String aObj = objectText(aOb)+(aOthers.length() == 0 ? "" : "\nOther objects of the model: "+aOthers);
			//The words of its own task only, for a request of several tasks: "Crée un projet Test avec un fond rouge et un titre
			//3D Bonjour" made the title red, the color of the background of another task (x04 of the 4B on 2.0.159)
			String[] aMat = material(taskCount <= 1 ? "Request of the user: "+aPrompt : "Task: "+aP.text, aObj, aHint.toString().trim(), aTex);
			aOb.remove("texture");
			aOb.remove("color");
			aOb.put(aMat[0], aMat[1]);
			if(!aMat[1].equalsIgnoreCase(aHint.toString().trim())) {
				Assistant.log("MATERIAL CHOSEN", aObj+": written \""+aHint+"\" -> "+aMat[0]+"="+aMat[1]);
			}
		}
		boolean aOnLines = wantsOnLines(aPrompt, "3D model", aP);
		//A name written with the line of the request ("Cube sur V2": "create a 3D cube and put it on the line V2"): the line
		//left out of the name
		if(aBuild.get("name") != null) {
			String aN = String.valueOf(aBuild.get("name")).replaceAll("(?i)\\s+(on|sur|auf|en|in|na|no|sulla|nella|em|sobre|dans)?\\s*(the|la|le|die|der|a|o)?\\s*(line|ligne|spur|pista|linha|traccia|piste)?\\s*[VA]\\d+\\b.*$", "").trim();
			if(!aN.isEmpty()) {
				aBuild.put("name", aN);
			}
		}
		//A line named by the task ("on the line V2", "above the photo"): placed by onLine() (the line selected first; built with
		//add_to_timeline=true it went after the selected clip, on V1: t1 of the tutorials)
		boolean aLinePlaced = aOnLines && aBuild.get("name") != null && (lineNamed(aP.text) || lineNamed(aPrompt) || PLACE_WORDS.matcher(aP.text).find());
		aBuild.put("add_to_timeline", aOnLines && !aLinePlaced ? "true" : "false");
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		aL.add(aBuild);
		if(aLinePlaced) {
			Assistant.log("PLAN", "3D MODEL PUT ON THE LINE THE WORDS NAME: "+aBuild.get("name"));
			aL.addAll(onLine(aCtx, String.valueOf(aBuild.get("name")), aP, false));
		}
		//Checked by the code: the new 3D model in the library (the model judged "3Denlive logo (3D model, not on the time
		//lines)" not to be "create a 3D clip" and it was undone)
		aP.expectMedia = true;
		//What a later task calls "it": "Crée un titre 3D Vacances et mets-le dans la timeline" -> "add it to the timeline"
		//went to the executor, which called add_media with the example of its card (d08 of the 2B on 2.0.173)
		if(aBuild.get("name") != null) {
			addedMedia = String.valueOf(aBuild.get("name"));
		}
		return aL;
	}

	//Words of the user for the depth (toward / away from the viewer) and the transparency, in the 6 languages
	/** Toward the viewer, out of the screen, in the 6 languages */
	static final Pattern TOWARD_WORDS = Pattern.compile("\\b(toward\\w* (the )?(viewer|spectator|camera)|out of the screen|closer|nearer|comes? forward"
			+"|vers (le|les) spectat\\w*|sort\\w* de l'écran|se rapproch\\w*|plus près|vers l'avant"
			+"|zum (betrachter|zuschauer)|auf den (betrachter|zuschauer)|aus dem bildschirm|näher"
			+"|hacia el espectador|hacia (el )?público|sal\\w* de la pantalla|más cerca|hacia adelante"
			+"|verso (lo|gli) spettator\\w*|esc\\w* dallo schermo|più vicin\\w*|in avanti"
			+"|em direção ao espectador|para o espectador|sa\\w* do ecrã|sa\\w* da tela|mais perto|para a frente)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** Away from the viewer, behind the screen */
	static final Pattern AWAY_WORDS = Pattern.compile("\\b(away|behind the screen|farther|further back|recede\\w*"
			+"|s'éloign\\w*|derrière l'écran|plus loin|entfern\\w*|hinter den bildschirm|weiter weg|alej\\w*|detrás de la pantalla|más lejos"
			+"|allontan\\w*|dietro lo schermo|più lontan\\w*|afast\\w*|atrás do ecrã|atrás da tela|mais longe)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	static final Pattern DEPTH_WORDS = Pattern.compile("\\b(depth|viewers?|spectators?|front|toward\\w*|towards|forward\\w*|backward\\w*|back|closer|nearer|away|out of the screen|behind"
			+"|profondeur|spectat\\w*|avant|arrière|rapproch\\w*|éloign\\w*|devant|derrière|sort\\w* de l'écran"
			+"|tiefe|zuschauer\\w*|vorn\\w*|näher|entfern\\w*|hinten|zurück"
			+"|profundidad\\w*|espectador\\w*|adelante|delante|hacia|acerc\\w*|alej\\w*|detrás"
			+"|profondità|spettator\\w*|avanti|davanti|vicin\\w*|lontan\\w*|allontan\\w*|dietro"
			+"|profundidade|frente|perto|aproxim\\w*|afast\\w*|atrás)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
	static final Pattern OPACITY_WORDS = Pattern.compile("\\b(transparen\\w*|opac\\w*|appear\\w*|disappear\\w*|fad\\w*|invisible|visible|vanish\\w*"
			+"|apparai\\w*|appara\\w*|dispara\\w*|fondu\\w*|durchsichtig\\w*|erschein\\w*|verschwind\\w*|einblend\\w*|ausblend\\w*|unsichtbar\\w*"
			+"|aparec\\w*|aparez\\w*|desaparec\\w*|desvanec\\w*|apparir\\w*|appar\\w*|scompar\\w*|dissolven\\w*|sumir|some\\w*|esbat\\w*)\\b",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
	static final Pattern CROSS_WORDS = Pattern.compile("\\b(cross\\w*|across|travers\\w*|durchquer\\w*|quer|cruz\\w*|attravers\\w*|atravess\\w*|from|de|von|da|des)\\b",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);

	/** The words aText speak of the value aKey of a key of the shapes (x / y: a place or a move; depth; opacity; color) */
	static boolean shapeValueSaid(String aKey,String aText) {
		String aL = aText.toLowerCase();
		switch(aKey) {
		case "x":
		case "y":
			return LEFT_WORDS.matcher(aL).find() || RIGHT_WORDS.matcher(aL).find() || TOP_WORDS.matcher(aL).find() || BOTTOM_WORDS.matcher(aL).find()
					|| CORNER_WORDS.matcher(aText).find() || PLACE_ASPECT_WORDS.matcher(aText).find() || CROSS_WORDS.matcher(aText).find() && Pattern.compile("(?i)\\b(cross|across|travers|durchquer|cruz|attravers|atravess)").matcher(aText).find();
		case "depth":
			return DEPTH_WORDS.matcher(aText).find();
		case "opacity":
			return OPACITY_WORDS.matcher(aText).find();
		case "color":
			return requestHasColor(aText) || Pattern.compile("(?i)\\b(colou?r\\w*|couleur\\w*|farbe\\w*|color\\w*|colore\\w*|cor)\\b").matcher(aText).find();
		}
		return true;
	}

	/** A key of the shapes (animate_shapes) changes a value of the shape made by aObj (its place, depth, opacity, color) */
	static boolean changes(Map<String,Object> aKey,Map<String,Object> aObj) {
		String[][] aDefs = {{"x", "0.5", "0.02"}, {"y", "0.5", "0.02"}, {"depth", "0", "0.1"}, {"opacity", "100", "1"}};
		for(String[] aD : aDefs) {
			if(aKey.get(aD[0]) == null) {
				continue;
			}
			try {
				double aK = Double.parseDouble(String.valueOf(aKey.get(aD[0])).replace("%", "").trim());
				double aO = Double.parseDouble(String.valueOf(aObj.getOrDefault(aD[0], aD[1])).replace("%", "").trim());
				if(Math.abs(aK-aO) > Double.parseDouble(aD[2])) {
					return true;
				}
			}
			catch(NumberFormatException e) {
				return true;
			}
		}
		return aKey.get("color") != null && !String.valueOf(aKey.get("color")).equalsIgnoreCase(String.valueOf(aObj.get("color")));
	}

	/**
	 * 2D shapes (a shapes clip): new shapes, or the shapes of a shapes clip already there; the steps written by the model
	 * (a generation constrained to build_shapes / object / animate_shapes lines, from the sections of the documentation
	 * "Create 2D shapes" / "Animate 2D shapes"), then placed by the code: the new clip on the line the words name (onLine()),
	 * else on the time lines when it is animated or the words name them, its animation on that clip
	 */
	@SuppressWarnings("unchecked")
	List<Map<String,Object>> shapes2DSteps(String aCtx,Part aP,String aPrompt) throws Exception {
		//The shapes clips of the project: new shapes, or the shapes of one of them
		String aClip = null;
		String aShapes = null;
		List<Ent> aSM = new ArrayList<Ent>();
		for(Ent aM : world.medias()) {
			if(aM.kind.startsWith("shapes")) {
				aSM.add(aM);
			}
		}
		if(addedMedia != null && aSM.stream().anyMatch(m -> m.name.equals(addedMedia))) {
			//Made by a task before of this request: its shapes
			aClip = addedMedia;
		}
		else if(!aSM.isEmpty()) {
			LinkedHashMap<String,String> aO = new LinkedHashMap<String,String>();
			aO.put("new", "make NEW 2D shapes (a new shapes clip)");
			for(int i = 0;i < aSM.size();i++) {
				String aDesc = world.shapesOf(aSM.get(i).name);
				aO.put("m"+i, "change or animate the shapes already in the shapes clip \""+aSM.get(i).name+"\""+(aDesc == null || aDesc.isEmpty() ? "" : " ("+aDesc+")"));
			}
			String aC = bestUntied(aCtx+knowledge(aP.text, aPrompt), "Which 2D shapes does the task speak about?", aO, null);
			if(aC != null && aC.startsWith("m")) {
				aClip = aSM.get(Integer.parseInt(aC.substring(1))).name;
			}
		}
		if(aClip != null) {
			aShapes = world.shapesOf(aClip);
		}
		StringBuilder aDoc = new StringBuilder();
		for(AssistantDocs.Section aSec : AssistantDocs.sections()) {
			if(aSec.heading != null && ((aClip == null && aSec.heading.startsWith("Create 2D shapes")) || aSec.heading.startsWith("Animate 2D shapes"))) {
				aDoc.append(aSec.text.startsWith("## ") ? "" : "## "+aSec.heading+"\n").append(aSec.text).append("\n");
			}
		}
		String aSys = "You write the 2D shapes asked by the user, for the shapes clips of 3Denlive, as step lines.\n"
				+(aClip == null
					? "FORMAT: first line ACTIONS <short sentence>, then build_shapes name=<short name>, then one object line per shape, then "
						+"one animate_shapes line per key when the shapes move or change over time (clip=<the same name>), then DONE.\n"
					: "FORMAT: first line ACTIONS <short sentence>, then one animate_shapes line per key (clip="+aClip+"), then DONE.\n")
				+"Only what the user describes, nothing more. Follow the documentation below.\n"
				+"\n=== Documentation ===\n"+aDoc;
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", (taskCount <= 1 ? "Request of the user: "+aPrompt+"\n" : "")+"Task: "+aP.text
				+(aClip != null ? "\nShapes clip \""+aClip+"\": "+aShapes : "")});
		List<String> aNames = aClip == null ? List.of("build_shapes", "object", "animate_shapes") : List.of("animate_shapes");
		String aAns = brain.chat(aSys, aMsgs, null, 500, aNames);
		if(aAns == null) {
			throw new Assistant.StoppedException();
		}
		Map<String,Object> aJ = AssistantGUI.parse(aAns);
		Object aStepsO = aJ == null ? null : aJ.get("steps");
		if(!(aStepsO instanceof List)) {
			return null;
		}
		Map<String,Object> aBuild = null;
		List<Map<String,Object>> aAnim = new ArrayList<Map<String,Object>>();
		for(Object aO : (List<Object>)aStepsO) {
			if(!(aO instanceof Map)) {
				continue;
			}
			Map<String,Object> aS = (Map<String,Object>)aO;
			if("build_shapes".equals(aS.get("do")) && aBuild == null) {
				aBuild = aS;
			}
			else if("animate_shapes".equals(aS.get("do"))) {
				aAnim.add(aS);
			}
		}
		if(aClip == null && (aBuild == null || !(aBuild.get("objects") instanceof List))) {
			return null;
		}
		if(aClip != null && aAnim.isEmpty()) {
			return null;
		}
		//A key that gives a new shape the values it is made with changes nothing ("Draw a yellow star ... and the 2D text ...":
		//the model added animate_shapes at=start with the same place, depth 0, opacity 100: two keys for nothing, h1 of the tutorials)
		if(aBuild != null && aClip == null) {
			for(java.util.Iterator<Map<String,Object>> aI = aAnim.iterator();aI.hasNext();) {
				Map<String,Object> aA = aI.next();
				Map<String,Object> aObj = null;
				String aRef = String.valueOf(aA.get("shape")).toLowerCase(java.util.Locale.ROOT);
				for(Object aO : (List<Object>)aBuild.get("objects")) {
					if(aO instanceof Map) {
						Map<String,Object> aOb = (Map<String,Object>)aO;
						if(aRef.equals(String.valueOf(aOb.get("text")).toLowerCase(java.util.Locale.ROOT))
								|| aRef.equals(String.valueOf(aOb.get("shape")).toLowerCase(java.util.Locale.ROOT))) {
							aObj = aOb;
							break;
						}
					}
				}
				if(aObj != null && !changes(aA, aObj)) {
					Assistant.log("PLAN", "KEY OF THE SHAPES CHANGING NOTHING DROPPED: "+aA);
					aI.remove();
				}
			}
		}
		//A text between quotes in the words of the user and no text shape for it (the 2B drew the star of "Draw a yellow star
		//... and the 2D text \"Bienvenue\" in white at the top" and not the text, h1 of the tutorials): added, white unless
		//its words say a color, at the top / bottom / middle its words say
		if(aBuild != null && aClip == null) {
			String aW = aP.text+(taskCount <= 1 ? "\n"+aPrompt : "");
			Matcher aQm = Pattern.compile("[\"«“]\\s*([^\"»”]{1,60}?)\\s*[\"»”]").matcher(aW);
			Set<String> aTexts = new java.util.LinkedHashSet<String>();
			while(aQm.find()) {
				aTexts.add(aQm.group(1).trim());
			}
			List<Object> aObjs = (List<Object>)aBuild.get("objects");
			for(String aT : aTexts) {
				boolean aHas = aObjs.stream().anyMatch(o -> o instanceof Map && aT.equalsIgnoreCase(String.valueOf(((Map<String,Object>)o).get("text")).trim()));
				if(!aHas && !aT.isEmpty()) {
					Map<String,Object> aO = new LinkedHashMap<String,Object>();
					aO.put("shape", "text");
					aO.put("text", aT);
					aO.put("x", "0.5");
					aO.put("y", TOP_WORDS.matcher(aW.toLowerCase()).find() ? "0.15" : BOTTOM_WORDS.matcher(aW.toLowerCase()).find() ? "0.85" : "0.5");
					aO.put("size", "0.12");
					aO.put("color", "White");
					aObjs.add(aO);
					Assistant.log("PLAN", "TEXT OF THE WORDS WITHOUT ITS SHAPE, ADDED: \""+aT+"\"");
				}
			}
		}
		//The depth of a key against the words: toward the viewer = negative (in front of the screen), away = positive ("Haz que
		//el texto Bienvenue venga hacia el espectador al final": depth=0.0 written, nothing came, h3 of the tutorials for 4 models)
		{
			String aW = (aP.text+(taskCount <= 1 ? "\n"+aPrompt : "")).toLowerCase();
			boolean aToward = TOWARD_WORDS.matcher(aW).find(), aAway = AWAY_WORDS.matcher(aW).find();
			for(Map<String,Object> aA : aAnim) {
				Object aD = aA.get("depth");
				if(aD == null || aToward == aAway) {
					continue;
				}
				double d;
				try {
					d = Double.parseDouble(String.valueOf(aD));
				}
				catch(NumberFormatException e) {
					continue;
				}
				if(aToward && d >= 0 && !"start".equals(aA.get("at"))) {
					aA.put("depth", "-5");
					Assistant.log("PLAN", "DEPTH OF A KEY TOWARD THE VIEWER (THE WORDS): "+d+" -> -5");
				}
				else if(aAway && d <= 0 && !"start".equals(aA.get("at"))) {
					aA.put("depth", "5");
					Assistant.log("PLAN", "DEPTH OF A KEY AWAY FROM THE VIEWER (THE WORDS): "+d+" -> 5");
				}
			}
		}
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		if(aBuild != null && aClip == null) {
			//Its name: a name of its own (the default "Shapes" of every shapes clip does not tell them apart), the line left out
			String aN = aBuild.get("name") == null ? "" : String.valueOf(aBuild.get("name")).replaceAll("(?i)\\s+(on|sur|auf|en|in|na|no|sulla|nella|em|sobre|dans)?\\s*(the|la|le|die|der|a|o)?\\s*(line|ligne|spur|pista|linha|traccia|piste)?\\s*[VA]\\d+\\b.*$", "").trim();
			if(aN.isEmpty()) {
				aN = "Shapes 2D";
			}
			Set<String> aTaken = new java.util.HashSet<String>();
			for(Ent aM : world.medias()) {
				aTaken.add(aM.name);
			}
			String aBase = aN;
			for(int k = 2;aTaken.contains(aN);k++) {
				aN = aBase+" "+k;
			}
			aBuild.put("name", aN);
			//Animated shapes are seen only on the time lines; else the words say it
			boolean aOnLines = !aAnim.isEmpty() || wantsOnLines(aPrompt, "shapes clip", aP);
			boolean aLinePlaced = aOnLines && (lineNamed(aP.text) || lineNamed(aPrompt) || PLACE_WORDS.matcher(aP.text).find());
			aBuild.put("add_to_timeline", aOnLines && !aLinePlaced ? "true" : "false");
			aL.add(aBuild);
			if(aLinePlaced) {
				Assistant.log("PLAN", "SHAPES CLIP PUT ON THE LINE THE WORDS NAME: "+aN);
				aL.addAll(onLine(aCtx, aN, aP, false));
			}
			aP.expectMedia = true;
			addedMedia = aN;
			aClip = aN;
		}
		//A color the words name and no key gives ("Fai diventare rosso il testo Bienvenue alla fine della clip": the model wrote the
		//place and the depth, not the red, h4 of the tutorials): in the last key, at the end when it has no time
		if(aAnim.stream().noneMatch(a -> a.get("color") != null) && shapeValueSaid("color", aP.text+(taskCount <= 1 ? " "+aPrompt : ""))) {
			String aColor = colorNamed(aCtx, aP.text);
			if(aColor != null) {
				Map<String,Object> aLast = aAnim.isEmpty() ? null : aAnim.get(aAnim.size()-1);
				if(aLast == null) {
					aLast = new LinkedHashMap<String,Object>();
					aLast.put("do", "animate_shapes");
					aLast.put("shape", "");
					aLast.put("at", "end");
					aAnim.add(aLast);
				}
				aLast.put("color", aColor);
				Assistant.log("PLAN", "COLOR OF THE SHAPES NAMED BY THE WORDS, IN THE KEY: "+aColor);
			}
		}
		//Each value of a key only when the words of the task speak of it ("Make the star cross the image, from left to right": the
		//model added opacity=0 at the start, a fade in nobody asked, h2 of the tutorials)
		String aWords = aP.text+(taskCount <= 1 ? " "+aPrompt : "");
		for(java.util.Iterator<Map<String,Object>> aI = aAnim.iterator();aI.hasNext();) {
			Map<String,Object> aA = aI.next();
			for(String aK : new String[] {"x", "y", "depth", "opacity", "color"}) {
				if(aA.get(aK) != null && !shapeValueSaid(aK, aWords)) {
					Assistant.log("PLAN", "VALUE OF A KEY OF THE SHAPES NOT SAID BY THE WORDS, DROPPED: "+aK+"="+aA.get(aK));
					aA.remove(aK);
				}
			}
			if(aA.get("x") == null && aA.get("y") == null && aA.get("depth") == null && aA.get("opacity") == null && aA.get("color") == null) {
				aI.remove();
			}
		}
		if(aClip != null && aBuild == null && aAnim.isEmpty()) {
			return null;
		}
		for(Map<String,Object> aA : aAnim) {
			aA.put("clip", aClip);
			aL.add(aA);
		}
		Assistant.log("PLAN", "2D SHAPES: "+(aBuild != null ? "new clip \""+aClip+"\"" : "the clip \""+aClip+"\"")+", "+aAnim.size()+" key(s)");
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
		//The option is defined by words the code can see: without a word of the time lines, of a line or of the montage, the
		//thing stays in the media list ("Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye": "on the time lines"
		//0.96 and 0.80 for Gemma 4, m14 of the real benches; on the 141 requests of the benches, this agrees with every plan
		//expected)
		if(!timeLinesNamed(aPrompt)) {
			Assistant.log("PLAN", "NO TIME LINES NAMED BY THE WORDS, THE "+aWhat.toUpperCase()+" STAYS IN THE MEDIA LIST: "+aPrompt);
			return false;
		}
		//With such words, put on the time lines without asking: the model answered by the place of the option ("auf der
		//Audiospur": "on the time lines" 0.84 in one order, 0.02 in the other; "alla fine del montaggio" 0.999 / 0.017: the
		//music and the MPO stayed in the media list, s1 / p6 of the tutorials); on the requests of all the benches, every
		//import or 3D object whose request has such words is expected on the time lines
		Assistant.log("PLAN", "TIME LINES NAMED BY THE WORDS, THE "+aWhat.toUpperCase()+" IS PUT ON THEM: "+aPrompt);
		return true;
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
		return step("set_value", "key", aSim.get("setting"), "value", ""+Math.round(aChosen), "processor", aSim.get("processor"));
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
	 * How the help finds its documentation: -Dtde.assistantRag=graph (default: the sections the knowledge graph links to
	 * the words of the question, AssistantGraph.retrieve(), the base shared with the facts of the actions) | decide (whole
	 * topics chosen by decisions, docsFor(), cut at ANSWER_DOC_MAX: a section far in a topic was lost)
	 */
	static final String RAG = System.getProperty("tde.assistantRag", "graph");
	//Documentation given to an answer by the graph: at most these characters, these sections
	static final int HELP_DOC_MAX = 7000, HELP_SECTIONS = 6;

	/** The sections of the documentation that answer a question (aTask: in English) */
	List<String> helpDocs(String aTask,String aPrompt) throws Exception {
		if(RAG.equals("graph")) {
			List<String> aIds = AssistantGraph.get().retrieve(aTask, aPrompt, world, HELP_DOC_MAX, HELP_SECTIONS);
			if(!aIds.isEmpty()) {
				Assistant.log("DOCUMENTATION FOUND BY THE GRAPH", aTask+" -> "+aIds);
				return aIds;
			}
		}
		return docsFor(aTask+" (from the request: "+aPrompt+")");
	}

	/** The answer to a request for help from the sections aDocs, in aLanguage (null: none) */
	String answerText(String aPrompt,List<String> aDocs,String aLanguage) throws Exception {
		String aTexts = AssistantGUI.sectionTexts(AssistantDocs.sections(), aDocs);
		if(aTexts.length() > ANSWER_DOC_MAX) {
			aTexts = aTexts.substring(0, ANSWER_DOC_MAX);
		}
		//The definitions of the words of the question, in its language (glossary-<lng>.md; the meaning most probable here
		//first): "Was bedeutet Parallaxe?" was answered by steps with the slider of the film grain whose name holds "parallax"
		String aGlossary = "";
		if(!GRAPH.equals("off")) {
			try {
				String aCode = "EN";
				for(String[] aL : AssistantGUI.LANGUAGE_NAMES) {
					if(aL[1].equalsIgnoreCase(aLanguage)) {
						aCode = aL[0];
					}
				}
				aGlossary = AssistantGraph.get().definitions(aPrompt, aCode, world);
				if(aGlossary.isEmpty() && !"EN".equals(aCode)) {
					aGlossary = AssistantGraph.get().definitions(aPrompt, "EN", world);
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		String aSystem = "You answer the questions of the user of the video editor 3Denlive. Answer in "+aLanguage
				+", at most 8 short lines: concrete steps with the buttons and fields as the user sees them (never the gestures "
				+"of the assistant written in the documentation: select_clip, add_media, set_value...). A general question: the "
				+"main steps in order. A question about what a word or a notion means (what is..., what does ... mean): its "
				+"definition first, in one or two lines, from the glossary and the documentation, then where it is in the "
				+"application if the documentation says it. Use only the documentation below, never copy it. If it does not "
				+"say, say you do not know. A greeting: greet back and say in one line what you can do. No JSON, no title.\n\n"
				+(aGlossary.isEmpty() ? "" : "=== Glossary: the words of the question ===\n"+aGlossary+"\n")
				+"=== Documentation ===\n"+aTexts;
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", aPrompt});
		return brain.chat(aSystem, aMsgs, null, ANSWER_TOKENS, null);
	}

	/** A question of the user in English, one line (the words of the documentation; the question as it is when it fails) */
	String inEnglish(String aPrompt) throws Exception {
		List<String[]> aMsgs = new ArrayList<String[]>();
		aMsgs.add(new String[] {"user", aPrompt});
		String aA = brain.chat("Write the question of the user in English, in one line. Only the question, nothing else.", aMsgs, null, 60, null);
		if(aA == null || aA.isBlank()) {
			return aPrompt;
		}
		aA = aA.trim().split("\n")[0].replaceAll("^['\"]|['\"]$", "").trim();
		//Given back in its language (the 2B copied "Comment générer une musique avec l'IA ?": no section found): asked again
		//as a translation, once
		if(!AssistantGraph.languagesOf(AssistantGraph.tokens(aPrompt)).contains("EN") && !isEnglish(aA)) {
			List<String[]> aTr = new ArrayList<String[]>();
			aTr.add(new String[] {"user", "Translate into English: "+aPrompt});
			String aB = brain.chat("Translate the text of the user into English. Only the English translation, in one line.", aTr, null, 60, null);
			if(aB != null && !aB.isBlank()) {
				aB = aB.trim().split("\n")[0].replaceAll("^['\"]|['\"]$", "").trim();
				Assistant.log("PLAN", "QUESTION NOT IN ENGLISH, TRANSLATED AGAIN: "+aA+" -> "+aB);
				if(isEnglish(aB)) {
					return aB;
				}
			}
		}
		return aA;
	}

	/** A text in English: the frequent words of English among its most likely languages */
	static boolean isEnglish(String aText) {
		java.util.Set<String> aL = AssistantGraph.languagesOf(AssistantGraph.tokens(aText));
		return aL.contains("EN") && aL.size() < AssistantGraph.LNGS.length;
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
		if(g != null) {
			g.status(g.tde.gui.lngs.get("Assistant.ReadingDocs"));
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(AssistantDocs.Topic aT : aTopics) {
			aOpts.put(aT.id, aT.name.replaceAll("\\*", ""));
		}
		List<String> aChosen = new ArrayList<String>();
		for(int i = 0;i < 2 && !aOpts.isEmpty() && (g == null || !g.stopRequested);i++) {
			if(i > 0) {
				String aState = "Task: "+aTask+"\nDocumentation already read: "+aChosen;
				//The question and its contrary in one pass
				List<LinkedHashMap<String,Double>> aYN = askAll(List.of(new Object[] {"noul", aState, "Does the task also need documentation about another kind of thing?", null, null}, new Object[] {"noul", aState, "Is the documentation already read enough for the task?", null, null}));
				Map<String,Double> aY = aYN == null ? null : aYN.get(0);
				Map<String,Double> aN = aYN == null ? null : aYN.get(1);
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

	/**
	 * The most probable key of a choice; a near tie asked option by option (bestUntied()): the model may answer a place in
	 * the list whatever the options ("On which line must the media go?" for "add the 3D clip to V1 ...": V2 0.987 listed
	 * third, V1 0.980 listed third in the other order, V2 kept by 0.502 / 0.496, j01 of the 4B on the real benches)
	 */
	String best(String aState,String aQuestion,LinkedHashMap<String,String> aOpts) throws Exception {
		return bestUntied(aState, aQuestion, aOpts, null);
	}

	//A choice whose best option, averaged over both orders, stays under TIE_P is a near tie: its options above TIE_MIN
	//(at most TIE_MAX) are asked one by one
	static final double TIE_P = 0.6, TIE_MIN = 0.15;
	//The questions per candidate decide only when their best leads the next one by at least that much
	static final double UNTIE_MIN = 0.1;
	static final int TIE_MAX = 4;

	/**
	 * The best of a choice among things of the project (aWhat: "the clip"): a near tie (the order of the options decided it:
	 * "Rends la plage un peu plus lumineuse", "Which clip must be changed?" gave Beach.mp4 0.88 listed after Color, Color
	 * 0.90 listed after Beach.mp4, Color by 0.51 / 0.49) asked again per candidate, a yes and its contrary ("does the task
	 * speak about the clip X?"), which no order of a list decides. aWhat null: any choice (best()), each option asked with
	 * the question ("<question> Is it X (its description)?")
	 */
	String bestUntied(String aState,String aQuestion,LinkedHashMap<String,String> aOpts,String aWhat) throws Exception {
		if(aOpts.size() == 1) {
			return aOpts.keySet().iterator().next();
		}
		LinkedHashMap<String,Double> aP = decideBoth(aState, aQuestion, aOpts);
		List<Map.Entry<String,Double>> aSorted = new ArrayList<Map.Entry<String,Double>>(aP.entrySet());
		aSorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
		String aBest = aSorted.get(0).getKey();
		if(aSorted.get(0).getValue() >= TIE_P) {
			return aBest;
		}
		List<String> aCands = new ArrayList<String>();
		for(Map.Entry<String,Double> aE : aSorted) {
			if(aE.getValue() >= TIE_MIN && aCands.size() < TIE_MAX) {
				aCands.add(aE.getKey());
			}
		}
		if(aCands.size() < 2) {
			return aBest;
		}
		List<Object[]> aQs = new ArrayList<Object[]>();
		for(String aC : aCands) {
			String[] aYesNo = aWhat == null ? perOption(aQuestion, aC, aOpts.get(aC)) : perCandidate(aQuestion, aWhat, aC);
			aQs.add(new Object[] {"noul", aState, aYesNo[0], null, null});
			aQs.add(new Object[] {"noul", aState, aYesNo[1], null, null});
		}
		List<LinkedHashMap<String,Double>> aYN = askAll(aQs);
		if(aYN == null) {
			throw new Assistant.StoppedException();
		}
		String aTop = null;
		double aTopY = -1;
		StringBuilder aLog = new StringBuilder();
		for(int i = 0; i < aCands.size(); i++) {
			double aY = (aYN.get(2*i).getOrDefault("1", 0.0)+1-aYN.get(2*i+1).getOrDefault("1", 0.0))/2;
			aLog.append(aCands.get(i)).append(" ").append(String.format(java.util.Locale.ROOT, "%.3f (choice %.3f); ", aY, aP.get(aCands.get(i))));
			if(aY > aTopY) {
				aTopY = aY;
				aTop = aCands.get(i);
			}
		}
		double aSecond = -1;
		for(int i = 0; i < aCands.size(); i++) {
			double aY = (aYN.get(2*i).getOrDefault("1", 0.0)+1-aYN.get(2*i+1).getOrDefault("1", 0.0))/2;
			if(!aCands.get(i).equals(aTop) && aY > aSecond) {
				aSecond = aY;
			}
		}
		if(aTopY-aSecond < UNTIE_MIN) {
			//The questions per candidate do not separate them either: no information, the choice kept. "Rends la plage un
			//peu plus lumineuse" (e01 of the 4B on 2.0.153): Beach.mp4 0.596 in the choice, then 0.626 against 0.665 for
			//Color asked per candidate, and the brightness went to the color background
			Assistant.log("NEAR TIE ASKED PER CANDIDATE", aQuestion+" "+aLog+"-> not decisive, the choice kept: "+aBest);
			return aBest;
		}
		Assistant.log("NEAR TIE ASKED PER CANDIDATE", aQuestion+" "+aLog+"-> "+aTop);
		return aTop;
	}

	/**
	 * The question of a choice asked for one of its options, a yes and its contrary: "Which clip must be moved?" -> "Must the
	 * clip X be moved by the task?" / "Must another clip than X be moved by the task?". "Does the task speak about the clip
	 * X?" chose the clip of reference of a move ("Mets la plage sur la même ligne que la couleur": the color, which the task
	 * speaks about too, t13 of Gemma 4 on the real benches); kept for a question of another form
	 */
	static String[] perOption(String aQuestion,String aKey,String aDesc) {
		String aX = aKey+(aDesc == null || aDesc.isEmpty() ? "" : " ("+aDesc+")");
		return new String[] {aQuestion+" Is it "+aX+"?", aQuestion+" Is it another one than "+aX+"?"};
	}

	static String[] perCandidate(String aQuestion,String aWhat,String aC) {
		Matcher aM = Pattern.compile("^Which clip (?:of [^?]*? )?(must be|is) (\\w+)\\?$").matcher(aQuestion);
		if(aM.find()) {
			String aV = "must be".equals(aM.group(1)) ? "Must" : "Is";
			String aBe = "Must".equals(aV) ? " be " : " ";
			return new String[] {aV+" "+aWhat+" "+aC+aBe+aM.group(2)+" by the task?", aV+" another clip than "+aC+aBe+aM.group(2)+" by the task?"};
		}
		aM = Pattern.compile("^Which clip gets (.+)\\?$").matcher(aQuestion);
		if(aM.find()) {
			return new String[] {"Does "+aWhat+" "+aC+" get "+aM.group(1)+" in the task?", "Does another clip than "+aC+" get "+aM.group(1)+" in the task?"};
		}
		return new String[] {"Does the task speak about "+aWhat+" "+aC+"?", "Does the task speak about something else than "+aWhat+" "+aC+"?"};
	}

	/**
	 * A choice asked twice, the options in their order and in the reverse order, the probabilities averaged: a small
	 * model prefers the first options (the bench: "the beach" gave the clip Color, the first of the list, 7 times)
	 */
	LinkedHashMap<String,Double> decideBoth(String aState,String aQuestion,LinkedHashMap<String,String> aOpts) throws Exception {
		List<String> aKeys = new ArrayList<String>(aOpts.keySet());
		java.util.Collections.reverse(aKeys);
		LinkedHashMap<String,String> aRev = new LinkedHashMap<String,String>();
		for(String aK : aKeys) {
			aRev.put(aK, aOpts.get(aK));
		}
		//Both orders in one pass (the state read once)
		List<LinkedHashMap<String,Double>> aBoth = askAll(List.of(new Object[] {"choice", aState, aQuestion, aOpts, null},
				new Object[] {"choice", aState, aQuestion, aRev, null}));
		LinkedHashMap<String,Double> aP = aBoth == null ? null : aBoth.get(0);
		LinkedHashMap<String,Double> aR = aBoth == null ? null : aBoth.get(1);
		if(aP == null || aR == null) {
			throw new Assistant.StoppedException();
		}
		//The same probabilities by position in both orders (0.963 for the second option, then asked one by one 0.971 for
		//the second again) are the model answering a letter whatever the options, its bf16 logits rounding both gaps to the
		//same value: the average says it does not know (0.5 / 0.5), nothing to ask again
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
		Ent aOwner = soundOwnerClip(aCtx, aCs);
		if(aOwner != null) {
			return aOwner;
		}
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(Ent aC : aCs) {
			aOpts.put(aC.label(), placedNow.containsKey(aC.name) ? PLACED_NOTE : "");
		}
		String aK = bestUntied(aCtx, aQuestion, aOpts, "the clip");
		for(Ent aC : aCs) {
			if(aC.label().equals(aK)) {
				return aC;
			}
		}
		return aCs.get(0);
	}

	/**
	 * The clip whose sound the words of the task say ("the sound of the video", "le son de la vidéo": a sound OF a thing,
	 * AssistantGraph Mention.soundOf), when that thing is ONE clip among aCs: the model chose the music clip for "mute the
	 * sound of the video" (0.92 / 0.56) with that fact given; null otherwise (the choice of the model)
	 */
	Ent soundOwnerClip(String aCtx,List<Ent> aCs) {
		if(GRAPH.equals("off") || aCtx == null) {
			return null;
		}
		java.util.regex.Matcher aT = Pattern.compile("(?m)^Task: (.*)$").matcher(aCtx);
		if(!aT.find()) {
			return null;
		}
		String aTask = aT.group(1);
		try {
			Set<String> aOwners = new java.util.HashSet<String>();
			for(String aText : taskCount <= 1 && lastPrompt != null ? new String[] {aTask, lastPrompt} : new String[] {aTask}) {
				for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
					if(aM.soundOf != null) {
						for(Ent aE : aM.ents) {
							aOwners.add(aE.name);
						}
					}
					else if(aM.soundOwner != null) {
						for(Ent aE : aM.soundOwner.ents) {
							aOwners.add(aE.name);
						}
					}
				}
			}
			Ent aFound = null;
			for(Ent aC : aCs) {
				if(aOwners.contains(aC.name)) {
					if(aFound != null) {
						return null;
					}
					aFound = aC;
				}
			}
			if(aFound != null) {
				Assistant.log("PLAN", "THE CLIP WHOSE SOUND THE WORDS SAY: "+aFound.name+" ("+aTask+")");
			}
			return aFound;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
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
	//Not a number: digits followed by letters that are not a unit, the 3 of "3D" or "3Denlive", the 4 of "4K", the 1080 of "1080p" (the split wrote "the 3D media \"3Denlive
	//logo\"" and a somersault of 3 degrees was done, a1 of the tutorials)
	static final Pattern NUMBER = Pattern.compile("(?<![\\w.])(?:(\\d++)\\s*(?:min\\w*|:)\\s*(\\d++(?:[.,]\\d++)?)|-?\\d++(?:[.,]\\d++)?)"
			+"(?!(?!(?i:s|ms|sec\\w*|secs?|x|h|min\\w*|deg\\w*|fps|db|px|st|nd|rd|th|e|er|ème)\\b)\\p{L})(?![\\w.]*\\.\\w)", Pattern.UNICODE_CHARACTER_CLASS);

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
	 * A text without the names of files (paths) and of the medias of the project: their digits are no values ("Add the video
	 * ~/Videos/Les 50 ans de la station du Corbier en Savoie.mp4 to the timeline": its start typed 00:00:50:00, f2 of the
	 * tutorials, Gemma and Qwen3.5)
	 */
	String withoutNames(String aText) {
		String aT = aText.replaceAll("(~|/|[A-Za-z]:\\\\)[^\\s\"]*(\\s+[^\\s\"]*)*?\\.[A-Za-z0-9]{2,4}\\b", " ");
		if(world != null) {
			List<String> aNames = new ArrayList<String>();
			try {
				for(Ent aM : world.medias()) {
					aNames.add(aM.name);
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			aNames.sort((a, b) -> b.length()-a.length());
			for(String aN : aNames) {
				if(aN.length() > 2) {
					aT = aT.replaceAll("(?i)"+Pattern.quote(aN), " ");
					//Its name without its extension too ("the photo 20240111_103226")
					String aBase = aN.replaceAll("\\.[A-Za-z0-9]{2,4}$", "");
					if(aBase.length() > 2 && !aBase.equals(aN)) {
						aT = aT.replaceAll("(?i)"+Pattern.quote(aBase), " ");
					}
				}
			}
		}
		return aT;
	}

	/**
	 * A number for the task: read in the text of the task (its numbers: one = it, several = a choice among them), else
	 * a short generation (a number said in words: "half", "one second"). The bench: the generation gave 10 for "at 5
	 * seconds"
	 */
	Double number(String aCtx,String aWhat) throws Exception {
		Matcher aTM = Pattern.compile("Task: (.*)").matcher(aCtx);
		String aTask = aTM.find() ? aTM.group(1) : aCtx;
		List<Object[]> aNs = numbers(withoutNames(aTask).replaceAll("\\b\\d+D\\b|\\bV\\d+\\b|\\bA\\d+\\b", ""));
		//The values the knowledge graph derives from the words (a number with its unit: "rotate ... twice" = 720 degrees): the
		//task said "twice", the question "does the task say the angle?" answered no, and one turn was made
		for(Object[] aQ : quantities(aCtx, aTask)) {
			boolean aOfIt = "degrees".equals(aQ[2]) ? aWhat.matches("(?s).*\\b(degrees?|angle)\\b.*") : aWhat.matches("(?s).*\\b(speed|percent)\\b.*");
			if(aOfIt && aNs.stream().noneMatch(n -> ((Double)n[0]).doubleValue() == ((Double)aQ[0]).doubleValue())) {
				aNs.add(aQ);
			}
		}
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
		//The words of the task name the field of that value ("the beginning of V2" = the start of the clip): said, not asked.
		//Bonsai answered 0.23 to "does the task say the new start time?" for "move the clip to the beginning of V2", the
		//fact "beginning" = "Start" of the clip panel given (x13 of Bonsai on 2.0.162: the clip moved, its start not typed)
		String aAsked = aWhat;
		if(aWhat.contains("start time") && aNs.isEmpty() && namesNode(aTask, "control:ClipStartTime")) {
			Assistant.log("PLAN", "THE START NAMED BY THE WORDS: "+aTask);
			//Said in words: the value asked as such (Bonsai answered NONE to "the new start time of the clip in seconds (NONE
			//when the task gives no time)" for "move the clip to the beginning of V2", x13 on 2.0.163)
			aAsked = aWhat.replaceAll("\\s*\\(NONE[^)]*\\)", "")+" (said in words: the beginning, the start = 0)";
		}
		else {
			Map<String,Double> aSays = ask("noul", aCtx, "Does the task say "+aWhat.replaceAll("\\s*\\([^)]*\\)", "")
					+"? (in words: at the beginning, half, one second...)", null, null);
			if(aSays == null) {
				throw new Assistant.StoppedException();
			}
			if(aSays.get("1") < 0.5) {
				return null;
			}
		}
		String aA = extract(aCtx, aAsked+" (a number only)");
		if(aA == null) {
			return null;
		}
		Matcher aM = Pattern.compile("-?\\d+(?:[.,]\\d+)?").matcher(aA);
		Double aV = aM.find() ? Double.parseDouble(aM.group().replace(',', '.')) : null;
		//A value is typed only when the words say it (digits, a number in words, the start named): the generation read it
		//elsewhere. "on the beach scene" (a line of the split of "Fondu d'entrée d'une seconde et fondu de sortie de deux
		//secondes sur la plage") got "0.0-12.0", the times of the clip in the state: an end at 0 s typed (x08 of the 4B Q8_0)
		if(aV != null && !saidByWords(aCtx, aTask, aV, aAsked != aWhat)) {
			Assistant.log("PLAN", "VALUE NOT IN THE WORDS, NOT USED: "+fmt(aV)+" for "+aWhat+" ("+aTask+")");
			return null;
		}
		return aV;
	}

	//"one second" and its words in the 6 languages: the value 1
	static final Pattern ONE_WORDS = Pattern.compile("(?<![\\p{L}])(one|a|an|un|une|ein|eine|einen|einer|uno|una|um|uma)\\s+(second|seconde|sekunde|segundo|secondo|minute|minuto)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/**
	 * The value aV is said by the words of the task or of its request (aCtx "Request of the user...: ..."): one of their
	 * numbers in digits, a number or a multiplier in words the graph knows ("deux", "half"), "one second" for 1, 0 when the
	 * start is named (aStartNamed: "the beginning of V2")
	 */
	boolean saidByWords(String aCtx,String aTask,double aV,boolean aStartNamed) {
		if(aV == 0 && aStartNamed) {
			return true;
		}
		Matcher aRM = Pattern.compile("Request of the user[^:\\n]*: (.*)").matcher(aCtx);
		String aReq = aRM.find() ? aRM.group(1) : null;
		String aAll = aTask+(aReq != null ? "\n"+aReq : "");
		for(Object[] aN : numbers(aAll)) {
			if(Math.abs((Double)aN[0]-aV) < 1e-6) {
				return true;
			}
		}
		if(aV == 1 && ONE_WORDS.matcher(aAll).find()) {
			return true;
		}
		if(GRAPH.equals("off")) {
			//Nothing to check the words with: the value as the model read it
			return true;
		}
		try {
			for(String aT : aReq != null ? List.of(aTask, aReq) : List.of(aTask)) {
				AssistantGraph.Qualification aQ = AssistantGraph.get().qualify(null, aT, world);
				for(AssistantGraph.Mention aMe : aQ.mentions) {
					String aId = aMe.label.node.id;
					if((aId.startsWith("number:") || aId.startsWith("times:")) && Math.abs(Double.parseDouble(aId.substring(aId.indexOf(':')+1))-aV) < 1e-6) {
						return true;
					}
				}
				for(Object[] aQt : aQ.quantities) {
					if(Math.abs(((Number)aQt[0]).doubleValue()-aV) < 1e-6) {
						return true;
					}
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return true;
		}
		return false;
	}

	static String fmt(double aV) {
		return aV == Math.rint(aV) ? ""+(long)aV : ""+aV;
	}

	/** The quantities the knowledge graph derives from the words of a task (and of its request when it is one task) */
	List<Object[]> quantities(String aCtx,String aTask) {
		if(GRAPH.equals("off")) {
			return List.of();
		}
		try {
			Matcher aRM = Pattern.compile("Request of the user[^:]*: (.*)").matcher(aCtx);
			String aReq = aRM.find() && taskCount <= 1 ? aRM.group(1) : null;
			return AssistantGraph.get().qualify(aTask, aReq, world).quantities;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return List.of();
		}
	}

	/** The kind of a media, in words (the decisions tell a 3D model from a color background) */
	static String kind(Media aM) {
		if(aM instanceof com.cubaix.TDenlive.medias.ColorBck) {
			return "color background";
		}
		int aK = com.cubaix.TDenlive.medias.MediaList.kindOf(aM);
		String aS = aK >= 0 && aK < AssistantDriver.KINDS.length ? AssistantDriver.KINDS[aK] : "media";
		aS += com.cubaix.TDenlive.medias.MediaList.isStereo(aM) ? ", 3D" : ", 2D";
		//The auto rotation of a 3D model: not seen in the state, a spin was "not verifiable", the task reported not done
		//although done, and a task giving its speed again was decided again (d04)
		if(aM instanceof com.cubaix.TDenlive.medias.Model3DMedia aMM && aMM.getModel() != null && aMM.getModel().spin != 0) {
			aS += ", "+spinText(aMM.getModel().spin);
		}
		return aS;
	}

	/** The auto rotation of a 3D model as the state says it (degrees per second) */
	static String spinText(double aSpin) {
		return "turns all the time: a turn in "+String.format(java.util.Locale.ROOT, "%.1f", 360/Math.abs(aSpin))+" s";
	}

	/** The one color of the palette the words of the task name (and of its request when it is one task), else null */
	String colorNamed(String aCtx,String aTask) {
		if(GRAPH.equals("off")) {
			return null;
		}
		try {
			Matcher aRM = Pattern.compile("Request of the user[^:]*: (.*)").matcher(aCtx);
			String aReq = aRM.find() && taskCount <= 1 ? aRM.group(1) : null;
			Set<String> aC = new java.util.LinkedHashSet<String>();
			for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aTask, aReq, world).mentions) {
				if(aM.label.node.type.equals("color")) {
					aC.add(aM.label.node.name);
				}
			}
			if(aC.size() == 1) {
				Assistant.log("PLAN", "COLOR NAMED BY THE WORDS: "+aC.iterator().next());
				return aC.iterator().next();
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return null;
	}

	/**
	 * The one layout of a file the words name (vocabulary.md: "one per eye" = left_right, "SBS" = parallel...): those of the
	 * task, else those of its request when it names one ("Add the two videos left.mp4 and right.mp4, one per eye" was split
	 * into one task per eye; the choice gave parallel to the left file: 0.59 left_right in one order, 0.01 in the other)
	 */
	/** A video / a photo named by its kind in the 6 languages (a texture of a 3D object) */
	static final Pattern VIDEO_WORDS = Pattern.compile("\\b(videos?|vid[ée]os?|v[íi]deos?|clips?|film\\w*)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern PHOTO_WORDS = Pattern.compile("\\b(photos?|fotos?|fotograf\\w*|images?|imagens?|imagen|immagin\\w*|bild\\w*|picture\\w*)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** A word of a stereo layout in the 6 languages (none said: a 2D file) */
	static final Pattern STEREO_WORDS = Pattern.compile("(\\b3D\\b|st[ée]r[ée]o|est[ée]reo|anagl[iy]\\w*|an[áa]glif\\w*|\\bSBS\\b|side by side|c[ôo]te [àa] c[ôo]te|"
			+"nebeneinander|lado a lado|affiancat\\w*|crois\\w*|cross\\w*|gekreuzt\\w*|cruzad\\w*|incrociat\\w*|parall[eè]l\\w*|paralel\\w*|\\bMPO\\b|"
			+"_(sbs|hsbs|x|p|lr|tb|ou)\\b|\\beyes?\\b|\\b[œo]eil\\b|\\byeux\\b|\\bAuge\\w*|\\bojos?\\b|\\bocchi[oe]?\\b|\\bolhos?\\b)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	static final Pattern AUDIO_FILE = Pattern.compile("\\.(mp3|wav|m4a|aac|flac|ogg|opus|wma|aiff?)$", Pattern.CASE_INSENSITIVE);
	/**
	 * The layouts a file can have: a sound file only "sound", an image or a video never; "two files, one per eye" only when
	 * the words name two files (k2 of the tutorials: one photo given left_right, 0.95 in one order and 0.03 in the other, and
	 * the import went to the executor, which gave the same file for both eyes)
	 */
	LinkedHashMap<String,String> layoutsFor(String aPath,String aText) {
		LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
		boolean aSound = aPath != null && AUDIO_FILE.matcher(aPath.trim()).find();
		Set<String> aFiles = new java.util.HashSet<String>();
		Matcher aM = FILE_NAMED.matcher(aText == null ? "" : aText);
		while(aM.find()) {
			aFiles.add(new java.io.File(aM.group().replaceAll("[.,;:!?)\\]\"']+$", "")).getName().toLowerCase());
		}
		for(Map.Entry<String,String> aE : LAYOUTS.entrySet()) {
			if(aSound != "sound".equals(aE.getKey()) || "left_right".equals(aE.getKey()) && aFiles.size() < 2) {
				continue;
			}
			aL.put(aE.getKey(), aE.getValue());
		}
		if(aL.size() < LAYOUTS.size()) {
			Assistant.log("PLAN", "LAYOUTS POSSIBLE FOR "+aPath+": "+aL.keySet());
		}
		return aL;
	}

	String layoutNamed(String aTask,String aPrompt) {
		if(GRAPH.equals("off")) {
			return null;
		}
		try {
			for(String aText : new String[] {aTask, aPrompt}) {
				if(aText == null) {
					continue;
				}
				Set<String> aL = new java.util.LinkedHashSet<String>();
				for(AssistantGraph.Mention aM : AssistantGraph.get().qualify(aText, null, world).mentions) {
					if(aM.label.node.id.startsWith("value:Layout.")) {
						aL.add(aM.label.node.name);
					}
				}
				if(aL.size() == 1 && LAYOUTS.containsKey(aL.iterator().next())) {
					Assistant.log("PLAN", "LAYOUT NAMED BY THE WORDS: "+aL.iterator().next());
					return aL.iterator().next();
				}
				if(aL.size() > 1) {
					return null;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return null;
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
