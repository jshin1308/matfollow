<script setup lang="ts">
// 출연자 고르기(ADM-11 3단계, ADM-14 고정 출연자·대표 출연자). 이름으로 찾고, 없으면 그 이름으로 새로 만든다.
import type { Schemas } from '~/utils/adminText'

const props = defineProps<{ label: string; exclude?: string[] }>()
const emit = defineEmits<{ pick: [person: Schemas['PersonRef']] }>()

const can = useCan()
const q = ref('')
const results = ref<Schemas['Person'][]>([])
const message = ref('')
let timer: ReturnType<typeof setTimeout> | undefined

watch(q, (value) => {
  clearTimeout(timer)
  if (!value.trim()) {
    results.value = []
    return
  }
  timer = setTimeout(() => search(value.trim()), 250)
})

async function search(value: string) {
  try {
    const page = await apiGet<Schemas['PersonList']>(
      `/api/v1/admin/people${query({ q: value, pageSize: 8 })}`,
    )
    if (q.value.trim() === value) results.value = page.items
  } catch (error) {
    message.value = problemText(error)
  }
}

const shown = computed(() => results.value.filter((p) => !props.exclude?.includes(p.publicId)))
const exact = computed(() => results.value.some((p) => p.name === q.value.trim()))

function pick(person: Schemas['PersonRef']) {
  emit('pick', { publicId: person.publicId, name: person.name })
  q.value = ''
  results.value = []
}

async function create() {
  message.value = ''
  try {
    pick(await apiPost<Schemas['Person']>('/api/v1/admin/people', { name: q.value.trim() }))
  } catch (error) {
    message.value = problemText(error)
  }
}
</script>

<template>
  <div class="adm-form">
    <label class="adm-field">
      <span>{{ label }}</span>
      <input
        v-model="q"
        class="adm-input"
        type="search"
        maxlength="50"
        placeholder="이름으로 찾기"
      />
    </label>
    <ul v-if="q.trim()" class="adm-picks">
      <li v-for="person in shown" :key="person.publicId">
        <button type="button" @click="pick(person)">{{ person.name }}</button>
      </li>
      <li v-if="!exact && can('person.edit')">
        <button type="button" @click="create">
          <span>새 출연자 "{{ q.trim() }}" 만들기</span>
        </button>
      </li>
    </ul>
    <ProblemNotice v-if="message" :message="message" />
  </div>
</template>
