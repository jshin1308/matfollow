#!/usr/bin/env bash
# 바탕 지도 묶음을 만든다(결정 기록 0038). 결과는 S3에 그대로 올리는 정적 파일이다.
#
#   infra/map/build-bundle.sh 20261210 [https://www.matfollow.com/map] [out/map]
#
# 첫 인자는 Protomaps 일일 빌드 날짜(https://maps.protomaps.com/builds 에서 고른다. 오래된 빌드는 지워진다).
# 필요한 도구: pmtiles(go-pmtiles), git, node(web/.nvmrc), web/에서 npm ci를 마친 상태.
#
# 결과(OUT 아래):
#   tiles/korea-YYYYMMDD.pmtiles   대한민국 둘레만 잘라 낸 타일(파일 하나, 범위 요청으로 읽는다)
#   styles/light.json, dark.json   MapLibre 스타일(한국어 라벨, 출처 표시 포함)
#   fonts/<글꼴>/<범위>.pbf         라틴 문자·숫자용 글꼴(한글은 브라우저 글꼴로 그린다), OFL.txt
#   sprites/v4/light*, dark*       아이콘
set -euo pipefail

DATE=${1:?Protomaps 빌드 날짜(YYYYMMDD)를 주세요}
BASE_URL=${2:-https://www.matfollow.com/map}
OUT=${3:-out/map}

if [[ ! $DATE =~ ^[0-9]{8}$ ]]; then
  echo "빌드 날짜는 YYYYMMDD 꼴이어야 합니다: $DATE" >&2
  exit 2
fi

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
mkdir -p "$OUT"
OUT=$(cd "$OUT" && pwd)

# 지도가 움직일 수 있는 둘레(web/app/components/site/MapView.client.vue의 KOREA_BOUNDS)와 같다.
BBOX=123.5,32.5,132.5,39.5
# 글꼴·아이콘은 Protomaps 공식 저장소의 고정된 커밋에서 가져온다. 올릴 때는 이 값을 바꾸고 화면을 다시 확인한다.
ASSETS_REPO=https://github.com/protomaps/basemaps-assets
ASSETS_SHA=028c18f713baecad011301ff7a69acc39bcc2ae7
TILES=korea-$DATE.pmtiles

echo "1/3 타일 잘라 내기: $TILES"
mkdir -p "$OUT/tiles"
pmtiles extract "https://build.protomaps.com/$DATE.pmtiles" "$OUT/tiles/$TILES" --bbox="$BBOX"
pmtiles verify "$OUT/tiles/$TILES"

echo "2/3 스타일 만들기"
(cd "$ROOT/web" && node scripts/map/build-style.ts --base-url "$BASE_URL" --tiles "$TILES" --out "$OUT")
mapfile -t FONTSTACKS < <(cd "$ROOT/web" && node scripts/map/build-style.ts --base-url "$BASE_URL" --tiles "$TILES" --fontstacks)

echo "3/3 글꼴·아이콘 가져오기(basemaps-assets ${ASSETS_SHA:0:7})"
ASSETS=$(mktemp -d)
trap 'rm -rf "$ASSETS"' EXIT
git -C "$ASSETS" init -q
git -C "$ASSETS" remote add origin "$ASSETS_REPO"
git -C "$ASSETS" fetch -q --depth 1 --filter=blob:none origin "$ASSETS_SHA"
PATHS=(fonts/OFL.txt sprites/v4/light.json sprites/v4/light.png sprites/v4/light@2x.json sprites/v4/light@2x.png
  sprites/v4/dark.json sprites/v4/dark.png sprites/v4/dark@2x.json sprites/v4/dark@2x.png)
for name in "${FONTSTACKS[@]}"; do PATHS+=("fonts/$name"); done
git -C "$ASSETS" checkout -q FETCH_HEAD -- "${PATHS[@]}"
mkdir -p "$OUT/fonts" "$OUT/sprites/v4"
cp "$ASSETS/fonts/OFL.txt" "$OUT/fonts/"
for name in "${FONTSTACKS[@]}"; do
  rm -rf "${OUT:?}/fonts/$name"
  cp -R "$ASSETS/fonts/$name" "$OUT/fonts/"
done
cp "$ASSETS"/sprites/v4/light* "$ASSETS"/sprites/v4/dark* "$OUT/sprites/v4/"

du -sh "$OUT/tiles/$TILES" "$OUT/fonts" "$OUT/sprites"
echo "완료: $OUT (스타일 주소 $BASE_URL/styles/light.json)"
