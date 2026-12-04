@echo off
rem Compiles src\ into bin\ and launches 3Denlive in the DEV configuration on Windows (Win-x64):
rem classes from bin\, resources (languages, images, fonts, VERSION.txt) from src\,
rem working directory distrib\ (ffmpeg\, lumas\ and frames\ are loaded from there).
rem
rem Usage: run_3De.bat [-n] [-- app args...]
rem   -n     : no compilation, run the classes already in bin\
rem Compiles with the JDK of the dev environment, JVMs\JDK (Install-Dev.bat --jdk-only), else with
rem a JDK 27+ of JAVA_HOME, the PATH or an installed one (Program Files\Java, Eclipse Adoptium...).
rem Always runs with the JRE of the config, JVMs\Win-x64, the one bundled in the delivery
rem (Install-Dev.bat --jvm-only): what is tested is what is delivered.
rem For videos, run `Install-Dev.bat --ffmpeg-only` once.
rem The app's standard and error outputs go to log\3De.log (replaced at each run).

setlocal EnableExtensions DisableDelayedExpansion

set "JAVA_RELEASE=27"
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
set "DISTRIB=%ROOT%\distrib"
set "CONFIG=Win-x64"
set "COMPILE=1"
set "APP_ARGS="

:args
if "%~1"=="" goto args_done
if "%~1"=="--" goto app_args
if /i "%~1"=="-n" (set "COMPILE=0" & shift & goto args)
if /i "%~1"=="--no-compile" (set "COMPILE=0" & shift & goto args)
if /i "%~1"=="-h" goto usage
if /i "%~1"=="--help" goto usage
if /i "%~1"=="/?" goto usage
if /i "%~1"=="Win-x64" (shift & goto args)
echo Unknown argument: %1 (see --help) 1>&2
exit /b 1
:app_args
shift
:app_args_loop
if "%~1"=="" goto args_done
set APP_ARGS=%APP_ARGS% "%~1"
shift
goto app_args_loop
:usage
for /f "usebackq skip=1 tokens=* delims=" %%l in ("%~f0") do (
	if /i "%%l"=="setlocal EnableExtensions DisableDelayedExpansion" goto :eof
	set "L=%%l"
	call :usage_line
)
goto :eof
:usage_line
set "L=%L:~4%"
echo(%L%
goto :eof
:args_done

set "SWT_JAR=%DISTRIB%\%CONFIG%\swt.jar"

rem Always the JRE of the delivery (JVMs\Win-x64, bundled in 3DenliveWin-x64.zip), never another Java
set "JAVA_BIN=%ROOT%\JVMs\%CONFIG%\bin"
set "JM=0"
if exist "%JAVA_BIN%\java.exe" call :java_major "%JAVA_BIN%\java.exe"
if %JM% LSS %JAVA_RELEASE% (
	echo No Java %JAVA_RELEASE%+ in JVMs\%CONFIG%: run Install-Dev.bat --jvm-only 1>&2
	exit /b 1
)
set "JAVA=%JAVA_BIN%\java.exe"

if "%COMPILE%"=="0" goto run
call :find_java_bin javac.exe
if not defined FOUND_BIN (
	echo No JDK %JAVA_RELEASE%+ found: set JAVA_HOME, or run Install-Dev.bat --jdk-only 1>&2
	exit /b 1
)
set "JAVAC=%FOUND_BIN%\javac.exe"
echo Compiling into bin\ ...
rem From scratch, so that no class of a deleted source stays in bin\
if exist "%ROOT%\bin" rmdir /s /q "%ROOT%\bin"
set "SOURCES=%ROOT%\bin.sources.tmp"
rem One quoted path per line, with '/' (a '\' is an escape character in a javac argument file)
setlocal EnableDelayedExpansion
(for /r "%ROOT%\src" %%f in (*.java) do (
	set "F=%%f"
	echo "!F:\=/!"
)) > "!SOURCES!"
endlocal
"%JAVAC%" --release %JAVA_RELEASE% -nowarn -encoding UTF-8 -d "%ROOT%\bin" -cp "%DISTRIB%\*;%SWT_JAR%" "@%SOURCES%"
set "RC=%ERRORLEVEL%"
del /q "%SOURCES%" 2>nul
if not "%RC%"=="0" (
	echo Compilation failed 1>&2
	exit /b %RC%
)

:run
set "LOG_DIR=%ROOT%\log"
set "LOG_FILE=%LOG_DIR%\3De.log"
if not exist "%LOG_DIR%" mkdir "%LOG_DIR%"
set "VERSION="
set /p VERSION=<"%ROOT%\src\com\cubaix\TDenlive\VERSION.txt"
for /f "tokens=* delims= " %%v in ("%VERSION%") do set "VERSION=%%v"
echo Running 3Denlive %VERSION% (%CONFIG%) ...
echo Java: %JAVA%
echo Log: %LOG_FILE%
cd /d "%DISTRIB%"
rem Java heap: half of the RAM, as the launchers of the deliveries (a fixed heap of 4 GB on a machine of 6 GB made the system swap)
rem SWT extracts its Windows natives itself (no lib\ folder for Win-x64)
"%JAVA%" -XX:MaxRAMPercentage=50 -XX:G1PeriodicGCInterval=30000 -XX:G1HeapRegionSize=32m --enable-native-access=ALL-UNNAMED ^
	-cp "%ROOT%\bin;%ROOT%\src;%DISTRIB%\*;%SWT_JAR%" ^
	com.cubaix.TDenlive.TDenlive %APP_ARGS% > "%LOG_FILE%" 2>&1
exit /b %ERRORLEVEL%

rem ---------------------------------------------------------------------------------------------
rem :java_major <java.exe | javac.exe>  sets JM = its major version (8 for 1.8), 0 when it cannot run
:java_major
set "JM=0"
set "JV="
set "JV_TMP=%TEMP%\3De_java_version_%RANDOM%.txt"
"%~1" -version > "%JV_TMP%" 2>&1
for /f "usebackq tokens=1-3" %%a in ("%JV_TMP%") do if not defined JV (
	if /i "%%b"=="version" (set "JV=%%~c") else if /i "%%a"=="javac" set "JV=%%b"
)
del /q "%JV_TMP%" 2>nul
if not defined JV goto :eof
for /f "tokens=1,2 delims=.-_+" %%a in ("%JV%") do (
	if "%%a"=="1" (set "JM=%%b") else set "JM=%%a"
)
set /a JM=JM+0 2>nul || set "JM=0"
goto :eof

rem :find_java_bin <tool.exe>  sets FOUND_BIN = the bin\ folder of a Java %JAVA_RELEASE%+ holding that tool,
rem or nothing. Searched in this order: JVMs\JDK\bin (the dev environment), %JAVA_HOME%\bin,
rem the tool on the PATH, then the installed JDKs (names in reverse order: most recent first).
:find_java_bin
set "FOUND_BIN="
set "FJ_TOOL=%~1"
call :try_bin "%ROOT%\JVMs\JDK\bin"
if defined FOUND_BIN goto :eof
if defined JAVA_HOME call :try_bin "%JAVA_HOME%\bin"
if defined FOUND_BIN goto :eof
for /f "delims=" %%p in ('where "%FJ_TOOL%" 2^>nul') do (
	if not defined FOUND_BIN call :try_bin "%%~dpp."
)
if defined FOUND_BIN goto :eof
for %%r in ("%ProgramFiles%\Java" "%ProgramFiles%\Eclipse Adoptium" "%ProgramFiles%\Zulu" "%ProgramFiles%\Microsoft" "%ProgramFiles%\BellSoft" "%ProgramFiles%\Amazon Corretto" "%USERPROFILE%\.jdks") do (
	if not defined FOUND_BIN if exist "%%~r\" (
		for /f "delims=" %%d in ('dir /b /ad /o-n "%%~r" 2^>nul') do (
			if not defined FOUND_BIN call :try_bin "%%~r\%%d\bin"
		)
	)
)
goto :eof

:try_bin
if not exist "%~1\%FJ_TOOL%" goto :eof
call :java_major "%~1\%FJ_TOOL%"
if %JM% GEQ %JAVA_RELEASE% set "FOUND_BIN=%~f1"
goto :eof
