#!/bin/sh
set -eu
cd "$(dirname "$0")"
esbuild view.ts --bundle --format=esm --outfile=../src/main/resources/static/courses.js
