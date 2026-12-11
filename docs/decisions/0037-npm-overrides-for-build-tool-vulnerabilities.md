---
status: accepted
date: 2026-12-11
---

# 빌드 도구의 하위 의존성 취약점은 npm overrides로 고친 판을 고정한다

## 맥락과 문제

2026-12-11 기준 웹(`web/`)에 Dependabot 보안 알림이 24건(높음 21, 중간 3) 열려 있었다. 모두 Nuxt의 서버 빌드 도구 nitropack 아래에 있는 두 패키지였다.

- `tar@7.5.24`: nitropack → `@vercel/nft` → `@mapbox/node-pre-gyp`. 고친 판은 8.0.2 이상인데, `@mapbox/node-pre-gyp`의 최신 판(2.0.3)이 아직 `tar@^7.4.0`만 받는다.
- `minimatch@10.2.6`: nitropack → `archiver@8.0.0` → `readdir-glob@3.0.0`. 고친 판은 11.0.8 이상인데, `archiver`의 최신 판(8.0.0)이 `readdir-glob@^3.0.0`만 받는다. `readdir-glob@4.0.0`은 `minimatch@^11.0.1`을 쓴다.

두 패키지는 `nuxt build` 때만 쓰이고 운영 이미지에는 들어가지 않는다. 운영 이미지는 빌드 결과(`.output`)만 복사하고, `.output/server/node_modules`에 두 패키지가 없다(`web/Dockerfile`). 그래도 출시 전 점검(L·T 목록 T6)에서 경고를 남겨 두면 진짜 문제가 섞여도 보이지 않으므로 0건으로 맞추기로 했다.

## 고려한 선택지

- 위 패키지가 새 판을 낼 때까지 기다린다
- Dependabot 알림을 "쓰지 않는 코드"로 닫는다
- npm `overrides`로 해당 부모 아래에서만 고친 판을 고정한다

## 결정

고른 것: "npm `overrides`로 해당 부모 아래에서만 고친 판을 고정한다". 이유: npm 공식 문서의 [`overrides`](https://docs.npmjs.com/cli/v11/configuring-npm/package-json#overrides)는 하위 의존성의 판을 바꾸는 표준 방법이고, 부모 이름 아래에 적으면 그 경로에만 적용된다. 기다리면 언제 고쳐질지 모르고, 알림을 닫으면 빌드 환경에서 실제로 쓰일 때를 놓친다.

```json
"overrides": {
  "@mapbox/node-pre-gyp": { "tar": "^8.1.7" },
  "archiver": { "readdir-glob": "^4.0.0" }
}
```

### 결과

- 좋은 점: `npm audit` 0건, Dependabot 보안 알림이 닫힌다. 운영 이미지는 바뀌지 않는다.
- 나쁜 점: 부모 패키지가 시험하지 않은 메이저 판(`tar` 8, `readdir-glob` 4)을 쓴다. `@mapbox/node-pre-gyp`의 `tar` 사용 경로(바이너리 내려받기·묶기)는 우리 빌드에서 실행되지 않고, `archiver`는 Nitro가 압축 결과를 만들 때만 쓴다.
- 부모 패키지가 고친 판을 받게 되면 해당 override를 지운다. Dependabot PR을 합칠 때 확인한다.

### 확인 방법

- CI의 웹 작업(형식·린트·타입·빌드), 컨테이너 이미지 빌드·연기 시험, E2E가 통과해야 한다.
- `npm audit`이 0건이어야 한다. 운영 매뉴얼 8.2절의 매주 점검(Dependabot PR과 보안 알림)에서 override를 지울 수 있는지 본다.
