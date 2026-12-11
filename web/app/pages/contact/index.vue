<script setup lang="ts">
import type { PlaceCard, PlacePage, SearchResult } from '~/utils/publicApi'

// PUB-09 제보·문의(FR-INQ-01~06, 설계 문서 F-11). 로그인 없이 보내고, 세션·쿠키를 만들지 않는다.
// 질의 type·requester·place·url로 유형과 대상을 미리 채운다(정보 구조도 PUB-09).
definePageMeta({ layout: 'site' })
useSeoMeta({ title: `${siteText.contact.title} | ${siteText.brand}`, robots: 'noindex' })

const TYPES = Object.keys(siteText.contact.types)
const PLACE_TYPES = new Set(['info_error', 'link_error', 'exclusion_request'])
const PRIVACY = 'privacy_request'

const route = useRoute()
const query = (name: string) => (typeof route.query[name] === 'string' ? route.query[name] : '')

const typeCode = ref(TYPES.includes(query('type')) ? query('type') : '')
const owner = ref(query('requester') === 'owner')
const body = ref('')
const linkUrl = ref(query('url'))
const replyEmail = ref('')
const consent = ref(false)
const privacyKind = ref('')
const website = ref('')
const place = ref<{ publicId: string; name: string } | null>(null)
const openedAt = ref(Date.now())

// 가게 페이지에서 왔으면 이름을 보이려고 가게를 읽는다.
const placeQuery = query('place')
if (placeQuery) {
  const { data } = await useFetch<PlacePage>(publicApi(`/places/${placeQuery}`), {
    key: `contact-place-${placeQuery}`,
  })
  if (data.value) place.value = { publicId: data.value.publicId, name: data.value.name }
}

watch(typeCode, (value) => {
  if (value === 'exclusion_request') owner.value = true
})

const needsPlace = computed(() => PLACE_TYPES.has(typeCode.value))
const isPrivacy = computed(() => typeCode.value === PRIVACY)
const isVideo = computed(() => typeCode.value === 'video_submission')
const needsConsent = computed(() => replyEmail.value.trim() !== '')

// 가게 고르기: 공개 검색 API의 가게 결과만 쓴다.
const placeTerm = ref('')
const placeHits = ref<PlaceCard[] | null>(null)
async function findPlaces() {
  const q = placeTerm.value.trim()
  if (!q) return
  try {
    const result = await $fetch<SearchResult>(publicApi('/search'), { query: { q } })
    placeHits.value = result.places.slice(0, 5)
  } catch {
    placeHits.value = []
  }
}
function pick(card: PlaceCard) {
  place.value = { publicId: card.publicId, name: card.name }
  placeHits.value = null
  placeTerm.value = ''
}

const errors = ref<Record<string, string>>({})
const failure = ref('')
const sending = ref(false)
const receipt = ref<{ dueOn: string; mail: boolean; privacy: boolean } | null>(null)

function check(): Record<string, string> {
  const found: Record<string, string> = {}
  const text = siteText.contact.errors
  if (!typeCode.value) found.typeCode = text.typeCode!
  if (needsPlace.value && !place.value) found.placeId = text.placeId!
  if (!body.value.trim() || body.value.length > 1000) found.body = text.body!
  const url = linkUrl.value.trim()
  if ((url && !/^https:\/\/\S+$/.test(url)) || url.length > 500 || (isVideo.value && !url)) {
    found.linkUrl = text.linkUrl!
  }
  const email = replyEmail.value.trim()
  if ((isPrivacy.value && !email) || (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))) {
    found.replyEmail = text.replyEmail!
  }
  if (email && !consent.value) found.replyConsent = text.replyConsent!
  if (isPrivacy.value && !privacyKind.value) found.privacyKind = text.privacyKind!
  return found
}

async function submit() {
  failure.value = ''
  errors.value = check()
  if (Object.keys(errors.value).length > 0) {
    await nextTick()
    document.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    return
  }
  sending.value = true
  const email = replyEmail.value.trim()
  try {
    const result = await $fetch<{ dueOn: string }>(publicApi('/inquiries'), {
      method: 'POST',
      body: {
        typeCode: typeCode.value,
        requesterType: owner.value ? 'owner' : 'visitor',
        placeId: needsPlace.value || place.value ? place.value?.publicId : undefined,
        body: body.value.trim(),
        linkUrl: linkUrl.value.trim() || undefined,
        replyEmail: email || undefined,
        replyConsent: email ? consent.value : undefined,
        privacyKind: isPrivacy.value ? privacyKind.value : undefined,
        website: website.value,
        elapsedMs: Date.now() - openedAt.value,
      },
    })
    receipt.value = { dueOn: result.dueOn, mail: email !== '', privacy: isPrivacy.value }
    window.scrollTo({ top: 0 })
  } catch (error) {
    const problem = error as {
      statusCode?: number
      data?: { errors?: { field: string }[] }
    }
    const fields = problem.data?.errors ?? []
    if (problem.statusCode === 400 && fields.length > 0) {
      errors.value = Object.fromEntries(
        fields.map((f) => [f.field, siteText.contact.errors[f.field] ?? siteText.contact.required]),
      )
    } else if (problem.statusCode === 429) {
      failure.value = siteText.contact.rateLimited
    } else if (problem.statusCode === 503) {
      failure.value = siteText.error.maintenance
    } else {
      failure.value = siteText.contact.failed
    }
  } finally {
    sending.value = false
  }
}

function reset() {
  receipt.value = null
  body.value = ''
  linkUrl.value = ''
  errors.value = {}
  openedAt.value = Date.now()
}

const field = (name: string) => ({
  'aria-invalid': errors.value[name] ? ('true' as const) : undefined,
  'aria-describedby': errors.value[name] ? `${name}-error` : undefined,
})
</script>

<template>
  <main class="page">
    <h1>{{ receipt ? siteText.contact.doneTitle : siteText.contact.title }}</h1>

    <section v-if="receipt" class="section" aria-live="polite">
      <p>{{ siteText.contact.due(formatDate(receipt.dueOn)) }}</p>
      <p v-if="receipt.privacy">{{ siteText.contact.donePrivacy }}</p>
      <p v-else-if="receipt.mail">{{ siteText.contact.doneMail }}</p>
      <div class="action-row">
        <NuxtLink class="action action-primary" to="/">{{ siteText.common.home }}</NuxtLink>
        <button type="button" class="action" @click="reset">{{ siteText.contact.again }}</button>
      </div>
    </section>

    <form v-else class="contact-form" novalidate @submit.prevent="submit">
      <fieldset class="field" v-bind="field('typeCode')">
        <legend>{{ siteText.contact.typeLegend }}</legend>
        <div class="chips">
          <label v-for="type in TYPES" :key="type" class="chip chip-radio">
            <input v-model="typeCode" type="radio" name="typeCode" :value="type" />
            {{ siteText.contact.types[type] }}
          </label>
        </div>
        <p v-if="typeCode" class="meta">{{ siteText.contact.typeHelp[typeCode] }}</p>
        <p v-if="errors.typeCode" id="typeCode-error" class="field-error">{{ errors.typeCode }}</p>
      </fieldset>

      <fieldset v-if="isPrivacy" class="field">
        <legend>{{ siteText.contact.privacyKind }}</legend>
        <div class="chips">
          <label
            v-for="(label, kind) in siteText.contact.privacyKinds"
            :key="kind"
            class="chip chip-radio"
          >
            <input v-model="privacyKind" type="radio" name="privacyKind" :value="kind" />
            {{ label }}
          </label>
        </div>
        <p v-if="errors.privacyKind" id="privacyKind-error" class="field-error">
          {{ errors.privacyKind }}
        </p>
      </fieldset>

      <div v-if="needsPlace || place" class="field">
        <span class="field-label">{{ siteText.contact.place }}</span>
        <p v-if="place" class="picked">
          {{ place.name }}
          <button
            type="button"
            class="action"
            :aria-label="siteText.contact.placeRemove(place.name)"
            @click="place = null"
          >
            ×
          </button>
        </p>
        <template v-else>
          <div class="form-row">
            <label class="visually-hidden" for="place-search">{{
              siteText.contact.placeSearch
            }}</label>
            <input
              id="place-search"
              v-model="placeTerm"
              type="search"
              maxlength="50"
              :placeholder="siteText.contact.placeSearch"
              v-bind="field('placeId')"
              @keydown.enter.prevent="findPlaces"
            />
            <button type="button" class="action" @click="findPlaces">
              {{ siteText.contact.placeSearchAction }}
            </button>
          </div>
          <ul v-if="placeHits && placeHits.length > 0" class="pick-list">
            <li v-for="hit in placeHits" :key="hit.publicId">
              <button type="button" class="action" @click="pick(hit)">
                {{ hit.name }} <span class="meta">{{ hit.address }}</span>
              </button>
            </li>
          </ul>
          <p v-else-if="placeHits" class="meta">{{ siteText.contact.placeNone }}</p>
        </template>
        <p v-if="errors.placeId" id="placeId-error" class="field-error">{{ errors.placeId }}</p>
      </div>

      <label v-if="!isPrivacy" class="check">
        <input v-model="owner" type="checkbox" />
        {{ siteText.contact.owner }}
      </label>

      <div class="field">
        <label class="field-label" for="contact-body">{{ siteText.contact.body }}</label>
        <textarea
          id="contact-body"
          v-model="body"
          rows="6"
          maxlength="1000"
          required
          v-bind="field('body')"
        />
        <p class="meta field-count">{{ siteText.contact.bodyCount(body.length) }}</p>
        <p v-if="errors.body" id="body-error" class="field-error">{{ errors.body }}</p>
      </div>

      <div class="field">
        <label class="field-label" for="contact-link">{{
          isVideo ? siteText.contact.linkUrlVideo : siteText.contact.linkUrl
        }}</label>
        <input
          id="contact-link"
          v-model="linkUrl"
          type="url"
          inputmode="url"
          maxlength="500"
          placeholder="https://…"
          v-bind="field('linkUrl')"
        />
        <p v-if="errors.linkUrl" id="linkUrl-error" class="field-error">{{ errors.linkUrl }}</p>
      </div>

      <div class="field">
        <label class="field-label" for="contact-email">{{ siteText.contact.replyEmail }}</label>
        <input
          id="contact-email"
          v-model="replyEmail"
          type="email"
          inputmode="email"
          autocomplete="email"
          maxlength="254"
          v-bind="field('replyEmail')"
        />
        <p class="meta">{{ siteText.contact.replyEmailHelp }}</p>
        <p v-if="errors.replyEmail" id="replyEmail-error" class="field-error">
          {{ errors.replyEmail }}
        </p>
      </div>

      <details class="consent-notice">
        <summary>{{ siteText.contact.noticeSummary }}</summary>
        <ul>
          <li v-for="line in siteText.contact.notice" :key="line">{{ line }}</li>
        </ul>
      </details>
      <p class="meta">{{ siteText.contact.under14 }}</p>
      <label v-if="needsConsent" class="check">
        <input v-model="consent" type="checkbox" v-bind="field('replyConsent')" />
        {{ siteText.contact.consent }}
      </label>
      <p v-if="errors.replyConsent" id="replyConsent-error" class="field-error">
        {{ errors.replyConsent }}
      </p>

      <div class="honeypot" aria-hidden="true">
        <label for="contact-website">website</label>
        <input
          id="contact-website"
          v-model="website"
          type="text"
          tabindex="-1"
          autocomplete="off"
        />
      </div>

      <p v-if="failure" class="field-error" role="alert">{{ failure }}</p>
      <button type="submit" class="action action-primary" :disabled="sending">
        {{ sending ? siteText.contact.sending : siteText.contact.submit }}
      </button>
    </form>
  </main>
</template>
