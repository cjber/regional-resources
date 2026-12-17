#!/usr/bin/env bash
# Rebuild docs/screenshots from a fresh generated world with the mod loaded.
# Needs Java 21 and Xvfb. Removes the local run world regional-demo first.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf run/saves/regional-demo
REGIONAL_SCREENSHOT=1 xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runClient
mkdir -p docs/screenshots
for shot in iron-cluster find-pumpkin sweet-berry-patch region-info region-border compass-reading nether-quartz; do
  mv "run/screenshots/${shot}.png" "docs/screenshots/${shot}.png"
done
