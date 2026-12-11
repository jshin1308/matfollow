import { h, type VNode } from 'vue'

// 운영 문서(약관·방침·공지)의 마크다운을 v-html 없이 Vue 노드로 그린다(결정 기록 0007: v-html 금지).
// 운영자가 쓰는 문서라 필요한 문법만 받는다: #·##·### 제목, - 또는 1. 목록, 빈 줄로 나눈 문단, **굵게**, [글](https 주소).
// 그 밖의 표기는 글자 그대로 보인다. 링크는 https와 같은 사이트 경로(/로 시작)만 만든다.

const INLINE = /\*\*(.+?)\*\*|\[([^\]]+)\]\(([^)\s]+)\)/g

function inline(text: string): (string | VNode)[] {
  const out: (string | VNode)[] = []
  let last = 0
  for (const match of text.matchAll(INLINE)) {
    const index = match.index ?? 0
    if (index > last) out.push(text.slice(last, index))
    if (match[1] !== undefined) {
      out.push(h('strong', match[1]))
    } else {
      const label = match[2] ?? ''
      const href = match[3] ?? ''
      const safe = /^https:\/\//i.test(href) || /^\/(?!\/)/.test(href)
      out.push(
        safe ? h('a', { href, rel: href.startsWith('/') ? undefined : 'noopener' }, label) : label,
      )
    }
    last = index + match[0].length
  }
  if (last < text.length) out.push(text.slice(last))
  return out
}

export function renderMarkdown(source: string): VNode[] {
  const nodes: VNode[] = []
  const blocks = source
    .replace(/\r\n?/g, '\n')
    .replace(/^(#{1,3}\s.*)$/gm, '\n$1\n')
    .split(/\n{2,}/)
  for (const block of blocks) {
    const lines = block.split('\n').filter((l) => l.trim() !== '')
    if (lines.length === 0) continue
    const first = lines[0] ?? ''
    const heading = /^(#{1,3})\s+(.*)$/.exec(first)
    if (heading && lines.length === 1) {
      // 페이지 h1은 문서 이름이므로 # 제목은 h2부터 쓴다.
      const level = Math.min((heading[1]?.length ?? 1) + 1, 4)
      nodes.push(h(`h${level}`, inline(heading[2] ?? '')))
    } else if (lines.every((l) => /^\s*[-*]\s+/.test(l))) {
      nodes.push(
        h(
          'ul',
          lines.map((l) => h('li', inline(l.replace(/^\s*[-*]\s+/, '')))),
        ),
      )
    } else if (lines.every((l) => /^\s*\d+\.\s+/.test(l))) {
      nodes.push(
        h(
          'ol',
          lines.map((l) => h('li', inline(l.replace(/^\s*\d+\.\s+/, '')))),
        ),
      )
    } else {
      const children: (string | VNode)[] = []
      lines.forEach((line, i) => {
        if (i > 0) children.push(h('br'))
        children.push(...inline(line))
      })
      nodes.push(h('p', children))
    }
  }
  return nodes
}
