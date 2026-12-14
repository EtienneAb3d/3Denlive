package com.cubaix.TDenlive;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Vector;

import org.eclipse.swt.graphics.Cursor;

import com.cubaix.TDenlive.GUI.TDeGUI;
import com.cubaix.TDenlive.ffmpeg.AudioReader;
import com.cubaix.TDenlive.ffmpeg.VideoThumbnailer;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.MediaList;
import com.cubaix.TDenlive.medias.Selected;
import com.cubaix.TDenlive.medias.StereoImage;
import com.cubaix.TDenlive.medias.StereoMovie;
import com.cubaix.TDenlive.medias.VideoTimeLine;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.Depthmap;
import com.cubaix.TDenlive.processors.DepthmapStereo;
import com.cubaix.TDenlive.depth.ComputedDepthmap;
import com.cubaix.TDenlive.medias.TimeLineStack;
import com.cubaix.TDenlive.shapes.ProjectFonts;
import com.cubaix.TDenlive.xml.XmlMinimalParser;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class TDenlive {
	static final public String TDeVersion = readVersion();

	//Version is kept in VERSION.txt, next to this class (src/ in dev, the jar in delivery)
	static String readVersion() {
		try(InputStream aIs = TDenlive.class.getResourceAsStream("VERSION.txt")) {
			return new String(aIs.readAllBytes(), StandardCharsets.UTF_8).trim();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return "?";
		}
	}
	
	public String tdeDir = System.getProperty("user.home")+File.separatorChar+"3Denlive";
	{
		if(!new File(tdeDir).exists()) {
			new File(tdeDir).mkdirs();
		}
	}
	public String configPath = tdeDir+File.separatorChar+"3De.conf";
	public String renderDir = tdeDir+File.separatorChar+"Rendered";
	
	public String lastDir = null;
	public String projectDir = null;
	public String projectName = null;
 
	public TDConfig config = null;
	public TDeGUI gui = null;
	
	public MediaList mediaList = null;
	//Time lines of the active montage (montage.stack): shown, played and rendered
	public TimeLineStack timeLineStack = null;
	//Montages of the project, the main one (the whole project) first; the active one (see Montage)
	public Vector<com.cubaix.TDenlive.medias.Montage> montages = new Vector<com.cubaix.TDenlive.medias.Montage>();
	public com.cubaix.TDenlive.medias.Montage montage = null;
	
	public Selected selected = new Selected();

	public com.cubaix.TDenlive.medias.Montage mainMontage() {
		return montages.isEmpty() ? null : montages.firstElement();
	}

	public com.cubaix.TDenlive.medias.Montage montageByUID(long aUID) {
		for(com.cubaix.TDenlive.medias.Montage aM : new Vector<com.cubaix.TDenlive.medias.Montage>(montages)) {
			if(aM.UID == aUID) {
				return aM;
			}
		}
		return null;
	}

	/** The montage of a stack, null if none */
	public com.cubaix.TDenlive.medias.Montage montageOf(TimeLineStack aStack) {
		for(com.cubaix.TDenlive.medias.Montage aM : new Vector<com.cubaix.TDenlive.medias.Montage>(montages)) {
			if(aM.stack == aStack) {
				return aM;
			}
		}
		return null;
	}

	/** The time lines of all the montages, the active one first */
	/** Nothing in the project: no media, no clip in any montage, no montage besides the main one */
	public boolean isEmptyProject() {
		if(mediaList != null && !mediaList.mediaList.isEmpty()) {
			return false;
		}
		if(montages.size() > 1) {
			return false;
		}
		for(TimeLineStack aS : allStacks()) {
			for(com.cubaix.TDenlive.medias.VideoTimeLine aL : aS.videoTimeLineStack) {
				if(!aL.clipList.isEmpty()) {
					return false;
				}
			}
			for(com.cubaix.TDenlive.medias.VideoTimeLine aL : aS.audioTimeLineStack) {
				if(!aL.clipList.isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	public Vector<TimeLineStack> allStacks() {
		Vector<TimeLineStack> aSs = new Vector<TimeLineStack>();
		if(timeLineStack != null) {
			aSs.add(timeLineStack);
		}
		for(com.cubaix.TDenlive.medias.Montage aM : new Vector<com.cubaix.TDenlive.medias.Montage>(montages)) {
			if(!aSs.contains(aM.stack)) {
				aSs.add(aM.stack);
			}
		}
		return aSs;
	}

	/** Makes aM the active montage (its time lines are timeLineStack): the views follow in TDeGUI.showMontage() */
	public void setActiveMontage(com.cubaix.TDenlive.medias.Montage aM) {
		if(aM == null) {
			return;
		}
		montage = aM;
		timeLineStack = aM.stack;
	}

	//Project file content at the last opening or saving: the montage is modified if it differs
	String savedXml = null;

	/**
	 * Keep the current state of the montage as the saved one (after opening or saving the project)
	 */
	public void markSaved() {
		try {
			savedXml = projectXml();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			savedXml = null;
		}
	}

	/**
	 * True if the montage changed since the last opening or saving of the project
	 */
	public boolean isModified() {
		try {
			return !projectXml().equals(savedXml);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return true;
		}
	}

	/**
	 * Work folder of the project: the WorkCache sub folder of the project folder, so that moving or
	 * deleting the project folder takes everything. It holds the decoded sounds (see ffmpeg.AudioReader)
	 * and the work copies of the videos (see StringUtils.path2workingcopy()), named from their source:
	 * the projects of the same folder can share it. A project not yet saved uses ~/3Denlive/WorkCache.
	 * The files of the former audio cache (<project>_3De_AudioCache, 1.0.15 and before) are moved into it.
	 */
	public String getWorkCacheDir() {
		String aProjectDir = projectDir == null || projectName == null ? tdeDir : projectDir;
		File aDir = new File(aProjectDir, "WorkCache");
		String aBase = projectName == null ? null : projectName.replaceAll("(?i)[.]3de$", "");
		for(String aOldName : new String[] {aBase == null ? null : aBase+"_3De_AudioCache", projectDir == null || projectName == null ? "Unsaved_3De_AudioCache" : null}) {
			if(aOldName != null) {
				moveCacheFiles(new File(aProjectDir, aOldName), aDir);
			}
		}
		return aDir.getPath();
	}

	/**
	 * Move the files of a former cache folder into the work folder, then remove it
	 */
	static void moveCacheFiles(File aOld,File aDir) {
		if(!aOld.isDirectory()) {
			return;
		}
		try {
			if(!aDir.exists() && aOld.renameTo(aDir)) {
				return;
			}
			aDir.mkdirs();
			File[] aFs = aOld.listFiles();
			if(aFs != null) {
				for(File aF : aFs) {
					File aTo = new File(aDir, aF.getName());
					if(aF.isFile() && !aTo.exists()) {
						java.nio.file.Files.move(aF.toPath(), aTo.toPath());
					}
				}
			}
			//Only if all moved (a file already in the work folder is kept in the old one)
			aOld.delete();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	/**
	 * Copy the video work copies from a previous work folder of the project to the current one
	 * (save under another name; the sounds are copied by saveProject())
	 */
	public void copyWorkCacheFrom(String aOldWorkCacheDir) {
		String aWorkCacheDir = getWorkCacheDir();
		if(aOldWorkCacheDir == null || new File(aOldWorkCacheDir).getAbsoluteFile().equals(new File(aWorkCacheDir).getAbsoluteFile())) {
			return;
		}
		for(Media aM : mediaList.mediaList) {
			if(aM instanceof StereoMovie) {
				((StereoMovie)aM).copyWorkCopies(aOldWorkCacheDir, aWorkCacheDir);
			}
		}
		//Depth maps computed for the clips, in the work folder when they could not go next to their media
		for(TimeLineStack aTLS : allStacks())
		for(VideoTimeLine aTL : aTLS.videoTimeLineStack) {
			for(Clip aC : aTL.clipList) {
				Processor aDP = aC.getDepthProcessor();
				ComputedDepthmap aCD = aDP instanceof Depthmap ? ((Depthmap)aDP).computed
						: (aDP instanceof DepthmapStereo ? ((DepthmapStereo)aDP).computed : null);
				if(aCD != null) {
					aCD.copyFromWorkDir(aOldWorkCacheDir, aWorkCacheDir);
				}
			}
		}
	}
	
	/**
	 * True if this output ratio name is the "1st media" one (in any language, as saved in the projects)
	 */
	public static boolean isFirstMediaRatioName(String aName) {
		return aName != null && (aName.equals(TDConfig.RATIONAMES[TDConfig.RATIO_FIRSTMEDIA])
				|| aName.equals(TDConfig.RATIOSHORTNAMES[TDConfig.RATIO_FIRSTMEDIA])
				|| aName.matches("1M|1er|1st|1er media|1st media"));
	}

	/**
	 * Ratio of the first media of the list having an image size of its own (16:9 if none),
	 * applied to the output if the "1st media" ratio is selected
	 */
	public void updateFirstMediaRatio() {
		double aRatio = TDConfig.RATIOVALUES[TDConfig.RATIO_16_9];
		for(Media aM : mediaList.mediaList) {
			if(com.cubaix.TDenlive.medias.Montage.of(this, aM) != null) {
				continue;
			}
			double aR = aM.getDisplayRatio();
			if(aR > 0) {
				aRatio = aR;
				break;
			}
		}
		config.origRatio = aRatio;
		if(isFirstMediaRatioName(config.outRatioName)) {
			config.outRatio = aRatio;
		}
	}

	public void resetViews() {
		gui.display.syncExec(new Runnable() {
			@Override
			public void run() {
				mediaList.mediaList.clear();
				updateFirstMediaRatio();
				//The main montage only, active
				com.cubaix.TDenlive.medias.Montage aMain = mainMontage();
				montages.clear();
				montages.add(aMain);
				aMain.name = null;
				setActiveMontage(aMain);
				timeLineStack.videoTimeLineStack.clear();
				timeLineStack.audioTimeLineStack.clear();
				gui.setMultiPropsPanel(gui.MULTIPROPSPANEL_PROPS);
				gui.setMultiMonitorPanel(gui.MULTIMONITORPANEL_MONITOR);
				gui.monitorGUI.setMedia(null);
				timeLineStack.setRequestedTimePosMS(0);
			}
		});
	}
	
	public void openProject(String aPath) {
		try {
			resetViews();
			//The fonts of its texts, even if not installed here
			ProjectFonts.register(aPath);
			
			XmlMinimalParser aXMP = new XmlMinimalParser();
			Vector<XmlObject> aOs = aXMP.parse(aPath);
			for(int o = 0;o < aOs.size();o++) {
				XmlObject aO = aOs.elementAt(o);
				if(aO instanceof XmlTag) {
					XmlTag aT = (XmlTag)aO;
					if("outRatio".equalsIgnoreCase(aT.tagName)) {
						o++;
						config.outRatio = Double.parseDouble(aOs.elementAt(o).text);
						continue;
					}
					if("outRatioName".equalsIgnoreCase(aT.tagName)) {
						o++;
						config.outRatioName = aOs.elementAt(o).text;
						continue;
					}
					if("MediaList".equalsIgnoreCase(aT.tagName)) {
						o = mediaList.openProject(aOs, o);
					}
					if("TimeLineList".equalsIgnoreCase(aT.tagName)) {
						o = timeLineStack.openProject(aOs, o);
					}
					if("masterName".equalsIgnoreCase(aT.tagName)) {
						o = com.cubaix.TDenlive.medias.Montage.openMasterName(this, aOs, o);
						continue;
					}
					if("Montage".equalsIgnoreCase(aT.tagName)) {
						com.cubaix.TDenlive.medias.Montage[] aM = new com.cubaix.TDenlive.medias.Montage[1];
						o = com.cubaix.TDenlive.medias.Montage.openProject(this, aOs, o, aM, null);
						if(aM[0] != null) {
							montages.add(aM[0]);
						}
					}
				}
			}
			//Renderings of the montages: up to date or not as saved
			com.cubaix.TDenlive.medias.Montage.afterOpen(this);
			//The saved ratio of a "1st media" project may be outdated
			updateFirstMediaRatio();
			if(gui.monitorControlGUI != null) {
				gui.monitorControlGUI.setRatio(config.outRatioName);
			}
			gui.mediaListGUI.redraw();
			if(gui.montageListGUI != null) {
				gui.montageListGUI.redraw();
			}
			gui.timeLinesGUI.redraw();
			//Show the montage in the monitor (as when clicking the timelines), instead of a black preview
			gui.display.syncExec(new Runnable() {
				@Override
				public void run() {
					gui.monitorGUI.setMedia(timeLineStack);
					markSaved();
				}
			});
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	/**
	 * The project file content (current state of the montage)
	 */
	/**
	 * The project file content written in the folder aDir: the paths of the files inside it relative to it
	 * (ProjectFiles.forSave()); aDir null: projectXml()
	 */
	public String projectXml(String aDir) throws Exception {
		if(aDir == null) {
			return projectXml();
		}
		return com.cubaix.TDenlive.utils.ProjectFiles.withSaveDir(aDir, () -> projectXml());
	}

	public String projectXml() throws Exception {
		StringBuffer aSB = new StringBuffer();
		aSB.append("<3De>\n");
		aSB.append("	<outRatio>"+config.outRatio+"</outRatio>\n");
		aSB.append("	<outRatioName>"+config.outRatioName+"</outRatioName>\n");
		aSB.append("	<MediaList>\n");
		mediaList.saveProject(aSB);
		aSB.append("	</MediaList>\n");
		aSB.append("	<TimeLineList>\n");
		//The main montage (the whole project), as before the montages
		(mainMontage() != null ? mainMontage().stack : timeLineStack).saveProject(aSB);
		aSB.append("	</TimeLineList>\n");
		com.cubaix.TDenlive.medias.Montage.saveMasterName(this, aSB);
		if(montages.size() > 1) {
			aSB.append("	<Montages>\n");
			for(com.cubaix.TDenlive.medias.Montage aM : new Vector<com.cubaix.TDenlive.medias.Montage>(montages)) {
				if(!aM.isMain()) {
					aM.saveProject(aSB);
				}
			}
			aSB.append("	</Montages>\n");
		}
		aSB.append("</3De>\n");
		return aSB.toString();
	}

	/**
	 * Zip the project (current state) and its media files into Packed/<project>.zip (<project>_2.zip... if it
	 * exists). Everything is in a <project>/ root folder, the .3De naming the medias by their file name only:
	 * opened from there, they are found next to it (see findPath()). Files not found are added to aMissing.
	 */
	public File packProject(Vector<String> aMissing) throws Exception {
		String aName = projectName == null ? "3Denlive" : projectName.replaceAll("(?i)([.]3de)+$", "");
		File aPackedDir = new File(tdeDir, "Packed");
		aPackedDir.mkdirs();
		File aZip = new File(aPackedDir, aName+".zip");
		for(int v = 2;aZip.exists();v++) {
			aZip = new File(aPackedDir, aName+"_"+v+".zip");
		}
		//Media files, with a unique name in the zip
		java.util.LinkedHashMap<String,String> aFiles = new java.util.LinkedHashMap<String,String>();
		java.util.HashSet<String> aNames = new java.util.HashSet<String>();
		aNames.add((aName+".3De").toLowerCase());
		for(Media aM : mediaList.mediaList) {
			//The renderings of the montages in their sub folder, as in the project folder
			String aSub = com.cubaix.TDenlive.medias.Montage.of(this, aM) != null ? com.cubaix.TDenlive.medias.Montage.DIR+"/" : "";
			for(String aP : aM.getFilePaths()) {
				if(aFiles.containsKey(aP)) {
					continue;
				}
				if(!new File(aP).isFile()) {
					aMissing.add(aP);
					continue;
				}
				String aFileName = new File(aP).getName();
				String aBase = aFileName.replaceAll("[.][^.]*$", "");
				String aExt = aFileName.substring(aBase.length());
				for(int n = 2;aNames.contains((aSub+aFileName).toLowerCase());n++) {
					aFileName = aBase+"_"+n+aExt;
				}
				aNames.add((aSub+aFileName).toLowerCase());
				aFiles.put(aP, aSub+aFileName);
			}
		}
		//Depth maps computed for the clips: next to their media, named after its packed name
		java.util.LinkedHashMap<String,String> aDepthFiles = new java.util.LinkedHashMap<String,String>();
		for(TimeLineStack aTLS : allStacks())
		for(VideoTimeLine aTL : aTLS.videoTimeLineStack) {
			for(Clip aC : aTL.clipList) {
				Processor aDP = aC.getDepthProcessor();
				ComputedDepthmap aCD = aDP instanceof Depthmap ? ((Depthmap)aDP).computed
						: (aDP instanceof DepthmapStereo ? ((DepthmapStereo)aDP).computed : null);
				if(aCD == null || !(aC.getMedia() instanceof StereoImage)) {
					continue;
				}
				String[] aSrcs = ComputedDepthmap.sources((StereoImage)aC.getMedia());
				for(int i = 0;i < aSrcs.length;i++) {
					String aDepth = aCD.files[Math.min(i, aCD.files.length-1)];
					String aPacked = aFiles.get(aSrcs[i]);
					if(aPacked != null && new File(aDepth).isFile() && !aDepthFiles.containsKey(aDepth)) {
						String aPackedSub = new File(aPacked).getParent();
						String aDepthDir = aPackedSub == null ? "" : aPackedSub.replace(File.separatorChar, '/')+"/";
						String aDepthName = new File(ComputedDepthmap.depthPath(aPacked, "", aDepth.toLowerCase().endsWith(".mp4"),
								new File(aDepth).getName().contains(ComputedDepthmap.SUFFIX_ANAGLYPH))).getName();
						if(aDepth.endsWith(".partial.mp4")) {
							//Computed on parts of the video (depth.DepthRanges): the partial depth video and its description
							aDepthName = ComputedDepthmap.partialPath(aDepthName);
							aDepthFiles.put(com.cubaix.TDenlive.depth.DepthRanges.txtPath(aDepth),
									aDepthDir+com.cubaix.TDenlive.depth.DepthRanges.txtPath(aDepthName));
						}
						aDepthFiles.put(aDepth, aDepthDir+aDepthName);
					}
				}
			}
		}
		//3D scenes precomputed for the 2D->3D scene processors (depth.ComputedScenes): next to their media, named after
		//its packed name (the end of the name kept: model, rotation), all the frames of a video (its folder)
		java.util.LinkedHashMap<File,String> aSceneFiles = new java.util.LinkedHashMap<File,String>();
		for(TimeLineStack aTLS : allStacks())
		for(VideoTimeLine aTL : aTLS.videoTimeLineStack) {
			for(Clip aC : aTL.clipList) {
				if(!(aC.getMedia() instanceof StereoImage)) {
					continue;
				}
				StereoImage aSI = (StereoImage)aC.getMedia();
				String aPacked = aFiles.get(aSI.getPathL());
				if(aPacked == null) {
					continue;
				}
				for(Processor aP : aC.getProcessors()) {
					if(!(aP instanceof com.cubaix.TDenlive.processors.Scene3D)) {
						continue;
					}
					com.cubaix.TDenlive.depth.ComputedScenes aCS = com.cubaix.TDenlive.depth.ComputedScenes.find(this, aSI
							, ((com.cubaix.TDenlive.processors.Scene3D)aP).sceneModel);
					if(aCS == null || aCS.file == null) {
						continue;
					}
					String aOrigBase = new File(aSI.getPathL()).getName().replaceAll("[.][^.]*$", "");
					String aName0 = aCS.file.getName();
					if(!aName0.startsWith(aOrigBase)) {
						continue;
					}
					String aPackedSub = new File(aPacked).getParent();
					String aDest = (aPackedSub == null ? "" : aPackedSub.replace(File.separatorChar, '/')+"/")
							+new File(aPacked).getName().replaceAll("[.][^.]*$", "")+aName0.substring(aOrigBase.length());
					if(aCS.file.isFile()) {
						aSceneFiles.putIfAbsent(aCS.file, aDest);
					}
					else if(aCS.file.isDirectory()) {
						File[] aFs = aCS.file.listFiles();
						if(aFs != null) {
							java.util.Arrays.sort(aFs);
							for(File aF : aFs) {
								if(aF.isFile()) {
									aSceneFiles.putIfAbsent(aF, aDest+"/"+aF.getName());
								}
							}
						}
					}
				}
			}
		}
		String aXml = projectXml();
		//Fonts of the texts, in the fonts folder of the packed project
		java.util.LinkedHashMap<File,String> aFonts = new java.util.LinkedHashMap<File,String>();
		java.util.HashSet<String> aFontNames = new java.util.HashSet<String>();
		for(File aF : ProjectFonts.usedFiles(aXml)) {
			if(aFontNames.add(aF.getName().toLowerCase())) {
				aFonts.put(aF, aName+"/"+ProjectFonts.DIR+"/"+aName+"/"+aF.getName());
			}
		}
		for(java.util.Map.Entry<String,String> aE : aFiles.entrySet()) {
			aXml = aXml.replace(">"+aE.getKey()+"<", ">"+aE.getValue()+"<");
		}
		File aTmp = new File(aPackedDir, aZip.getName()+".tmp");
		try(java.util.zip.ZipOutputStream aZOS = new java.util.zip.ZipOutputStream(
				new java.io.BufferedOutputStream(new FileOutputStream(aTmp)), StandardCharsets.UTF_8)) {
			aZOS.putNextEntry(new java.util.zip.ZipEntry(aName+"/"));
			aZOS.closeEntry();
			aZOS.putNextEntry(new java.util.zip.ZipEntry(aName+"/"+aName+".3De"));
			aZOS.write(aXml.getBytes(StandardCharsets.UTF_8));
			aZOS.closeEntry();
			for(java.util.Map.Entry<String,String> aE : aFiles.entrySet()) {
				java.util.zip.ZipEntry aZE = new java.util.zip.ZipEntry(aName+"/"+aE.getValue());
				aZE.setTime(new File(aE.getKey()).lastModified());
				aZOS.putNextEntry(aZE);
				java.nio.file.Files.copy(new File(aE.getKey()).toPath(), aZOS);
				aZOS.closeEntry();
			}
			for(java.util.Map.Entry<String,String> aE : aDepthFiles.entrySet()) {
				java.util.zip.ZipEntry aZE = new java.util.zip.ZipEntry(aName+"/"+aE.getValue());
				aZE.setTime(new File(aE.getKey()).lastModified());
				aZOS.putNextEntry(aZE);
				java.nio.file.Files.copy(new File(aE.getKey()).toPath(), aZOS);
				aZOS.closeEntry();
			}
			for(java.util.Map.Entry<File,String> aE : aSceneFiles.entrySet()) {
				java.util.zip.ZipEntry aZE = new java.util.zip.ZipEntry(aName+"/"+aE.getValue());
				aZE.setTime(aE.getKey().lastModified());
				aZOS.putNextEntry(aZE);
				java.nio.file.Files.copy(aE.getKey().toPath(), aZOS);
				aZOS.closeEntry();
			}
			for(java.util.Map.Entry<File,String> aE : aFonts.entrySet()) {
				java.util.zip.ZipEntry aZE = new java.util.zip.ZipEntry(aE.getValue());
				aZE.setTime(aE.getKey().lastModified());
				aZOS.putNextEntry(aZE);
				java.nio.file.Files.copy(aE.getKey().toPath(), aZOS);
				aZOS.closeEntry();
			}
		}
		catch(Throwable t) {
			aTmp.delete();
			throw t;
		}
		//Complete only: a stopped or failed packing leaves no partial zip
		if(!aTmp.renameTo(aZip)) {
			aTmp.delete();
			throw new java.io.IOException("Cannot rename "+aTmp+" to "+aZip);
		}
		return aZip;
	}

	public boolean saveProject(String aPath) {
		try {
			//The renderings of the montages: in the project folder, saved out of date when they are (see Montage)
			if(new File(aPath).getAbsoluteFile().getParentFile().equals(projectDir == null ? null : new File(projectDir).getAbsoluteFile())) {
				com.cubaix.TDenlive.medias.Montage.keepRendersInProject(this);
			}
			com.cubaix.TDenlive.medias.Montage.refreshStates(this);
			//The files inside the folder of the project file written relative to it (folder movable)
			String aXml = projectXml(new File(aPath).getAbsoluteFile().getParent());
			BufferedWriter aBW = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(aPath), "UTF-8"));
			aBW.write(aXml);
			aBW.flush();
			aBW.close();
			//The decoded sounds go with the project
			AudioReader.copyCachesTo(getWorkCacheDir());
			//The images precomputed by the AI hole filling, as videos (background): found again at the next opening
			com.cubaix.TDenlive.processors.InpaintVideos.save(this);
			//And the fonts of its texts (only those used)
			ProjectFonts.save(aPath, aXml);
			return true;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return false;
		}
	}
	
	/**
	 * Images of the medias of the media list used as textures of the 3D models (Texture3D.MEDIA): both views,
	 * rotation included, a video at the time looped over its duration
	 */
	void installTextureMedias() {
		com.cubaix.TDenlive.model3d.Texture3D.medias = new com.cubaix.TDenlive.model3d.Texture3D.MediaSource() {
			Media media(long aUID) {
				Media aM = mediaList != null ? mediaList.getMediaByUID(aUID) : null;
				return aM instanceof com.cubaix.TDenlive.medias.StereoImage && !(aM instanceof com.cubaix.TDenlive.medias.Model3DMedia) ? aM : null;
			}

			@Override
			public java.awt.image.BufferedImage[] views(long aUID, int aMode, long aTimeMS) {
				return views(aUID, aMode, aTimeMS, "");
			}

			@Override
			public java.awt.image.BufferedImage[] views(long aUID, int aMode, long aTimeMS, String aStream) {
				Media aM = media(aUID);
				if(aM == null) {
					return null;
				}
				long aT = aTimeMS;
				if(aM instanceof com.cubaix.TDenlive.medias.StereoMovie) {
					long aD = aM.getDurationMS();
					aT = aD > 0 ? aTimeMS % aD : 0;
					if(aMode != TDConfig.PROCESSING_MODE_RENDER) {
						//The monitor: its texture copy at the VHS height (WorkCache), with readers of its own
						return ((com.cubaix.TDenlive.medias.StereoMovie)aM).textureViews(aT, aStream);
					}
				}
				try {
					synchronized(aM) {
						aM.reBuild(aMode, aT);
						return new java.awt.image.BufferedImage[] {aM.getWorkLeft(aMode, aT), aM.getWorkRight(aMode, aT)};
					}
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
					return null;
				}
			}

			@Override
			public boolean isMoving(long aUID) {
				return media(aUID) instanceof com.cubaix.TDenlive.medias.StereoMovie;
			}

			@Override
			public long durationMS(long aUID) {
				Media aM = media(aUID);
				return aM instanceof com.cubaix.TDenlive.medias.StereoMovie ? aM.getDurationMS() : 0;
			}

			@Override
			public String name(long aUID) {
				Media aM = media(aUID);
				return aM != null ? aM.displayName() : null;
			}
		};
	}

	public void start(String aProjectPath) throws Exception {
		config = new TDConfig();

		mediaList = new MediaList(this);
		installTextureMedias();
	    gui = new TDeGUI(this);
	    timeLineStack = new TimeLineStack(this);
	    montage = new com.cubaix.TDenlive.medias.Montage(com.cubaix.TDenlive.medias.Montage.MAIN_UID, null, timeLineStack);
	    montages.add(montage);
	    //Waveforms and film strips appear when the sounds are decoded / the images extracted
	    Runnable aRedrawTimeLines = () -> {
	    	if(gui.display.isDisposed()) {
	    		return;
	    	}
	    	gui.display.asyncExec(() -> {
	    		if(gui.timeLinesGUI != null) {//redraw() checks the disposal
	    			gui.timeLinesGUI.redraw();
	    		}
	    	});
	    };
	    AudioReader.decodedListener = aRedrawTimeLines;
	    //The thumbnails of the lists are chosen among the images of the film strips (StereoMovie.chooseThumb())
	    VideoThumbnailer.readyListener = () -> {
	    	aRedrawTimeLines.run();
	    	if(gui.display.isDisposed()) {
	    		return;
	    	}
	    	gui.display.asyncExec(() -> {
	    		if(gui.mediaListGUI != null) {
	    			gui.mediaListGUI.redraw();
	    		}
	    		if(gui.montageListGUI != null) {
	    			gui.montageListGUI.redraw();
	    		}
	    	});
	    };

	    //An empty montage has nothing to save
	    markSaved();
	    //Undo / redo from the empty montage
	    gui.history.reset();
	    if(aProjectPath != null) {
	    	gui.openProject(aProjectPath);
	    }
	    gui.run();
	}

	//Optional argument: a project file to open
	public static void main(String[] args) {
		//AWT is only used for off-screen images (BufferedImage, fonts). Headless, it never calls the
		//native window system: on macOS its initialization from a worker thread otherwise needs the
		//main thread, which SWT holds, and both threads deadlock
		System.setProperty("java.awt.headless", "true");
		//Snap GTK / GIO paths (VS Code installed as a snap) removed before GTK starts: WebKit crashes otherwise
		com.cubaix.TDenlive.utils.SnapEnv.clean();
		//Windows: the WebView2 of the news / demos panel may take more than the 5 s of SWT to start on a slow or busy
		//machine (cold start, hard disk): "Waiting for Edge operation to terminate timed out", no page shown
		if(System.getProperty("org.eclipse.swt.internal.win32.Edge.timeout") == null) {
			System.setProperty("org.eclipse.swt.internal.win32.Edge.timeout", "60000");
		}
		try {
			new TDenlive().start(args.length > 0 ? args[0] : null);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		finally {
			//Force exit, because of possible threads keeping it alive (feeding of the video readers, play...),
			//also after an error at the closing (an exception of display.dispose() skipped it: the application
			//never gave the terminal back)
			System.exit(0);
		}
	}

}
