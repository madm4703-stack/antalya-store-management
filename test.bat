@echo off
setlocal
cd /d "%~dp0"
call build.bat
if errorlevel 1 exit /b 1
set "JAVAC=javac"
set "JAVA=java"
if defined JAVA_HOME set "JAVAC=%JAVA_HOME%\bin\javac.exe"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
if not exist build\test-classes mkdir build\test-classes
"%JAVAC%" --release 21 -encoding UTF-8 -cp "lib/*;build/classes" -d build/test-classes src/test/java/antalya/*.java
if errorlevel 1 exit /b 1
"%JAVA%" -cp "lib/*;build/classes;build/test-classes" antalya.ServiceTest
pause
