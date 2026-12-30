#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Writes the app's icons from Phosphor Icons (MIT, https://github.com/phosphor-icons/core).

Usage: phosphor.py <folder of phosphor-icons/core>
One line per icon: our name, theirs, weight. "duotone" keeps their second, paler tone.
"""
import os, re, sys

ICONS = """
accessibility person-arms-spread regular
account_circle user-circle regular
add plus bold
offline phone-slash fill
no_internet wifi-slash fill
phone_device device-mobile regular
work briefcase regular
ai sparkle fill
arrow_back arrow-left bold
assistant robot fill
keyboard keyboard fill
languages translate fill
autostart rocket-launch regular
backspace backspace regular
battery battery-charging regular
bedtime moon regular
block prohibit regular
bluetooth bluetooth regular
bolt lightning fill
bubble app-window regular
bug_report bug-beetle regular
busy minus-circle fill
cake cake regular
call phone fill
call_end phone-disconnect fill
call_made arrow-up-right bold
call_merge arrows-merge regular
call_missed phone-x bold
call_received arrow-down-left bold
call_split arrows-split regular
camera camera regular
car car-profile regular
cell_tower cell-tower regular
check check bold
checklist list-checks regular
chevron_right caret-right bold
close x bold
cloud cloud-arrow-down fill
code code regular
contact_page address-book regular
contacts users regular
content_copy copy regular
delete trash regular
dialpad dots-nine bold
download download-simple bold
earpiece device-mobile-speaker regular
edit pencil-simple regular
euro currency-eur regular
event calendar-dots regular
expand_less caret-up bold
expand_more caret-down bold
favorite heart fill
flash_on flashlight regular
folder folder regular
globe globe regular
grid_view squares-four fill
group users-three regular
headphones headphones fill
desk headset fill
hearing ear fill
history clock-counter-clockwise regular
home house regular
image image regular
info info regular
key key regular
keypad_hide caret-double-down bold
layers stack regular
link link bold
location_on map-pin regular
lock lock-simple regular
mail envelope-simple regular
message chat-circle-text fill
mic microphone fill
mic_off microphone-slash fill
more_vert dots-three-vertical bold
music music-notes fill
note note-pencil fill
notes article regular
notifications bell-simple-ringing regular
palette palette fill
pause pause fill
person user regular
person_add user-plus fill
person_fill user fill
pip picture-in-picture regular
play_arrow play fill
record record fill
replay arrow-counter-clockwise bold
report flag fill
restart arrow-clockwise bold
schedule clock fill
screen_rotation device-rotate regular
search magnifying-glass bold
send paper-plane-right fill
settings gear-six fill
share share-network regular
shield shield-check fill
signal cell-signal-full regular
sim_card sim-card fill
sort sort-ascending regular
speed_dial number-square-one regular
star star regular
star_fill star fill
swap_calls arrows-down-up bold
swipe hand-swipe-right regular
sync arrows-clockwise bold
touch_app hand-tap regular
tune sliders-horizontal regular
upload upload-simple bold
verified seal-check fill
vibration vibrate regular
videocam video-camera regular
visibility eye regular
visibility_off eye-slash regular
voice user-sound regular
voicemail voicemail bold
volume_up speaker-high fill
volume_off speaker-slash fill
font text-aa regular
corners corners-out regular
picture image regular
warning warning fill
waves waveform bold
wifi_call wifi-high bold
tab_calls phone-call duotone
tab_calls_on phone-call fill
tab_contacts users duotone
tab_contacts_on users fill
tab_favourites star duotone
tab_favourites_on star fill
tab_settings gear-six duotone
tab_settings_on gear-six fill
widgets squares-four duotone
brush paint-brush-broad fill
text_size text-aa bold
shapes shapes fill
drop drop-half-bottom fill
swatches swatches fill
backup cloud-arrow-up fill
heartbeat heartbeat bold
megaphone megaphone-simple fill
skip skip-forward fill
shuffle shuffle bold
repeat repeat bold
hourglass hourglass-medium fill
"""
# Pictures that point along the line of reading.
MIRRORED = "skip arrow_back backspace call_made call_merge call_missed call_received call_split chevron_right content_copy message note notes pip send sort videocam volume_up volume_off".split()


def main():
    src = os.path.join(sys.argv[1], "assets")
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/res/drawable")
    for line in ICONS.strip().splitlines():
        ours, theirs, weight = line.split()
        name = theirs + ("" if weight == "regular" else "-" + weight)
        svg = open(f"{src}/{weight}/{name}.svg").read()
        paths = re.findall(r"<path ([^>]*)/?>", svg)
        assert paths and svg.count("<") - svg.count("</") == len(paths) + 1, f"{name}: more than paths inside"
        body = ""
        for p in paths:
            d = re.search(r'd="([^"]+)"', p).group(1)
            pale = re.search(r'opacity="([\d.]+)"', p)
            body += '  <path\n      android:fillColor="#FF000000"\n' + (f'      android:fillAlpha="{float(pale.group(1)) + 0.08:.2f}"\n' if pale else "") + f'      android:pathData="{d}"/>\n'
        with open(f"{out}/ic_{ours}.xml", "w") as f:
            f.write(f'<!-- Phosphor Icons, {name}, MIT -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="24dp"\n    android:height="24dp"\n'
                    '    android:viewportWidth="256"\n    android:viewportHeight="256"' + ('\n    android:autoMirrored="true"' if ours in MIRRORED else "") + f">\n{body}</vector>\n")


main()
