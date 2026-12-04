@echo off
rem Initialise the 3Denlive dev environment on Windows: ffmpeg, JRE of Win-x64, JDK, 3D objects.
rem Usage: Install-Dev.bat [-f] [--ffmpeg-only|--jvm-only|--jdk-only|--objects-only]  (see Install-Dev.ps1)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Install-Dev.ps1" %*
exit /b %ERRORLEVEL%
