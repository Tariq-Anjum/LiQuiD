#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
[ -f local.env ] && . ./local.env
: "${JAVA_HOME:?set JAVA_HOME to a JDK 17 or newer}"
JAR="${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}/platforms/android-36/android.jar" # Walk names one Android class.
rm -rf build/*-test-*
mkdir -p build/test
"$JAVA_HOME/bin/javac" --release 11 -classpath "$JAR" -d build/test src/local/foyer/Switch.java src/local/foyer/Layout.java src/local/foyer/LayoutStore.java src/local/foyer/CrashWindow.java src/local/foyer/Walk.java src/local/foyer/AerialList.java src/local/foyer/IconMap.java src/local/foyer/WeatherText.java src/local/foyer/Logo.java src/local/foyer/Update.java src/local/foyer/UpdateDone.java src/local/foyer/Foyer.java test/local/foyer/*.java
"$JAVA_HOME/bin/java" -cp build/test local.foyer.SwitchTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.LayoutTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.CrashWindowTest
"$JAVA_HOME/bin/java" -cp "build/test:$JAR" local.foyer.WalkTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.AerialListTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.IconMapTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.WeatherTextTest
"$JAVA_HOME/bin/java" -cp build/test local.foyer.LogoTest
"$JAVA_HOME/bin/java" -cp "build/test:$JAR" local.foyer.UpdateTest
bash test/install-test.sh
