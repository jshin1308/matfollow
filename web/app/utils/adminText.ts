// 관리자 화면의 상태 이름과 작은 도우미(화면 설계서 5장, 용어집). 코드 값은 서버 그대로 두고 보이는 이름만 여기서 정한다.
import type { components } from '~/types/api'

export type Schemas = components['schemas']

export const adminLabels = {
  intake: { waiting: '대기', in_progress: '입력 중', published: '공개함', skipped: '제외' },
  media: { draft: '입력 중', done: '입력 끝', skipped: '제외' },
  visit: { draft: '초안', published: '공개', skipped: '제외', unlinked: '해제' },
  link: { ok: '정상', private: '비공개', removed: '삭제됨', platform_ended: '서비스 종료' },
  place: { open: '영업 중', closed: '폐업', unknown: '모름' },
  placeSource: { license: '인허가', manual: '직접 등록' },
  inquiry: { new: '새 문의', in_progress: '처리 중', done: '완료', rejected: '반려' },
  privacy: { access: '열람', correction: '정정', deletion: '삭제', suspension: '처리정지' },
  requester: { visitor: '방문자', owner: '업주' },
  mail: { queued: '보낼 차례', sent: '보냄', failed: '실패' },
  restriction: { ranking_excluded: '순위 제외', reviews_closed: '리뷰 닫기', hidden: '숨김' },
  job: {
    license: '인허가 동기화',
    juso: '주소 좌표',
    map_tiles: '지도 타일',
    backup: '백업',
    link_check: '링크 점검',
  },
  jobStatus: { running: '도는 중', ok: '성공', failed: '실패' },
  weekday: ['', '월', '화', '수', '목', '금', '토', '일'],
  linkService: {
    kakao_map: '카카오맵',
    naver_map: '네이버 지도',
    google_maps: 'Google 지도',
    naver_booking: '네이버 예약',
    catchtable: '캐치테이블',
    baemin: '배달의민족',
    coupangeats: '쿠팡이츠',
    website: '공식 홈페이지',
    instagram: '인스타그램',
  },
} as const

/** 상태 코드의 보이는 이름. 모르는 값은 코드 그대로. */
export function label(group: Record<string, string>, code: string | null | undefined): string {
  if (!code) return ''
  return group[code] ?? code
}

const dateTime = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul',
  month: 'numeric',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

/** 서울 시각으로 "12. 11. 14:05". */
export function shortDateTime(value: string | null | undefined): string {
  return value ? dateTime.format(new Date(value)) : ''
}

/** 오늘 날짜(서울, YYYY-MM-DD). */
export function seoulToday(): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date())
}

/** "12:34"·"1:02:03"·"754" → 초. 형식이 틀리면 null. */
export function parseScene(text: string): number | null {
  const value = text.trim()
  if (!value) return null
  if (/^\d+$/.test(value)) return Number(value)
  const match = /^(?:(\d+):)?([0-5]?\d):([0-5]\d)$/.exec(value)
  if (!match) return null
  return Number(match[1] ?? 0) * 3600 + Number(match[2]) * 60 + Number(match[3])
}

/** 공통 코드(GET /api/v1/common-codes/{group}). 화면마다 한 번 읽는다. */
export function useCodes(group: string) {
  const codes = ref<Schemas['Code'][]>([])
  onMounted(async () => {
    try {
      codes.value = (await apiGet<Schemas['CommonCodes']>(`/api/v1/common-codes/${group}`)).items
    } catch {
      codes.value = []
    }
  })
  return codes
}

/** 관리자 권한 확인(메뉴·버튼 숨김용). 서버가 요청마다 다시 확인한다. */
export function useCan() {
  const { me } = useAdminMe()
  return (permission: string) => me.value?.permissions.includes(permission) ?? false
}
