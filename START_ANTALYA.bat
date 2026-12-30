@echo off
setlocal
cd /d "%~dp0"
set "JAVA=java"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
"%JAVA%" "-Dantalya.home=%CD%" -jar dist\ANTALYA.jar
if errorlevel 1 (
 echo Could not start. Use Java 21 and keep lib, data and dist together.
 pause
)
