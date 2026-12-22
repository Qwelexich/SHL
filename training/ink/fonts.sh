#!/bin/bash
set -euo pipefail
url=https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl
mkdir -p fonts
cd fonts
for dir in caveat marckscript badscript neucha pangolin comfortaa kellyslab shantellsans kurale playfairdisplay; do
    if [ -e "$dir.ttf" ];then continue;fi
    curl -fsSL --retry 3 --connect-timeout 18 --max-time 60 "$url/$dir/METADATA.pb" -o "$dir.pb" || continue
    grep -q 'subsets: "cyrillic"' "$dir.pb" || continue
    file=$(awk -F'"' '/filename: /{print $2;exit}' "$dir.pb")
    curl -gfsSL --retry 3 --connect-timeout 18 --max-time 60 "$url/$dir/$file" -o "$dir.ttf"
    curl -fsSL --retry 3 --connect-timeout 18 --max-time 60 "$url/$dir/OFL.txt" -o "$dir.license"
    sha256sum "$dir.ttf"
done
