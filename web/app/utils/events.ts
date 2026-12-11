// 행동 로그(설계 문서 F-18, FR-EVT-01~04). 기기에 둔 무작위 익명 ID만 쓰고 IP·위치는 보내지 않는다.
// 10건마다 또는 페이지를 떠날 때(visibilitychange → hidden) sendBeacon으로 한 번에 보낸다.

export type EventType =
  | 'page_view'
  | 'place_view'
  | 'video_play'
  | 'directions_click'
  | 'booking_click'
  | 'share_click'
  | 'search'
  | 'search_zero'
  | 'find_lookup'
  | 'save_place'

export type Entry = 'search' | 'video_link' | 'map' | 'share' | 'direct'

interface QueuedEvent {
  type: EventType
  occurredAt: string
  placeId?: string
  entry?: Entry
  props?: Record<string, string | number | boolean>
}

const ANON_STORAGE_NAME = 'mf.anon.v1'
const FLUSH_SIZE = 10
const queue: QueuedEvent[] = []

function anonId(): string | undefined {
  try {
    let id = localStorage.getItem(ANON_STORAGE_NAME)
    if (!id) {
      id = crypto.randomUUID()
      localStorage.setItem(ANON_STORAGE_NAME, id)
    }
    return id
  } catch {
    return undefined
  }
}

function device(): 'mobile' | 'tablet' | 'desktop' {
  if (!matchMedia('(pointer: coarse)').matches) return 'desktop'
  return Math.min(screen.width, screen.height) >= 768 ? 'tablet' : 'mobile'
}

/** 모인 행동을 보낸다. 실패해도 화면에는 알리지 않는다(FR-EVT-04). */
export function flushEvents() {
  if (queue.length === 0 || typeof navigator.sendBeacon !== 'function') return
  const events = queue.splice(0, queue.length)
  const body = JSON.stringify({ anonId: anonId(), device: device(), events })
  // text/plain은 CORS 사전 요청 없이 보내지는 형식이라 sendBeacon이 그대로 보낸다(API 명세서 8.4).
  navigator.sendBeacon('/api/v1/events', new Blob([body], { type: 'text/plain' }))
}

/** 행동 하나를 모은다. 서버 렌더링 중에는 아무것도 하지 않는다. */
export function trackEvent(type: EventType, detail: Omit<QueuedEvent, 'type' | 'occurredAt'> = {}) {
  if (import.meta.server) return
  queue.push({ type, occurredAt: new Date().toISOString(), ...detail })
  if (queue.length >= FLUSH_SIZE) flushEvents()
}
