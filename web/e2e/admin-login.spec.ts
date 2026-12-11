import { expect, test, type BrowserContext, type CDPSession, type Page } from '@playwright/test'

// 관리자 로그인 E2E: 소셜 로그인 → 첫 패스키 만들기 → 패스키 확인 → 첫 화면 → 로그아웃, 그리고 초대 링크로 새 운영자 등록.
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
