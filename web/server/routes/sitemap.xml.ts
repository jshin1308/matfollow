// sitemap.xml(FR-SEO-04). 검색 노출 기준을 채운 가게·영상·출연자·지역 페이지만 API가 골라 준다.
// 주소는 대표 주소(NUXT_PUBLIC_SITE_URL)로 만들고, CDN이 5분 둔다.

interface Entry {
  kind: string
  id: string
  slug: string | null
  lastModified: string | null
}

function escapeXml(value: string): string {
  return value.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`)
}

function pathOf(entry: Entry): string | null {
  const name = encodeURIComponent(entry.slug ?? '')
  switch (entry.kind) {
    case 'place':
      return `/p/${entry.id}/${name}`
    case 'person':
      return `/c/${entry.id}/${name}`
    case 'media':
      return `/v/${entry.id}`
    case 'area':
      return `/area/${entry.id}/${encodeURIComponent((entry.slug ?? '').trim().replace(/\s+/g, '-'))}`
    default:
      return null
  }
}

export default defineEventHandler(async (event) => {
  const { apiBase, public: pub } = useRuntimeConfig(event)
  const { items } = await $fetch<{ items: Entry[] }>(`${apiBase}/v1/seo/sitemap-entries`)
  const urls = items
    .map((entry) => {
      const path = pathOf(entry)
      if (!path) return ''
      const loc = escapeXml(new URL(path, pub.siteUrl).toString())
      const lastmod = entry.lastModified
        ? `<lastmod>${escapeXml(entry.lastModified)}</lastmod>`
        : ''
      return `<url><loc>${loc}</loc>${lastmod}</url>`
    })
    .join('')
  setHeader(event, 'Content-Type', 'application/xml; charset=utf-8')
  setHeader(event, 'Cache-Control', 'public, s-maxage=300')
  return `<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">${urls}</urlset>`
})
