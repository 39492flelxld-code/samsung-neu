#!/usr/bin/env bash
# Einmalig ausführen, falls gradlew/gradle-wrapper.jar fehlen (lokal muss Gradle installiert sein):
#   gradle wrapper --gradle-version 8.7
# In GitHub Actions wird das automatisch vom Workflow erledigt (siehe unten).
set -e
cd "$(dirname "$0")"
if ! command -v gradle >/dev/null 2>&1; then echo "Gradle nicht gefunden – bitte installieren oder IDE nutzen"; exit 1; fi
gradle wrapper --gradle-version 8.7
chmod +x gradlew
