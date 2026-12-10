<script setup lang="ts">
// 첫 패스키 만들기(FR-AUTH-02). 소셜 로그인만 한 운영자가 패스키가 없을 때 온다. 만든 뒤 그 패스키로 2단계 확인을 한다.
useHead({ title: `${loginMessages.register.title} | ${loginMessages.productName}` })

const LABEL_MAX = 50

const supported = ref(true)
const label = ref<string>(loginMessages.register.labelDefault)
const labelError = ref(false)
const working = ref(false)
const message = ref('')
const traceId = ref<string | null>(null)

onMounted(() => {
  supported.value = passkeySupported()
})

async function register() {
  const trimmed = label.value.trim()
  labelError.value = trimmed.length < 1 || trimmed.length > LABEL_MAX
  if (labelError.value) return

  working.value = true
  message.value = ''
  traceId.value = null
  try {
    const options = await apiPost<PublicKeyCredentialCreationOptionsJSON>(
      '/api/v1/admin/me/passkeys:createOptions',
    )
    const credential = await createPasskey(options)
    await apiPost('/api/v1/admin/me/passkeys', { label: trimmed, credential })
    await useAdminMe().load()
    await navigateTo('/admin/login/passkey', { replace: true })
  } catch (error) {
    if (error instanceof ApiProblem && error.status === 401) {
      await navigateTo({ path: '/admin/login', query: { error: 'expired' } }, { replace: true })
      return
    }
    message.value = isCancelled(error)
      ? loginMessages.register.cancelled
      : loginMessages.register.failed
    traceId.value = error instanceof ApiProblem ? error.traceId : null
  } finally {
    working.value = false
  }
}
</script>

<template>
  <AdminAuthShell :title="loginMessages.register.title" :step="2">
    <p class="muted">{{ loginMessages.register.lead }}</p>
    <ProblemNotice v-if="!supported" :message="loginMessages.unsupported" />
    <form v-else class="stack" novalidate @submit.prevent="register">
      <div class="field">
        <label for="passkey-label">{{ loginMessages.register.label }}</label>
        <input
          id="passkey-label"
          v-model="label"
          class="input"
          type="text"
          :maxlength="LABEL_MAX"
          autocomplete="off"
          aria-describedby="passkey-label-hint"
          :aria-invalid="labelError"
        />
        <p id="passkey-label-hint" class="field-hint">
          {{ labelError ? loginMessages.register.labelInvalid : loginMessages.register.labelHint }}
        </p>
      </div>
      <ProblemNotice v-if="message" :message="message" :trace-id="traceId" />
      <button type="submit" class="btn btn-primary" :disabled="working">
        {{ working ? loginMessages.register.working : loginMessages.register.action }}
      </button>
    </form>
  </AdminAuthShell>
</template>
