# Initialise the 3Denlive dev environment on Windows (Win-x64), the counterpart of Install-Dev.sh
# (all the folders are gitignored):
#  - distrib\ffmpeg\ffmpeg-amd64.exe : latest stable static ffmpeg build (GPL, with libx264), where
#                      the app looks for it (Ffmpeg.findFfmpeg(), relative to the working dir)
#  - JVMs\Win-x64\   : the Java runtime (JRE) of the Windows delivery, used by run_3De.bat
#  - JVMs\JDK\       : a Java JDK for this machine, used by run_3De.bat to compile
#                      when no JDK 27+ is installed
#  - distrib\objects3d\ : every object of the library of the 3D modeler (res/objects3d/objects.txt)
#                      with its thumbnail (model3d.ObjectCatalog.main())
#
# Usage: Install-Dev.bat [-f] [--ffmpeg-only|--jvm-only|--jdk-only|--objects-only]
#   -f            : re-download even if already present (to update to the latest versions)
#   --ffmpeg-only : only ffmpeg
#   --jvm-only    : only the JRE of the Win-x64 config
#   --jdk-only    : only the JDK of this machine (to compile when the system has no JDK 27+)
#   --objects-only: only the 3D objects (-f: their thumbnails made again)
#
# Sources:
#   ffmpeg   : https://github.com/BtbN/FFmpeg-Builds (latest nX.Y release branch, win64 GPL)
#   JRE, JDK : Eclipse Temurin (https://adoptium.net)
# Requires: curl.exe and tar.exe (in Windows 10 1803+ / Windows 11).
# The other configs (Linux, macOS...) and JavaFX: ./Install-Dev.sh from Git Bash, or on those systems.

$ErrorActionPreference = 'Stop'

$JAVA_VERSION = 27   # must be >= the --release used to compile (see run_3De.bat)
$ROOT = $PSScriptRoot
$FFMPEG_DEST = Join-Path $ROOT 'distrib\ffmpeg'
$JVM_DEST = Join-Path $ROOT 'JVMs'
$FORCE = $false
$DO_FFMPEG = $true; $DO_JVM = $true; $DO_JDK = $true; $DO_OBJECTS = $true

foreach ($arg in $args) {
	switch -exact ($arg) {
		{ $_ -in '-f', '--force' } { $FORCE = $true; break }
		'--ffmpeg-only' { $DO_JVM = $false; $DO_JDK = $false; $DO_OBJECTS = $false; break }
		'--jvm-only' { $DO_FFMPEG = $false; $DO_JDK = $false; $DO_OBJECTS = $false; break }
		'--jdk-only' { $DO_FFMPEG = $false; $DO_JVM = $false; $DO_OBJECTS = $false; break }
		'--objects-only' { $DO_FFMPEG = $false; $DO_JVM = $false; $DO_JDK = $false; break }
		'Win-x64' { break }
		{ $_ -in '-h', '--help', '/?' } {
			Get-Content $PSCommandPath | Select-Object -First 23 | ForEach-Object { $_ -replace '^# ?', '' }
			exit 0
		}
		default { [Console]::Error.WriteLine("Unknown argument: $arg (see --help)"); exit 1 }
	}
}

foreach ($tool in 'curl.exe', 'tar.exe') {
	if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
		[Console]::Error.WriteLine("Missing required tool: $tool"); exit 1
	}
}

$TMP = Join-Path ([IO.Path]::GetTempPath()) ("3De-install-" + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $TMP | Out-Null

# Downloads $aUrl and extracts it into $aOut (tar.exe = bsdtar: zip, tar.gz, tar.xz)
function Get-Extracted($aUrl, $aOut) {
	New-Item -ItemType Directory -Force $aOut | Out-Null
	$aName = [IO.Path]::GetFileName(([Uri]$aUrl).AbsolutePath)
	$aArchive = Join-Path $TMP $aName
	& curl.exe -fL --progress-bar -o $aArchive $aUrl
	if ($LASTEXITCODE -ne 0) { throw "download failed: $aUrl" }
	& tar.exe -xf $aArchive -C $aOut
	if ($LASTEXITCODE -ne 0) { throw "extraction failed: $aArchive" }
	Remove-Item -Force $aArchive
}

# Final URL of a redirect (the Adoptium API gives the real archive name this way)
function Get-Redirect($aUrl) {
	$aR = & curl.exe -fsS -o NUL -w '%{redirect_url}' $aUrl
	if ($LASTEXITCODE -ne 0) { return '' }
	return "$aR".Trim()
}

########## ffmpeg ##########

function Install-Ffmpeg {
	$aName = 'ffmpeg-amd64.exe'
	$aDest = Join-Path $FFMPEG_DEST $aName
	if ((Test-Path $aDest) -and -not $FORCE) {
		Write-Host "[Win-x64] ffmpeg: $aName already present (use -f to update)"; return
	}
	$aRel = Invoke-RestMethod -UseBasicParsing 'https://api.github.com/repos/BtbN/FFmpeg-Builds/releases/latest'
	$aUrl = $aRel.assets.browser_download_url |
		Where-Object { $_ -match '/ffmpeg-n([0-9.]+)-latest-win64-gpl-[0-9.]+\.zip$' } |
		Sort-Object { $aV = $_ -replace '.*/ffmpeg-n([0-9.]+)-.*', '$1'; if ($aV -notlike '*.*') { $aV += '.0' }; [version]$aV } |
		Select-Object -Last 1
	if (-not $aUrl) { [Console]::Error.WriteLine('[Win-x64] ffmpeg: could not find a download URL'); return }
	Write-Host "[Win-x64] ffmpeg: downloading $aUrl"
	$aWork = Join-Path $TMP 'ffmpeg'
	Get-Extracted $aUrl $aWork
	$aBin = Get-ChildItem -Recurse -File -Filter 'ffmpeg.exe' $aWork | Select-Object -First 1
	if (-not $aBin) { [Console]::Error.WriteLine('[Win-x64] ffmpeg not found in archive'); return }
	New-Item -ItemType Directory -Force $FFMPEG_DEST | Out-Null
	Move-Item -Force $aBin.FullName $aDest
	$aMB = [math]::Round((Get-Item $aDest).Length / 1MB)
	Write-Host "[Win-x64] ffmpeg: installed $aDest ($aMB MB)"
	Add-Content -Encoding utf8 (Join-Path $FFMPEG_DEST 'SOURCES.txt') ("$aName`t$aUrl`t" + (Get-Date -Format 'yyyy-MM-dd'))
}

########## JRE / JDK ##########

function Install-Jvm($aPkg) {   # jre: JVMs\Win-x64, jdk: JVMs\JDK
	if ($aPkg -eq 'jdk') { $aDest = Join-Path $JVM_DEST 'JDK'; $aLabel = 'JDK' }
	else { $aDest = Join-Path $JVM_DEST 'Win-x64'; $aLabel = 'JRE' }
	$aTool = if ($aPkg -eq 'jdk') { 'javac.exe' } else { 'java.exe' }
	if ((Test-Path (Join-Path $aDest "bin\$aTool")) -and -not $FORCE) {
		$aV = (Get-Content (Join-Path $aDest 'release') -ErrorAction SilentlyContinue | Where-Object { $_ -like 'JAVA_VERSION=*' })
		Write-Host "[Win-x64] ${aLabel}: already present, $aV (use -f to update)"; return
	}
	$aUrl = Get-Redirect "https://api.adoptium.net/v3/binary/latest/$JAVA_VERSION/ga/windows/x64/$aPkg/hotspot/normal/eclipse"
	if (-not $aUrl) { [Console]::Error.WriteLine("[Win-x64] ${aLabel}: no Java $JAVA_VERSION runtime available"); return }
	Write-Host "[Win-x64] ${aLabel}: downloading $aUrl"
	$aWork = Join-Path $TMP "jvm-$aPkg"
	Get-Extracted $aUrl $aWork
	# The runtime home is the folder holding bin\java.exe
	$aJava = Get-ChildItem -Recurse -File -Filter 'java.exe' $aWork | Where-Object { $_.Directory.Name -eq 'bin' } | Select-Object -First 1
	if (-not $aJava) { [Console]::Error.WriteLine("[Win-x64] ${aLabel}: bin\java.exe not found in archive"); return }
	$aHome = $aJava.Directory.Parent.FullName
	if (Test-Path $aDest) { Remove-Item -Recurse -Force $aDest }
	New-Item -ItemType Directory -Force $JVM_DEST | Out-Null
	Move-Item $aHome $aDest
	Set-Content -Encoding utf8 (Join-Path $aDest 'SOURCE.txt') ("$aUrl`t" + (Get-Date -Format 'yyyy-MM-dd'))
	$aV = (Get-Content (Join-Path $aDest 'release') | Where-Object { $_ -like 'JAVA_VERSION=*' })
	Write-Host "[Win-x64] ${aLabel}: installed $aDest, $aV"
}

# Major version of a java.exe / javac.exe (8 for 1.8), 0 when it cannot run
function Get-JavaMajor($aExe) {
	try { $aOut = (& $aExe -version 2>&1 | ForEach-Object { "$_" }) -join "`n" } catch { return 0 }
	if ($aOut -match '(?:javac |version ")(\d+)(?:\.(\d+))?') {
		if ($matches[1] -eq '1' -and $matches[2]) { return [int]$matches[2] }
		return [int]$matches[1]
	}
	return 0
}

# bin\ folder of a JDK $aMin+ (same order as run_3De.bat), or $null
function Find-Jdk($aMin) {
	$aDirs = @(Join-Path $JVM_DEST 'JDK\bin')
	if ($env:JAVA_HOME) { $aDirs += (Join-Path $env:JAVA_HOME 'bin') }
	$aOnPath = Get-Command javac.exe -ErrorAction SilentlyContinue
	if ($aOnPath) { $aDirs += (Split-Path $aOnPath.Source) }
	foreach ($aR in "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium", "$env:ProgramFiles\Zulu",
		"$env:ProgramFiles\Microsoft", "$env:ProgramFiles\BellSoft", "$env:ProgramFiles\Amazon Corretto", "$env:USERPROFILE\.jdks") {
		if (Test-Path $aR) { $aDirs += (Get-ChildItem -Directory $aR | Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName 'bin' }) }
	}
	foreach ($aD in $aDirs) {
		$aJavac = Join-Path $aD 'javac.exe'
		if ((Test-Path $aJavac) -and (Get-JavaMajor $aJavac) -ge $aMin) { return $aD }
	}
	return $null
}

########## 3D objects ##########

# Downloaded by the application itself (same code as the downloads at the first use), compiled
# into a temporary folder, with their thumbnails
function Install-Objects {
	$aJbin = Find-Jdk $JAVA_VERSION
	if (-not $aJbin) { [Console]::Error.WriteLine("Objects 3D: no JDK $JAVA_VERSION+ to compile the downloader (Install-Dev.bat --jdk-only)"); return }
	$aCls = Join-Path $TMP 'objects3d-classes'
	New-Item -ItemType Directory -Force $aCls | Out-Null
	$aSwt = Join-Path $ROOT 'distrib\Win-x64\swt.jar'
	$aCp = (Join-Path $ROOT 'distrib\*') + ';' + $aSwt
	# javac argument file: one quoted path per line, with '/' ('\' is an escape character there)
	$aSources = Join-Path $TMP 'sources.txt'
	Get-ChildItem -Recurse -File -Filter '*.java' (Join-Path $ROOT 'src') |
		ForEach-Object { '"' + ($_.FullName -replace '\\', '/') + '"' } |
		Set-Content -Encoding ascii $aSources
	Write-Host 'Objects 3D: compiling the downloader...'
	& (Join-Path $aJbin 'javac.exe') --release $JAVA_VERSION -nowarn -encoding UTF-8 -d $aCls -cp $aCp "@$aSources" 2>&1 |
		ForEach-Object { "$_" } | Where-Object { $_ -notlike 'Note:*' } | ForEach-Object { Write-Host $_ }
	if ($LASTEXITCODE -ne 0) { [Console]::Error.WriteLine('Objects 3D: compilation failed'); return }
	$aDest = Join-Path $ROOT 'distrib\objects3d'
	$aArgs = @('-Djava.awt.headless=true', '-Xmx2G', '-cp', ($aCls + ';' + (Join-Path $ROOT 'src') + ';' + $aCp),
		'com.cubaix.TDenlive.model3d.ObjectCatalog', $aDest)
	if ($FORCE) { $aArgs += '-f' }
	Push-Location (Join-Path $ROOT 'distrib')
	try { & (Join-Path $aJbin 'java.exe') @aArgs } finally { Pop-Location }
	if ($LASTEXITCODE -ne 0) { [Console]::Error.WriteLine('Objects 3D: some objects failed (see above); run Install-Dev.bat --objects-only again') }
	if (Test-Path $aDest) {
		$aMB = [math]::Round(((Get-ChildItem -Recurse -File $aDest | Measure-Object Length -Sum).Sum) / 1MB)
		Write-Host "Objects 3D: $aMB MB in distrib\objects3d"
	}
}

try {
	if ($DO_JDK) { Install-Jvm 'jdk' }
	if ($DO_FFMPEG) { Install-Ffmpeg }
	if ($DO_JVM) { Install-Jvm 'jre' }
	if ($DO_OBJECTS) { Install-Objects }
} catch {
	[Console]::Error.WriteLine("Error: $($_.Exception.Message)")
	exit 1
} finally {
	Remove-Item -Recurse -Force $TMP -ErrorAction SilentlyContinue
}
exit 0
