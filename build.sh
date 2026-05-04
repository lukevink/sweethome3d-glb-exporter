#!/bin/sh
set -eu

ROOT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
SH3D_APP_LIB=${SH3D_APP_LIB:-"/Applications/Sweet Home 3D.app/Contents/app"}
BUILD_DIR="$ROOT_DIR/build"
CLASSES_DIR="$BUILD_DIR/classes"
DIST_DIR="$ROOT_DIR/dist"

if [ ! -f "$SH3D_APP_LIB/SweetHome3D.jar" ]; then
  echo "SweetHome3D.jar not found in $SH3D_APP_LIB" >&2
  echo "Set SH3D_APP_LIB to the folder containing SweetHome3D.jar." >&2
  exit 1
fi

if ! command -v javac >/dev/null 2>&1 || ! javac -version >/dev/null 2>&1; then
  echo "javac was not found. Install a JDK 8+ to build the plugin." >&2
  exit 1
fi

mkdir -p "$CLASSES_DIR" "$DIST_DIR"
find "$CLASSES_DIR" -type f -delete

CP="$SH3D_APP_LIB/SweetHome3D.jar:$SH3D_APP_LIB/j3dcore.jar:$SH3D_APP_LIB/j3dutils.jar:$SH3D_APP_LIB/vecmath.jar"

find "$ROOT_DIR/src/main/java" -name "*.java" > "$BUILD_DIR/sources.list"
if javac --help 2>&1 | grep -q -- "--release"; then
  javac --release 8 -encoding UTF-8 -classpath "$CP" -d "$CLASSES_DIR" @"$BUILD_DIR/sources.list"
else
  javac -source 1.8 -target 1.8 -encoding UTF-8 -classpath "$CP" -d "$CLASSES_DIR" @"$BUILD_DIR/sources.list"
fi

cp "$ROOT_DIR/src/main/resources/ApplicationPlugin.properties" "$CLASSES_DIR/ApplicationPlugin.properties"

rm -f "$DIST_DIR/SweetHome3D-GLB-Exporter.sh3p"
(cd "$CLASSES_DIR" && zip -qr "$DIST_DIR/SweetHome3D-GLB-Exporter.sh3p" .)

echo "$DIST_DIR/SweetHome3D-GLB-Exporter.sh3p"
