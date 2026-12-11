import type { OpeningHour } from './publicApi'
import { formatClock } from './format'

// 영업시간 표와 영업 중 표시(화면 설계서 PUB-02, FR-PLACE-05). 가게 시간대 기준, 자정 넘김(closesNextDay)을 바르게 다룬다.

export const weekdayNames = ['', '월', '화', '수', '목', '금', '토', '일'] as const

interface LocalNow {
  weekday: number // ISO 1=월 ~ 7=일
  minutes: number // 0시부터 지난 분
}

const isoWeekday: Record<string, number> = {
  Mon: 1,
  Tue: 2,
  Wed: 3,
  Thu: 4,
  Fri: 5,
  Sat: 6,
  Sun: 7,
}

/** 가게 시간대의 지금 요일과 시각. */
export function localNow(timeZone: string, now: Date = new Date()): LocalNow {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    weekday: 'short',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(now)
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '0'
  return {
    weekday: isoWeekday[get('weekday')] ?? 1,
    minutes: Number(get('hour')) * 60 + Number(get('minute')),
  }
}

function toMinutes(value: string | null | undefined): number | null {
  if (!value) return null
  const [h, m] = value.split(':').map(Number)
  return h === undefined || m === undefined ? null : h * 60 + m
}

interface Span {
  open: number
  close: number
  closesAt: string
}

function spans(hours: OpeningHour[], weekday: number): Span[] {
  return hours
    .filter((h) => h.weekday === weekday && !h.dayOff)
    .flatMap((h) => {
      const open = toMinutes(h.opensAt)
      const close = toMinutes(h.closesAt)
      if (open === null || close === null) return []
      return [
        {
          open,
          close: h.closesNextDay ? close + 24 * 60 : close,
          closesAt: formatClock(h.closesAt),
        },
      ]
    })
    .sort((a, b) => a.open - b.open)
}

export type OpenState =
  { kind: 'open'; until: string } | { kind: 'soon'; opensAt: string } | { kind: 'closed' }

/** 지금 영업 중인지. 영업시간이 없으면 null(화면이 영역을 숨김). */
export function openState(
  hours: OpeningHour[],
  timeZone: string,
  now: Date = new Date(),
): OpenState | null {
  if (hours.length === 0) return null
  const { weekday, minutes } = localNow(timeZone, now)
  const yesterday = weekday === 1 ? 7 : weekday - 1
  const late = spans(hours, yesterday).find((s) => minutes + 24 * 60 < s.close)
  if (late) return { kind: 'open', until: late.closesAt }
  const today = spans(hours, weekday)
  const current = today.find((s) => s.open <= minutes && minutes < s.close)
  if (current) return { kind: 'open', until: current.closesAt }
  const next = today.find((s) => s.open > minutes)
  if (next) {
    const h = String(Math.floor(next.open / 60)).padStart(2, '0')
    const m = String(next.open % 60).padStart(2, '0')
    return { kind: 'soon', opensAt: `${h}:${m}` }
  }
  return { kind: 'closed' }
}

export interface DayRow {
  weekday: number
  label: string
  text: string
  today: boolean
}

/** 오늘 요일부터 7일. 한 요일에 시간대가 여럿이면 쉼표로 잇는다. */
export function weekRows(hours: OpeningHour[], timeZone: string, now: Date = new Date()): DayRow[] {
  const { weekday: today } = localNow(timeZone, now)
  return Array.from({ length: 7 }, (_, i) => {
    const weekday = ((today - 1 + i) % 7) + 1
    const rows = hours.filter((h) => h.weekday === weekday)
    let text = '정보 없음'
    if (rows.some((h) => h.dayOff)) {
      text = '휴무'
    } else if (rows.length > 0) {
      text = rows
        .filter((h) => h.opensAt && h.closesAt)
        .sort((a, b) => (a.opensAt ?? '').localeCompare(b.opensAt ?? ''))
        .map(
          (h) =>
            `${formatClock(h.opensAt)}~${formatClock(h.closesAt)}${h.closesNextDay ? '(다음 날)' : ''}`,
        )
        .join(', ')
    }
    return { weekday, label: weekdayNames[weekday] ?? '', text, today: i === 0 }
  })
}

/** 표 아래에 보일 메모(브레이크 타임 등). 같은 문구는 한 번만. */
export function hourMemos(hours: OpeningHour[]): string[] {
  return [...new Set(hours.map((h) => h.memo).filter((m): m is string => Boolean(m)))]
}
