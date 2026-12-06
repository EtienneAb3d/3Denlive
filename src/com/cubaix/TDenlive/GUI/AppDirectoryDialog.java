package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Shell;

/**
 * Folder chooser of the application, in place of org.eclipse.swt.widgets.DirectoryDialog (same API: setText(),
 * setMessage(), setFilterPath(), open() returns the folder): the file chooser of the application (AppFileDialog)
 * showing the folders only, "Choose" returns the folder shown (or the one selected).
 */
public class AppDirectoryDialog extends AppFileDialog {
	public AppDirectoryDialog(Shell aParent) {
		this(aParent, SWT.OPEN);
	}

	public AppDirectoryDialog(Shell aParent,int aStyle) {
		super(aParent, aStyle);
		folders = true;
	}
}
