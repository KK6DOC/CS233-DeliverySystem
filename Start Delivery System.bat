@echo off
setlocal
rem ------------------------------------------------------------------
rem  CS233 Delivery System - one-click launcher for Windows.
rem  Double-click this file to open the desktop app.
rem  From a terminal, add --cli for the text version:
rem      "Start Delivery System.bat" --cli
rem
rem  1. If a JDK is installed, the source is compiled and run, so the
rem     app always matches the code in src\.
rem  2. If only a Java runtime is installed, the prebuilt
rem     CS233DeliverySystem.jar beside this file is used instead.
rem  3. If Java is missing, this window says what to install.
rem ------------------------------------------------------------------
cd /d "%~dp0"
title CS233 Delivery System

set "MODE=desktop"
for %%A in (%*) do if /i "%%~A"=="--cli" set "MODE=cli"

if defined CS233_USE_JAR goto findjava
where javac >nul 2>nul
if not errorlevel 1 goto compile

:findjava
where java >nul 2>nul
if errorlevel 1 goto nojava
if exist "CS233DeliverySystem.jar" goto runjar
goto nojava

:compile
echo Starting the CS233 Delivery System...
if not exist build\classes mkdir build\classes
javac --release 17 -d build\classes src\*.java
if errorlevel 1 goto compilefail
if "%MODE%"=="cli" (
    java -cp build\classes Main %*
    exit /b %errorlevel%
)
start "" javaw -cp build\classes Main %*
exit /b 0

:runjar
echo Starting the CS233 Delivery System from CS233DeliverySystem.jar...
if "%MODE%"=="cli" (
    java -jar CS233DeliverySystem.jar %*
    exit /b %errorlevel%
)
start "" javaw -jar CS233DeliverySystem.jar %*
exit /b 0

:nojava
echo.
echo  Java was not found on this computer.
echo.
echo  Install a free Java Development Kit, version 17 or newer, for example:
echo    https://adoptium.net/temurin/releases/
echo    https://learn.microsoft.com/java/openjdk/download
echo.
echo  During setup, keep the option that adds Java to PATH.
echo  Then double-click "Start Delivery System.bat" again.
echo.
pause
exit /b 1

:compilefail
echo.
echo  The app could not be compiled. It needs JDK 17 or newer.
echo  Check your version by typing:  javac -version
echo.
pause
exit /b 1
