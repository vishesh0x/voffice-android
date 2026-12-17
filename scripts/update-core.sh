#!/usr/bin/env bash
# Bump the voffice-core submodule to its latest main and sync voffice.coreVersion in gradle.properties,
# so the pin and the declared version never drift apart. Review and commit the result.
set -euo pipefail
cd "$(dirname "$0")/.."
git submodule update --init voffice-core
git -C voffice-core fetch origin main
git -C voffice-core checkout origin/main
version="$(tr -d '[:space:]' < voffice-core/VERSION)"
sed -i.bak "s/^voffice.coreVersion=.*/voffice.coreVersion=$version/" gradle.properties && rm -f gradle.properties.bak
git add voffice-core gradle.properties
echo "voffice-core updated to $version; review with 'git diff --cached' and commit."
