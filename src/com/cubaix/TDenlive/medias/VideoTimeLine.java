package com.cubaix.TDenlive.medias;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;

import com.cubaix.TDenlive.ffmpeg.AudioReader;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.util.Vector;

import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.Drawable;
import com.cubaix.TDenlive.xml.XmlObject;
import com.cubaix.TDenlive.xml.XmlTag;

public class VideoTimeLine extends Media {
	public Vector<Clip> clipList = new Vector<Clip>();
	String name = null;
	Rectangle isActiveCheckboxBounds = null;
	Rectangle soundIconBounds = null;
	//Arrows moving the whole line up / down in the stack (see TimeLineStack.moveLine()), null if not shown
	Rectangle lineUpBounds = null;
	Rectangle lineDownBounds = null;
	//Set by TimeLineStack before drawing: the line is not the top / bottom one of its kind
	boolean canMoveUp = false;
	boolean canMoveDown = false;
	//Trash below the name: removes the whole line (not the last one of its kind), null if not shown
	Rectangle lineTrashBounds = null;
	boolean canDelete = false;
	public static final int SOUND_BAR_H = 16;
	//Sound of the clips of this line (play and rendering): the left video (the only one for a single file),
	//the right one of two files (else the single one), or none
	public static final int SOUND_LEFT = 0;
	public static final int SOUND_RIGHT = 1;
	public static final int SOUND_MUTE = 2;
	static final String[] SOUND_NAMES = {"left", "right", "mute"};
	public int soundSource = SOUND_LEFT;

	public VideoTimeLine(TDenlive aTDe,String aName) {
		super(aTDe);
		name = aName;
	}

	@Override
	public int openProject(Vector<XmlObject> aOs,int o) throws Exception{
		for(;o < aOs.size();o++) {
			XmlObject aO = aOs.elementAt(o);
			if(aO instanceof XmlTag) {
				XmlTag aT = (XmlTag)aO;
				if("/VideoTimeLine".equalsIgnoreCase(aT.tagName)
						//For compatibility
						|| "/TimeLine".equalsIgnoreCase(aT.tagName)) {
					return o;
				}
				if("lineTitle".equalsIgnoreCase(aT.tagName)) {
					o++;
					String aV = com.cubaix.TDenlive.shapes.Shape.decode(aOs.elementAt(o).text);
					title = aV == null || aV.trim().isEmpty() ? null : aV;
				}
				if("isActive".equalsIgnoreCase(aT.tagName)) {
					o++;
					isActive = !"false".equalsIgnoreCase(aOs.elementAt(o).text);
				}
				if("soundMuted".equalsIgnoreCase(aT.tagName)) {
					//Projects before the sound source choice
					o++;
					soundSource = "true".equalsIgnoreCase(aOs.elementAt(o).text) ? SOUND_MUTE : SOUND_LEFT;
				}
				if("soundSource".equalsIgnoreCase(aT.tagName)) {
					o++;
					String aV = aOs.elementAt(o).text.trim();
					soundSource = SOUND_LEFT;
					for(int s = 0;s < SOUND_NAMES.length;s++) {
						if(SOUND_NAMES[s].equalsIgnoreCase(aV)) {
							soundSource = s;
						}
					}
				}
				if("Clip".equalsIgnoreCase(aT.tagName)) {
					Clip aC = new Clip(tde, null);
					clipList.add(aC);
					o = aC.openProject(aOs, o);
				}
			}
		}
		return o;
	}

	@Override
	public void saveProject(StringBuffer aSB) throws Exception {
		aSB.append("			<VideoTimeLine>\n");
		aSB.append("				<isActive>" + isActive + "</isActive>\n");
		aSB.append("				<soundSource>" + SOUND_NAMES[soundSource] + "</soundSource>\n");
		saveTitle(aSB);
		for(Clip aTL : clipList) {
			aTL.saveProject(aSB);
		}
		aSB.append("			</VideoTimeLine>\n");
	}

	/**
	 * New clip for a media placed on this time line
	 */
	protected Clip newClip(Media aMedia) {
		Clip aC = new Clip(tde,aMedia);
		//Several audio streams (AI remix, languages): their mixer
		com.cubaix.TDenlive.processors.TrackMixer.addIfMultiTrack(aC);
		return aC;
	}
	
	protected Rectangle drawClipAwt(Clip aC,Graphics2D aGC, int aX, int aY, Rectangle aClippingR) {
		aC.soundRight = soundSource == SOUND_RIGHT;
		return aC.drawAwt(aGC, aX, aY, aClippingR, SOUND_BAR_H, isSoundMuted() || !isActive);
	}
	
	/**
	 * True if no clip of this time line overlaps [aStartMS, aEndMS[
	 */
	public boolean isFree(long aStartMS,long aEndMS,Clip aIgnored) {
		for(Clip aC : clipList) {
			if(aC == aIgnored) {
				continue;
			}
			if(aC.getStartTimeMS() < aEndMS && aC.getStartTimeMS()+aC.getDurationMS() > aStartMS) {
				return false;
			}
		}
		return true;
	}
	
	/** Arrows of its head (null: not drawn), for the AI assistant (AssistantDriver) */
	public Rectangle getUpBounds() {
		return lineUpBounds;
	}

	public Rectangle getDownBounds() {
		return lineDownBounds;
	}

	public boolean addMedia(Media aMedia,boolean aOnlyAfterSelected) {
		Clip aClipNew = null;
		//After the main selected clip (the last selected) if it is on this line
		Clip aMain = tde.selected.clips.size() > 0 ? tde.selected.clips.lastElement() : null;
		int aMainI = aMain == null ? -1 : clipList.indexOf(aMain);
		if(aMainI >= 0) {
			aClipNew = newClip(aMedia);
			aClipNew.startTimeMS = aMain.startTimeMS+aMain.durationMS;
			clipList.add(aMainI+1,aClipNew);
		}
		else if(!aOnlyAfterSelected || selState > 0) {
			aClipNew = newClip(aMedia);
			if(clipList.size() > 0) {
				aClipNew.startTimeMS = clipList.lastElement().startTimeMS+clipList.lastElement().durationMS;
			}
			clipList.add(aClipNew);
		}
		if(aClipNew != null) {
			//The new clip is the only selection
			tde.timeLineStack.selectClip(aClipNew, false);
		}
		return aClipNew != null;
	}
	
	public void addClip(Clip aClip) {
		for(int c = 0;c < clipList.size();c++) {
			Clip aC = clipList.elementAt(c);
			if(aC.getStartTimeMS() > aClip.getStartTimeMS()) {
				clipList.add(c, aClip);
				return;
			}
		}
		clipList.add(aClip);
	}

	public boolean containsClip(Clip aClip) {
		for(int c = 0;c < clipList.size();c++) {
			Clip aC = clipList.elementAt(c);
			if(aC == aClip) {
				return true;
			}
		}
		return false;
	}
	
	public Clip getClipByUID(long aUID) {
		for(int c = 0;c < clipList.size();c++) {
			Clip aC = clipList.elementAt(c);
			if(aC.UID == aUID) {
				return aC;
			}
		}
		return null;
	}

	public void trashClip(Clip aClip) {
		for(int c = 0;c < clipList.size();c++) {
			Clip aC = clipList.elementAt(c);
			if(aC == aClip) {
				clipList.remove(c);
				return;
			}
		}
	}
	
	public void trashAllClips() {
		clipList.clear();
	}
	
	//Title given by the user (line panel, saved as <lineTitle>), null: its name by position (V1, A1...)
	public String title = null;

	/** Name shown: its title, else its name by position */
	public String getName() {
		return title != null && !title.trim().isEmpty() ? title : name;
	}

	/** Name by position (V1, A1...), given again when the lines move */
	/** <lineTitle> when the user gave one */
	void saveTitle(StringBuffer aSB) {
		if(title != null && !title.trim().isEmpty()) {
			aSB.append("				<lineTitle>" + com.cubaix.TDenlive.shapes.Shape.encode(title) + "</lineTitle>\n");
		}
	}

	public String defaultName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Thumbnail of the line: that of the media of its first clip (by start), null without clip
	 */
	public Media firstMedia() {
		Clip aFirst = null;
		for(Clip aC : new Vector<Clip>(clipList)) {
			if(aC.getMedia() != null && (aFirst == null || aC.getStartTimeMS() < aFirst.getStartTimeMS())) {
				aFirst = aC;
			}
		}
		return aFirst == null ? null : aFirst.getMedia();
	}

	@Override
	public Rectangle drawSwt(GC aGC, int aX, int aY, Rectangle aClippingR) {
		aGC.setClipping(aClippingR);
		aGC.setBackground(selState == 0 ? tde.gui.colorsSwt.WHITE : tde.gui.colorsSwt.BLUE_L60);
		aGC.setForeground(selState == 0 ? tde.gui.colorsSwt.CUBAIX_BLUE : tde.gui.colorsSwt.WHITE);
		aGC.fillRectangle(aClippingR.x, aY, aClippingR.width, tde.config.thumbH);
		
		aGC.setFont(tde.gui.fontsSwt.robotoBold);
		aGC.drawText(getName(), aClippingR.x+tde.config.thumbW+6, aY+4);
//		Point aTPN = aGC.stringExtent(name);
		//Some else to write...
		//..
		
		isActiveCheckboxBounds = new Rectangle(aClippingR.x+tde.config.thumbW+26, aY+24, 16, 16);
		aGC.drawImage(tde.gui.imgsSwt.getIcon(isActive?"checkboxBlackChecked.gif":"checkboxBlackUnchecked.gif")
				, isActiveCheckboxBounds.x, isActiveCheckboxBounds.y);
		
		int aHeadW = tde.config.lineHeadW();
		aGC.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		aGC.drawLine(aHeadW, aY, aHeadW, aY+tde.config.thumbH);
		
		int aStart = aX+aHeadW;
		Rectangle aClippingNew = new Rectangle(aClippingR.x+aHeadW+2, aY, aClippingR.width-aHeadW, tde.config.thumbH);
		int aW = 0;
		for(Clip aC : clipList) {
			Rectangle aR = aC.drawSwt(aGC, aStart, aY, aClippingNew);
			if(aX+aW < aR.x+aR.width) {
				aW = aR.x+aR.width-aX;
			}
		}
		
		if(selState > 0) {
			aGC.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
			aGC.drawRectangle(aStart, aY, aW-1, tde.config.thumbH-1);
		}
		
		return bounds = new Rectangle(aX, aY, Math.max(aW+200,aClippingR.x+aClippingR.width-aX), tde.config.thumbH);
	}

	@Override
	public Rectangle drawAwt(Graphics2D aGC, int aX, int aY, Rectangle aClippingR) {
		int aRowH = getRowH();
		aGC.setClip(aClippingR.x,aClippingR.y,aClippingR.width,aClippingR.height);
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.WHITE : tde.gui.colorsAwt.BLUE_L60);
		aGC.fillRect(aClippingR.x, aY, aClippingR.width, aRowH);
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.CUBAIX_BLUE : tde.gui.colorsAwt.WHITE);
		
		//Head as the rows of the lists: thumbnail (media of the first clip), title, trash on the right; below the
		//title the sound source, the checkbox and the arrows
		int aHeadW = tde.config.lineHeadW();
		int aX0 = aClippingR.x;
		Media aFM = firstMedia();
		java.awt.image.BufferedImage aThumb = aFM == null ? null : aFM.getThumbAwt();
		int aTW = tde.config.thumbW-4, aTH = Math.min(tde.config.thumbH, aRowH)-4;
		if(aThumb != null && aThumb.getWidth() > 0 && aThumb.getHeight() > 0) {
			double aK = Math.min(aTW/(double)aThumb.getWidth(), aTH/(double)aThumb.getHeight());
			int aW2 = Math.max(1, (int)(aThumb.getWidth()*aK)), aH2 = Math.max(1, (int)(aThumb.getHeight()*aK));
			aGC.drawImage(aThumb, aX0+2+(aTW-aW2)/2, aY+2+(aTH-aH2)/2, aW2, aH2, null);
		}
		else {
			aGC.setColor(tde.gui.colorsAwt.LIGHTGRAY);
			aGC.fillRect(aX0+2, aY+2, aTW, aTH);
		}
		int aTX = aX0+tde.config.thumbW+4;
		//Trash on the right of the title: remove the whole line
		lineTrashBounds = null;
		if(canDelete) {
			lineTrashBounds = new Rectangle(aX0+aHeadW-20, aY+4, 16, 16);
			aGC.drawImage(tde.gui.imgsAwt.getIcon("trash.png"), lineTrashBounds.x, lineTrashBounds.y, 16, 16, null);
		}
		aGC.setColor(selState == 0 ? tde.gui.colorsAwt.CUBAIX_BLUE : tde.gui.colorsAwt.WHITE);
		aGC.setFont(tde.gui.fontsAwt.robotoBold);
		java.awt.Shape aOldClip = aGC.getClip();
		aGC.clipRect(aTX, aY, Math.max(1, aX0+aHeadW-24-aTX), aRowH);
		java.awt.FontMetrics aFMt = aGC.getFontMetrics();
		aGC.drawString(getName(), aTX, aY+4+aFMt.getAscent());
		aGC.setClip(aOldClip);
		
		//Below the title: sound source (left / right video, mute), active checkbox, move the line up / down
		int aIY = aY+24;
		soundIconBounds = null;
		if(hasSoundIcon()) {
			soundIconBounds = new Rectangle(aTX, aIY, 16, 16);
			aGC.drawImage(tde.gui.imgsAwt.getIcon("sound.gif")
					, soundIconBounds.x, soundIconBounds.y, 16, 16, null);
			if(isSoundMuted()) {
				aGC.setColor(tde.gui.colorsAwt.RED);
				aGC.setStroke(new BasicStroke(2));
				aGC.drawLine(soundIconBounds.x, soundIconBounds.y+soundIconBounds.height
						, soundIconBounds.x+soundIconBounds.width, soundIconBounds.y);
				aGC.setStroke(new BasicStroke(1));
			}
		}
		isActiveCheckboxBounds = new Rectangle(aTX+22, aIY, 16, 16);
		aGC.drawImage(tde.gui.imgsAwt.getIcon(isActive?"checkboxBlackChecked.gif":"checkboxBlackUnchecked.gif")
				, isActiveCheckboxBounds.x, isActiveCheckboxBounds.y,null);
		lineUpBounds = lineDownBounds = null;
		if(canMoveUp) {
			lineUpBounds = new Rectangle(aTX+44, aIY, 16, 16);
			aGC.drawImage(tde.gui.imgsAwt.getIcon("arrowUp.png"), lineUpBounds.x, lineUpBounds.y, 16, 16, null);
		}
		if(canMoveDown) {
			lineDownBounds = new Rectangle(aTX+64, aIY, 16, 16);
			aGC.drawImage(tde.gui.imgsAwt.getIcon("arrowDown.png"), lineDownBounds.x, lineDownBounds.y, 16, 16, null);
		}
		
		aGC.setColor(tde.gui.colorsAwt.CUBAIX_BLUE);
		aGC.drawLine(aHeadW, aY, aHeadW, aY+aRowH);
		
		int aStart = aX+aHeadW;
		Rectangle aClippingNew = new Rectangle(aClippingR.x+aHeadW+2,Math.max(aClippingR.y,aY)
				,aClippingR.width-aHeadW, aRowH);
		int aW = 0;
		//Copy: the GUI thread may add or remove clips while drawing
		for(Clip aC : new Vector<Clip>(clipList)) {
			Rectangle aR = drawClipAwt(aC, aGC, aStart, aY, aClippingNew);
			if(aX+aW < aR.x+aR.width) {
				aW = aR.x+aR.width-aX;
			}
		}
		
		if(selState > 0) {
			aGC.setColor(tde.gui.colorsAwt.CUBAIX_BLUE);
			aGC.drawRect(aStart, aY, aW-1, aRowH-1);
		}
		
		return bounds = new Rectangle(aX, aY, Math.max(aW+200,aClippingR.x+aClippingR.width-aX), aRowH);
	}

	/**
	 * Height of the line: images, and the sound bar below them
	 */
	public int getRowH() {
		return tde.config.thumbH+SOUND_BAR_H;
	}
	
	protected boolean hasSoundIcon() {
		return true;
	}
	
	/**
	 * Add the sound of the clips of the line to aOut (see Clip.mixAudio).
	 * Nothing if the line is off or muted.
	 */
	public void mixAudio(long aStartFrame,float[] aOut,int aNbFrames) {
		if(!isActive || isSoundMuted()) {
			return;
		}
		for(Clip aC : new Vector<Clip>(clipList)) {
			if(!aC.soundOn || !plays(aC)) {
				continue;
			}
			aC.soundRight = soundSource == SOUND_RIGHT;
			try {
				aC.mixAudio(aStartFrame, aOut, aNbFrames);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}
	
	/**
	 * False for a clip left out of a rendering of some clips only (TimeLineStack.soloClips, RangeClipGUI)
	 */
	boolean plays(Clip aC) {
		java.util.Set<Clip> aSolo = tde.timeLineStack == null ? null : tde.timeLineStack.soloClips;
		return aSolo == null || aSolo.contains(aC);
	}

	public boolean isSoundMuted() {
		return soundSource == SOUND_MUTE;
	}

	/**
	 * Sound read for a clip of this line (left or right video)
	 */
	public AudioReader soundReaderOf(Clip aC) {
		aC.soundRight = soundSource == SOUND_RIGHT;
		return aC.getSoundReader();
	}

	/**
	 * Popup menu of the sound icon: Left (default) / Right / Mute
	 */
	void chooseSoundSource() {
		Canvas aCanvas = tde.gui.timeLinesGUI.getCanvas();
		Menu aMenu = new Menu(aCanvas);
		String[] aKeys = {"TimeLine.SoundLeft", "TimeLine.SoundRight", "TimeLine.SoundMute"};
		for(int s = 0;s < aKeys.length;s++) {
			final int aSource = s;
			MenuItem aMI = new MenuItem(aMenu, SWT.RADIO);
			aMI.setText(tde.gui.lngs.get(aKeys[s]));
			aMI.setSelection(soundSource == s);
			aMI.addListener(SWT.Selection, e -> {
				if(aMI.getSelection() && soundSource != aSource) {
					soundSource = aSource;
					tde.gui.timeLinesGUI.redraw();
				}
			});
		}
		aMenu.setLocation(tde.gui.display.getCursorLocation());
		aMenu.setVisible(true);
	}

	/**
	 * True if something can be heard from this line
	 */
	public boolean hasSound() {
		if(!isActive || isSoundMuted()) {
			return false;
		}
		for(Clip aC : new Vector<Clip>(clipList)) {
			aC.soundRight = soundSource == SOUND_RIGHT;
			if(aC.soundOn && plays(aC) && aC.hasSound()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Key (in the "Tip" language section) of the help message of the widget at this place, or null
	 */
	public String getWidgetTip(int aX, int aY) {
		if(isActiveCheckboxBounds != null && isActiveCheckboxBounds.contains(aX,aY)) {
			return (this instanceof AudioTimeLine) ? "AudioLineActive" : "LineActive";
		}
		if(hasSoundIcon() && soundIconBounds != null && soundIconBounds.contains(aX,aY)) {
			return "LineSound";
		}
		if(lineUpBounds != null && lineUpBounds.contains(aX,aY)) {
			return "LineUp";
		}
		if(lineDownBounds != null && lineDownBounds.contains(aX,aY)) {
			return "LineDown";
		}
		if(lineTrashBounds != null && lineTrashBounds.contains(aX,aY)) {
			return "LineTrash";
		}
		return null;
	}

	@Override
	public boolean selectWidget(int aX, int aY) {
		if(isActiveCheckboxBounds != null && isActiveCheckboxBounds.contains(aX,aY)) {
			isActive = !isActive;
			return true;
		}
		if(hasSoundIcon() && soundIconBounds != null && soundIconBounds.contains(aX,aY)) {
			chooseSoundSource();
			return true;
		}
		return false;
	}

	@Override
	public void select(int aX, int aY, boolean aOutUnselect) {
		boolean aClipSelected = false;
		for(Clip aC : clipList) {
			aC.select(aX, aY,aOutUnselect);
			aClipSelected |= aC.selState > 0;
		}
		if(!aClipSelected && aX > 0 && aY > 0 //Negative values are used to unselect all (can't click outside the panel)
				&& bounds != null && bounds.contains(aX, aY)) {
			selState = Drawable.THUMBSELSTATE_SELECTED;
			tde.selected.timeLines.add(this);
		}
		else if(aOutUnselect) {
			selState = Drawable.THUMBSELSTATE_NONE;
		}
	}

	@Override
	public long getMaxTimePosMS() {
		long aMax = 0;
		for(Clip aClip : new Vector<Clip>(clipList)) {//In fact, should be only one
			long aMaxC = aClip.getMaxTimePosMS();
			if(aMaxC > aMax) {
				aMax = aMaxC;
			}
		}
		return aMax;
	}

	@Override
	public void reBuild(int aProcessingMode, long aTime) {
		for(Clip aClip : new Vector<Clip>(clipList)) {//Copy: the UI thread may move a clip to another line meanwhile (ConcurrentModificationException)
			if(!plays(aClip)) {
				continue;
			}
			aClip.reBuild(aProcessingMode, aTime);
		}
	}

	@Override
	public void setWorkLeft(BufferedImage aBI) {
		// TODO Auto-generated method stub
		
	}

	@Override
	public void setWorkRight(BufferedImage aBI) {
		// TODO Auto-generated method stub
		
	}

	@Override
	public BufferedImage getWorkLeft(int aProcessingMode,long aTime) {
		return null;
	}

	@Override
	public BufferedImage getWorkRight(int aProcessingMode,long aTime) {
		return null;
	}

	@Override
	public BufferedImage getFinalLeft(int aProcessingMode,long aTime) {
		BufferedImage aBI = null;
		for(Clip aClip : new Vector<Clip>(clipList)) {//In fact, should be only one, otherwise the last is overlapping
			if(!plays(aClip)) {
				continue;
			}
			BufferedImage aCBI = aClip.getFinalLeft(aProcessingMode, aTime);
			if(aCBI != null) {
				aBI = aCBI;
			}
		}
		return aBI;
	}

	@Override
	public BufferedImage getFinalRight(int aProcessingMode,long aTime) {
		BufferedImage aBI = null;
		for(Clip aClip : new Vector<Clip>(clipList)) {//In fact, should be only one, otherwise the last is overlapping
			if(!plays(aClip)) {
				continue;
			}
			BufferedImage aCBI = aClip.getFinalRight(aProcessingMode, aTime);
			if(aCBI != null) {
				aBI = aCBI;
			}
		}
		return aBI;
	}

	@Override
	public float getAlpha(long aTime) {
		float aAlpha = -1.0f;
		for(Clip aClip : new Vector<Clip>(clipList)) {//In fact, should be only one, otherwise the last is overlapping
			if(!plays(aClip)) {
				continue;
			}
			float aCA = aClip.getAlpha(aTime);
			if(aCA >= 0) {
				aAlpha = aCA;
			}
		}
		return aAlpha;
	}
	
	

}
