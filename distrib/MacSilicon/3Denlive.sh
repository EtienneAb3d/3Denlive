#!/bin/sh
# Launches 3Denlive with the bundled JVM (./jre) if present, else the system java (Java 27+)
DIR="$( cd "$( dirname "$0" )" && pwd )"
cd "$DIR"
JAVA=java
if [ -x "$DIR/jre/bin/java" ]; then
	JAVA="$DIR/jre/bin/java"
fi
# Java heap: half of the RAM (a fixed heap of 4 GB on a machine of 6 GB made the system swap)
exec "$JAVA" -XstartOnFirstThread -XX:MaxRAMPercentage=50 -XX:G1PeriodicGCInterval=30000 -XX:G1HeapRegionSize=32m --enable-native-access=ALL-UNNAMED -cp 3Denlive.jar:swt.jar:MetaDataExtractor.jar:xmpcore-6.0.6.jar:svgSalamander-1.1.2.jar:bsh-2.0b6.jar -Djava.library.path=./lib com.cubaix.TDenlive.TDenlive "$@"
