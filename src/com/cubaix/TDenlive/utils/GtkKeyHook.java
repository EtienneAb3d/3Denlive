package com.cubaix.TDenlive.utils;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.eclipse.swt.widgets.Shell;

/**
 * The shortcuts of the application (Ctrl+Shift+R recording, Ctrl+Shift+C screen copy) seen at the level of the window (Linux,
 * GTK 3), before any control.
 * <p>
 * A display filter of SWT (Display.addFilter(SWT.KeyDown)) only sees the keys that a control hands over: SWT drops the key
 * of a control that is not the one it knows as focused (Control.hasFocus()), and the input method context of a canvas
 * (filterKey()) takes the key before the KeyDown event is sent. So a shortcut worked with the focus in the chat field (a text:
 * no such context) and not elsewhere. The "key-press-event" signal of the GtkWindow comes first, whatever the focused control
 * is; a handler connected there (before the default handler, which passes the key on to the focused widget) sees every key
 * of the window and may keep it: the control does not get it then.
 * <p>
 * Only the keys asked for by the handler are kept; any failure leaves the display filter of SWT as it was.
 */
public class GtkKeyHook {
	/** What the application does with a key: true = the shortcut was taken, the key goes no further */
	public interface Handler {
		boolean key(int aKeyval, int aGdkState);
	}

	/** GdkModifierType */
	public static final int GDK_SHIFT = 1<<0, GDK_CONTROL = 1<<2, GDK_ALT = 1<<3;

	static final String DATA = "tde.gtkKeyHook";
	static Handler handler = null;
	static boolean failed = false;
	static MemorySegment stub = null;
	static MethodHandle connect, getToplevel, getKeyval, getState;

	/** The window of aShell gets the hook (once per shell; UI thread) */
	public static synchronized void install(Shell aShell,Handler aHandler) {
		if(failed || aShell == null || aShell.isDisposed() || aShell.getData(DATA) != null) {
			return;
		}
		try {
			if(!System.getProperty("os.name").toLowerCase().contains("linux") || "1".equals(System.getenv("SWT_GTK4"))) {
				failed = true;
				return;
			}
			if(stub == null) {
				init();
			}
			handler = aHandler;
			// Widget.handle (GtkWidget*) exists only in the SWT of GTK: read by reflection, so that the class compiles with the
			// SWT of any platform (run_3De.sh compiles with the one of the machine)
			long aHandle = aShell.getClass().getField("handle").getLong(aShell);
			MemorySegment aWindow = (MemorySegment)getToplevel.invokeExact(MemorySegment.ofAddress(aHandle));
			if(aWindow.address() == 0) {
				return;
			}
			long aId = (long)connect.invokeExact(aWindow, Arena.global().allocateFrom("key-press-event"), stub, MemorySegment.NULL
					, MemorySegment.NULL, 0);
			aShell.setData(DATA, aId);
			System.out.println("Shortcuts: key hook on the window "+Long.toHexString(aWindow.address())+" (signal "+aId+")");
		}
		catch(Throwable t) {
			failed = true;
			System.err.println("Shortcuts: key hook not installed: "+t);
		}
	}

	static void init() throws Throwable {
		Linker aL = Linker.nativeLinker();
		Arena aA = Arena.global();
		SymbolLookup aGobject = SymbolLookup.libraryLookup("libgobject-2.0.so.0", aA);
		SymbolLookup aGtk = SymbolLookup.libraryLookup("libgtk-3.so.0", aA);
		SymbolLookup aGdk = SymbolLookup.libraryLookup("libgdk-3.so.0", aA);
		connect = aL.downcallHandle(aGobject.find("g_signal_connect_data").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_LONG
				, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS
				, ValueLayout.JAVA_INT));
		getToplevel = aL.downcallHandle(aGtk.find("gtk_widget_get_toplevel").orElseThrow(), FunctionDescriptor.of(ValueLayout.ADDRESS
				, ValueLayout.ADDRESS));
		getKeyval = aL.downcallHandle(aGdk.find("gdk_event_get_keyval").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_INT
				, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		getState = aL.downcallHandle(aGdk.find("gdk_event_get_state").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_INT
				, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		MethodHandle aTarget = MethodHandles.lookup().findStatic(GtkKeyHook.class, "onKey", MethodType.methodType(int.class
				, MemorySegment.class, MemorySegment.class, MemorySegment.class));
		stub = aL.upcallStub(aTarget, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS
				, ValueLayout.ADDRESS), aA);
	}

	/** gboolean key_press_event(GtkWidget *window, GdkEvent *event, gpointer data): TRUE = the key is kept */
	static int onKey(MemorySegment aWidget,MemorySegment aEvent,MemorySegment aData) {
		try {
			Handler aH = handler;
			if(aH == null) {
				return 0;
			}
			try(Arena aA = Arena.ofConfined()) {
				MemorySegment aVal = aA.allocate(ValueLayout.JAVA_INT);
				MemorySegment aSt = aA.allocate(ValueLayout.JAVA_INT);
				int aOk = (int)getKeyval.invokeExact(aEvent, aVal);
				int aOk2 = (int)getState.invokeExact(aEvent, aSt);
				if(aOk == 0 || aOk2 == 0) {
					return 0;
				}
				return aH.key(aVal.get(ValueLayout.JAVA_INT, 0), aSt.get(ValueLayout.JAVA_INT, 0)) ? 1 : 0;
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return 0;
		}
	}
}
