<script setup lang="ts">
// 관리자 화면 틀(화면 설계서 4.1). 데스크톱은 왼쪽 메뉴, 휴대폰은 위쪽 가로 메뉴. 권한 없는 메뉴는 숨기고, 서버도 요청마다 확인한다.
const { me } = useAdminMe()
const route = useRoute()
const loggingOut = ref(false)
const message = ref('')

const MENU = [
  { to: '/admin', label: '홈', permission: null },
  { to: '/admin/intake', label: '입력 대기열', permission: 'intake.read' },
  { to: '/admin/media', label: '콘텐츠', permission: 'media.read' },
  { to: '/admin/places', label: '가게', permission: 'place.read' },
  { to: '/admin/catalog', label: '출연자·채널', permission: 'person.read' },
  { to: '/admin/inquiries', label: '문의·제보', permission: 'inquiry.read' },
  { to: '/admin/mail', label: '메일 발송', permission: 'mail.read' },
  { to: '/admin/jobs', label: '정기 작업', permission: 'job.read' },
] as const

const menu = computed(() =>
  MENU.filter((item) => !item.permission || me.value?.permissions.includes(item.permission)),
)

function isCurrent(to: string): boolean {
  return to === '/admin' ? route.path === '/admin' : route.path.startsWith(to)
}

async function logout() {
  loggingOut.value = true
  message.value = ''
  try {
    await apiPost('/api/logout')
    me.value = null
    await navigateTo('/admin/login', { replace: true })
  } catch (error) {
    message.value = problemText(error)
  } finally {
    loggingOut.value = false
  }
}
</script>

<template>
  <div class="adm">
    <aside class="adm-side">
      <NuxtLink to="/admin" class="adm-brand">{{ loginMessages.productName }}</NuxtLink>
      <nav aria-label="관리 메뉴">
        <ul class="adm-menu">
          <li v-for="item in menu" :key="item.to">
            <NuxtLink :to="item.to" :aria-current="isCurrent(item.to) ? 'page' : undefined">
              {{ item.label }}
            </NuxtLink>
          </li>
        </ul>
      </nav>
      <div class="adm-me">
        <span v-if="me">{{ me.nickname }} · {{ me.role.name }}</span>
        <button type="button" class="adm-link" :disabled="loggingOut" @click="logout">
          {{ loginMessages.home.logout }}
        </button>
      </div>
    </aside>
    <main class="adm-main">
      <ProblemNotice v-if="message" :message="message" />
      <slot />
    </main>
  </div>
</template>
