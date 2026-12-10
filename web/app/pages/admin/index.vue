<script setup lang="ts">
// 관리자 첫 화면. 두 요소 로그인을 마친 운영자만 온다(전역 미들웨어). 운영 메뉴는 다음 마일스톤에서 더한다.
import type { components } from '~/types/api'

useHead({ title: loginMessages.productName })

type PasskeyList = components['schemas']['PasskeyList']

const { me } = useAdminMe()
const passkeyCount = ref<number | null>(null)
const loggingOut = ref(false)
const message = ref('')

onMounted(async () => {
  try {
    const list = await apiGet<PasskeyList>('/api/v1/admin/me/passkeys')
    passkeyCount.value = list.items.length
  } catch {
    // 안내만 못 보여 줄 뿐 첫 화면은 그대로 쓴다.
    passkeyCount.value = null
  }
})

async function logout() {
  loggingOut.value = true
  message.value = ''
  try {
    await apiPost('/api/logout')
    me.value = null
    await navigateTo('/admin/login', { replace: true })
  } catch {
    message.value = loginMessages.common.error
  } finally {
    loggingOut.value = false
  }
}
</script>

<template>
  <div class="home">
    <header class="home-head">
      <p class="wordmark">{{ loginMessages.productName }}</p>
      <button type="button" class="btn btn-secondary logout" :disabled="loggingOut" @click="logout">
        {{ loginMessages.home.logout }}
      </button>
    </header>
    <main v-if="me" class="home-main">
      <h1>{{ loginMessages.home.title }}, {{ me.nickname }}님</h1>
      <dl class="profile">
        <dt>{{ loginMessages.home.role }}</dt>
        <dd>{{ me.role.name }}</dd>
      </dl>
      <!-- POL-AUTH-06 ①: 패스키가 하나뿐이면 추가 등록을 안내한다. -->
      <div v-if="passkeyCount === 1" class="notice" role="status">
        {{ loginMessages.home.onePasskey }}
      </div>
      <ProblemNotice v-if="message" :message="message" />
    </main>
  </div>
</template>

<style scoped>
.home {
  min-height: 100dvh;
  border-top: 6px solid var(--c-accent);
}

.home-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  max-width: 960px;
  margin: 0 auto;
  padding: 14px 20px;
  border-bottom: 1px solid var(--c-line);
}

.wordmark {
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--c-accent);
}

.logout {
  width: auto;
  min-height: 44px;
}

.home-main {
  display: grid;
  gap: 20px;
  max-width: 960px;
  margin: 0 auto;
  padding: 32px 20px;
}

h1 {
  font-size: 26px;
  line-height: 1.3;
  letter-spacing: -0.02em;
}

.profile {
  display: flex;
  gap: 12px;
  margin: 0;
}

.profile dt {
  color: var(--c-muted);
}

.profile dd {
  margin: 0;
  font-weight: 600;
}
</style>
