<script setup lang="ts">
// ADM-01 관리자 첫 화면(FR-ADMIN-01). 오늘 할 일 숫자와 서비스 수준을 한 번에 읽는다. 숫자를 누르면 그 일을 하는 화면으로 간다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: loginMessages.productName })

type PasskeyList = Schemas['PasskeyList']
type Todo = Schemas['TodoCounts']

const { me } = useAdminMe()
const can = useCan()
const passkeyCount = ref<number | null>(null)
const dashboard = ref<Schemas['Dashboard'] | null>(null)
const message = ref('')

// 순서는 급한 일부터(기한 넘긴 개인정보 요청 → 문의 → 폐업 확인 → 입력 → 정비).
const TODO: { key: keyof Todo; label: string; to: string }[] = [
  { key: 'overduePrivacy', label: '기한 넘긴 개인정보 요청', to: '/admin/inquiries' },
  { key: 'overdueInquiries', label: '기한 넘긴 문의', to: '/admin/inquiries' },
  { key: 'closureCandidates', label: '폐업 확인할 가게', to: '/admin/places?status=closed' },
  { key: 'intakeWaiting', label: '입력 대기 영상', to: '/admin/intake' },
  { key: 'licenseCandidates', label: '인허가 연결 후보', to: '/admin/places/license-candidates' },
  { key: 'staleVerifications', label: '180일 넘게 확인 안 한 가게', to: '/admin/places' },
  { key: 'brokenLinks', label: '비공개·삭제된 영상', to: '/admin/media' },
  { key: 'failedJobs', label: '실패한 정기 작업', to: '/admin/jobs' },
  { key: 'failedMails', label: '보내지 못한 메일', to: '/admin/mail?status=failed' },
]

function percent(value: number | null | undefined): string {
  return value === null || value === undefined ? '자료 없음' : `${Math.round(value * 100)}%`
}

onMounted(async () => {
  const [passkeys, summary] = await Promise.allSettled([
    apiGet<PasskeyList>('/api/v1/admin/me/passkeys'),
    can('dashboard.read') ? apiGet<Schemas['Dashboard']>('/api/v1/admin/dashboard') : null,
  ])
  // 패스키 안내는 못 보여 줘도 첫 화면은 그대로 쓴다.
  passkeyCount.value = passkeys.status === 'fulfilled' ? passkeys.value.items.length : null
  if (summary.status === 'fulfilled') dashboard.value = summary.value
  else message.value = problemText(summary.reason)
})
</script>

<template>
  <div v-if="me" class="adm-page">
    <h1>{{ loginMessages.home.title }}, {{ me.nickname }}님</h1>
    <!-- POL-AUTH-06 ①: 패스키가 하나뿐이면 추가 등록을 안내한다. -->
    <div v-if="passkeyCount === 1" class="notice" role="status">
      {{ loginMessages.home.onePasskey }}
    </div>
    <ProblemNotice v-if="message" :message="message" />

    <template v-if="dashboard">
      <section class="adm-section" aria-labelledby="todo-title">
        <h2 id="todo-title">오늘 할 일</h2>
        <ul class="adm-todo">
          <li
            v-for="item in TODO"
            :key="item.key"
            :class="{ done: dashboard.todo[item.key] === 0 }"
          >
            <NuxtLink :to="item.to">
              <span>{{ item.label }}</span>
              <strong>{{ dashboard.todo[item.key] }}</strong>
            </NuxtLink>
          </li>
        </ul>
      </section>

      <section class="adm-section" aria-labelledby="sla-title">
        <h2 id="sla-title">서비스 수준 <small class="adm-hint">최근 28일</small></h2>
        <dl class="adm-dl">
          <dt>새 영상 48시간 안 공개</dt>
          <dd>
            {{ percent(dashboard.serviceLevels.newVideoOnTime) }}
            <small class="adm-hint">목표 90%</small>
          </dd>
          <dt>문의 기한 안 처리</dt>
          <dd>
            {{ percent(dashboard.serviceLevels.inquiryOnTime) }}
            <small class="adm-hint">목표 90%</small>
          </dd>
          <dt>폐업 확인 3일 넘김</dt>
          <dd>
            {{ dashboard.serviceLevels.closureOverdue }}곳 <small class="adm-hint">목표 0</small>
          </dd>
          <dt>확인 180일 넘은 가게 비율</dt>
          <dd>{{ percent(dashboard.serviceLevels.staleRatio) }}</dd>
          <dt>가게 페이지 조회</dt>
          <dd>{{ dashboard.metrics.placeViews.toLocaleString('ko-KR') }}</dd>
          <dt>길찾기·예약 클릭</dt>
          <dd>
            {{ dashboard.metrics.actionClicks.toLocaleString('ko-KR') }}
            <small class="adm-hint">조회 대비 {{ percent(dashboard.metrics.actionRatio) }}</small>
          </dd>
        </dl>
      </section>
    </template>

    <dl class="adm-dl">
      <dt>{{ loginMessages.home.role }}</dt>
      <dd>{{ me.role.name }}</dd>
    </dl>
  </div>
</template>
