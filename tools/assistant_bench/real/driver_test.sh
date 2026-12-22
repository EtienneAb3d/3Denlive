#!/usr/bin/env bash
# The gestures of the assistant on the real application WITHOUT a model (GUI/DriverTest: the steps of the planner done
# for real, set_value of the sliders of the processors checked), in the sandbox of the real benches: the machine read
# only, a copy of the world (project Demo), a private /tmp, no network, no graphics card, its own virtual screen. Compiled
# into its own folder (never build_real, which the queue of the benches runs).
#   tools/assistant_bench/real/driver_test.sh [report.txt]
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
BENCH="$ROOT/tools/assistant_bench"
WORLD="$BENCH/real/world"
REPORT="${1:-$ROOT/log/real/driver_test.txt}"
source "$ROOT/find_jdk.sh"
JAVAC_BIN="$(find_java_bin 27 javac)"
BUILD="$(mktemp -d /tmp/3de_driver_build_XXXXXX)"
( cd "$ROOT" && "$JAVAC_BIN/javac" --release 27 -encoding UTF-8 -nowarn -d "$BUILD" -cp "distrib/*:distrib/Linux/swt.jar" \
	$(find src "$BENCH/src" -name '*.java') 2>&1 | grep -v '^Note:' || true )
[ -f "$BUILD/com/cubaix/TDenlive/GUI/DriverTest.class" ] || { echo "Compilation failed" >&2; exit 1; }
JAVA="$ROOT/JVMs/Linux/bin/java"
E="$(mktemp -d /tmp/3de_driver_XXXXXX)"
mkdir -p "$E/home" "$E/log" "$E/distrib" "$E/run"
chmod 700 "$E/run"
cp -a "$WORLD/home/." "$E/home/"
# The standard configuration of a new installation, not the one of the user
python3 "$BENCH/real/standard_conf.py" "$E/home/3Denlive/3De.conf" "$HOME/3Denlive/3De.conf"
for F in "$ROOT"/distrib/*; do ln -s "$F" "$E/distrib/$(basename "$F")"; done
timeout 600 bwrap --ro-bind / / --dev /dev --tmpfs /dev/shm --proc /proc --tmpfs /tmp --bind "$E" "$E" --ro-bind "$BUILD" "$BUILD" \
	--setenv HOME "$E/home" --setenv XDG_RUNTIME_DIR "$E/run" --unsetenv DBUS_SESSION_BUS_ADDRESS \
	--unshare-pid --unshare-net --unshare-ipc --die-with-parent --chdir "$E/distrib" \
	bash -c '
		Xvnc :99 -geometry 1920x1080 -depth 24 -SecurityTypes None -localhost -extension GLX > "$HOME/../log/Xvnc.log" 2>&1 &
		for i in $(seq 1 50); do [ -S /tmp/.X11-unix/X99 ] && break; sleep 0.2; done
		export DISPLAY=:99 GTK_OVERLAY_SCROLLING=0 GDK_BACKEND=x11
		"$0" -XX:MaxRAMPercentage=25 --enable-native-access=ALL-UNNAMED -Duser.home="$HOME" \
			-cp "$1:'"$ROOT"'/src:'"$ROOT"'/distrib/*:'"$ROOT"'/distrib/Linux/swt.jar" -Djava.library.path='"$ROOT"'/distrib/Linux/lib \
			com.cubaix.TDenlive.GUI.DriverTest "$2" "$3"
	' "$JAVA" "$BUILD" "$E/home/3Denlive/Demo/Demo.3De" "$E/report.txt" > "$E/log/3De.out" 2>&1
RC=$?
mkdir -p "$(dirname "$REPORT")"
cp "$E/report.txt" "$REPORT" 2>/dev/null || { echo "no report (exit $RC)"; tail -30 "$E/log/3De.out"; }
cp "$E/log/Assistant.log" "${REPORT%.txt}.Assistant.log" 2>/dev/null || true
tail -100 "$E/log/3De.out" > "${REPORT%.txt}.out" 2>/dev/null || true
cat "$REPORT" 2>/dev/null
chmod -R u+rwx "$E" "$BUILD" 2>/dev/null; rm -rf "$E" "$BUILD"
exit $RC
