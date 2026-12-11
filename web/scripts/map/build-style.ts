import { mkdir, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { parseArgs } from 'node:util'
import { buildStyle, fontstacks, type Flavor } from './style.ts'

// 지도 묶음의 스타일 JSON(밝은·어두운)을 만든다(결정 기록 0033). infra/map/build-bundle.sh가 부른다.
//   node scripts/map/build-style.ts --base-url https://www.matfollow.com/map --tiles korea-20261210.pmtiles --out ../out/map
// --fontstacks를 주면 파일을 쓰지 않고 스타일이 쓰는 글꼴 묶음 이름을 한 줄에 하나씩 내보낸다.

const { values } = parseArgs({
  options: {
    'base-url': { type: 'string' },
    tiles: { type: 'string' },
    out: { type: 'string' },
    fontstacks: { type: 'boolean', default: false },
  },
})

const baseUrl = values['base-url']
const tilesFile = values.tiles
if (!baseUrl || !tilesFile || (!values.out && !values.fontstacks)) {
  console.error(
    '사용법: build-style.ts --base-url URL --tiles korea-YYYYMMDD.pmtiles (--out DIR | --fontstacks)',
  )
  process.exit(2)
}

const flavors: Flavor[] = ['light', 'dark']
const styles = flavors.map((flavor) => ({
  flavor,
  style: buildStyle({ baseUrl, tilesFile, flavor }),
}))

if (values.fontstacks) {
  const names = new Set(styles.flatMap(({ style }) => fontstacks(style)))
  console.log([...names].sort().join('\n'))
} else if (values.out) {
  const dir = join(values.out, 'styles')
  await mkdir(dir, { recursive: true })
  for (const { flavor, style } of styles) {
    await writeFile(join(dir, `${flavor}.json`), `${JSON.stringify(style)}\n`)
  }
}
