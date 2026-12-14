@echo off
REM Builds mmr.jar using only the JDK (Java 17 or newer). No Maven or internet needed.
cd /d "%~dp0"
if exist build rmdir /s /q build
mkdir build\classes
dir /s /b src\main\java\*.java > build\sources.txt
javac --release 17 -encoding UTF-8 -d build\classes @build\sources.txt || exit /b 1
xcopy /e /i /q /y src\main\resources build\classes >nul
jar --create --file mmr.jar --main-class mmr.Main -C build\classes . || exit /b 1
echo Built mmr.jar
