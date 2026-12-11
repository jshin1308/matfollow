<script setup lang="ts">
// ADM-00 로그인 2단계: 등록한 패스키로 확인해 세션을 두 요소로 올린다(결정 기록 0020).
useHead({ title: `${loginMessages.verify.title} | ${loginMessages.productName}` })

/** 이 횟수만큼 실패하면 세션을 끝내고 처음부터 로그인하게 한다(ADM-00). 화면의 안내일 뿐이고, 서버 쪽 시도 제한은 TC-AUTH-012에서 따로 한다. */
const MAX_FAILURES = 5

const supported = ref(true)
const working = ref(false)
const failures = ref(0)
const message = ref('')
const traceId = ref<string | null>(null)

onMounted(() => {
  supported.value = passkeySupported()
})

async function verify() {
  working.value = true
  message.value = ''
  traceId.value = null
  try {
    const options = await apiPost<PublicKeyCredentialRequestOptionsJSON>(
      '/api/webauthn/authenticate/options',
    )
    const credential = await getPasskey(options)
    await apiPost('/api/login/webauthn', credential)
    await useAdminMe().load()
    await navigateTo(takeNext(), { replace: true })
  } catch (error) {
    await fail(error)
  } finally {
    working.value = false
  }
}

async function fail(error: unknown) {
  if (error instanceof ApiProblem && error.status === 401 && error.code !== 'PASSKEY_REJECTED') {
    // 세션이 끝났다. 처음부터 로그인한다.
    await navigateTo({ path: '/admin/login', query: { error: 'expired' } }, { replace: true })
    return
  }
  if (isRateLimited(error)) {
    // 요청 제한은 패스키 실패로 세지 않는다.
    message.value = loginMessages.common.rateLimited
    return
  }
  if (isCancelled(error)) {
    message.value = loginMessages.verify.cancelled
    return
  }
  failures.value += 1
  if (failures.value >= MAX_FAILURES) {
    await logoutQuietly()
    await navigateTo(
      { path: '/admin/login', query: { error: 'too_many_attempts' } },
      { replace: true },
    )
    return
  }
  message.value = loginMessages.verify.failed
  traceId.value = error instanceof ApiProblem ? error.traceId : null
}

async function logoutQuietly() {
  try {
    await apiPost('/api/logout')
  } catch {
    // 이미 끝난 세션이면 그대로 로그인 화면으로 간다.
  }
}
</script>

<template>
  <AdminAuthShell :title="loginMessages.verify.title" :step="2">
    <p class="muted">{{ loginMessages.verify.lead }}</p>
    <ProblemNotice v-if="!supported" :message="loginMessages.unsupported" />
    <template v-else>
      <ProblemNotice v-if="message" :message="message" :trace-id="traceId" />
      <button type="button" class="btn btn-primary" :disabled="working" @click="verify">
        {{ working ? loginMessages.verify.working : loginMessages.verify.action }}
      </button>
    </template>
    <p class="muted">{{ loginMessages.verify.lost }}</p>
  </AdminAuthShell>
</template>
