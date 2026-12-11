import type { PlaceSummary } from '~/utils/publicApi'

// 기기 저장(가 볼 곳·다녀옴). 서버에 보내지 않고 이 브라우저의 localStorage에만 둔다(FR-SAVE-01, POL-PRIV-08).

export type SavedList = 'want' | 'visited'

export interface SavedPlace {
  publicId: string
  slug: string
  name: string
  list: SavedList
  savedAt: string
}

const SAVED_STORAGE_NAME = 'mf.saved.v1'
/** 기기당 저장 한도(화면 설계서 PUB-08 제안값). */
export const SAVED_LIMIT = 500

function read(): SavedPlace[] {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(SAVED_STORAGE_NAME) ?? '[]')
    if (!Array.isArray(parsed)) return []
    return parsed.filter(
      (p): p is SavedPlace =>
        typeof p?.publicId === 'string' &&
        typeof p?.slug === 'string' &&
        typeof p?.name === 'string' &&
        (p?.list === 'want' || p?.list === 'visited') &&
        typeof p?.savedAt === 'string',
    )
  } catch {
    return []
  }
}

export function useSaved() {
  // 서버 렌더링 때는 빈 목록이다. 화면이 붙은 뒤(onMounted) 기기 저장소에서 읽는다.
  const saved = useState<SavedPlace[]>('saved-places', () => [])
  const loaded = useState('saved-loaded', () => false)

  onMounted(() => {
    if (!loaded.value) {
      saved.value = read()
      loaded.value = true
    }
  })

  function write(next: SavedPlace[]) {
    saved.value = next
    localStorage.setItem(SAVED_STORAGE_NAME, JSON.stringify(next))
  }

  function find(publicId: string): SavedPlace | undefined {
    return saved.value.find((p) => p.publicId === publicId)
  }

  /** 가 볼 곳에 더한다. 한도를 넘으면 false. */
  function add(place: Pick<PlaceSummary, 'publicId' | 'slug' | 'name'>): boolean {
    if (find(place.publicId)) return true
    if (saved.value.length >= SAVED_LIMIT) return false
    write([
      {
        publicId: place.publicId,
        slug: place.slug,
        name: place.name,
        list: 'want',
        savedAt: new Date().toISOString(),
      },
      ...saved.value,
    ])
    return true
  }

  function remove(publicId: string): SavedPlace | undefined {
    const removed = find(publicId)
    write(saved.value.filter((p) => p.publicId !== publicId))
    return removed
  }

  /** 지운 항목이나 옮기기 전 항목을 그대로 되돌린다(되돌리기 토스트). */
  function restore(place: SavedPlace) {
    write([place, ...saved.value.filter((p) => p.publicId !== place.publicId)])
  }

  function move(publicId: string, list: SavedList) {
    write(saved.value.map((p) => (p.publicId === publicId ? { ...p, list } : p)))
  }

  return { saved, find, add, remove, restore, move }
}
