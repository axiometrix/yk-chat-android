#!/bin/bash
# YK Chat: a short "an update is out" post in the news channel, without what has changed. BUILD from the workflow;
# YK_BOT_TOKEN is the token of a bot that is an admin of the channel. The update itself is already out when this runs,
# so nothing here may fail the job.
set -uo pipefail
channel='@YKchat_uz'
api=${YK_BOT_API:-https://api.telegram.org}
apk="https://github.com/$GITHUB_REPOSITORY/releases/latest/download/YKChat.apk"

token=$(printf %s "${YK_BOT_TOKEN:-}" | tr -d '[:space:]')
if [ -z "$token" ]; then
  echo "::warning::The YK_BOT_TOKEN secret is not set: no post in the channel."
  exit 0
fi
echo "::add-mask::$token"

text='🔄 <b>YK Chat uchun yangilanish chiqdi</b>

Ilovani yangilab oling: YK Chatni oching, yangilanish oynasi oʻzi chiqadi. Chiqmasa, pastdagi tugmani bosing.'
# the token is part of the address: curl reads it from stdin, so that it is not in the list of processes
answer=$(printf 'url = "%s/bot%s/sendPhoto"\n' "$api" "$token" | curl -sS --max-time 60 --config - \
  --form-string "chat_id=$channel" \
  --form-string "caption=$text" \
  --form-string "parse_mode=HTML" \
  --form-string "reply_markup={\"inline_keyboard\":[[{\"text\":\"📲 Yangilash\",\"url\":\"$apk\"}]]}" \
  -F "photo=@$(dirname "$0")/channel-post.png;type=image/png" 2> /dev/null)
# never repeated on an unclear answer: twice the same post is worse than none
if [ "$(jq -r '.ok' <<< "$answer" 2> /dev/null)" = true ]; then
  echo "Posted in $channel about build $BUILD."
else
  why=$(jq -r '.description // empty' <<< "$answer" 2> /dev/null)
  echo "::warning::No post in the channel: ${why:-no answer}"
fi
exit 0
