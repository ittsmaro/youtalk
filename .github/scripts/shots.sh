#!/usr/bin/env bash
set -x
ADB="adb"
PKG=com.youtalk.app
ACT=$PKG/.MainActivity
VERIFY=.github/scripts/pngbg.py
mkdir -p shots

adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 3; done
for i in $(seq 1 40); do
  if adb shell service check activity 2>/dev/null | grep -q "found"; then break; fi
  sleep 3
done
until adb shell pm path android >/dev/null 2>&1; do sleep 3; done
sleep 15

for i in $(seq 1 5); do
  if adb install -r -g app/build/outputs/apk/debug/app-debug.apk | tee /tmp/install.log | grep -q "Success"; then break; fi
  sleep 5
done
grep -q "Success" /tmp/install.log || { echo "install failed"; cat /tmp/install.log; exit 1; }
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell wm size 1080x2340
adb shell wm density 440

# shot <name> <dark|paper> <extras...>
# Every shot states its theme explicitly and the captured pixels must match it,
# otherwise the job fails before the file can be used.
shot() {
  local name="$1"; local want="$2"; shift 2
  local extra=("$@")
  case "$want" in
    dark)  extra+=(--es yt_theme DARK) ;;
    paper) extra+=(--es yt_theme WARM_PAPER) ;;
    *) echo "bad theme $want"; exit 1 ;;
  esac
  adb shell am force-stop $PKG
  sleep 1
  adb shell am start -W -n $ACT "${extra[@]}" >/dev/null
  sleep 7
  adb exec-out screencap -p > "shots/$name.png"
  if ! python3 "$VERIFY" "shots/$name.png" "$want"; then
    echo "THEME MISMATCH: $name expected $want"
    exit 1
  fi
}

shot 01_api_setup        dark  --es yt_screen api --es yt_accent YELLOW
shot 01b_api_setup_locked_dark dark --es yt_screen api --es yt_accent YELLOW --es yt_theme WARM_PAPER
shot 02_placement_dark   dark  --es yt_screen placement --es yt_accent YELLOW
shot 02b_placement_paper paper --es yt_screen placement --es yt_accent YELLOW

for accent in YELLOW TEAL COBALT CORAL; do
  shot "03_home_dark_${accent}"  dark  --es yt_screen home --es yt_accent $accent
  shot "04_home_paper_${accent}" paper --es yt_screen home --es yt_accent $accent
done

shot 05_settings_dark  dark  --es yt_screen settings --es yt_accent YELLOW
shot 06_settings_paper paper --es yt_screen settings --es yt_accent YELLOW

# settings scrolled to the bottom
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n $ACT --es yt_screen settings --es yt_theme DARK --es yt_accent YELLOW >/dev/null
sleep 7
adb shell input swipe 540 1800 540 600 300; sleep 1
adb shell input swipe 540 1800 540 600 300; sleep 2
adb exec-out screencap -p > "shots/06b_settings_dark_bottom.png"
python3 "$VERIFY" "shots/06b_settings_dark_bottom.png" dark || exit 1

shot 06c_debrief_loading     dark  --es yt_screen debrief --es yt_debrief loading --es yt_accent YELLOW
shot 06d_debrief_loaded      dark  --es yt_screen debrief --es yt_debrief loaded  --es yt_accent YELLOW
shot 06e_debrief_error       dark  --es yt_screen debrief --es yt_debrief error   --es yt_accent YELLOW
shot 06f_debrief_short       dark  --es yt_screen debrief --es yt_debrief short   --es yt_accent YELLOW
shot 06g_debrief_loaded_paper paper --es yt_screen debrief --es yt_debrief loaded --es yt_accent YELLOW

shot 07_live_listening      dark  --es yt_screen live --es yt_caption "Listening…" --es yt_accent YELLOW
shot 08_live_speaking       dark  --es yt_screen live --es yt_caption "Speaking" --es yt_accent TEAL
shot 08b_live_listening_paper paper --es yt_screen live --es yt_caption "Listening…" --es yt_accent YELLOW
shot 09_live_thinking_paper paper --es yt_screen live --es yt_caption "Thinking…" --es yt_accent COBALT
shot 10_live_muted          dark  --es yt_screen live --es yt_caption "Muted · Data paused" --es yt_accent CORAL
shot 11_live_starting       dark  --es yt_screen live --es yt_caption "Starting conversation…" --es yt_accent YELLOW
shot 12_live_drill          dark  --es yt_screen live --es yt_caption "Listening…" --es yt_accent TEAL

ls -la shots
