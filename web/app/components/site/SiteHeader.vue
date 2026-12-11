<script setup lang="ts">
const { saved } = useSaved()
</script>

<template>
  <header class="site-header">
    <NuxtLink to="/" class="brand" :aria-label="siteText.header.home">
      <span class="brand-pin" aria-hidden="true" />{{ siteText.brand }}
    </NuxtLink>
    <SiteSearchBox />
    <NuxtLink
      to="/saved"
      class="header-saved"
      :aria-label="`${siteText.header.saved} ${saved.length}`"
    >
      <span aria-hidden="true">☆</span>
      <span v-if="saved.length > 0" class="count-badge" aria-hidden="true">{{ saved.length }}</span>
    </NuxtLink>
  </header>
</template>
