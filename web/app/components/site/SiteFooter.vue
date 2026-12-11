<template>
  <footer class="site-footer">
    <nav :aria-label="siteText.brand">
      <NuxtLink to="/terms">{{ siteText.footer.terms }}</NuxtLink>
      <NuxtLink to="/privacy">
        <strong>{{ siteText.footer.privacy }}</strong>
      </NuxtLink>
      <NuxtLink to="/notices">{{ siteText.footer.notices }}</NuxtLink>
      <NuxtLink to="/contact">{{ siteText.footer.contact }}</NuxtLink>
    </nav>
    <p>{{ siteText.footer.disclaimer }}</p>
    <p>
      {{ siteText.footer.dataSource }}
      <a href="https://www.data.go.kr" target="_blank" rel="noopener">{{
        siteText.footer.dataSourceLink
      }}</a>
    </p>
  </footer>
</template>
