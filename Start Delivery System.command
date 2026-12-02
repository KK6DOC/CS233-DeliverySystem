#!/bin/sh
# ------------------------------------------------------------------
#  CS233 Delivery System - one-click launcher for macOS and Linux.
#  Double-click this file in Finder to open the desktop app.
#  From a terminal, add --cli for the text version.
#
#  1. If a JDK is installed, the source is compiled and run.
#  2. If only a Java runtime is installed, the prebuilt
#     CS233DeliverySystem.jar beside this file is used instead.
#  3. If Java is missing, this window says what to install.
# ------------------------------------------------------------------
cd "$(dirname "$0")" || exit 1

pause_and_exit() {
    printf '\nPress Return to close this window.'
    read -r _
    exit 1
}

# macOS has a javac placeholder even without a JDK, so ask it for its version.
if [ -z "${CS233_USE_JAR:-}" ] && javac -version >/dev/null 2>&1; then
    echo "Starting the CS233 Delivery System..."
    mkdir -p build/classes
    if javac --release 17 -d build/classes src/*.java; then
        exec java -cp build/classes Main "$@"
    fi
    echo
    echo "The app could not be compiled. It needs JDK 17 or newer."
    echo "Check your version by typing:  javac -version"
    pause_and_exit
fi

if java -version >/dev/null 2>&1 && [ -f CS233DeliverySystem.jar ]; then
    echo "Starting the CS233 Delivery System from CS233DeliverySystem.jar..."
    exec java -jar CS233DeliverySystem.jar "$@"
fi

echo
echo "Java was not found on this computer."
echo
echo "Install a free Java Development Kit, version 17 or newer, for example:"
echo "  https://adoptium.net/temurin/releases/"
echo
echo "Then double-click \"Start Delivery System.command\" again."
pause_and_exit
