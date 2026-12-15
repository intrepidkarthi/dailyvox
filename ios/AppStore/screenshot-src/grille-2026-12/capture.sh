#!/bin/bash
# like review.sh, but en-GB formats (day-month dates: "11 December 2027"), English strings
S=/private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/bbeffa53-c5f5-40a6-bb38-bd7325733fce/scratchpad/store
D=${D:-BDAEEF66-27CC-45C2-A774-CB730BD42649}
THEME=$1; OUT=${2:-$S/ios-raw2}
while read -r name wait rest; do
  [ -z "$name" ] && continue
  $S/shoot.sh $D $OUT "$name" $THEME $wait $rest -AppleLanguages "(en)" -AppleLocale en_GB
done
