#!/bin/bash
cd /private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/e9bdd006-5e1d-49bc-bcdd-6fe246ac6fa8/scratchpad/store; P=BDAEEF66-27CC-45C2-A774-CB730BD42649; I=A41216A8-A34E-4B30-9808-0A7296D4BB50
for LOC in de-DE es-ES fr-FR it pt-BR; do
  L=${LOC%%-*}; R=${LOC/-/_}; [ $LOC = pt-BR ] && L=pt-BR; [ $LOC = it ] && R=it_IT
  O=cap-$LOC; mkdir -p $O; A=(-AppleLanguages "($L)" -AppleLocale "$R" -ScreenshotSeedFile "/Users/karthikeyanng/CascadeProjects/voicetotext-ios116-seal/ios/AppStore/screenshot-src/locales/$LOC/seed.json")
  ./shoot.sh $P $O p-journal Night 9 -StartTab journal "${A[@]}"
  ./shoot.sh $P $O p-recording Night 8 -ScreenshotScene recording "${A[@]}"
  ./shoot.sh $P $O p-privacy Night 14 -ScreenshotScene privacyCheck "${A[@]}"
  ./shoot.sh $P $O p-year Night 9 -ScreenshotScene yourYear "${A[@]}"
  ./shoot.sh $P $O p-typing Night 8 -ScreenshotScene typing "${A[@]}"
  ./shoot.sh $P $O p-seal Night 8 -ScreenshotScene seal "${A[@]}"
  ./shoot.sh $P $O p-ask Day 14 -StartTab ask -ScreenshotScene ask "${A[@]}"
  ./shoot.sh $P $O p-capsule Day 9 -ScreenshotScene capsule -ScreenshotDate 2027-12-15 "${A[@]}"
  ./shoot.sh $I $O i-journal Night 12 -StartTab journal "${A[@]}"
  ./shoot.sh $I $O i-recording Night 10 -ScreenshotScene recording "${A[@]}"
  ./shoot.sh $I $O i-seal Night 12 -ScreenshotScene seal "${A[@]}"
  ./shoot.sh $I $O i-capsule Day 11 -ScreenshotScene capsule -ScreenshotDate 2027-12-15 "${A[@]}"
done
echo ALLDONE
