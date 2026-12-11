// robots.txt(FR-SEO-06). 검색 결과·영상 링크 찾기·저장·관리자·API 주소는 검색엔진이 긁지 않게 하고 sitemap을 알린다.
export default defineEventHandler((event) => {
  const { public: pub } = useRuntimeConfig(event)
  setHeader(event, 'Content-Type', 'text/plain; charset=utf-8')
  return [
    'User-agent: *',
    'Disallow: /search',
    'Disallow: /find',
    'Disallow: /saved',
    'Disallow: /admin',
    'Disallow: /api/',
    '',
    `Sitemap: ${new URL('/sitemap.xml', pub.siteUrl).toString()}`,
    '',
  ].join('\n')
})
