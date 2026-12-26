#!/bin/bash
# Tirik emulyator: ekran-buyruq shoxida "n" o'zgarsa, cmd.sh ni ishlatadi, natijani (jurnal va rasmlar) ekran-natija shoxiga qo'yadi.
export PATH="$ANDROID_HOME/platform-tools:$PATH"
REPO="https://x-access-token:$GH_TOKEN@github.com/$GITHUB_REPOSITORY"
git clone -q --depth 1 -b ekran-buyruq "$REPO" buyruq || exit 1
git init -q -b ekran-natija natija; git -C natija remote add origin "$REPO"
git -C natija config user.name "github-actions[bot]"; git -C natija config user.email "41898282+github-actions[bot]@users.noreply.github.com"
last=""; run=$(cat run-id); idle=$SECONDS
while [ $SECONDS -lt 6000 ] && [ $((SECONDS - idle)) -lt 1500 ]; do
  git -C buyruq fetch -q --depth 1 origin ekran-buyruq 2>/dev/null && git -C buyruq reset -q --hard FETCH_HEAD
  n=$(cat buyruq/n)
  if [ "$n" = "$last" ]; then sleep 2; continue; fi
  last=$n; idle=$SECONDS
  [ "$n" = stop ] && break
  rm -rf out; mkdir out
  new=$(cat buyruq/run-id 2>/dev/null)
  if [ -n "$new" ] && [ "$new" != "$run" ]; then
    rm -rf apk; gh run download "$new" -R "$GITHUB_REPOSITORY" -n YKChat-apk -D apk >> out/log.txt 2>&1 && run=$new
  fi
  if [ "$(timeout 5 adb get-state 2>/dev/null)" != device ]; then echo "emulyator qayta yoqilyapti"; tail -5 emu.log; bash emu.sh; fi >> out/log.txt 2>&1
  (cd buyruq && env -u GH_TOKEN -u GITHUB_TOKEN OUT="$PWD/../out" APK="$PWD/../apk/YKChat.apk" timeout 240 bash cmd.sh) >> out/log.txt 2>&1
  echo "tugadi: $?" >> out/log.txt
  find natija -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
  cp -r out/. natija/; echo "$n" > natija/n
  (cd natija && git add -A && (git commit -q --amend -m "Natija $n" 2>/dev/null || git commit -q -m "Natija $n") && git push -q -f origin ekran-natija) 2>&1 | sed 's/x-access-token:[^@]*@//' | tail -3
  echo "$n bajarildi"
done
