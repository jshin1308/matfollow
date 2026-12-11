import { expect, test, type Page } from '@playwright/test'

// 공개 화면 E2E(시험 사례서 TC-MAP·TC-PLACE·TC-FIND·TC-SEARCH·TC-SAVE). 시험용 API가 시작할 때 만드는 보기 콘텐츠
// (LocalSampleContent: 가게 7곳, 영상 4개)를 읽는다. 바탕 지도 스타일은 외부 서비스 대신 빈 스타일로 바꿔 지도 층 없이 핀만 확인한다.

const SCREEN_DIR = 'test-results/screens'
const VIEWPORTS = [
  { name: 'mobile', width: 390, height: 844 },
  { name: 'desktop', width: 1280, height: 800 },
] as const
const FEATURED = '을지로 골목 칼국수'
const EMPTY_STYLE = {
  version: 8,
  sources: {},
  layers: [{ id: 'background', type: 'background', paint: { 'background-color': '#e9edf2' } }],
}

test.beforeEach(async ({ page }) => {
  await page.route('https://tiles.openfreemap.org/**', (route) =>
    route.fulfill({ json: EMPTY_STYLE }),
  )
  await page.route('https://www.youtube-nocookie.com/**', (route) =>
    route.fulfill({ contentType: 'text/html', body: '<html><body></body></html>' }),
  )
})

async function snap(page: Page, name: string) {
  for (const viewport of VIEWPORTS) {
    await page.setViewportSize({ width: viewport.width, height: viewport.height })
    await page.screenshot({ path: `${SCREEN_DIR}/${name}-${viewport.name}.png`, fullPage: true })
  }
}

test('지도 홈은 목록과 핀을 같은 결과로 보이고, 핀을 누르면 가게 요약이 열린다', async ({
  page,
}) => {
  await page.goto('/', { waitUntil: 'networkidle' })
  await expect(page.getByRole('heading', { level: 1 })).toContainText('이 지역 다녀간 맛집 7곳')
  // 목록과 지도 핀(묶음 포함)이 같은 수다(FR-MAP-04).
  await expect(page.locator('.place-card')).toHaveCount(7)
  await expect
    .poll(async () =>
      page.evaluate(() => {
        const pins = document.querySelectorAll('.pin').length
        const clustered = [...document.querySelectorAll('.pin-cluster')].reduce(
          (sum, el) => sum + Number(el.textContent),
          0,
        )
        return pins + clustered
      }),
    )
    .toBe(7)
  // 바닥글이 없는 지도 홈은 지도 출처 표시에 가게 기본 정보의 출처를 함께 둔다.
  await expect(
    page.locator('.maplibregl-ctrl-attrib a[href="https://www.data.go.kr"]'),
  ).toBeAttached()
  await snap(page, 'pub-01-home')

  // 휴대폰에서도 지도 출처 표시가 목록 시트에 가려지지 않는다(OpenFreeMap·OpenStreetMap 출처 표시 조건).
  await page.setViewportSize({ width: 390, height: 844 })
  await expect
    .poll(() =>
      page.evaluate(() => {
        const attribution = document.querySelector('.maplibregl-ctrl-attrib')
        if (!attribution) return 'missing'
        const box = attribution.getBoundingClientRect()
        const top = document.elementFromPoint(box.left + box.width / 2, box.top + box.height / 2)
        return top && attribution.contains(top) ? 'visible' : 'covered'
      }),
    )
    .toBe('visible')
  await page.setViewportSize({ width: 1280, height: 800 })

  // 음식 종류로 거르면 목록과 주소가 함께 바뀐다(견본 가게는 모두 한식).
  const food = page.getByRole('combobox', { name: '음식 종류' })
  await food.selectOption({ label: '중식' })
  await expect(page).toHaveURL(/food=chinese/)
  await expect(page.locator('.place-card')).toHaveCount(0)
  await food.selectOption({ label: '한식' })
  await expect(page.locator('.place-card')).toHaveCount(7)

  // 확대하면 묶음이 풀려 가게마다 핀이 보인다.
  await page.goto('/?lat=37.5663&lng=126.9912&z=17', { waitUntil: 'networkidle' })
  await page.getByRole('button', { name: new RegExp(`^${FEATURED}, 다녀간 영상 2개`) }).click()
  await expect(page).toHaveURL(/place=/)
  await expect(page.getByRole('heading', { level: 2, name: FEATURED })).toBeVisible()
  await page.getByRole('link', { name: '가게 페이지 보기' }).click()
  await expect(page.getByRole('heading', { level: 1, name: FEATURED })).toBeVisible()
})

test('가게 페이지는 서버에서 근거·영업시간·구조화 데이터를 그리고, 틀린 이름 주소는 301로 바로잡는다', async ({
  page,
  request,
}) => {
  const search = await (
    await request.get(`/api/v1/search?q=${encodeURIComponent(FEATURED)}`)
  ).json()
  const place = search.places[0] as { publicId: string; slug: string }

  const wrong = await request.get(`/p/${place.publicId}/wrong-name`, { maxRedirects: 0 })
  expect(wrong.status()).toBe(301)
  expect(decodeURIComponent(wrong.headers()['location'] ?? '')).toBe(
    `/p/${place.publicId}/${place.slug}`,
  )

  // 자바스크립트 없이도 HTML에 상호·주소·근거가 있다(FR-PLACE-01).
  const html = await (
    await request.get(`/p/${place.publicId}/${encodeURIComponent(place.slug)}`)
  ).text()
  expect(html).toContain(FEATURED)
  expect(html).toContain('서울특별시 중구 을지로 100')
  expect(html).toContain('영상에서 다녀감')
  expect(html).toContain('"@type":"Restaurant"')
  expect(html).toContain('rel="canonical"')

  await page.goto(`/p/${place.publicId}/${encodeURIComponent(place.slug)}`, {
    waitUntil: 'networkidle',
  })
  await expect(page.getByRole('button', { name: /장면부터 재생/ }).first()).toBeVisible()
  await expect(page.getByText('브레이크 타임 15:00~17:00')).toBeVisible()
  await expect(page.getByRole('button', { name: '길찾기' })).toBeVisible()
  await expect(page.getByRole('link', { name: '예약' })).toBeVisible()
  // 가게 기본 정보의 출처(공공데이터포털 인허가)를 사이트 아래에 밝힌다.
  await expect(
    page.getByRole('contentinfo').getByRole('link', { name: '공공데이터포털' }),
  ).toHaveAttribute('href', 'https://www.data.go.kr')
  await snap(page, 'pub-02-place')

  // 길찾기 앱 고르기(FR-PLACE-08): 기억을 끄고 고르면 카카오맵 주소로 넘긴다.
  await page.getByRole('button', { name: '길찾기' }).click()
  await expect(page.getByRole('dialog', { name: '길찾기 앱 고르기' })).toBeVisible()
  await page.route('https://map.kakao.com/**', (route) => route.fulfill({ body: 'kakao' }))
  await page.getByRole('button', { name: '카카오맵' }).click()
  await expect(page).toHaveURL(/^https:\/\/map\.kakao\.com\/link\/to\//)
})

test('저장한 가게는 이 기기에만 남고, 다녀옴으로 옮기고 되돌린다', async ({ page }) => {
  await page.goto(`/search?q=${encodeURIComponent('ㅇㅈㄹ')}`, { waitUntil: 'networkidle' })
  // 초성 검색(FR-SEARCH-02)
  await expect(page.locator('.place-card')).toHaveCount(2)
  await page.getByRole('button', { name: `가 볼 곳에 저장: ${FEATURED}` }).click()
  await expect(page.getByText('가 볼 곳에 저장했어요')).toBeVisible()

  await page.goto('/saved', { waitUntil: 'networkidle' })
  await expect(page.getByText('이 기기에만 저장돼요')).toBeVisible()
  await expect(page.locator('.place-card')).toHaveCount(1)
  await page.getByRole('button', { name: '다녀왔어요' }).click()
  await expect(page.locator('.place-card')).toHaveCount(0)
  await page.getByRole('button', { name: '되돌리기' }).click()
  await expect(page.locator('.place-card')).toHaveCount(1)
  await snap(page, 'pub-08-saved')
})

test('영상 링크로 찾기: 없는 영상은 제보를, 유튜브가 아닌 주소는 형식을 안내한다', async ({
  page,
}) => {
  await page.goto(`/find?url=${encodeURIComponent('https://youtu.be/zzzzzzzzzzz')}`, {
    waitUntil: 'networkidle',
  })
  await expect(page.getByText('아직 등록되지 않았거나 확인 중인 영상이에요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '이 영상 제보하기' })).toHaveAttribute(
    'href',
    /type=video_submission/,
  )

  await page.goto(`/find?url=${encodeURIComponent('https://vimeo.com/1')}`, {
    waitUntil: 'networkidle',
  })
  await expect(page.getByText('유튜브 영상 주소를 넣어 주세요.')).toBeVisible()
  await snap(page, 'pub-06-find')

  // 등록된 영상의 가게가 2곳 이상이면 영상 페이지로 간다(FR-FIND-01).
  await page.goto(`/find?url=${encodeURIComponent('https://youtu.be/bBbBbBbBbB2')}`, {
    waitUntil: 'networkidle',
  })
  await expect(page).toHaveURL(/\/v\//)
  await expect(page.getByRole('heading', { level: 1 })).toContainText('속 맛집 3곳')
})

test('없는 가게는 404 화면이고, sitemap과 robots는 공개 페이지만 알린다', async ({
  page,
  request,
}) => {
  const missing = await page.goto('/p/nothere00/x', { waitUntil: 'networkidle' })
  expect(missing?.status()).toBe(404)
  await expect(page.getByRole('heading', { name: '찾는 페이지가 없어요' })).toBeVisible()

  const sitemap = await (await request.get('/sitemap.xml')).text()
  expect(sitemap).toContain('<urlset')
  expect(sitemap).toContain('/area/11140/')
  const robots = await (await request.get('/robots.txt')).text()
  expect(robots).toContain('Disallow: /search')
  expect(robots).toContain('Sitemap:')

  // 취약점 신고 연락처(RFC 9116): Contact와 Expires가 있고, 만료일은 지나지 않았고 1년 안이다.
  const security = await request.get('/.well-known/security.txt')
  expect(security.status()).toBe(200)
  expect(security.headers()['content-type']).toMatch(/^text\/plain;\s*charset=utf-8$/i)
  const securityText = await security.text()
  expect(securityText).toMatch(/^Contact: https:\/\/\S+$/m)
  const expires = Date.parse(/^Expires: (\S+)$/m.exec(securityText)?.[1] ?? '')
  expect(expires).toBeGreaterThan(Date.now())
  expect(expires - Date.now()).toBeLessThan(366 * 24 * 60 * 60 * 1000)
})

test('약관과 개인정보 처리방침은 게시한 1판을 조항 제목과 함께 보인다', async ({ page }) => {
  await page.goto('/terms', { waitUntil: 'networkidle' })
  await expect(page.getByRole('heading', { level: 1, name: '이용약관' })).toBeVisible()
  await expect(page.getByText('1판', { exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: '제7조 YouTube 서비스' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'YouTube 서비스 약관' })).toHaveAttribute(
    'href',
    'https://www.youtube.com/t/terms',
  )
  await snap(page, 'pub-11-terms')

  await page.goto('/privacy', { waitUntil: 'networkidle' })
  await expect(page.getByRole('heading', { level: 1, name: '개인정보처리방침' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '제8조 개인정보 보호책임자' })).toBeVisible()
  await expect(page.getByText('[출시 전 기입: 보호책임자 이름]')).toBeVisible()
  await snap(page, 'pub-11-privacy')
})

test('제보·문의는 칸을 먼저 확인하고 접수 기한을 보이며, 잘못된 확인 링크는 다시 요청하게 한다', async ({
  page,
}) => {
  await page.goto('/contact?type=service_feedback', { waitUntil: 'networkidle' })
  await expect(page.getByRole('radio', { name: '서비스 제보' })).toBeChecked()
  // 만 14세 미만 안내는 펼치지 않아도 보인다(POL-PRIV-11).
  await expect(
    page.getByText('만 14세 미만은 법정대리인의 동의를 받아 문의해 주세요.'),
  ).toBeVisible()

  await page.getByLabel('내용').fill('지도에서 가게 이름이 잘 보여요. 고마워요.')
  await page.getByLabel('회신 이메일').fill('e2e@example.com')
  await page.getByRole('button', { name: '보내기' }).click()
  // 이메일을 적으면 수집·이용 안내 확인이 필요하다(FR-INQ-02).
  await expect(page.getByText('수집·이용 안내를 확인해 주세요.')).toBeVisible()
  await snap(page, 'pub-09-contact')

  await page.getByLabel('위 내용을 확인했어요').check()
  // 최소 작성 시간(3초)보다 빨리 보내면 서버가 저장하지 않으므로 사람처럼 기다린다.
  await page.waitForTimeout(3100)
  await page.getByRole('button', { name: '보내기' }).click()
  await expect(page.getByRole('heading', { name: '접수했어요' })).toBeVisible()
  await expect(page.getByText('결과를 메일로 알려 드려요.')).toBeVisible()

  await page.goto('/contact/verify?token=1.1.bad', { waitUntil: 'networkidle' })
  await page.getByRole('button', { name: '본인 확인하기' }).click()
  await expect(page.getByText('링크가 만료됐거나 올바르지 않아요.')).toBeVisible()
  await snap(page, 'pub-10-verify')
})
