@echo off
setlocal
rem ------------------------------------------------------------------
rem  Optional: builds a stand-alone copy of the app that runs on a
rem  Windows computer WITHOUT Java installed. Java's jpackage tool
rem  bundles a private Java runtime with the program (about 150 MB).
rem
rem  Result: build\package\CS233 Delivery System\CS233 Delivery System.exe
rem  Copy that whole folder anywhere and double-click the .exe.
rem  Saved data goes in %USERPROFILE%\.cs233-delivery
rem ------------------------------------------------------------------
cd /d "%~dp0"
call "%~dp0build.bat"
if errorlevel 1 exit /b 1
if exist "build\package" rmdir /s /q "build\package"
jpackage --type app-image --name "CS233 Delivery System" --input build\app ^
    --main-jar CS233DeliverySystem.jar --main-class Main --dest build\package
if errorlevel 1 exit /b 1
echo Built "build\package\CS233 Delivery System\CS233 Delivery System.exe"
