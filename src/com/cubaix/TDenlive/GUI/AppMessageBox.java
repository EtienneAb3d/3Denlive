package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;

/**
 * Message box of the application, in place of org.eclipse.swt.widgets.MessageBox (same API: the style gives the
 * icon, SWT.ICON_*, and the buttons, SWT.OK / CANCEL / YES / NO / RETRY / ABORT / IGNORE; setText(), setMessage(),
 * setButtonLabels(), open() returns the button pressed). A window of SWT: the AI assistant reads it and clicks its
 * buttons. Closed by its title bar or Esc: CANCEL when it has it, else NO, else the only button.
 */
public class AppMessageBox extends AppDialog {
	//Data of the shell of a message with only OK: its text (AssistantDriver.closeInfoMessages())
	public static final String INFO_ONLY = "appMessageInfoOnly";
	//Data of the shell of a question that has a default answer in automatic mode (the AI assistant acts alone, the user
	//corrects afterwards): {button of the default answer, what it decides (English, said to the user), button of the other
	//answer, what it decides} (AssistantDriver.answerDefaults())
	public static final String ASSISTANT_DEFAULT = "appMessageAssistantDefault";
	String message = "";
	Map<Integer,String> labels = null;
	int result = -1;
	int defaultButton = -1, otherButton = -1;
	String defaultWhat = null, otherWhat = null;

	/**
	 * The answer of the assistant in automatic mode: aDefault (the button that does aDefaultWhat) unless the user asked for
	 * the other one, aOther (aOtherWhat). The texts are English, said to the user at the end of the request.
	 */
	public void setAssistantDefault(int aDefault,String aDefaultWhat,int aOther,String aOtherWhat) {
		defaultButton = aDefault;
		defaultWhat = aDefaultWhat;
		otherButton = aOther;
		otherWhat = aOtherWhat;
	}

	public AppMessageBox(Shell aParent) {
		this(aParent, SWT.OK | SWT.ICON_INFORMATION);
	}

	public AppMessageBox(Shell aParent,int aStyle) {
		super(aParent, aStyle);
	}

	public void setMessage(String aMessage) {
		message = aMessage == null ? "" : aMessage;
	}

	public String getMessage() {
		return message;
	}

	public void setButtonLabels(Map<Integer,String> aLabels) {
		labels = aLabels;
	}

	/** The buttons of the style, in their order of display */
	List<int[]> buttons() {
		List<int[]> aL = new ArrayList<int[]>();
		int[][] aOrder = {{SWT.ABORT}, {SWT.RETRY}, {SWT.IGNORE}, {SWT.YES}, {SWT.NO}, {SWT.CANCEL}, {SWT.OK}};
		for(int[] aB : aOrder) {
			if((style & aB[0]) != 0) {
				aL.add(aB);
			}
		}
		if(aL.isEmpty()) {
			aL.add(new int[] {SWT.OK});
		}
		//OK before Cancel
		if((style & SWT.OK) != 0 && (style & SWT.CANCEL) != 0) {
			aL.clear();
			aL.add(new int[] {SWT.CANCEL});
			aL.add(new int[] {SWT.OK});
		}
		return aL;
	}

	String label(int aId) {
		if(labels != null && labels.get(aId) != null) {
			return labels.get(aId);
		}
		switch(aId) {
		case SWT.YES: return lng("Yes", "Yes");
		case SWT.NO: return lng("No", "No");
		case SWT.CANCEL: return lng("Cancel", "Cancel");
		case SWT.RETRY: return lng("Retry", "Retry");
		case SWT.ABORT: return lng("Abort", "Abort");
		case SWT.IGNORE: return lng("Ignore", "Ignore");
		default: return lng("OK", "OK");
		}
	}

	int closeResult(List<int[]> aButtons) {
		for(int aId : new int[] {SWT.CANCEL, SWT.NO}) {
			for(int[] aB : aButtons) {
				if(aB[0] == aId) {
					return aId;
				}
			}
		}
		return aButtons.get(aButtons.size()-1)[0];
	}

	public int open() {
		createShell(false);
		GridLayout aGL = new GridLayout(2, false);
		aGL.marginWidth = 14;
		aGL.marginHeight = 12;
		aGL.horizontalSpacing = 14;
		shell.setLayout(aGL);
		int aIcon = style & (SWT.ICON_ERROR | SWT.ICON_INFORMATION | SWT.ICON_QUESTION | SWT.ICON_WARNING | SWT.ICON_WORKING);
		Label aIL = new Label(shell, SWT.NONE);
		applyFont(aIL);
		Image aImg = aIcon != 0 ? shell.getDisplay().getSystemImage(aIcon) : null;
		if(aImg != null) {
			aIL.setImage(aImg);
		}
		aIL.setLayoutData(new GridData(SWT.CENTER, SWT.BEGINNING, false, false));
		Label aML = new Label(shell, SWT.WRAP);
		applyFont(aML);
		aML.setText(message);
		GridData aMGD = new GridData(GridData.FILL_HORIZONTAL);
		aMGD.widthHint = Math.min(520, Math.max(260, aML.computeSize(SWT.DEFAULT, SWT.DEFAULT).x));
		aML.setLayoutData(aMGD);

		List<int[]> aButtons = buttons();
		//A message with only OK (information, error): its text, for the AI assistant, which reads it and closes it
		if(aButtons.size() == 1 && aButtons.get(0)[0] == SWT.OK) {
			shell.setData(INFO_ONLY, message);
		}
		Composite aRow = new Composite(shell, SWT.NONE);
		applyFont(aRow);
		GridData aRGD = new GridData(GridData.HORIZONTAL_ALIGN_END);
		aRGD.horizontalSpan = 2;
		aRGD.verticalIndent = 10;
		aRow.setLayoutData(aRGD);
		GridLayout aRL = new GridLayout(aButtons.size(), true);
		aRL.marginWidth = aRL.marginHeight = 0;
		aRow.setLayout(aRL);
		Button aDefault = null, aAssistantDefault = null, aAssistantOther = null;
		for(int[] aB : aButtons) {
			Button aBt = new Button(aRow, SWT.PUSH);
			applyFont(aBt);
			aBt.setText(label(aB[0]));
			GridData aBGD = new GridData(GridData.FILL_HORIZONTAL);
			aBGD.widthHint = Math.max(90, aBt.computeSize(SWT.DEFAULT, SWT.DEFAULT).x);
			aBt.setLayoutData(aBGD);
			int aId = aB[0];
			aBt.addListener(SWT.Selection, e -> {
				result = aId;
				shell.close();
			});
			if(aId == defaultButton) {
				aAssistantDefault = aBt;
			}
			if(aId == otherButton) {
				aAssistantOther = aBt;
			}
			if(aId == SWT.YES || aId == SWT.OK || aId == SWT.RETRY) {
				aDefault = aBt;
			}
		}
		//A question that declares no default answer: the AI assistant, acting alone, answers the affirmative button (Yes,
		//OK, Retry) as the most logical answer (the user corrects afterwards), and says it at the end of its request
		if(aAssistantDefault == null && aDefault != null && aButtons.size() > 1) {
			aAssistantDefault = aDefault;
			String aMsg = message.replaceAll("\\s+", " ").trim();
			defaultWhat = "answered \""+aDefault.getText().replace("&", "")+"\" to \""+(aMsg.length() > 90 ? aMsg.substring(0, 90)+"..." : aMsg)+"\"";
		}
		if(aDefault != null) {
			shell.setDefaultButton(aDefault);
		}
		if(aAssistantDefault != null) {
			shell.setData(ASSISTANT_DEFAULT, new Object[] {aAssistantDefault, defaultWhat, aAssistantOther, otherWhat});
		}
		int aClose = closeResult(aButtons);
		shell.addListener(SWT.Close, e -> {
			if(result < 0) {
				result = aClose;
			}
		});
		shell.addListener(SWT.Traverse, e -> {
			if(e.detail == SWT.TRAVERSE_ESCAPE) {
				result = aClose;
			}
		});
		run(aDefault);
		return result < 0 ? aClose : result;
	}
}
