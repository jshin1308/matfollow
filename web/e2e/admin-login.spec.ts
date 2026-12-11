import { expect, test, type BrowserContext, type CDPSession, type Page } from '@playwright/test'

// 관리자 로그인 E2E: 소셜 로그인 → 첫 패스키 만들기 → 패스키 확인 → 첫 화면 → 로그아웃, 그리고 초대 링크로 새 운영자 등록.
// 이어서 로그인한 소유자가 관리자 입력 화면(ADM-10·11)으로 영상 근거를 공개한다. 앞 시험이 만든 패스키를 이어 쓰므로 한 파일에 둔다.
// 패스키는 Chrome DevTools Protocol의 가상 인증기(WebAuthn.addVirtualAuthenticator)로 만든다.
// 시험용 API는 시작할 때 소유자 한 명(sub: local-owner)을 만든다(LocalDevData).

const SCREEN_DIR = 'test-results/screens'
const VIEWPORTS = [
  { name: 'mobile', width: 390, height: 844 },
  { name: 'desktop', width: 1280, height: 800 },
] as const

test.describe.configure({ mode: 'serial' })

type Authenticator = { cdp: CDPSession; authenticatorId: string }

async function exportCredentials({ cdp, authenticatorId }: Authenticator) {
  return (await cdp.send('WebAuthn.getCredentials', { authenticatorId })).credentials
}

/** 앞 시험에서 만든 소유자의 패스키. 다음 시험의 가상 인증기에 넣어 같은 기기처럼 쓴다. */
let ownerCredentials: Awaited<ReturnType<typeof exportCredentials>> = []

async function addVirtualAuthenticator(
  context: BrowserContext,
  page: Page,
): Promise<Authenticator> {
  const cdp = await context.newCDPSession(page)
  await cdp.send('WebAuthn.enable')
  const { authenticatorId } = await cdp.send('WebAuthn.addVirtualAuthenticator', {
    options: {
      protocol: 'ctap2',
      transport: 'internal',
      hasResidentKey: true,
      hasUserVerification: true,
      isUserVerified: true,
      automaticPresenceSimulation: true,
    },
  })
  return { cdp, authenticatorId }
}

/** 지금 화면을 두 크기로 찍는다. */
async function snap(page: Page, name: string) {
  const original = page.viewportSize()
  for (const viewport of VIEWPORTS) {
    await page.setViewportSize({ width: viewport.width, height: viewport.height })
    await page.screenshot({ path: `${SCREEN_DIR}/${name}-${viewport.name}.png`, fullPage: true })
  }
  if (original) await page.setViewportSize(original)
}

/** 가짜 로그인 서비스의 화면에서 사용자 번호를 넣어 로그인한다. */
async function socialLogin(page: Page, subject: string) {
  await page.getByRole('link', { name: '카카오로 로그인' }).click()
  await page.getByLabel('사용자 번호(sub)').fill(subject)
  await page.getByRole('button', { name: '로그인' }).click()
}

test('소유자가 소셜 로그인, 첫 패스키 만들기, 패스키 확인을 거쳐 들어오고 로그아웃한다', async ({
  context,
  page,
}) => {
  const authenticator = await addVirtualAuthenticator(context, page)

  await page.goto('/admin')
  await expect(page).toHaveURL(/\/admin\/login\?next=/)
  await expect(page.getByRole('heading', { name: '운영자 로그인' })).toBeVisible()
  await snap(page, '01-login')

  await socialLogin(page, 'local-owner')
  await expect(page).toHaveURL('/admin/passkeys')
  await expect(page.getByRole('heading', { name: '패스키 만들기' })).toBeVisible()
  await snap(page, '02-passkey-register')

  await page.getByLabel('패스키 이름').fill('')
  await page.getByRole('button', { name: '패스키 만들기' }).click()
  await expect(page.getByText('패스키 이름을 1~50자로 적어 주세요.')).toBeVisible()

  await page.getByLabel('패스키 이름').fill('E2E 노트북')
  await page.getByRole('button', { name: '패스키 만들기' }).click()
  await expect(page).toHaveURL('/admin/login/passkey')
  await expect(page.getByRole('heading', { name: '패스키로 확인' })).toBeVisible()
  await snap(page, '03-passkey-verify')

  await page.getByRole('button', { name: '패스키로 확인' }).click()
  await expect(page).toHaveURL('/admin')
  await expect(page.getByRole('heading', { name: '반가워요, 로컬 소유자님' })).toBeVisible()
  await expect(page.getByText('다른 기기에도 하나 더 등록해 두세요.')).toBeVisible()
  await snap(page, '04-home')
  // 서명 횟수까지 맞도록 확인을 마친 뒤의 패스키를 가져간다(서버는 횟수가 줄어든 복제 인증기를 거부한다).
  ownerCredentials = await exportCredentials(authenticator)
  expect(ownerCredentials).toHaveLength(1)

  // 두 요소를 마친 뒤에는 로그인 단계 화면으로 돌아가지 않는다.
  await page.goto('/admin/login/passkey')
  await expect(page).toHaveURL('/admin')

  await page.getByRole('button', { name: '로그아웃' }).click()
  await expect(page).toHaveURL('/admin/login')
  await page.goto('/admin')
  await expect(page).toHaveURL(/\/admin\/login\?next=/)
})

test('다시 로그인하면 패스키 확인을 거쳐 처음 열려던 주소로 돌아가고, 초대 링크로 새 운영자를 등록한다', async ({
  browser,
  context,
  page,
}) => {
  const owner = await addVirtualAuthenticator(context, page)
  for (const credential of ownerCredentials) {
    await owner.cdp.send('WebAuthn.addCredential', {
      authenticatorId: owner.authenticatorId,
      credential,
    })
  }

  await page.goto('/admin?from=e2e')
  await expect(page).toHaveURL(
    (url) => url.pathname === '/admin/login' && url.searchParams.get('next') === '/admin?from=e2e',
  )
  await socialLogin(page, 'local-owner')
  await expect(page).toHaveURL('/admin/login/passkey')
  await page.getByRole('button', { name: '패스키로 확인' }).click()
  await expect(page).toHaveURL('/admin?from=e2e')
  // 서명 횟수가 늘었으므로 다음 시험이 쓸 패스키를 다시 가져간다.
  ownerCredentials = await exportCredentials(owner)

  // 소유자가 초대를 만든다(초대 관리 화면은 다음 마일스톤). 화면과 같은 방식으로 CSRF 토큰을 붙여 부른다.
  const token = await page.evaluate(async () => {
    const csrf = await (await fetch('/api/v1/csrf')).json()
    const response = await fetch('/api/v1/admin/invitations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify({ roleCode: 'operator', nickname: '초대 운영자' }),
    })
    return (await response.json()).token as string
  })
  expect(token).toBeTruthy()

  const inviteeContext = await browser.newContext({ viewport: { width: 1280, height: 800 } })
  const invitee = await inviteeContext.newPage()
  await addVirtualAuthenticator(inviteeContext, invitee)
  await invitee.goto(`/admin/invite#${token}`)
  await expect(invitee.getByText('초대를 확인했어요.')).toBeVisible()
  expect(new URL(invitee.url()).hash).toBe('')
  await snap(invitee, '05-invite-ready')

  await socialLogin(invitee, 'invited-operator')
  await expect(invitee).toHaveURL('/admin/passkeys')
  await invitee.getByRole('button', { name: '패스키 만들기' }).click()
  await expect(invitee).toHaveURL('/admin/login/passkey')
  await invitee.getByRole('button', { name: '패스키로 확인' }).click()
  await expect(invitee.getByRole('heading', { name: '반가워요, 초대 운영자님' })).toBeVisible()
  await expect(invitee.getByText('운영자', { exact: true })).toBeVisible()
  await inviteeContext.close()
})

test('운영자가 영상 주소를 대기열에 넣고, 꺼내서 가게를 연결해 근거를 공개한다', async ({
  context,
  page,
}) => {
  const owner = await addVirtualAuthenticator(context, page)
  for (const credential of ownerCredentials) {
    await owner.cdp.send('WebAuthn.addCredential', {
      authenticatorId: owner.authenticatorId,
      credential,
    })
  }
  // 화면 사진이 외부 플레이어에 따라 달라지지 않게 YouTube 요청은 막는다.
  await page.route(/youtube(-nocookie)?\.com/, (route) => route.abort())

  await page.goto('/admin/intake')
  await socialLogin(page, 'local-owner')
  await page.getByRole('button', { name: '패스키로 확인' }).click()
  await expect(page).toHaveURL('/admin/intake')

  // ADM-10 입력 대기열
  const videoUrl = 'https://youtu.be/eEeEeEeEeE5'
  await page.getByLabel('영상 주소').fill(videoUrl)
  await page.getByRole('button', { name: '넣기' }).click()
  await expect(page.getByText('대기열에 넣었어요.')).toBeVisible()
  await expect(page.getByRole('link', { name: 'youtube.com/watch?v=eEeEeEeEeE5' })).toBeVisible()
  await snap(page, '10-intake')

  // 같은 영상을 다시 넣으면 막는다.
  await page.getByLabel('영상 주소').fill(videoUrl)
  await page.getByRole('button', { name: '넣기' }).click()
  await expect(page.getByRole('alert')).toBeVisible()

  // ADM-11 근거 등록: 꺼내면 주소가 채워진 새 콘텐츠 화면이 열린다.
  await page.getByRole('button', { name: '꺼내기' }).click()
  await expect(page).toHaveURL(/\/admin\/media\/new\?url=/)
  await expect(page.getByLabel('영상 주소')).toHaveValue(/eEeEeEeEeE5/)
  await page
    .getByRole('combobox', { name: '채널', exact: true })
    .selectOption({ label: '맛길 따라 (matgil)' })
  // 채널 대표 출연자를 자동으로 채운다.
  await expect(page.getByText('김맛길 · 진행')).toBeVisible()
  await page.getByLabel(/^제목/).fill('광화문 점심 한 끼')
  await page.getByLabel('게시일').fill('2026-12-01')
  await page.getByRole('button', { name: '콘텐츠 만들기' }).click()
  await expect(page).toHaveURL(/\/admin\/media\/[0-9a-z]{10}$/)
  await expect(page.getByRole('heading', { name: '광화문 점심 한 끼' })).toBeVisible()

  await page.getByLabel('가게 찾기').fill('광화문')
  await page.getByRole('button', { name: '찾기' }).click()
  await page.getByRole('button', { name: /광화문 백반/ }).click()
  const visit = page.locator('.adm-visit', { hasText: '광화문 백반' })
  await expect(visit.getByText('초안')).toBeVisible()

  await visit.getByLabel('장면').fill('1:05')
  await visit.getByLabel('메뉴 이름').fill('백반 정식')
  await visit.getByRole('button', { name: '메뉴 더하기' }).click()
  await visit.getByLabel(/^방문 요약/).fill('반찬이 여섯 가지 나오는 백반 정식')
  const publish = visit.getByRole('button', { name: '공개', exact: true })
  await expect(publish).toBeDisabled()
  for (const check of ['가게 특정', '광고 확인', '국내', '이해관계 없음', '원 채널']) {
    await visit.getByRole('checkbox', { name: new RegExp(`^${check}`) }).check()
  }
  await snap(page, '11-evidence')
  await publish.click()
  await expect(visit.locator('.adm-badge', { hasText: '공개' })).toBeVisible()
  await expect(visit.getByRole('button', { name: '근거 해제' })).toBeVisible()

  // 모든 근거를 정하면 대기열 항목도 공개함으로 끝난다.
  await page.goto('/admin/intake?status=published')
  await expect(page.getByRole('link', { name: 'youtube.com/watch?v=eEeEeEeEeE5' })).toBeVisible()

  // 나머지 관리 화면이 열리는지와 두 크기의 배치를 확인한다.
  await page.goto('/admin/media')
  await expect(page.getByRole('link', { name: '광화문 점심 한 끼' })).toBeVisible()
  await snap(page, '12-media')
  await page.goto(`/admin/places?q=${encodeURIComponent('을지로')}`)
  await page.getByRole('link', { name: '을지로 골목 칼국수' }).first().click()
  await expect(page).toHaveURL(/\/admin\/places\/[0-9a-z]{10}$/)
  await page.getByRole('link', { name: '영업시간' }).click()
  await expect(page.getByLabel('여는 시각').first()).toHaveValue('11:00')
  await snap(page, '13-place-hours')
  // 노출 조치: 사생활 사유는 기간 없이 숨길 수 있고, 지금 끝낼 수 있다.
  await page.getByRole('link', { name: '노출 조치' }).click()
  await page.getByLabel('사유').selectOption({ label: '사생활 침해' })
  await page.getByRole('button', { name: '조치 걸기' }).click()
  const hidden = page.getByRole('row').filter({ hasText: '사생활 침해' })
  await expect(hidden.getByText('기간 없음')).toBeVisible()
  await snap(page, '15-place-restrictions')
  await hidden.getByRole('button', { name: '지금 끝내기' }).click()
  await expect(hidden.getByText('끝남·예정')).toBeVisible()
  await page.goto('/admin/catalog?tab=channels')
  await expect(page.getByRole('cell', { name: '맛길 따라' })).toBeVisible()
  await snap(page, '14-catalog')
  await page.goto('/admin/inquiries')
  await expect(page.getByRole('heading', { name: '문의·제보' })).toBeVisible()
  await page.goto('/admin/mail')
  await expect(page.getByRole('heading', { name: '메일 발송' })).toBeVisible()
  await page.goto('/admin/places/license-candidates')
  await expect(page.getByText('확인할 후보가 없어요.')).toBeVisible()
  // 시험 환경에는 공공데이터포털 인증키가 없으므로 지금 돌리기를 막고 이유를 보여 준다.
  await page.goto('/admin/jobs')
  await page.getByRole('button', { name: '인허가 동기화 지금 돌리기' }).click()
  await expect(page.getByRole('alert')).toContainText('인증키가 설정되지 않아')
  await snap(page, '16-jobs')
  await page.goto('/admin')
  await expect(page.getByRole('heading', { name: '오늘 할 일' })).toBeVisible()
  await expect(page.getByRole('link', { name: /입력 대기 영상/ })).toBeVisible()
  await snap(page, '17-dashboard')
})

test('등록되지 않은 계정은 안내와 함께 로그인 화면으로 돌아온다', async ({ page }) => {
  await page.goto('/admin/login')
  await socialLogin(page, 'stranger')
  await expect(page).toHaveURL('/admin/login?error=not_registered')
  await expect(page.getByRole('alert')).toContainText('등록된 운영자 계정이 아니에요.')
  await snap(page, '06-login-not-registered')
})

test('쓸 수 없는 초대 링크는 안내하고, 주소에서 토큰을 지운다', async ({ page }) => {
  await page.goto('/admin/invite#too-short')
  await expect(page.getByRole('alert')).toContainText('초대 링크가 잘렸어요.')

  // 주소의 조각만 바뀌면 새로 불러오지 않으므로 다른 화면을 거친다.
  await page.goto('/admin/login')
  await page.goto(`/admin/invite#${'A'.repeat(43)}`)
  await expect(page.getByRole('alert')).toContainText('쓸 수 없는 초대예요.')
  expect(new URL(page.url()).hash).toBe('')
  await snap(page, '07-invite-invalid')
})

test('화면 응답에 보안 헤더가 붙는다(클릭재킹·형식 추측 방지)', async ({ request }) => {
  const response = await request.get('/admin/login')
  const headers = response.headers()
  expect(headers['x-frame-options']).toBe('DENY')
  expect(headers['content-security-policy']).toContain("frame-ancestors 'none'")
  expect(headers['x-content-type-options']).toBe('nosniff')
  expect(headers['referrer-policy']).toBe('strict-origin-when-cross-origin')
})
