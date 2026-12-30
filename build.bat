@echo off
setlocal
cd /d "%~dp0"
set "JAVAC=javac"
set "JAR=jar"
if defined JAVA_HOME set "JAVAC=%JAVA_HOME%\bin\javac.exe"
if defined JAVA_HOME set "JAR=%JAVA_HOME%\bin\jar.exe"
if not exist build\classes mkdir build\classes
if not exist dist mkdir dist
"%JAVAC%" --release 21 -encoding UTF-8 -cp "lib/*" -d build/classes src/main/java/antalya/*.java
if errorlevel 1 goto fail
"%JAR%" --create --file dist/ANTALYA.jar --manifest manifest.mf -C build/classes .
if errorlevel 1 goto fail
echo Built dist\ANTALYA.jar
exit /b 0
:fail
echo Build failed. Install JDK 21 and check JAVA_HOME.
pause
exit /b 1
