#!/bin/sh
# renders the stage-1 pictures into app/build/shots
cd "$(dirname "$0")" && ./gradlew :app:testDebugUnitTest ${1:+--tests "*Shots.$1"} -q 2>&1 | grep -vE "Picked up|^\s+at (org|java|jdk)" | tail -40; ls -la app/build/shots
