#!/usr/bin/env bash
# 컨테이너 이미지 연기 시험(결정 기록 0025).
# compose.yaml의 app 프로필로 DB·API·웹 이미지를 빌드해 띄우고, 사용자가 지나는 길(웹 → /api → API → DB)이 동작하는지 본다.
# CI의 "컨테이너 이미지" 작업과 로컬에서 같은 명령을 쓴다: infra/docker/smoke-test.sh
set -euo pipefail

cd "$(dirname "$0")/../.."
project="matfollow-smoke"
compose=(docker compose --project-name "$project" --profile app)
web="http://127.0.0.1:${MATFOLLOW_WEB_PORT:-3000}"

cleanup() {
  status=$?
  if [ "$status" -ne 0 ]; then
    echo "::group::컨테이너 로그"
    "${compose[@]}" logs --no-color || true
    echo "::endgroup::"
  fi
  "${compose[@]}" down --volumes --remove-orphans || true
  exit "$status"
}
trap cleanup EXIT

fail() {
  echo "실패: $*" >&2
  exit 1
}

# --wait는 모든 컨테이너가 healthy가 될 때까지 기다린다(시작 검사가 없는 이미지는 실패로 본다).
"${compose[@]}" up --build --detach --wait --wait-timeout 240

echo "1) 웹 첫 화면"
code=$(curl -s -o /dev/null -w '%{http_code}' "$web/" || true)
[ "$code" = "200" ] || fail "웹 첫 화면 응답 $code"

echo "2) 웹 → API → DB(사이트 설정)"
body=$(curl -sf "$web/api/v1/site-settings") || fail "웹을 거친 /api/v1/site-settings 응답 실패"
grep -q '"maintenance"' <<<"$body" || fail "사이트 설정 응답에 maintenance가 없음: $body"

echo "3) root가 아닌 사용자로 실행"
for service in api web; do
  uid=$("${compose[@]}" exec -T "$service" id -u)
  [ "$uid" != "0" ] || fail "$service 컨테이너가 root로 돈다"
done

echo "통과: 컨테이너 이미지 연기 시험"
