<script setup>
import { ref, watch } from "vue";
import { useRoute } from "vue-router";
import AppIcon from "../components/AppIcon.vue";
const route = useRoute(),
  mobileOpen = ref(false);
watch(
  () => route.path,
  () => {
    mobileOpen.value = false;
    document.title = (route.meta.title || "BioPortal") + " · BioPortal";
  },
);
</script>
<template>
  <div class="portal-shell">
    <a class="skip-link" href="#main-content">跳转到主要内容</a>
    <header class="portal-header">
      <div class="portal-header-inner">
        <router-link class="portal-brand" to="/tool-recommend"><span class="portal-brand-mark"><AppIcon name="dna" :size="30" /></span><span><strong>BioPortal</strong><small>生物数据资源平台</small></span></router-link>
        <button class="portal-menu-button" :aria-expanded="mobileOpen" aria-controls="portal-navigation" aria-label="切换导航菜单" @click="mobileOpen = !mobileOpen"><AppIcon name="menu" /></button>
        <nav id="portal-navigation" class="portal-navigation" :class="{ open: mobileOpen }" aria-label="主导航">
          <router-link to="/tool-recommend"><AppIcon name="grid" :size="18" />资源与工具推荐</router-link>
          <router-link to="/research-analysis"><AppIcon name="chart" :size="18" />科研产出分析</router-link>
          <router-link to="/knowledge-discovery"><AppIcon name="search" :size="18" />知识发现与年度趋势</router-link>
        </nav>
        <a class="portal-home-link" href="https://ngdc.cncb.ac.cn/" target="_blank" rel="noopener noreferrer">中心资源门户 <AppIcon name="external" :size="14" /></a>
      </div>
    </header>
    <section class="portal-banner" aria-label="当前栏目"><div class="portal-banner-inner"><p>生物数据资源服务 / {{ route.meta.section }}</p><h2>生物数据资源服务平台</h2><p>连接生物数据资源与分析工具，探索科研产出与知识发现</p></div><div class="portal-banner-art" aria-hidden="true"><span></span><span></span><span></span></div></section>
    <div class="portal-main-shell">
      <main id="main-content" class="main-content"><slot /></main>
      <footer class="portal-footer">
        <span>BioPortal · 生物数据资源推荐与科研产出分析</span
        ><span>以调研为依据，连接数据与发现</span>
      </footer>
    </div>
  </div>
</template>
<!-- 三个业务页面共用门户导航、栏目横幅与浅色内容布局。 -->
