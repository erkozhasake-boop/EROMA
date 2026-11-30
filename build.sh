#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build
javac --release 21 -encoding UTF-8 -d build src/main/java/kz/darihana/DarihanaApplication.java
jar --create --file Darihana.jar --main-class kz.darihana.DarihanaApplication -C build . -C src/main/resources .
