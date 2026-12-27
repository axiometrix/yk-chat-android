#!/bin/bash
# YK Chat: puts out/YKChat.apk into a GitHub release with the update.json the app looks for. BUILD, SHA, NOTES, GH_TOKEN from the workflow.
set -euo pipefail
python3 - <<'PY'
import hashlib, json, os, re
apk = open('out/YKChat.apk', 'rb').read()
version = re.search(r'^APP_VERSION_NAME=(.+)$', open('gradle.properties').read(), re.M).group(1).strip()
notes = '\n'.join(line.strip() for line in os.environ['NOTES'].split('|') if line.strip())
json.dump({'build': int(os.environ['BUILD']), 'version': version, 'size': len(apk),
           'sha256': hashlib.sha256(apk).hexdigest(), 'notes': notes}, open('out/update.json', 'w'), ensure_ascii=False)
open('out/title', 'w').write('YK Chat %s (%s)' % (version, os.environ['BUILD']))
open('out/notes.md', 'w').write('\n'.join('- ' + line for line in notes.split('\n') if line) or 'YK Chat')
PY
cat out/update.json
gh release create "b$BUILD" out/YKChat.apk out/update.json --repo "$GITHUB_REPOSITORY" --target "$SHA" --title "$(cat out/title)" --notes-file out/notes.md --latest
