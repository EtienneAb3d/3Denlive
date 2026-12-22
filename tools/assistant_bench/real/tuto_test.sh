#!/usr/bin/env bash
# The gestures of the end of a tutorial (GUI/TutoTest: MontageStart, a click on the ruler of the monitor) on the real
# application, without a model, in the sandbox of the tutorials (openbox as window manager), on a saved state of the
# tutorials (log/tutos/states/<case>, default f7).
#   tools/assistant_bench/real/tuto_test.sh [case] [report.txt]
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
BENCH="$ROOT/tools/assistant_bench"
WORLD="$BENCH/real/world"
CASE="${1:-f7}"
REPORT="${2:-$ROOT/log/real/tuto_test.txt}"
ST="$ROOT/log/tutos/states/$CASE"
source "$ROOT/find_jdk.sh"
JAVAC_BIN="$(find_java_bin 27 javac)"
BUILD="$(mktemp -d /tmp/3de_tutotest_build_XXXXXX)"
( cd "$ROOT" && "$JAVAC_BIN/javac" --release 27 -encoding UTF-8 -nowarn -d "$BUILD" -cp "distrib/*:distrib/Linux/swt.jar" \
	$(find src "$BENCH/src" -name '*.java') 2>&1 | grep -v '^Note:' || true )
[ -f "$BUILD/com/cubaix/TDenlive/GUI/TutoTest.class" ] || { echo "Compilation failed" >&2; exit 1; }
JAVA="$ROOT/JVMs/Linux/bin/java"
E="$(mktemp -d /tmp/3de_tutotest_XXXXXX)"
mkdir -p "$E/home" "$E/log" "$E/distrib" "$E/run"
chmod 700 "$E/run"
cp -a "$WORLD/home/." "$E/home/"
python3 "$BENCH/real/standard_conf.py" "$E/home/3Denlive/3De.conf" "$HOME/3Denlive/3De.conf"
DIR=$(python3 -c "import json,sys; print(json.load(open(sys.argv[1]))['dir'])" "$ST/state.json")
FILE=$(python3 -c "import json,sys; print(json.load(open(sys.argv[1]))['file'])" "$ST/state.json")
mkdir -p "$E/home/3Denlive/$DIR"; cp -a "$ST/files/." "$E/home/3Denlive/$DIR/"
for F in "$ROOT"/distrib/*; do ln -s "$F" "$E/distrib/$(basename "$F")"; done
WM="$WORLD/openbox"
timeout 300 bwrap --ro-bind / / --dev /dev --tmpfs /dev/shm --proc /proc --tmpfs /tmp --bind "$E" "$E" --ro-bind "$BUILD" "$BUILD" \
	--setenv HOME "$E/home" --setenv TDE_WM "$WM" --setenv TT_STEPS "${TT_STEPS:-}" --setenv XDG_RUNTIME_DIR "$E/run" --unsetenv DBUS_SESSION_BUS_ADDRESS \
	--unshare-pid --unshare-net --unshare-ipc --die-with-parent --chdir "$E/distrib" \
	bash -c '
		Xvnc :99 -geometry 1920x1080 -depth 24 -SecurityTypes None -localhost -extension GLX > "$HOME/../log/Xvnc.log" 2>&1 &
		for i in $(seq 1 50); do [ -S /tmp/.X11-unix/X99 ] && break; sleep 0.2; done
		export DISPLAY=:99 GTK_OVERLAY_SCROLLING=0 GDK_BACKEND=x11
		command -v xsetroot >/dev/null && xsetroot -cursor_name left_ptr 2>/dev/null
		if [ -x "$TDE_WM/usr/bin/openbox" ] && [ -z "${NO_WM:-}" ]; then
			LD_LIBRARY_PATH="$TDE_WM/usr/lib/x86_64-linux-gnu" XDG_DATA_DIRS="$TDE_WM/usr/share" XDG_CONFIG_DIRS="$TDE_WM/etc/xdg" \
				"$TDE_WM/usr/bin/openbox" > "$HOME/../log/openbox.log" 2>&1 &
			sleep 0.5
		fi
		"$0" -XX:MaxRAMPercentage=25 --enable-native-access=ALL-UNNAMED -Duser.home="$HOME" -Dtt.steps="$TT_STEPS" \
			-cp "$1:'"$ROOT"'/src:'"$ROOT"'/distrib/*:'"$ROOT"'/distrib/Linux/swt.jar" -Djava.library.path='"$ROOT"'/distrib/Linux/lib \
			com.cubaix.TDenlive.GUI.TutoTest "$2" "$3"
	' "$JAVA" "$BUILD" "$E/home/3Denlive/$DIR/$FILE" "$E/report.txt" > "$E/log/3De.out" 2>&1
RC=$?
grep -a "^File chooser\|^Tuto" "$E/log/3De.out" >> "$E/report.txt" 2>/dev/null
mkdir -p "$(dirname "$REPORT")"
cp "$E/report.txt" "$REPORT" 2>/dev/null || { echo "no report (exit $RC)"; tail -30 "$E/log/3De.out"; }
tail -100 "$E/log/3De.out" > "${REPORT%.txt}.out" 2>/dev/null || true
cat "$REPORT" 2>/dev/null
chmod -R u+rwx "$E" "$BUILD" 2>/dev/null; rm -rf "$E" "$BUILD"
exit $RC
