<script setup lang="ts">
// 초대 링크(/admin/invite#토큰)로 들어온 화면(결정 기록 0022). 토큰을 확인해 세션에 두고, 소셜 로그인으로 등록을 마친다.
useHead({ title: `${loginMessages.invite.title} | ${loginMessages.productName}` })

type State = 'checking' | 'ready' | 'invalid' | 'missing' | 'rateLimited' | 'error'
const state = ref<State>('checking')
const traceId = ref<string | null>(null)

async function claim(token: string) {
  state.value = 'checking'
  try {
    await publicPost('/api/v1/admin-invitations:claim', { token })
    state.value = 'ready'
  } catch (error) {
    const problem = error instanceof ApiProblem ? error : null
    traceId.value = problem?.traceId ?? null
    if (isRateLimited(error)) {
      state.value = 'rateLimited'
    } else {
      state.value = problem?.code === 'INVITATION_INVALID' ? 'invalid' : 'error'
    }
  }
}

/** 초대 토큰 형식(256비트 base64url 43자, 결정 기록 0022). 형식이 다르면 링크가 잘린 것으로 본다. */
const TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/

let token = ''

onMounted(() => {
  token = window.location.hash.slice(1)
  // 토큰이 방문 기록·화면 공유에 남지 않도록 주소에서 바로 지운다.
  history.replaceState(history.state, '', window.location.pathname)
  if (!TOKEN_PATTERN.test(token)) {
    state.value = 'missing'
    return
  }
  void claim(token)
})
</script>

<template>
  <AdminAuthShell :title="loginMessages.invite.title">
    <p v-if="state === 'checking'" class="muted" role="status">
      {{ loginMessages.invite.checking }}
    </p>
    <template v-else-if="state === 'ready'">
      <div class="notice" role="status">{{ loginMessages.invite.ready }}</div>
      <SocialLoginButtons />
    </template>
    <ProblemNotice v-else-if="state === 'invalid'" :message="loginMessages.invite.invalid" />
    <ProblemNotice v-else-if="state === 'missing'" :message="loginMessages.invite.missing" />
    <template v-else>
      <ProblemNotice
        :message="
          state === 'rateLimited' ? loginMessages.common.rateLimited : loginMessages.common.error
        "
        :trace-id="traceId"
      />
      <button type="button" class="btn btn-secondary" @click="claim(token)">
        {{ loginMessages.common.retry }}
      </button>
    </template>
  </AdminAuthShell>
</template>
