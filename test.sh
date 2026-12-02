#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build/test-classes
javac --release 17 -Xlint:all -d build/test-classes src/*.java tests/*.java
java -ea -cp build/test-classes ProjectTest
java -ea -cp build/test-classes TerminalFlowTest
if [ "${1:-}" = "--desktop" ] || [ "${1:-}" = "--real" ]; then
    java -Dapple.awt.UIElement=true -ea -cp build/test-classes DesktopFlowTest
    java -Dapple.awt.UIElement=true -cp build/test-classes UiPreview
fi
# --real opens the window and moves the mouse, so hands off the computer while it runs.
if [ "${1:-}" = "--real" ]; then
    java -ea -cp build/test-classes RealClickTest
fi
