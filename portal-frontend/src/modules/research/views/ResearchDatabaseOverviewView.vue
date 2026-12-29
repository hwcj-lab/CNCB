<script setup>
import { nonPaperMode } from "../../knowledge/utils/recordModes";
import { onMounted, ref, computed } from "vue";
import { useRoute, useRouter } from "vue-router";
import { getResearchSnapshotResult, getLatestSnapshotResult, getResearchSnapshotDatabases, getResearchTopicDatabases } from "../api/research";

const route = useRoute(), router = useRouter();
const snapshotId = ref(Number(route.query.snapshotId) || null);
const topic = computed(() => String(route.query.topic || "").toUpperCase());
const resourceMode = ref(false);
const databases = ref([]), matching = ref([]), loading = ref(true), error = ref("");
async function load() {
  loading.value = true; error.value = "";
  try {
    if (!snapshotId.value) snapshotId.value = (await getLatestSnapshotResult(1)).snapshot.id;
    resourceMode.value = nonPaperMode((await getResearchSnapshotResult(snapshotId.value,1)).snapshot);
    databases.value = await getResearchSnapshotDatabases(snapshotId.value);
    matching.value = topic.value ? await getResearchTopicDatabases(snapshotId.value, topic.value) : databases.value;
  } catch (e) { error.value = e.message; }
  finally { loading.value = false; }
}
function openDatabase(code) {
  router.push({ path: `/research-analysis/database/${encodeURIComponent(code)}`, query: { snapshotId: snapshotId.value } });
}
onMounted(load);
</script>

<template>
  <div class="database-overview">
    <div class="overview-heading">
      <div><div class="eyebrow">DATABASE RESEARCH INSIGHTS</div><h1>数据库统计总览</h1>
        <p>当前快照的数据库来源。选择一个数据库查看它自己的年度、主题、作者、机构和基金统计。</p></div>
      <el-button @click="router.push('/research-analysis')">返回总统计</el-button>
    </div>
    <el-skeleton v-if="loading" :rows="5" animated />
    <el-alert v-else-if="error" :title="error" type="error" show-icon />
    <template v-else>
      <h2 v-if="topic">{{ topic }} · 关联数据库</h2>
      <p v-if="topic && !matching.length">当前主题没有已映射的文献来源。下方仍列出本快照的全部数据库。</p>
      <div class="database-grid">
        <button v-for="db in (matching.length ? matching : databases)" :key="db.code" class="database-card" type="button" @click="openDatabase(db.code)">
          <strong>{{ db.name || db.code }}</strong><span>{{ db.code }}</span><span>{{ db.publicationCount }} {{ resourceMode ? "条记录" : "篇文献" }}</span>
        </button>
      </div>
      <template v-if="topic && matching.length && matching.length < databases.length">
        <h2>其他数据库</h2>
        <div class="database-grid"><button v-for="db in databases.filter(v => !matching.some(m => m.code === v.code))" :key="db.code" class="database-card" type="button" @click="openDatabase(db.code)"><strong>{{ db.name || db.code }}</strong><span>{{ db.code }}</span><span>{{ db.publicationCount }} {{ resourceMode ? "条记录" : "篇文献" }}</span></button></div>
      </template>
    </template>
  </div>
</template>

<style scoped>
/* 数据库总览沿用门户浅色主题，避免深色卡片与浅色页面混用。 */
.database-overview{padding:8px 0 24px;color:#233f42}
.overview-heading{display:flex;justify-content:space-between;gap:24px;align-items:center;margin-bottom:28px}
.overview-heading h1{font-size:26px;color:#245f59;margin:8px 0 12px}
.overview-heading p{color:#526d73;line-height:1.8}
.database-overview h2{font-size:19px;color:#285b58;margin:26px 0 16px}
.database-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:16px}
.database-card{display:flex;flex-direction:column;text-align:left;gap:12px;padding:22px;background:#fff;border:1px solid #cbdfe0;border-top:3px solid #8abbb5;border-radius:5px;color:#233f42;cursor:pointer;box-shadow:0 2px 6px #245f5906;transition:background .15s,border-color .15s}
.database-card:hover{border-color:#438c80;background:#edf6f3}
.database-card:focus-visible{outline:3px solid #438c80;outline-offset:3px}
.database-card strong{font-size:19px;color:#245f59;overflow-wrap:anywhere}
.database-card span{font-size:13px;color:#536f75;overflow-wrap:anywhere}
.database-card span:last-child{color:#32685f;font-weight:600}
@media(max-width:600px){.overview-heading{align-items:flex-start;flex-direction:column;gap:12px}.overview-heading h1{font-size:23px}.database-grid{grid-template-columns:minmax(0,1fr)}}
</style>
