import { defineConfig, devices } from '@playwright/test'

// 관리자 로그인 E2E(시험 사례서 TC-AUTH). 시험용 API(Testcontainers PostGIS + 가짜 OIDC)와 Nuxt 개발 서버를 함께 띄운다.
// 화면 확인용 사진은 휴대폰(390x844)과 데스크톱(1280x800) 두 크기로 test-results/screens/에 남긴다.
const isCI = Boolean(process.env.CI)

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  forbidOnly: isCI,
  retries: 0,
  reporter: isCI ? [['github'], ['list']] : 'list',
  timeout: 60_000,
  use: {
    baseURL: 'http://localhost:3000',
    trace: 'off',
    viewport: { width: 1280, height: 800 },
    // 이 저장소가 고정한 Playwright와 다른 판의 브라우저가 미리 깔린 환경이면 그 경로를 쓴다.
    launchOptions: process.env.PLAYWRIGHT_CHROMIUM_PATH
      ? { executablePath: process.env.PLAYWRIGHT_CHROMIUM_PATH }
      : {},
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 } },
    },
  ],
  webServer: [
    {
      name: 'API',
      // 시험 설정으로 API를 띄운다: 빈 PostGIS 컨테이너, 가짜 로그인 서비스, 로컬 소유자(local-owner).
      command: './mvnw -B -q -ntp -pl api spring-boot:test-run',
      cwd: '..',
      url: 'http://127.0.0.1:8081/actuator/health',
      env: { MATFOLLOW_LOGIN_BASEURL: 'http://localhost:3000' },
      timeout: 240_000,
      reuseExistingServer: !isCI,
      gracefulShutdown: { signal: 'SIGTERM', timeout: 10_000 },
    },
    {
      name: 'Web',
      command: 'npm run dev -- --port 3000',
      url: 'http://localhost:3000/',
      timeout: 120_000,
      reuseExistingServer: !isCI,
    },
  ],
})
