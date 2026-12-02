#!/bin/sh
# ------------------------------------------------------------------
#  Optional: builds a stand-alone copy of the app that runs WITHOUT
#  Java installed. Java's jpackage tool bundles a private Java runtime
#  with the program. On macOS the result is
#  "build/package/CS233 Delivery System.app"; on Linux it is a folder
#  with a launcher in its bin directory.
#  Saved data goes in ~/.cs233-delivery
# ------------------------------------------------------------------
set -eu
cd "$(dirname "$0")"
./build.sh
rm -rf build/package
jpackage --type app-image --name "CS233 Delivery System" --input build/app \
    --main-jar CS233DeliverySystem.jar --main-class Main --dest build/package
echo 'Built the stand-alone app in build/package'
