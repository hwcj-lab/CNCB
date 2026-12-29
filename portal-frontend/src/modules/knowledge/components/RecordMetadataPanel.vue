<script setup>
import { computed } from "vue";
import { safeExternalUrl } from "../../../shared/utils/links";
const props = defineProps({ detail: { type: Object, required: true }, sourceNames: { type: Object, default: () => ({}) } });
const sourceText = row => (row.sourceCodes || row.sourceCode || "").split(",").filter(Boolean).map(code => props.sourceNames[code] || code).join("、") || "未提供";
const fields = { authors: "来源作者完整记录", funds: "完整资助记录", affiliationInfo: "来源机构原文", keywords: "关键词", meshHeadings: "MeSH主题词", cncbBanks: "数据库资源关联" };
const pretty = value => typeof value === "string" ? value : JSON.stringify(value, null, 2);
// 项目编号只取明确的grant字段，不把来源内部自增ID当作基金项目号。
const fundProjects = computed(() => (props.detail.sources || []).flatMap(source => {
  const raw = source.metadata?.funds;
  const rows = Array.isArray(raw) ? raw : raw && typeof raw === "object" ? [raw] : [];
  return rows.filter(grant => grant && typeof grant === "object").map(grant => ({ agency: grant.agency || grant.funder || "未提供", grantId: grant.grantId || grant.grantID || grant.grantNumber || "未提供", title: grant.grantTitle || grant.title || "未提供", sourceName: source.sourceName || sourceText(source) }));
}));
</script>

<template>
  <section class="record-metadata">
    <el-descriptions :column="2" border>
      <el-descriptions-item label="PMID">{{ detail.record.pmid || '未提供' }}</el-descriptions-item>
      <el-descriptions-item label="DOI">{{ detail.record.doi || '未提供' }}</el-descriptions-item>
      <el-descriptions-item label="来源数据库" :span="2">{{ sourceText(detail.record) }}</el-descriptions-item>
      <el-descriptions-item label="快照 / 整理修订" :span="2">{{ detail.snapshotId || '—' }} / {{ detail.revision || '—' }}</el-descriptions-item>
    </el-descriptions>
    <el-alert v-if="detail.metadataNote" :title="detail.metadataNote" type="info" :closable="false" />
    <el-tabs>
      <el-tab-pane :label="`作者（${detail.authors?.length || 0}）`">
        <p>按作者姓名和署名机构列出全部署名。同一作者有多个机构时分行展示。</p>
        <el-table :data="detail.authors || []" max-height="420" empty-text="该版本未提供作者信息">
          <el-table-column label="作者姓名" min-width="130"><template #default="{row}">{{ row.authorName || row.name }}</template></el-table-column>
          <el-table-column prop="institutionName" label="署名机构" min-width="240" />
          <el-table-column label="来源数据库" min-width="150"><template #default="{row}">{{ sourceText(row) }}</template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane :label="`机构（${detail.institutions?.length || 0}）`">
        <el-table :data="detail.institutions || []" max-height="420" empty-text="该版本未提供机构信息">
          <el-table-column prop="name" label="机构名称" min-width="260" />
          <el-table-column label="来源数据库" min-width="150"><template #default="{row}">{{ sourceText(row) }}</template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane :label="`基金资助（${detail.funds?.length || 0}）`">
        <el-table :data="detail.funds || []" max-height="320" empty-text="该版本未提供基金信息">
          <el-table-column prop="name" label="资助方" min-width="250" />
          <el-table-column label="来源数据库" min-width="150"><template #default="{row}">{{ sourceText(row) }}</template></el-table-column>
        </el-table>
        <template v-if="fundProjects.length"><h4>来源保存的基金项目</h4><el-table :data="fundProjects" max-height="320"><el-table-column prop="agency" label="资助方" min-width="170" /><el-table-column prop="grantId" label="项目编号" min-width="140" /><el-table-column prop="title" label="项目名称" min-width="200" /><el-table-column prop="sourceName" label="来源数据库" min-width="130" /></el-table></template>
      </el-tab-pane>
      <el-tab-pane :label="`主题（${detail.topics?.length || 0}）`"><div class="topic-list"><el-tag v-for="topic in detail.topics || []" :key="topic.key">{{ topic.name }}</el-tag><el-empty v-if="!detail.topics?.length" description="该版本未提供主题信息" /></div></el-tab-pane>
      <el-tab-pane label="来源完整信息">
        <el-collapse><el-collapse-item v-for="source in detail.sources || []" :key="`${source.sourceCode}|${source.sourceKey}`" :title="`${source.sourceName || source.sourceCode} · ${source.sourceKey}`" :name="`${source.sourceCode}|${source.sourceKey}`">
          <el-descriptions :column="1" border>
            <el-descriptions-item label="标题">{{ source.title || '未提供' }}</el-descriptions-item>
            <el-descriptions-item label="期刊">{{ source.journalTitle || '未提供' }}</el-descriptions-item>
            <el-descriptions-item label="发表年份">{{ source.pubYear || '未提供' }}</el-descriptions-item>
            <el-descriptions-item label="PMID / DOI">{{ source.pmid || '未提供' }} / {{ source.doi || '未提供' }}</el-descriptions-item>
            <el-descriptions-item label="来源记录地址"><a v-if="safeExternalUrl(source.sourceUrl)" :href="safeExternalUrl(source.sourceUrl)" target="_blank" rel="noopener noreferrer">访问该来源记录</a><span v-else>未提供</span></el-descriptions-item>
            <el-descriptions-item label="资源编号">{{ [source.resourceAccession,source.gsaAccessions,source.bioprojectAccession].filter(Boolean).join('；') || '未提供' }}</el-descriptions-item>
            <el-descriptions-item label="来源归属">{{ source.primaryFlag===true ? '本库数据' : source.primaryFlag===false ? '关联数据' : '未提供' }}</el-descriptions-item>
            <el-descriptions-item v-for="(label,key) in fields" :key="key" :label="label"><pre v-if="source.metadata?.[key]!=null">{{ pretty(source.metadata[key]) }}</pre><span v-else>{{ source.metadata ? '来源未提供' : '该版本未保存' }}</span></el-descriptions-item>
          </el-descriptions>
        </el-collapse-item></el-collapse>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>
<style scoped>
.record-metadata{margin:20px 0}.record-metadata .el-alert{margin:14px 0}.record-metadata pre{white-space:pre-wrap;overflow-wrap:anywhere;max-height:360px;overflow:auto;margin:0}.topic-list{display:flex;flex-wrap:wrap;gap:10px;max-height:400px;overflow:auto}
</style>
