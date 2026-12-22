package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;

/**
 * File chooser of the application, in place of org.eclipse.swt.widgets.FileDialog (same API: SWT.OPEN / SWT.SAVE,
 * setText(), setFilterNames(), setFilterExtensions(), setFilterPath(), setFileName(), open(), getFilterPath(),
 * getFileName(), getFileNames()). Also the folder chooser of AppDirectoryDialog (folders only).
 * A window of SWT: the AI assistant drives it (a place chosen in "Places", the path of a folder typed into
 * "Folder", a row opened by a double click, the name typed into "File name", Open / Save clicked).
 * Rows: ".." (the parent folder), the folders, then the files of the filter; a double click on a folder enters it,
 * on a file chooses it; typing a whole path into the name (or the folder) field goes there.
 */
public class AppFileDialog extends AppDialog {
	String[] filterNames = null;
	String[] filterExtensions = null;
	String filterPath = null;
	String fileName = "";
	boolean overwrite = false;
	//Folder chooser (AppDirectoryDialog)
	boolean folders = false;
	String message = null;
	String result = null;

	Text dirT;
	Combo placesC;
	Combo filterC;
	Table table;
	Text nameT;
	Button okB;
	File current;
	static final int MAX_ROWS = 4000;

	public AppFileDialog(Shell aParent) {
		this(aParent, SWT.OPEN);
	}

	public AppFileDialog(Shell aParent,int aStyle) {
		super(aParent, aStyle);
	}

	public void setFilterNames(String[] aNames) {
		filterNames = aNames;
	}

	public void setFilterExtensions(String[] aExtensions) {
		filterExtensions = aExtensions;
	}

	public void setFilterPath(String aPath) {
		filterPath = aPath;
	}

	public String getFilterPath() {
		return filterPath;
	}

	public void setFileName(String aName) {
		fileName = aName == null ? "" : aName;
	}

	public String getFileName() {
		return result == null ? "" : new File(result).getName();
	}

	public String[] getFileNames() {
		return result == null ? new String[0] : new String[] {new File(result).getName()};
	}

	public void setOverwrite(boolean aOverwrite) {
		overwrite = aOverwrite;
	}

	public void setMessage(String aMessage) {
		message = aMessage;
	}

	boolean isSave() {
		return (style & SWT.SAVE) != 0;
	}

	/** The pattern of the filter chosen (a file matches one of its globs: "*.jpg;*.png"), null: all */
	Pattern filter() {
		if(folders || filterExtensions == null || filterExtensions.length == 0) {
			return null;
		}
		int i = filterC == null || filterC.getSelectionIndex() < 0 ? 0 : filterC.getSelectionIndex();
		String aExt = filterExtensions[Math.min(i, filterExtensions.length-1)];
		if(aExt == null || aExt.trim().isEmpty() || aExt.trim().equals("*") || aExt.trim().equals("*.*")) {
			return null;
		}
		StringBuilder aRe = new StringBuilder();
		for(String aG : aExt.split(";")) {
			aG = aG.trim();
			if(aG.isEmpty()) {
				continue;
			}
			if(aG.equals("*") || aG.equals("*.*")) {
				return null;
			}
			if(aRe.length() > 0) {
				aRe.append('|');
			}
			StringBuilder aOne = new StringBuilder();
			for(char c : aG.toCharArray()) {
				if(c == '*') {
					aOne.append(".*");
				}
				else if(c == '?') {
					aOne.append('.');
				}
				else {
					aOne.append(Pattern.quote(""+c));
				}
			}
			aRe.append("(?:").append(aOne).append(")");
		}
		return aRe.length() == 0 ? null : Pattern.compile(aRe.toString(), Pattern.CASE_INSENSITIVE);
	}

	/** Places: home, its usual folders, the folder of the application, the project, the disks */
	List<File> places() {
		List<File> aL = new ArrayList<File>();
		File aHome = new File(System.getProperty("user.home"));
		aL.add(aHome);
		if(tde != null) {
			aL.add(new File(tde.tdeDir));
			if(tde.projectDir != null) {
				aL.add(new File(tde.projectDir));
			}
		}
		for(String aN : new String[] {"Desktop", "Documents", "Downloads", "Pictures", "Movies", "Videos", "Music"}) {
			aL.add(new File(aHome, aN));
		}
		File aVolumes = new File("/Volumes");
		File[] aVs = aVolumes.isDirectory() ? aVolumes.listFiles() : null;
		if(aVs != null) {
			aL.addAll(Arrays.asList(aVs));
		}
		File[] aRoots = File.listRoots();
		if(aRoots != null) {
			aL.addAll(Arrays.asList(aRoots));
		}
		List<File> aOut = new ArrayList<File>();
		for(File aF : aL) {
			if(aF.isDirectory() && !aOut.contains(aF)) {
				aOut.add(aF);
			}
		}
		return aOut;
	}

	void go(File aDir) {
		if(aDir == null || !aDir.isDirectory()) {
			return;
		}
		current = aDir.getAbsoluteFile();
		dirT.setText(shownPath(current));
		fill();
	}

	void fill() {
		table.removeAll();
		if(current == null) {
			return;
		}
		SimpleDateFormat aDF = new SimpleDateFormat("yyyy-MM-dd HH:mm");
		if(current.getParentFile() != null) {
			TableItem aUp = new TableItem(table, SWT.NONE);
			aUp.setText(new String[] {"..", lng("ParentFolder", "(parent folder)"), ""});
			aUp.setData(current.getParentFile());
		}
		File[] aFs = current.listFiles();
		if(aFs == null) {
			return;
		}
		Arrays.sort(aFs, (aA, aB) -> aA.getName().compareToIgnoreCase(aB.getName()));
		Pattern aP = filter();
		int aN = 0;
		for(int aPass = 0;aPass < 2;aPass++) {
			for(File aF : aFs) {
				if(aF.isHidden() || aF.getName().startsWith(".") || aN >= MAX_ROWS) {
					continue;
				}
				boolean aDir = aF.isDirectory();
				if(aPass == 0 ? !aDir : aDir) {
					continue;
				}
				if(!aDir && (folders || (aP != null && !aP.matcher(aF.getName()).matches()))) {
					continue;
				}
				TableItem aI = new TableItem(table, SWT.NONE);
				aI.setText(new String[] {aDir ? "[ "+aF.getName()+" ]" : aF.getName(),
						aDir ? lng("FolderKind", "folder") : sizeOf(aF.length()), aDF.format(new Date(aF.lastModified()))});
				aI.setData(aF);
				aN++;
			}
		}
	}

	static String sizeOf(long aB) {
		if(aB < 1024) {
			return aB+" B";
		}
		if(aB < 1024*1024) {
			return (aB/1024)+" KB";
		}
		if(aB < 1024L*1024*1024) {
			return String.format("%.1f MB", aB/(1024.0*1024));
		}
		return String.format("%.2f GB", aB/(1024.0*1024*1024));
	}

	/** The file (or folder) chosen by the fields, null if none */
	File chosen() {
		String aName = nameT == null ? "" : nameT.getText().trim();
		if(folders) {
			if(!aName.isEmpty()) {
				return typedName(aName);
			}
			return current;
		}
		if(aName.isEmpty()) {
			return null;
		}
		return typedName(aName);
	}

	/**
	 * A name typed into the name field: absolute or "~/..." as it is; else in the folder shown, unless it is a
	 * path (a separator) found from the base folder (~/3Denlive) and not in the folder shown
	 */
	File typedName(String aName) {
		File aF = new File(aName);
		if(aF.isAbsolute() || aName.startsWith("~")) {
			return typedPath(aName);
		}
		File aHere = new File(current, aName);
		if(aHere.exists() || !(aName.contains("/") || aName.contains(File.separator))) {
			return aHere;
		}
		File aFromBase = typedPath(aName);
		return aFromBase.exists() || aFromBase.getParentFile() != null && aFromBase.getParentFile().isDirectory() ? aFromBase : aHere;
	}

	void ok() {
		File aF = chosen();
		if(aF == null) {
			return;
		}
		if(aF.isDirectory() && !folders) {
			go(aF);
			nameT.setText("");
			return;
		}
		if(folders) {
			if(!aF.isDirectory()) {
				return;
			}
		}
		else if(!isSave() && !aF.isFile()) {
			return;
		}
		else if(isSave()) {
			//The extension of the filter when the name has none
			if(!aF.getName().contains(".") && filterExtensions != null && filterExtensions.length > 0) {
				int i = Math.max(0, filterC.getSelectionIndex());
				String aExt = filterExtensions[Math.min(i, filterExtensions.length-1)].split(";")[0].trim();
				if(aExt.startsWith("*.") && !aExt.equals("*.*")) {
					aF = new File(aF.getParentFile(), aF.getName()+aExt.substring(1));
				}
			}
			if(overwrite && aF.exists()) {
				AppMessageBox aMB = new AppMessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
				aMB.setText(title);
				aMB.setMessage(aF.getName()+"\n"+lng("Overwrite", "The file already exists. Replace it?"));
				if(aMB.open() != SWT.YES) {
					return;
				}
			}
		}
		result = aF.getAbsolutePath();
		filterPath = aF.getParent();
		shell.close();
	}

	void update() {
		File aF = chosen();
		boolean aOk;
		if(aF == null) {
			aOk = false;
		}
		else if(folders) {
			aOk = aF.isDirectory();
		}
		else if(isSave()) {
			aOk = !aF.getName().isEmpty() && (aF.getParentFile() == null || aF.getParentFile().isDirectory());
		}
		else {
			aOk = aF.exists();
		}
		okB.setEnabled(aOk);
	}

	public String open() {
		createShell(true);
		if(title == null) {
			shell.setText(folders ? lng("ChooseFolder", "Choose a folder") : isSave() ? lng("SaveFile", "Save a file")
					: lng("OpenFile", "Open a file"));
		}
		shell.setLayout(new GridLayout(4, false));
		if(message != null && !message.isEmpty()) {
			Label aM = new Label(shell, SWT.WRAP);
			applyFont(aM);
			aM.setText(message);
			GridData aMGD = new GridData(GridData.FILL_HORIZONTAL);
			aMGD.horizontalSpan = 4;
			aM.setLayoutData(aMGD);
		}
		//Places
		Label aPL = new Label(shell, SWT.NONE);
		applyFont(aPL);
		aPL.setText(lng("Places", "Places:"));
		placesC = new Combo(shell, SWT.READ_ONLY);
		applyFont(placesC);
		GridData aPGD = new GridData(GridData.FILL_HORIZONTAL);
		aPGD.horizontalSpan = 3;
		placesC.setLayoutData(aPGD);
		List<File> aPlaces = places();
		for(File aF : aPlaces) {
			String aShown = shownPath(aF);
			placesC.add(aShown.isEmpty() ? aF.getName() : aShown);
		}
		placesC.addListener(SWT.Selection, e -> {
			int i = placesC.getSelectionIndex();
			if(i >= 0) {
				go(aPlaces.get(i));
			}
		});
		//Folder
		Label aDL = new Label(shell, SWT.NONE);
		applyFont(aDL);
		aDL.setText(lng("Folder", "Folder:"));
		dirT = new Text(shell, SWT.BORDER | SWT.SINGLE);
		applyFont(dirT);
		dirT.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		dirT.addListener(SWT.DefaultSelection, e -> {
			File aD = typedPath(dirT.getText());
			if(aD.isDirectory()) {
				go(aD);
			}
		});
		Button aUp = new Button(shell, SWT.PUSH);
		applyFont(aUp);
		aUp.setText(lng("Up", "Up"));
		aUp.addListener(SWT.Selection, e -> {
			if(current != null && current.getParentFile() != null) {
				go(current.getParentFile());
			}
		});
		Button aNew = new Button(shell, SWT.PUSH);
		applyFont(aNew);
		aNew.setText(lng("NewFolder", "New folder"));
		aNew.addListener(SWT.Selection, e -> {
			String aName = nameT.getText().trim();
			if(aName.isEmpty() || current == null) {
				return;
			}
			File aD = typedName(aName);
			if(aD.isDirectory() || aD.mkdirs()) {
				go(aD);
				nameT.setText("");
			}
		});
		aNew.setToolTipText(lng("NewFolderTip", "Creates the folder named in the name field"));
		//Rows
		table = new Table(shell, SWT.BORDER | SWT.SINGLE | SWT.FULL_SELECTION);
		applyFont(table);
		table.setHeaderVisible(true);
		table.setLinesVisible(true);
		GridData aTGD = new GridData(GridData.FILL_BOTH);
		aTGD.horizontalSpan = 4;
		aTGD.widthHint = 680;
		aTGD.heightHint = 340;
		table.setLayoutData(aTGD);
		String[] aCols = {lng("Name", "Name"), lng("Size", "Size"), lng("Modified", "Modified")};
		int[] aWs = {400, 110, 140};
		for(int c = 0;c < aCols.length;c++) {
			TableColumn aC = new TableColumn(table, SWT.LEFT);
			aC.setText(aCols[c]);
			aC.setWidth(aWs[c]);
		}
		table.addListener(SWT.Selection, e -> {
			if(e.item instanceof TableItem && e.item.getData() instanceof File) {
				File aF = (File)e.item.getData();
				if(!aF.isDirectory() || folders) {
					if(!"..".equals(((TableItem)e.item).getText(0))) {
						nameT.setText(folders ? aF.getName() : aF.getName());
					}
				}
			}
		});
		table.addListener(SWT.DefaultSelection, e -> {
			if(e.item instanceof TableItem && e.item.getData() instanceof File) {
				File aF = (File)e.item.getData();
				if(aF.isDirectory()) {
					go(aF);
					nameT.setText("");
				}
				else {
					nameT.setText(aF.getName());
					ok();
				}
			}
		});
		//Name
		Label aNL = new Label(shell, SWT.NONE);
		applyFont(aNL);
		aNL.setText(folders ? lng("FolderName", "Folder:") : lng("FileName", "File name:"));
		nameT = new Text(shell, SWT.BORDER | SWT.SINGLE);
		applyFont(nameT);
		GridData aNGD = new GridData(GridData.FILL_HORIZONTAL);
		aNGD.horizontalSpan = 3;
		nameT.setLayoutData(aNGD);
		nameT.setText(fileName);
		//Found by the AI assistant (add_media path=...)
		nameT.setData(AssistantDriver.TIP_KEY, "FileName");
		nameT.addListener(SWT.Modify, e -> update());
		nameT.addListener(SWT.DefaultSelection, e -> ok());
		//Filter
		if(!folders && filterExtensions != null && filterExtensions.length > 0) {
			Label aFL = new Label(shell, SWT.NONE);
			applyFont(aFL);
			aFL.setText(lng("Filter", "Type:"));
			filterC = new Combo(shell, SWT.READ_ONLY);
			applyFont(filterC);
			GridData aFGD = new GridData(GridData.FILL_HORIZONTAL);
			aFGD.horizontalSpan = 3;
			// The list of all the extensions of a filter is long: it must not make the window as wide as the screen
			aFGD.widthHint = 300;
			filterC.setLayoutData(aFGD);
			for(int i = 0;i < filterExtensions.length;i++) {
				String aN = filterNames != null && i < filterNames.length && filterNames[i] != null ? filterNames[i] : filterExtensions[i];
				filterC.add(aN.contains("*") ? aN : aN+" ("+filterExtensions[i]+")");
			}
			filterC.select(0);
			filterC.addListener(SWT.Selection, e -> fill());
		}
		//Buttons
		Composite aRow = new Composite(shell, SWT.NONE);
		applyFont(aRow);
		GridData aRGD = new GridData(GridData.HORIZONTAL_ALIGN_END);
		aRGD.horizontalSpan = 4;
		aRGD.verticalIndent = 6;
		aRow.setLayoutData(aRGD);
		GridLayout aRL = new GridLayout(2, true);
		aRL.marginWidth = aRL.marginHeight = 0;
		aRow.setLayout(aRL);
		Button aCancel = new Button(aRow, SWT.PUSH);
		applyFont(aCancel);
		aCancel.setText(lng("Cancel", "Cancel"));
		aCancel.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aCancel.addListener(SWT.Selection, e -> shell.close());
		okB = new Button(aRow, SWT.PUSH);
		applyFont(okB);
		okB.setText(folders ? lng("Choose", "Choose") : isSave() ? lng("Save", "Save") : lng("Open", "Open"));
		GridData aOGD = new GridData(GridData.FILL_HORIZONTAL);
		aOGD.widthHint = 100;
		okB.setLayoutData(aOGD);
		okB.addListener(SWT.Selection, e -> ok());
		shell.setDefaultButton(okB);

		File aStart = filterPath != null ? typedPath(filterPath) : null;
		if(aStart != null && aStart.isFile()) {
			aStart = aStart.getParentFile();
		}
		if(aStart == null || !aStart.isDirectory()) {
			aStart = tde != null ? new File(tde.tdeDir) : new File(System.getProperty("user.home"));
		}
		if(!aStart.isDirectory()) {
			aStart = new File(System.getProperty("user.home"));
		}
		go(aStart);
		update();
		run(isSave() || folders ? nameT : table);
		return result;
	}
}
