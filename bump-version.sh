#!/bin/bash

# Bumps the application version in app/build.gradle, the single source of truth
# for versioning. A release is tagged v<versionName> when it reaches main.

set -euo pipefail

GRADLE_FILE="$(dirname "$0")/app/build.gradle"

usage() {
    echo "Usage: $0 <major|minor|patch>"
    echo "       $0 --print"
    echo ""
    echo "  major, minor, patch  Increment that part of versionName (MAJOR.MINOR.PATCH)"
    echo "                       and add 1 to versionCode."
    echo "  --print              Print the current versionName and exit."
    exit 1
}

[ "$#" -eq 1 ] || usage

current_name=$(sed -n "s/^[[:space:]]*versionName '\([^']*\)'.*/\1/p" "$GRADLE_FILE")
current_code=$(sed -n "s/^[[:space:]]*versionCode \([0-9][0-9]*\).*/\1/p" "$GRADLE_FILE")

if [ -z "$current_name" ] || [ -z "$current_code" ]; then
    echo "Error: could not read versionName and versionCode from $GRADLE_FILE"
    exit 1
fi

if [ "$1" = "--print" ]; then
    echo "$current_name"
    exit 0
fi

# Versions written as MAJOR.MINOR are read as MAJOR.MINOR.0
IFS=. read -r major minor patch <<< "$current_name"
minor=${minor:-0}
patch=${patch:-0}

case $1 in
    major)
        major=$((major + 1))
        minor=0
        patch=0
        ;;
    minor)
        minor=$((minor + 1))
        patch=0
        ;;
    patch)
        patch=$((patch + 1))
        ;;
    *)
        usage
        ;;
esac

new_name="$major.$minor.$patch"
new_code=$((current_code + 1))

# The rest of each line is kept as is, so the file's line endings do not change
sed -i.bak \
    -e "s/^\([[:space:]]*versionName '\)[^']*'/\1$new_name'/" \
    -e "s/^\([[:space:]]*versionCode \)[0-9][0-9]*/\1$new_code/" \
    "$GRADLE_FILE"
rm "$GRADLE_FILE.bak"

echo "versionName: $current_name -> $new_name"
echo "versionCode: $current_code -> $new_code"
