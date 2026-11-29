#!/usr/bin/env bash
# Publishes a short CI result to the "ci-log" branch so it can be read without opening GitHub.
# usage: ci-report.sh <name> <status> <logfile>
set -u
name="$1"; status="$2"; log="$3"
[ -f "$log" ] || : > "$log"
subject="$(git log -1 --format=%s 2>/dev/null || echo unknown)"
tmp="$(mktemp -d)"
{
  echo "job:     $name"
  echo "status:  $status"
  echo "commit:  ${GITHUB_SHA:-unknown}"
  echo "message: $subject"
  echo "run:     ${GITHUB_RUN_NUMBER:-?}"
  echo "time:    $(date -u +%FT%TZ)"
  echo
  echo "==== problems (first 80 matching lines)"
  grep -E "^e: |error:|FAILED|Exception|BUILD |Unresolved|What went wrong" "$log" | head -80
  echo
  echo "==== last 120 lines"
  tail -n 120 "$log"
} > "$tmp/$name.txt"

git config user.name "ci-report"
git config user.email "ci-report@users.noreply.github.com"
if git ls-remote --exit-code --heads origin ci-log >/dev/null 2>&1; then
  git fetch --depth=1 origin ci-log && git checkout -q -B ci-log FETCH_HEAD
else
  git checkout -q --orphan ci-log && git rm -rf -q . 2>/dev/null
fi
cp "$tmp/$name.txt" "./$name.txt"
git add "$name.txt"
git commit -q -m "ci report: $name $status (${GITHUB_SHA:-?})" || true
for i in 1 2 3; do
  git push -q origin ci-log && exit 0
  git pull -q --rebase -X theirs origin ci-log || true
  sleep 2
done
exit 0
