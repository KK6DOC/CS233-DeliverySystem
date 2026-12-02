@echo off
setlocal
cd /d "%~dp0"
if not exist build\test-classes mkdir build\test-classes
javac --release 17 -Xlint:all -d build\test-classes src\*.java tests\*.java
if errorlevel 1 exit /b 1
java -ea -cp build\test-classes ProjectTest
if errorlevel 1 exit /b 1
java -ea -cp build\test-classes TerminalFlowTest
if errorlevel 1 exit /b 1
set DESKTOP=
if "%~1"=="--desktop" set DESKTOP=1
if "%~1"=="--real" set DESKTOP=1
if defined DESKTOP (
    java -ea -cp build\test-classes DesktopFlowTest
    if errorlevel 1 exit /b 1
    java -cp build\test-classes UiPreview
    if errorlevel 1 exit /b 1
)
rem --real opens the window and moves the mouse, so hands off the computer while it runs.
if "%~1"=="--real" (
    java -ea -cp build\test-classes RealClickTest
    if errorlevel 1 exit /b 1
)
exit /b %errorlevel%
