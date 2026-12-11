// 공개 페이지의 검색엔진·공유 장치(FR-SEO-02·03·05, FR-SHARE-02). canonical은 질의 없는 대표 주소다.

interface SiteSeo {
  title: string
  description: string
  path: string
  indexable?: boolean
  jsonLd?: Record<string, unknown> | Record<string, unknown>[]
}

/** JSON-LD를 script 안에 안전하게 넣는다. `<`를 이스케이프해 문서 속 `</script>`가 태그를 닫지 못하게 한다. */
export function jsonLdText(value: unknown): string {
  return JSON.stringify(value).replace(/</g, '\\u003c')
}

export function useSiteSeo(seo: SiteSeo) {
  const config = useRuntimeConfig()
  const url = new URL(seo.path, config.public.siteUrl).toString()
  useSeoMeta({
    title: seo.title,
    description: seo.description,
    ogTitle: seo.title,
    ogDescription: seo.description,
    ogType: 'website',
    ogUrl: url,
    ogSiteName: siteText.brand,
    ogLocale: 'ko_KR',
    robots: seo.indexable === false ? 'noindex' : undefined,
  })
  useHead({
    link: [{ rel: 'canonical', href: url }],
    script: seo.jsonLd ? [{ type: 'application/ld+json', innerHTML: jsonLdText(seo.jsonLd) }] : [],
  })
  return url
}
