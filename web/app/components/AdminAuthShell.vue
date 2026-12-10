<script setup lang="ts">
// 로그인 단계 화면의 틀(화면 설계서 ADM-00). 로그인은 계정 확인 → 패스키 확인 두 단계라 단계 표시를 둔다.
const props = defineProps<{
  title: string
  /** 지금 단계. 단계가 없는 화면(초대 확인 등)은 비운다. */
  step?: 1 | 2
}>()

const steps = [loginMessages.steps.account, loginMessages.steps.passkey]
</script>

<template>
  <div class="auth">
    <header class="auth-head">
      <p class="wordmark">{{ loginMessages.productName }}</p>
    </header>
    <main class="auth-main">
      <ol v-if="props.step" class="steps" aria-label="로그인 단계">
        <li
          v-for="(label, index) in steps"
          :key="label"
          :class="{ done: index + 1 < props.step, current: index + 1 === props.step }"
          :aria-current="index + 1 === props.step ? 'step' : undefined"
        >
          <span class="dot" aria-hidden="true">{{ index + 1 }}</span>
          {{ label }}
        </li>
      </ol>
      <h1 class="auth-title">{{ props.title }}</h1>
      <slot />
    </main>
  </div>
</template>

<style scoped>
.auth {
  min-height: 100dvh;
  display: grid;
  grid-template-rows: auto 1fr;
  background: linear-gradient(var(--c-accent) 0 6px, transparent 6px);
}

.auth-head {
  padding: 22px 20px 0;
  max-width: 440px;
  width: 100%;
  margin: 0 auto;
}

.wordmark {
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--c-accent);
}

.auth-main {
  width: 100%;
  max-width: 440px;
  margin: 0 auto;
  padding: 40px 20px 48px;
  display: grid;
  align-content: start;
  gap: 20px;
}

.auth-title {
  font-size: 28px;
  line-height: 1.3;
  letter-spacing: -0.02em;
}

.steps {
  display: flex;
  gap: 18px;
  margin: 0;
  padding: 0;
  list-style: none;
  color: var(--c-muted);
  font-size: 14px;
}

.steps li {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dot {
  display: inline-grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 1.5px solid var(--c-line);
  font-size: 13px;
  font-weight: 700;
}

.steps .current {
  color: var(--c-ink);
  font-weight: 700;
}

.steps .current .dot {
  background: var(--c-accent);
  border-color: var(--c-accent);
  color: var(--c-accent-ink);
}

.steps .done .dot {
  border-color: var(--c-accent);
  color: var(--c-accent);
}

@media (min-width: 768px) {
  .auth {
    background: linear-gradient(var(--c-accent) 0 6px, transparent 6px), var(--c-surface);
  }

  .auth-main {
    align-self: start;
    margin-top: 48px;
    padding: 40px 36px 44px;
    background: var(--c-bg);
    border: 1px solid var(--c-line);
    border-radius: 14px;
  }
}
</style>
