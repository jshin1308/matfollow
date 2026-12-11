<script setup lang="ts">
// 관리자 첫 화면. 두 요소 로그인을 마친 운영자만 온다(전역 미들웨어). 오늘 할 일 숫자는 대시보드(ADM-01)에서 더한다.
import type { components } from '~/types/api'

definePageMeta({ layout: 'admin' })
useHead({ title: loginMessages.productName })

type PasskeyList = components['schemas']['PasskeyList']

const { me } = useAdminMe()
const passkeyCount = ref<number | null>(null)

onMounted(async () => {
  try {
    const list = await apiGet<PasskeyList>('/api/v1/admin/me/passkeys')
    passkeyCount.value = list.items.length
  } catch {
    // 안내만 못 보여 줄 뿐 첫 화면은 그대로 쓴다.
    passkeyCount.value = null
  }
})
</script>

<template>
  <div v-if="me" class="adm-page">
    <h1>{{ loginMessages.home.title }}, {{ me.nickname }}님</h1>
    <dl class="adm-dl">
      <dt>{{ loginMessages.home.role }}</dt>
      <dd>{{ me.role.name }}</dd>
    </dl>
    <!-- POL-AUTH-06 ①: 패스키가 하나뿐이면 추가 등록을 안내한다. -->
    <div v-if="passkeyCount === 1" class="notice" role="status">
      {{ loginMessages.home.onePasskey }}
    </div>
  </div>
</template>
