#!/usr/bin/env bash
# Prints the CHANGELOG.md section of a version (default: the one in gradle.properties).
# Fails when the version is not x.y or x.y.z or has no notes, so no version ships without them.
set -euo pipefail
cd "$(dirname "$0")/.."

version=${1:-$(sed -n 's/^meel\.version=//p' gradle.properties)}
# versionCode is major*10000 + minor*100 + patch, so minor and patch stop at 99.
if ! [[ $version =~ ^[0-9]+\.[0-9]{1,2}(\.[0-9]{1,2})?$ ]]; then
  echo "Version '$version' is not x.y or x.y.z with y and z below 100" >&2
  exit 1
fi

notes=$(awk -v head="## [$version]" '
  index($0, head) == 1 { found = 1; next }
  found && /^## \[/ { exit }
  found' CHANGELOG.md)
if [[ -z ${notes//[[:space:]]/} ]]; then
  echo "CHANGELOG.md has no notes for $version" >&2
  exit 1
fi
printf '%s\n' "$notes"
