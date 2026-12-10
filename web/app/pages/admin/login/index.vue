<script setup lang="ts">
// ADM-00 로그인 1단계: 소셜 로그인으로 계정을 확인한다. 실패하면 API가 ?error=코드로 돌려보낸다.
useHead({ title: `${loginMessages.login.title} | ${loginMessages.productName}` })

const route = useRoute()
const errorCode = computed(() => (typeof route.query.error === 'string' ? route.query.error : ''))
const errorMessage = computed(() =>
  errorCode.value
    ? (loginMessages.login.errors[errorCode.value] ?? loginMessages.login.errors.login_failed)
    : '',
)

onMounted(() => {
  if (route.query.next !== undefined) {
    rememberNext(route.query.next)
  }
})
</script>

<template>
  <AdminAuthShell :title="loginMessages.login.title" :step="1">
    <p class="muted">{{ loginMessages.login.lead }}</p>
    <ProblemNotice v-if="errorMessage" :message="errorMessage" />
    <SocialLoginButtons />
  </AdminAuthShell>
</template>
