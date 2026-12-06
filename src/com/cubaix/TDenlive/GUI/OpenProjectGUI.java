package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import com.cubaix.TDenlive.GUI.AppFileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;

import com.cubaix.TDenlive.TDenlive;

/**
 * Window "Open a project" (main toolbar, key OpenProject), instead of the file chooser of the system: the projects
 * found in the folder of the projects (~/3Denlive, its sub-folders and theirs: the demos) and in the last folder
 * used, most recent first (name, folder, date), the path of the project file (typed, or filled by a click on a row,
 * or by "Browse..." = the file chooser of the system), Cancel / Open (a double click on a row opens it). A window of
 * the application: the AI assistant fills it as a user (a row selected, Open clicked).
 */
public class OpenProjectGUI {
	//Folders of the data of the application, not searched
	static final String SKIP = ";Models;WorkCache;Cache;AI;Montages;Clips;Snapshots;Rendered;Packed;Fonts;AssistantDoc;"
			+"Objects3D;Python;Inpaint;";
	static final int MAX = 200;

	final TDenlive tde;
	Shell shell;
	Table table;
	Text pathT;
	Button okB;
	String result = null;
	final List<File> projects = new ArrayList<File>();

	public OpenProjectGUI(TDenlive aTDe) {
		tde = aTDe;
	}

	String lng(String aKey) {
		return tde.gui.lngs.get(aKey);
	}

	/**
	 * The .3De files of aDir and of its sub-folders down to aDepth levels
	 */
	static void find(File aDir,int aDepth,List<File> aOut) {
		File[] aFs = aDir.listFiles();
		if(aFs == null) {
			return;
		}
		for(File aF : aFs) {
			if(aOut.size() >= MAX) {
				return;
			}
			if(aF.isFile() && aF.getName().toLowerCase().endsWith(".3de") && !aOut.contains(aF)) {
				aOut.add(aF);
			}
			else if(aDepth > 0 && aF.isDirectory() && !aF.getName().startsWith(".") && !SKIP.contains(";"+aF.getName()+";")) {
				find(aF, aDepth-1, aOut);
			}
		}
	}

	/**
	 * The projects shown: the folder of the projects (3 levels: ~/3Denlive/Demos/<demo>/<demo>.3De) and the last
	 * folder used, most recent first
	 */
	static List<File> projectsOf(TDenlive aTDe) {
		List<File> aL = new ArrayList<File>();
		find(new File(aTDe.tdeDir).getAbsoluteFile(), 2, aL);
		if(aTDe.lastDir != null) {
			find(new File(aTDe.lastDir).getAbsoluteFile(), 0, aL);
		}
		aL.sort((aA, aB) -> Long.compare(aB.lastModified(), aA.lastModified()));
		return aL;
	}

	void update() {
		File aF = AppDialog.typedPath(pathT.getText());
		okB.setEnabled(aF.isFile() && aF.getName().toLowerCase().endsWith(".3de"));
	}

	void choose() {
		if(!okB.isEnabled()) {
			return;
		}
		result = AppDialog.typedPath(pathT.getText()).getAbsolutePath();
		shell.close();
	}

	/**
	 * @return the project file chosen, null if canceled
	 */
	public String open() {
		shell = new Shell(tde.gui.shell, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL | SWT.RESIZE);
		shell.setText(lng("OpenProjectWin.Title"));
		shell.setLayout(new GridLayout(3, false));
		tde.gui.applyColorFont(shell);
		shell.setImage(tde.gui.imgsSwt.getIcon("3Denlive32.png"));

		projects.addAll(projectsOf(tde));
		Label aLL = new Label(shell, SWT.NONE);
		tde.gui.applyColorFont(aLL);
		aLL.setText((projects.isEmpty() ? lng("OpenProjectWin.None") : lng("OpenProjectWin.List")).replace("%DIR%", tde.tdeDir));
		GridData aLGD = new GridData(GridData.FILL_HORIZONTAL);
		aLGD.horizontalSpan = 3;
		aLL.setLayoutData(aLGD);

		table = new Table(shell, SWT.BORDER | SWT.SINGLE | SWT.FULL_SELECTION);
		table.setHeaderVisible(true);
		table.setLinesVisible(true);
		GridData aTGD = new GridData(GridData.FILL_BOTH);
		aTGD.horizontalSpan = 3;
		aTGD.widthHint = 720;
		aTGD.heightHint = 320;
		table.setLayoutData(aTGD);
		String[] aCols = {lng("OpenProjectWin.Name"), lng("OpenProjectWin.Folder"), lng("OpenProjectWin.Date")};
		int[] aWs = {200, 380, 130};
		for(int c = 0;c < aCols.length;c++) {
			TableColumn aC = new TableColumn(table, SWT.LEFT);
			aC.setText(aCols[c]);
			aC.setWidth(aWs[c]);
		}
		SimpleDateFormat aDF = new SimpleDateFormat("yyyy-MM-dd HH:mm");
		for(File aF : projects) {
			TableItem aI = new TableItem(table, SWT.NONE);
			aI.setText(new String[] {aF.getName().replaceAll("(?i)[.]3de$", ""), AppDialog.shownPath(aF.getParentFile()), aDF.format(new Date(aF.lastModified()))});
			aI.setData(aF);
		}
		table.addListener(SWT.Selection, e -> {
			if(e.item instanceof TableItem && e.item.getData() instanceof File) {
				pathT.setText(AppDialog.shownPath((File)e.item.getData()));
			}
		});
		table.addListener(SWT.DefaultSelection, e -> {
			if(e.item instanceof TableItem && e.item.getData() instanceof File) {
				pathT.setText(AppDialog.shownPath((File)e.item.getData()));
			}
			choose();
		});

		Label aPL = new Label(shell, SWT.NONE);
		tde.gui.applyColorFont(aPL);
		aPL.setText(lng("OpenProjectWin.File"));
		pathT = new Text(shell, SWT.BORDER | SWT.SINGLE);
		tde.gui.applyColorFont(pathT);
		pathT.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		pathT.addListener(SWT.Modify, e -> update());
		pathT.addListener(SWT.DefaultSelection, e -> choose());
		Button aBrowse = new Button(shell, SWT.PUSH);
		tde.gui.applyColorFont(aBrowse);
		aBrowse.setText(lng("OpenProjectWin.Browse"));
		tde.gui.tip(aBrowse, "OpenProjectBrowse");
		aBrowse.addListener(SWT.Selection, e -> {
			AppFileDialog aFD = new AppFileDialog(shell, SWT.OPEN);
			aFD.setFilterNames(new String[] {"3De projects"});
			aFD.setFilterExtensions(new String[] {"*.3De"});
			aFD.setFilterPath(tde.lastDir == null ? tde.tdeDir : tde.lastDir);
			String aPath = aFD.open();
			if(aPath != null) {
				pathT.setText(AppDialog.shownPath(aPath));
			}
		});

		Composite aButtons = new Composite(shell, SWT.NONE);
		GridData aBGD = new GridData(GridData.HORIZONTAL_ALIGN_END);
		aBGD.horizontalSpan = 3;
		aBGD.verticalIndent = 8;
		aButtons.setLayoutData(aBGD);
		tde.gui.applyColorFont(aButtons);
		GridLayout aBGL = new GridLayout(2, true);
		tde.gui.applyNoMargin(aBGL);
		aButtons.setLayout(aBGL);
		Button aCancel = new Button(aButtons, SWT.PUSH);
		aCancel.setText(lng("OpenProjectWin.Cancel"));
		tde.gui.applyColorFont(aCancel);
		aCancel.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aCancel.addListener(SWT.Selection, e -> shell.close());
		okB = new Button(aButtons, SWT.PUSH);
		okB.setText(lng("OpenProjectWin.Open"));
		okB.setImage(tde.gui.imgsSwt.getIcon("openProject.png"));
		tde.gui.applyColorFont(okB);
		okB.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		okB.addListener(SWT.Selection, e -> choose());
		shell.setDefaultButton(okB);
		update();

		shell.pack();
		Rectangle aP = tde.gui.shell.getBounds();
		Rectangle aS = shell.getBounds();
		shell.setLocation(aP.x+(aP.width-aS.width)/2, aP.y+(aP.height-aS.height)/2);
		shell.open();
		table.setFocus();
		while(!shell.isDisposed()) {
			if(!tde.gui.display.readAndDispatch()) {
				tde.gui.display.sleep();
			}
		}
		return result;
	}
}
