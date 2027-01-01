#!/usr/bin/env bash
# Runs inside the Android TV emulator job: installs the debug APK, opens each screen with the
# made-up demo playlist (no real account), and saves a screenshot of it.
set -x
mkdir -p shots
PKG=com.badboda.iptv.debug
adb install -r app/build/outputs/apk/sideload/app-sideload.apk
adb logcat -c || true
adb shell cmd uimode night yes || true
adb shell settings put system screen_off_timeout 1800000 || true

shot() { # $1 tab, $2 screen, $3 file name, $4 wait seconds
  adb shell am force-stop "$PKG"
  adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab "$1" --es screen "$2"
  sleep "$4"
  adb exec-out screencap -p > "shots/$3.png"
}

# First launch installs the demo playlist; give it time, then reopen so every section is filled.
shot HOME none warmup 25
shot HOME none tv-1-home 15
# Move the focus onto the first card to show the focus glow.
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 2
adb exec-out screencap -p > shots/tv-2-home-focus.png
# The other home looks.
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none --es homeStyle cinematic; sleep 15
adb exec-out screencap -p > shots/tv-24-home-cinematic.png
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 1.5
adb exec-out screencap -p > shots/tv-25-home-cinematic-focus.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none --es homeStyle glass; sleep 15
adb exec-out screencap -p > shots/tv-26-home-glass.png
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 1.5
adb exec-out screencap -p > shots/tv-27-home-glass-focus.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab MOVIES --es screen none; sleep 12
adb exec-out screencap -p > shots/tv-28-movies-glass.png
# Upright tablet size (800 dp wide): Glass in one column, then Cinematic.
adb shell wm size 1200x1920; adb shell wm density 240; sleep 3
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none; sleep 14
adb exec-out screencap -p > shots/tv-29-tablet-glass.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none --es homeStyle cinematic; sleep 14
adb exec-out screencap -p > shots/tv-30-tablet-cinematic.png
adb shell wm size reset; adb shell wm density reset; sleep 3
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none --es homeStyle classic; sleep 8
shot LIVE none tv-3-live 12
shot MOVIES none tv-4-movies 12
shot SERIES none tv-5-series 12
shot FAVORITES none tv-6-favorites 12
shot HOME movie tv-7-movie-page 14
shot HOME series tv-9-series-page 14
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 2
adb exec-out screencap -p > shots/tv-10-series-episodes.png
shot HOME downloads tv-8-downloads 10
# Settings: the card holding the focus should light up.
shot HOME sources tv-19-settings 10
for i in 1 2 3 4; do adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.7; done; sleep 1
adb exec-out screencap -p > shots/tv-20-settings-focus.png
for i in 1 2 3; do adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.7; done; sleep 1
adb exec-out screencap -p > shots/tv-21-settings-focus2.png
for i in 1 2 3 4 5 6 7 8; do adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.6; done; sleep 1
adb exec-out screencap -p > shots/tv-23-settings-playback.png
# Player controls: open a movie, press Play, show the controls and move the focus.
shot HOME movie tv-11-player-prep 12
adb shell input keyevent KEYCODE_DPAD_CENTER; sleep 6
adb shell input keyevent KEYCODE_DPAD_CENTER; sleep 2
adb exec-out screencap -p > shots/tv-11-player.png
adb shell input keyevent KEYCODE_DPAD_LEFT; sleep 0.6
adb exec-out screencap -p > shots/tv-12-player-left.png
adb shell input keyevent KEYCODE_DPAD_LEFT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_LEFT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_LEFT; sleep 0.6
adb exec-out screencap -p > shots/tv-13-player-edge.png
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6
adb exec-out screencap -p > shots/tv-14-player-right.png
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.6
adb exec-out screencap -p > shots/tv-15-player-seekbar.png
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.6
adb exec-out screencap -p > shots/tv-16-player-seeked.png
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.6
adb exec-out screencap -p > shots/tv-17-player-bottom.png
adb shell input keyevent KEYCODE_DPAD_UP; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_UP; sleep 0.6
adb exec-out screencap -p > shots/tv-18-player-up.png
# Options panel (Back hides the controls, Up opens it).
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_DPAD_UP; sleep 2
adb exec-out screencap -p > shots/tv-22-player-options.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml shots/player-ui.xml >/dev/null 2>&1 || true
tr '>' '\n' < shots/player-ui.xml 2>/dev/null | grep -E 'focused="true"|exo_' | sed -E 's/.*resource-id="([^"]*)".*class="([^"]*)".*focused="([^"]*)".*/\1 \2 focused=\3/' | head -30 || true
rm -f shots/tv-11-player-prep.png
rm -f shots/warmup.png
# Programme guide grid (Live, all channels), then move around in it.
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab LIVE --es screen guide; sleep 14
adb exec-out screencap -p > shots/tv-33-guide.png
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.6; adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 1
adb exec-out screencap -p > shots/tv-34-guide-move.png
adb shell input keyevent KEYCODE_BACK; sleep 1
# Settings focus ring on a chip.
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen sources; sleep 12
for i in 1 2 3 4 5; do adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.6; done
adb exec-out screencap -p > shots/tv-35-settings-chip.png
# Phone held sideways (about 915 x 411 dp): the home as phone users see it.
adb shell wm size 2400x1080; adb shell wm density 420; sleep 3
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --ez phone true --es tab HOME --es screen none --es homeStyle classic; sleep 14
adb exec-out screencap -p > shots/tv-36-phone-land-home.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --ez phone true --es tab MOVIES --es screen none; sleep 12
adb exec-out screencap -p > shots/tv-37-phone-land-movies.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --ez phone true --es tab HOME --es screen none --es homeStyle glass --es lang ar; sleep 14
adb exec-out screencap -p > shots/tv-38-phone-land-ar.png
adb shell wm size reset; adb shell wm density reset; sleep 3
# Languages: Arabic home, French settings, then back to the device language.
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen none --es lang ar; sleep 14
adb exec-out screencap -p > shots/tv-31-home-ar.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen sources --es lang fr; sleep 14
adb exec-out screencap -p > shots/tv-32-settings-fr.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es tab HOME --es screen sources --es lang system; sleep 8
# Dusk on the TV: remote focus on play, then on the heart.
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es theme dusk --es tab HOME --es screen movie; sleep 10
adb exec-out screencap -p > shots/tv-46-dusk-tv-play.png
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 1
adb exec-out screencap -p > shots/tv-47-dusk-tv-heart.png
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1
adb exec-out screencap -p > shots/tv-48-dusk-tv-download.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es theme dusk --es tab HOME --es screen sources; sleep 8
for i in 1 2 3 4; do adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 0.7; done
adb exec-out screencap -p > shots/tv-49-dusk-tv-settings.png
# Dusk theme on an upright phone: home, home scrolled, movie and series pages.
adb shell wm size 1080x2400; adb shell wm density 420; sleep 3
D="--ez demo true --ez phone true --es theme dusk"
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab HOME --es screen none; sleep 14
adb exec-out screencap -p > shots/tv-39-dusk-home.png
adb shell input swipe 500 1800 500 500 400; sleep 3
adb exec-out screencap -p > shots/tv-40-dusk-home-rows.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab HOME --es screen movie; sleep 12
adb exec-out screencap -p > shots/tv-41-dusk-movie.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab HOME --es screen series; sleep 12
adb exec-out screencap -p > shots/tv-42-dusk-series.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab MOVIES --es screen none; sleep 10
adb exec-out screencap -p > shots/tv-44-dusk-movies.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab HOME --es screen sources; sleep 8
adb exec-out screencap -p > shots/tv-45-dusk-settings.png
adb shell wm size 2400x1080; sleep 3
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" $D --es tab HOME --es screen none; sleep 14
adb exec-out screencap -p > shots/tv-43-dusk-land.png
adb shell am force-stop "$PKG"; adb shell am start -n "$PKG/com.badboda.iptv.MainActivity" --ez demo true --es theme system --es tab HOME --es screen none; sleep 6
adb shell wm size reset; adb shell wm density reset; sleep 3
# Smoothness and crashes, for checking the optimized build.
adb shell dumpsys gfxinfo "$PKG" > shots/gfxinfo.txt || true
adb logcat -d -b crash > shots/crashes.txt || true
grep -E "Total frames|Janky frames|percentile" shots/gfxinfo.txt || true
echo "Crashes:"; cat shots/crashes.txt
ls -la shots
