<script setup lang="ts">
// ADM-20 문의·제보, ADM-21 개인정보 요청(FR-ADMIN-20~22). 상태·유형·기한 넘김 필터는 주소에 남는다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `문의·제보 | ${loginMessages.productName}` })

const route = useRoute()
const types = useCodes('inquiry_type')
const status = computed(() => String(route.query.status ?? ''))
const typeCode = computed(() => String(route.query.typeCode ?? ''))
const overdue = computed(() => route.query.overdue === 'true')
const list = useAdminList<Schemas['Inquiry']>(
  () =>
    `/api/v1/admin/inquiries${query({
      status: status.value,
      typeCode: typeCode.value,
      overdue: overdue.value || undefined,
      pageSize: 20,
    })}`,
)

function typeLabel(code: string) {
  return types.value.find((t) => t.code === code)?.label ?? code
}

function setQuery(change: Record<string, string | undefined>) {
  navigateTo({ query: { ...route.query, ...change } })
}
</script>

<template>
  <div class="adm-page">
    <h1>문의·제보</h1>
    <nav class="adm-tabs" aria-label="상태">
      <NuxtLink
        v-for="tab in ['', 'new', 'in_progress', 'done', 'rejected']"
        :key="tab"
        :to="{ query: { ...route.query, status: tab || undefined } }"
        :aria-current="status === tab ? 'page' : undefined"
      >
        {{ tab ? label(adminLabels.inquiry, tab) : '전체' }}
      </NuxtLink>
    </nav>
    <div class="adm-row">
      <label class="adm-field">
        <span>유형</span>
        <select
          class="adm-input"
          :value="typeCode"
          @change="setQuery({ typeCode: ($event.target as HTMLSelectElement).value || undefined })"
        >
          <option value="">모든 유형</option>
          <option v-for="type in types" :key="type.code" :value="type.code">
            {{ type.label }}
          </option>
        </select>
      </label>
      <label class="adm-check adm-end">
        <input
          type="checkbox"
          :checked="overdue"
          @change="
            setQuery({ overdue: ($event.target as HTMLInputElement).checked ? 'true' : undefined })
          "
        />
        기한 넘긴 것만
      </label>
    </div>
    <ProblemNotice v-if="list.error.value" :message="list.error.value" />
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>번호</th>
            <th>유형·내용</th>
            <th>상태</th>
            <th>기한</th>
            <th>받은 때</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in list.items.value" :key="item.id">
            <td>
              <NuxtLink :to="`/admin/inquiries/${item.id}`">{{ item.id }}</NuxtLink>
            </td>
            <td>
              <strong>{{ typeLabel(item.typeCode) }}</strong>
              <template v-if="item.privacyKind">
                · {{ label(adminLabels.privacy, item.privacyKind) }}</template
              >
              <span class="adm-hint adm-clip">{{ item.place?.name ?? '' }} {{ item.body }}</span>
            </td>
            <td>{{ label(adminLabels.inquiry, item.status) }}</td>
            <td>
              <span
                class="adm-badge"
                :class="{
                  'adm-badge-warn':
                    item.dueOn &&
                    item.dueOn < seoulToday() &&
                    item.status !== 'done' &&
                    item.status !== 'rejected',
                }"
              >
                {{ item.dueOn ?? '없음' }}
              </span>
            </td>
            <td>{{ shortDateTime(item.createdAt) }}</td>
          </tr>
          <tr v-if="!list.loading.value && list.items.value.length === 0">
            <td colspan="5" class="adm-empty">문의가 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="list.hasMore.value" type="button" class="adm-btn" @click="list.more">
      더 보기
    </button>
  </div>
</template>
