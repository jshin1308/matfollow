// 관리자 로그인 화면 문구(화면 설계서 ADM-00, 1.3 문구). 화면 문구는 이 파일에 모은다.
export const loginMessages = {
  productName: '맛팔로우 관리',
  steps: { account: '계정 확인', passkey: '패스키 확인' },
  login: {
    title: '운영자 로그인',
    lead: '운영자로 등록된 계정만 들어올 수 있어요.',
    kakao: '카카오로 로그인',
    google: 'Google로 로그인',
    errors: {
      not_registered: '등록된 운영자 계정이 아니에요. 소유자에게 초대 링크를 받아 주세요.',
      invitation_invalid: '쓸 수 없는 초대예요. 소유자에게 새 초대 링크를 받아 주세요.',
      login_failed: '로그인하지 못했어요. 다시 시도해 주세요.',
      expired: '로그인 시간이 끝났어요. 다시 로그인해 주세요.',
      too_many_attempts: '패스키 확인에 여러 번 실패했어요. 처음부터 다시 로그인해 주세요.',
    } as Record<string, string>,
  },
  invite: {
    title: '운영자 초대',
    checking: '초대 링크를 확인하고 있어요.',
    ready: '초대를 확인했어요. 운영자로 쓸 계정으로 로그인하면 등록이 끝나요.',
    invalid:
      '쓸 수 없는 초대예요. 이미 쓰였거나, 취소됐거나, 7일이 지났어요. 소유자에게 새 링크를 받아 주세요.',
    missing: '초대 링크가 잘렸어요. 받은 링크 전체를 다시 열어 주세요.',
  },
  verify: {
    title: '패스키로 확인',
    lead: '이 기기나 휴대폰에 저장한 패스키로 본인임을 확인해요.',
    action: '패스키로 확인',
    working: '확인하는 중…',
    cancelled: '확인이 취소됐어요. 다시 시도해 주세요.',
    failed: '패스키를 확인하지 못했어요. 다른 기기에 저장한 패스키로도 확인할 수 있어요.',
    lost: '패스키를 모두 잃었다면 다른 소유자에게 패스키 초기화를 요청하세요.',
  },
  register: {
    title: '패스키 만들기',
    lead: '이 기기나 휴대폰에 패스키를 만들어요. 다음부터는 소셜 로그인 뒤 이 패스키로 확인해요.',
    label: '패스키 이름',
    labelHint: '어느 기기인지 알아볼 이름(1~50자). 예: 휴대폰, 회사 노트북',
    labelDefault: '이 기기',
    action: '패스키 만들기',
    working: '만드는 중…',
    cancelled: '패스키 만들기가 취소됐어요. 다시 시도해 주세요.',
    failed: '패스키를 만들지 못했어요. 다시 시도해 주세요.',
    labelInvalid: '패스키 이름을 1~50자로 적어 주세요.',
  },
  unsupported: '패스키를 지원하는 브라우저에서 열어 주세요.',
  home: {
    title: '반가워요',
    role: '역할',
    onePasskey: '패스키를 잃으면 들어올 수 없어요. 다른 기기에도 하나 더 등록해 두세요.',
    logout: '로그아웃',
  },
  common: {
    retry: '다시 시도',
    error: '요청을 처리하지 못했어요. 잠시 뒤 다시 시도해 주세요.',
    traceId: '문의할 때 알려 줄 번호',
  },
} as const
