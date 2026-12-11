#!/usr/bin/env bash
# 만든 지도 묶음을 S3에 올린다(결정 기록 0038). CloudFront의 /map/* 동작이 이 버킷을 원본으로 읽는다.
#
#   infra/map/upload.sh out/map s3://<버킷>/map
#
# 순서가 중요하다: 타일·글꼴·아이콘을 먼저 올리고 스타일을 마지막에 올린다. 스타일이 새 타일 파일 이름을 가리키는 순간
# 그 파일이 이미 있어야 한다. 이전 타일 파일은 지우지 않는다(캐시된 스타일이 1시간 동안 옛 파일을 가리킬 수 있다).
# 필요한 것: AWS CLI와 버킷 쓰기 권한.
set -euo pipefail

SRC=${1:?묶음 폴더를 주세요(예: out/map)}
DEST=${2:?올릴 곳을 주세요(예: s3://버킷/map)}
DEST=${DEST%/}

# 타일 파일은 이름에 날짜가 있어 내용이 바뀌지 않는다.
aws s3 cp "$SRC/tiles/" "$DEST/tiles/" --recursive --exclude '*' --include 'korea-*.pmtiles' \
  --content-type application/vnd.pmtiles --cache-control 'public, max-age=31536000, immutable'
aws s3 cp "$SRC/fonts/" "$DEST/fonts/" --recursive --exclude '*' --include '*.pbf' \
  --content-type application/x-protobuf --cache-control 'public, max-age=86400'
aws s3 cp "$SRC/fonts/OFL.txt" "$DEST/fonts/OFL.txt" \
  --content-type 'text/plain; charset=utf-8' --cache-control 'public, max-age=86400'
aws s3 cp "$SRC/sprites/" "$DEST/sprites/" --recursive \
  --cache-control 'public, max-age=86400'
aws s3 cp "$SRC/styles/" "$DEST/styles/" --recursive --exclude '*' --include '*.json' \
  --content-type application/json --cache-control 'public, max-age=3600'
echo "올림: $DEST"
