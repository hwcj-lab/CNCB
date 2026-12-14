<script setup>
import { ref, onBeforeUnmount } from "vue";
import { ElMessage } from "element-plus";
import request from "../../../shared/api/request";

const open = ref(false), busy = ref(false), source = ref("omix");
const state = ref({}), error = ref("");
const form = ref({ pageSize: 50, minDelayMs: 800, maxAttempts: 3, maxPages: 1 });
let timer, sequence = 0;
function close() { clearTimeout(timer); sequence++; }
async function refresh() {
  clearTimeout(timer);
  const token = ++sequence, selected = source.value;
  try {
    const result = await request.get(`/collection/${selected}/status`);
    if (token !== sequence || !open.value) return;
    state.value = result; error.value = "";
    if (result.running) timer = setTimeout(refresh, 2500);
  } catch (e) { if (token === sequence) error.value = e.message; }
}
async function show() { open.value = true; await refresh(); }
async function change() { close(); state.value = {}; error.value = ""; await refresh(); }
async function action(path, body) {
  busy.value = true;
  try { await request.post(`/collection/${source.value}/${path}`, body); await refresh(); }
  catch (e) { ElMessage.error(e.message); }
  finally { busy.value = false; }
}
onBeforeUnmount(close);
</script>

<template>
  <el-button @click="show">OMIX / GVM / BioSample 采集</el-button>
  <el-dialog v-model="open" title="来源文献独立采集" width="min(800px, 96vw)" @closed="close">
    <el-select v-model="source" :disabled="busy" @change="change" style="width: 200px">
      <el-option label="OMIX" value="omix" /><el-option label="GVM" value="gvm" /><el-option label="BioSample" value="biosample" />
    </el-select>
    <p v-if="source === 'omix'">按页面文章 DOI／标题匹配项目出版文献，写入 OMIX。</p>
    <p v-else>按资源编号找到 BioProject，收录项目全部出版文献，写入当前数据库。</p>
    <p>每页处理后保存断点。每轮页数为 0 表示不限；BioSample 数据量大，建议先运行少量页查看结果。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-form :model="form" label-width="125px" inline>
      <el-form-item label="每页条数"><el-input-number v-model="form.pageSize" :min="1" :max="50" :disabled="state.running" /></el-form-item>
      <el-form-item label="请求间隔(ms)"><el-input-number v-model="form.minDelayMs" :min="350" :max="10000" /></el-form-item>
      <el-form-item label="请求尝试次数"><el-input-number v-model="form.maxAttempts" :min="1" :max="5" /></el-form-item>
      <el-form-item label="每轮页数"><el-input-number v-model="form.maxPages" :min="0" /></el-form-item>
    </el-form>
    <p>{{ state.message || '尚未启动' }}</p>
    <p>状态：{{ state.job?.status || '—' }} · 下一页：{{ state.job?.nextPage ?? 1 }} · 扫描线索：{{ state.job?.rowsScanned ?? 0 }} · 补全/更新尝试：{{ state.job?.publicationsProcessed ?? 0 }}</p>
    <p v-if="state.currentRecord">当前记录：{{ state.currentRecord }}</p>
    <el-alert v-if="state.job?.lastError" :title="state.job.lastError" type="warning" :closable="false" />
    <el-button type="primary" :disabled="busy || state.running" @click="action('jobs/start', form)">开始 / 断点继续</el-button>
    <el-button :disabled="busy || !state.running" @click="action('jobs/stop')">停止</el-button>
    <el-button :disabled="busy" @click="refresh">刷新</el-button>
    <el-button :disabled="busy || state.running" @click="action('jobs/restart', form)">从头新建扫描</el-button>
    <el-button v-if="!state.running && state.job?.status === 'RUNNING'" :disabled="busy" @click="action('jobs/recover')">旧进程退出后恢复状态</el-button>
    <el-table :data="state.counts || []">
      <el-table-column prop="kind" label="类型（RECORD线索 / PUBLICATION文献）" min-width="270" />
      <el-table-column prop="status" label="处理状态" /><el-table-column prop="count" label="数量" />
    </el-table>
    <p>主采集不自动启动关联查询或整理。关联使用公共接口选择当前数据库，读取已保存项目并排除当前文献；随后整理、生成快照。</p>
  </el-dialog>
</template>
