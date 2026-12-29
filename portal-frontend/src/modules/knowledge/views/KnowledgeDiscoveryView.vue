<script setup>
import {ref, reactive, computed, onMounted} from "vue";
import {useRoute, useRouter} from "vue-router";
import {ElMessage} from "element-plus";
import * as api from "../api/knowledge";
import {recordModeLabel} from "../utils/recordModes";
import {safeExternalUrl} from "../../../shared/utils/links";
import EntityTrendChart from "../components/EntityTrendChart.vue";
import RecordMetadataPanel from "../components/RecordMetadataPanel.vue";

const route = useRoute(), router = useRouter();
const tab = ref("search"), options = ref({}), versions = ref([]);
// 不把统一发现请求的超时显示到对象搜索页，也不阻塞另一页的独立查询。
const pending = reactive({ global: 0, search: 0, entities: 0, contracts: 0 });
const errors = reactive({ global: "", search: "", entities: "", contracts: "" });
const busy = computed(() => pending.global>0 || pending[tab.value]>0);
const error = computed(() => errors.global || errors[tab.value]);
const entityTotal = ref(null), entitySize = ref(20), entityStatus = ref("idle"), entityAppliedRequest = ref(null);
let entityRequestSequence = 0;
let discoveryRequestSequence = 0;
const discoveryAppliedRequest = ref(null);
const form = reactive({
  snapshotId: Number(route.query.snapshotId) || null,
  query: "",
  target: "ALL",
  dataType: "",
  discipline: "",
  scope: "TOTAL",
  sort: "RELEVANCE",
  fromYear: null,
  toYear: null
});
const result = ref(null), entities = ref([]), entityType = ref("AUTHOR"), entityQuery = ref(""),
    entitySort = ref("COUNT"), entityPage = ref(1), entityHasMore = ref(false);
const selectedRequest = ref({});
const authorName = ref(""), authorInstitution = ref("");
const authorExact = ref(true);
const openApiUrl = import.meta.env.VITE_OPENAPI_URL || `${window.location.protocol}//${window.location.hostname}:8080/swagger-ui/index.html`;
const selected = ref(null), selectedType = ref("AUTHOR"), trend = ref(null), records = ref(null), recordsPage = ref(1);
const detailOpen = ref(false), detail = ref(null), related = ref(null), relationSource = ref(null),
    relationBusy = ref(false), contracts = ref([]);
const labels = {
  PAPER: "论文",
  RESOURCE: "科研数据成果",
  PATENT: "专利",
  AUTHOR: "作者＋机构",
  INSTITUTION: "机构",
  FUND: "基金资助方"
};
const currentSnapshot = computed(() => versions.value.find((v) => v.id === form.snapshotId));
const snapshotLabel = computed(() => recordModeLabel(currentSnapshot.value));
const sources = computed(() => Object.entries(options.value.sources || {}));

function params(extra = {}) {
  return {
    ...form,
    dataType: form.dataType || undefined,
    discipline: form.discipline || undefined,
    snapshotId: form.snapshotId || undefined, ...extra
  };
}

// 清空查询条件时保留所选历史快照，避免无意切换统计版本。
function clearEntityResults() {
  entityRequestSequence++;
  selected.value = null;
  trend.value = null;
  records.value = null;
  entities.value = [];
  selectedRequest.value = {};
  entityPage.value = 1;
  entityHasMore.value = false;
  entityTotal.value = null; entityStatus.value = "idle"; entityAppliedRequest.value = null;
  recordsPage.value = 1;
}

async function refreshFilters() {
  clearEntityResults();
  if (tab.value === "entities") await findEntities(1);
  else await search(1);
}

async function resetFilters() {
  Object.assign(form, {
    query: "",
    target: "ALL",
    dataType: "",
    discipline: "",
    scope: "TOTAL",
    sort: "RELEVANCE",
    fromYear: null,
    toYear: null
  });
  entityQuery.value = "";
  authorName.value = ""; authorInstitution.value = "";
  authorExact.value = true;
  entityType.value = "AUTHOR";
  entitySort.value = "COUNT";
  clearEntityResults();
  detailOpen.value = false;
  if (tab.value === "entities") await findEntities(1);
  else await search(1);
}

async function toggleFacet(field, value) {
  form[field] = form[field] === value ? (field === "target" ? "ALL" : "") : value;
  await refreshFilters();
}

function setYear(field, value) {
  // 年份选择器使用字符串；接口仍接收原有整数参数，清空时恢复不限。
  form[field] = value ? Number(value) : null;
}

function yearOutsideRange(date) {
  const year = date.getFullYear();
  return year < 1500 || year > 2200;
}

function hitTitle(row) {
  return row?.title?.trim() || (row?.kind === "PAPER" ? "论文标题缺失" : "名称缺失");
}

async function perform(action, lane = tab.value) {
  pending[lane]++; errors[lane] = "";
  try {
    if (form.fromYear && form.toYear && form.fromYear>form.toYear) throw new Error("起始年份不能晚于结束年份");
    await action(); return true;
  } catch(e) { errors[lane] = e.message || "请求失败"; return false; }
  finally { pending[lane]--; }
}

function sourceText(row) {
  return (row.sourceCodes || row.sourceCode || "").split(",").filter(Boolean).map(code => options.value.sources?.[code] || code).join("、") || "未提供";
}

// 切换快照时清理旧实体，避免把新版本的计数接到旧对象图表上。
async function changeSnapshot() {
  clearEntityResults(); detailOpen.value=false; result.value=null;
  discoveryRequestSequence++; discoveryAppliedRequest.value=null;
  errors.search="";errors.entities="";form.scope="TOTAL";form.discipline="";
  const ok=await perform(async()=>{
    options.value=await api.discoveryOptions(form.snapshotId);form.snapshotId=options.value.snapshotId;
  },"global");
  if(ok && tab.value==="entities")await findEntities(1);
  else if(ok && tab.value==="search")await search(1);
}

async function search(page = 1) {
  const sequence=++discoveryRequestSequence, request=params({page});
  await perform(async () => {
    let value;
    try { value=await api.searchKnowledge(request); } catch(e) { if(sequence!==discoveryRequestSequence)return;throw e; }
    if(sequence===discoveryRequestSequence){result.value=value;discoveryAppliedRequest.value={...request};}
  }, "search");
}

async function findEntities(page = 1) {
  if (page===1) clearEntityResults();
  const sequence=++entityRequestSequence;
  const request = entityAppliedRequest.value && page>1 ? {...entityAppliedRequest.value,page} : params({
    query: entityType.value==="AUTHOR" ? undefined : entityQuery.value,
    authorName: entityType.value==="AUTHOR" ? authorName.value.trim() || undefined : undefined,
    institutionName: entityType.value==="AUTHOR" ? authorInstitution.value.trim() || undefined : undefined,
    authorMatch: entityType.value==="AUTHOR" ? (authorExact.value ? "EXACT" : "CONTAINS") : undefined,
    sort: entitySort.value, page, size: entitySize.value
  });
  entityAppliedRequest.value={...request}; entityPage.value=page; entityStatus.value="loading";
  const ok = await perform(async () => {
    let value;
    try { value=await api.searchEntities(entityType.value,request); } catch(e) { if(sequence!==entityRequestSequence)return;throw e; }
    if(sequence!==entityRequestSequence)return;
    entities.value=value.items; entityTotal.value=typeof value.total==="number" ? value.total : null;
    entityHasMore.value=value.hasMore; entityStatus.value="ready";
  },"entities");
  if(!ok && sequence===entityRequestSequence){entityStatus.value="error";entities.value=[];}
}
function changeEntitySize(size){entitySize.value=size;findEntities(1);}

async function chooseEntity(type, row) {
  const applied=tab.value==="entities" ? entityAppliedRequest.value : discoveryAppliedRequest.value;
  const fixedScope={...(applied || params()),query:undefined,authorName:undefined,institutionName:undefined,authorMatch:undefined,page:undefined,size:undefined,sort:"RELEVANCE"};
  selected.value = row;
  selectedType.value = type;
  tab.value = "entities";
  trend.value = null;
  records.value = null;
  await perform(async () => {
    const scope = fixedScope;
    selectedRequest.value = {...scope};
    trend.value = await api.entityTrend(type, row.key, scope);
    records.value = await api.entityRecords(type, row.key, {...scope, page: 1, size: 10});
    recordsPage.value = 1;
  });
}

async function showRecords(page = 1, year = null) {
  if (!selected.value) return;
  recordsPage.value = page;
  await perform(async () => {
    records.value = await api.entityRecords(selectedType.value, selected.value.key, {
      ...selectedRequest.value,
      page,
      size: 10, ...(year ? {fromYear: year, toYear: year} : {})
    });
  });
}

async function openDetail(row, fixedScope = null) {
  detailOpen.value = true;
  detail.value = null;
  related.value = null;
  relationSource.value = null;
  try {
    detail.value = await api.recordDetail(row.id, {...(fixedScope || discoveryAppliedRequest.value || params()),query:undefined,fromYear:undefined,toYear:undefined});
    detail.value.sources = (detail.value.sources || []).map((source) => ({
      ...source,
      selectionKey: `${source.sourceCode}|${source.sourceKey}`
    }));
    relationSource.value = detail.value.sources?.[0] || null;
  } catch (e) {
    ElMessage.error(e.message);
  }
}

async function openRelated() {
  const source = relationSource.value;
  if (!source) return;
  // 使用成果详情返回的真实来源业务键，避免把跨库桥接PMID误用于无PMID来源。
  const key = source.sourceKey || "", pos = key.indexOf(":"), prefix = key.slice(0, pos);
  const identifierType = prefix === "PAPER" ? "PAPER_ID" : ["PMID", "DOI"].includes(prefix) ? prefix : "SOURCE_KEY";
  relationBusy.value = true;
  try {
    related.value = await api.relatedRecords({
      databaseCode: source.sourceCode,
      identifierType,
      identifier: identifierType === "SOURCE_KEY" ? key : key.slice(pos + 1),
      page: 1,
      size: 100
    });
  } catch (e) {
    ElMessage.error(e.message);
  } finally {
    relationBusy.value = false;
  }
}

onMounted(async () => {
  const ok=await perform(async () => {
    versions.value=(await api.snapshots()).filter(v=>v.status==="SUCCESS");
    options.value=await api.discoveryOptions(form.snapshotId);form.snapshotId=options.value.snapshotId;
    contracts.value=await api.serviceContracts();
  },"global");
  if(ok && tab.value==="search") await search(1);
});
</script>

<template>
  <div class="knowledge-page">
    <header class="knowledge-heading">
      <div>
        <div class="eyebrow">KNOWLEDGE DISCOVERY</div>
        <h1>知识发现与年度趋势</h1>
        <p>统一查找论文、科研数据成果和专利，查看具体作者或机构的年度产出变化。</p></div>
      <el-button @click="router.push('/research-analysis')">科研统计快照</el-button>
    </header>
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false"/>
    <section class="knowledge-filters" aria-label="统计范围">
      <label>科研快照
        <el-select v-model="form.snapshotId" :disabled="pending.global>0" placeholder="暂无成功快照" @change="changeSnapshot">
          <el-option v-for="v in versions" :key="v.id" :value="v.id"
                     :label="`${v.snapshotName || `v${v.versionNo}`} · ${recordModeLabel(v)}`"/>
        </el-select>
      </label>
      <label>来源数据库
        <el-select v-model="form.scope" @change="refreshFilters">
          <el-option value="TOTAL" label="全部来源"/>
          <el-option v-for="[code,name] in sources" :key="code" :value="code" :label="name"/>
        </el-select>
      </label>
      <label>来源数据库数据类型
        <el-select v-model="form.dataType" clearable placeholder="全部类型" @change="refreshFilters">
          <el-option v-for="v in options.dataTypes" :key="v.code" :value="v.code" :label="v.name"/>
        </el-select>
      </label>
      <label>来源数据库主题分类
        <el-select v-model="form.discipline" clearable placeholder="全部分类" @change="refreshFilters">
          <el-option v-for="v in options.disciplines" :key="v.code" :value="v.code" :label="v.name"/>
        </el-select>
      </label>
      <label>起始年份
        <el-date-picker :model-value="form.fromYear ? String(form.fromYear) : null" type="year" value-format="YYYY"
                        format="YYYY年" clearable placeholder="不限，点击选择年份" :disabled-date="yearOutsideRange"
                        @update:model-value="value => setYear('fromYear', value)"/>
      </label>
      <label>结束年份
        <el-date-picker :model-value="form.toYear ? String(form.toYear) : null" type="year" value-format="YYYY"
                        format="YYYY年" clearable placeholder="不限，点击选择年份" :disabled-date="yearOutsideRange"
                        @update:model-value="value => setYear('toYear', value)"/>
      </label>
    </section>
    <div class="page-actions">
      <el-button :disabled="busy" @click="refreshFilters">应用筛选</el-button>
      <el-button :disabled="busy" @click="resetFilters">重置筛选</el-button>
      <span class="scope-note">年份按发表或发布年份筛选；可清空为不限。</span></div>
    <p class="scope-note">科研范围：{{
        form.snapshotId ? `快照 ${form.snapshotId} · ${snapshotLabel}` : '暂无成功快照'
      }}。科研结果固定到快照整理版本。资源指科研数据成果，专利暂未接入。</p>
    <el-tabs v-model="tab">
      <el-tab-pane label="统一发现" name="search">
        <p class="scope-note">
          统一发现检索快照中的论文、科研数据成果和专利。数据类型和主题按来源数据库筛选，并非论文自身的学科标签。点击已选分类可取消。</p>
        <form class="search-bar" @submit.prevent="search(1)">
          <el-input v-model="form.query" maxlength="200" clearable placeholder="输入成果标题、PMID、DOI、作者、机构或基金名称"/>
          <el-select v-model="form.target" @change="search(1)">
            <el-option value="ALL" label="全部结果类型"/>
            <el-option v-for="code in ['PAPER','RESOURCE','PATENT']" :key="code"
                       :label="labels[code]" :value="code"/>
          </el-select>
          <el-select v-model="form.sort" @change="search(1)">
            <el-option value="RELEVANCE"
                       :label="form.query.trim() ? '相关度排序（精确标题优先）' : '默认排序（有标题优先）'"/>
            <el-option value="NAME" label="名称排序"/>
            <el-option value="YEAR" label="年份倒序"/>
          </el-select>
          <el-button native-type="submit" type="primary" :loading="busy">检索</el-button>
        </form>
        <p v-if="result?.expandedTerms?.length" class="term-list">词表扩展：
          <el-tag v-for="term in result.expandedTerms" :key="term">{{ term }}</el-tag>
        </p>
        <div class="facet-bar"><span>结果类型</span>
          <el-button :disabled="busy" :type="form.target==='ALL'?'primary':'default'" plain
                     @click="form.target='ALL';refreshFilters()">全部类型
          </el-button>
          <el-button :disabled="busy" v-for="v in result?.types || []" :key="v.code"
                     :type="form.target===v.code?'primary':'default'" plain @click="toggleFacet('target',v.code)">
            {{ v.name }} {{ v.count }}
          </el-button>
        </div>
        <div class="facet-bar"><span>来源数据库主题</span>
          <el-button :disabled="busy" :type="!form.discipline?'primary':'default'" plain
                     @click="form.discipline='';refreshFilters()">全部主题
          </el-button>
          <el-button :disabled="busy" v-for="v in result?.disciplines || []" :key="v.code"
                     :type="form.discipline===v.code?'primary':'default'" plain
                     @click="toggleFacet('discipline',v.code)">{{ v.name }} {{ v.count }}
          </el-button>
        </div>
        <div v-for="(rows,type) in result?.priorityEntities || {}" :key="type" class="entity-priority">
          <template v-if="rows.length"><h3>匹配的{{ labels[type] }}</h3>
            <button v-for="row in rows" :key="row.key" class="entity-chip" @click="chooseEntity(type,row)">{{
                row.name
              }}<span>{{ row.count }} 条产出 · 查看年度趋势</span></button>
          </template>
        </div>
        <p v-if="result">共 {{ result.total }} 条结果 <span v-if="result.revision">· 整理修订 {{
            result.revision
          }}</span></p>
        <el-empty v-if="result && !result.items.length"
                  :description="form.target==='PATENT'?'暂无专利数据，已预留类型编码3':'当前范围没有匹配结果'"/>
        <article v-for="row in result?.items || []" :key="row.id" class="knowledge-hit">
          <el-tag>{{ labels[row.kind] }}</el-tag>
          <button class="hit-title" @click="openDetail(row)">{{ hitTitle(row) }}</button>
          <p>{{ row.id }} · {{ row.sourceCodes }} <span v-if="row.year">· {{ row.year }}年</span></p><a
            v-if="safeExternalUrl(row.url)" :href="safeExternalUrl(row.url)" target="_blank" rel="noopener noreferrer">访问来源</a>
          <el-button link @click="openDetail(row)">详情与关联导航</el-button>
        </article>
        <el-pagination v-if="result" :total="result.total" :page-size="20" :current-page="result.page"
                       layout="total,prev,pager,next" @current-change="search"/>
      </el-tab-pane>
      <el-tab-pane label="对象搜索与年度趋势" name="entities">
        <p>搜索全部整理对象，不受首页前50排名限制。作者默认按完整姓名匹配，机构可填部分名称；同时填写时须匹配同一条作者署名。机构留空可查看同名作者，取消“精确姓名”可按姓名片段搜索。基金按资助方统计。</p>
        <form class="search-bar" @submit.prevent="findEntities(1)">
          <el-select v-model="entityType" :disabled="busy" @change="clearEntityResults">
            <el-option value="AUTHOR" label="作者＋机构"/>
            <el-option value="INSTITUTION" label="机构"/>
            <el-option value="FUND" label="基金资助方"/>
          </el-select>
          <template v-if="entityType==='AUTHOR'">
            <el-input v-model="authorName" maxlength="200" clearable placeholder="作者姓名，如 Xia Li" aria-label="作者姓名"/>
            <el-input v-model="authorInstitution" maxlength="1000" clearable placeholder="署名机构（可选），如 Harbin Medical University" aria-label="作者署名机构"/>
            <el-checkbox v-model="authorExact">精确姓名</el-checkbox>
          </template>
          <el-input v-else v-model="entityQuery" maxlength="200" clearable placeholder="输入对象名称；留空按产出量查看"/>
          <el-select v-model="entitySort">
            <el-option value="COUNT" label="产出量排序"/>
            <el-option value="NAME" label="名称排序"/>
          </el-select>
          <el-button native-type="submit" type="primary" :disabled="!form.snapshotId" :loading="busy">搜索对象
          </el-button>
        </form>
        <p v-if="entityStatus==='ready'">{{ entityTotal===null ? '当前接口未返回总数，请更新后端' : `共 ${entityTotal} 个对象 · 每页 ${entitySize} 条 · 第 ${entityPage} 页` }}</p>
        <el-table :key="entityType" :data="entities" :empty-text="entityStatus==='idle' ? '尚未查询，请输入条件后点击搜索对象' : entityStatus==='loading' ? '正在查询…' : entityStatus==='error' ? '本次查询失败，请重试' : '当前范围没有匹配对象'" @row-click="row=>chooseEntity(entityType,row)">
          <template v-if="entityType==='AUTHOR'">
            <el-table-column prop="authorName" label="作者姓名" min-width="150"/>
            <el-table-column prop="institutionName" label="署名机构" min-width="240"/>
          </template>
          <el-table-column v-else prop="name" label="对象" min-width="240"/>
          <el-table-column label="来源数据库" min-width="190"><template #default="{row}">{{ sourceText(row) }}</template></el-table-column>
          <el-table-column prop="count" label="去重产出量" width="130"/>
          <el-table-column label="操作" width="160">
            <template #default="{row}">
              <el-button link @click.stop="chooseEntity(entityType,row)">查看年度趋势</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="entityTotal!==null" :total="entityTotal" :page-size="entitySize" :page-sizes="[10,20,50,100]" :current-page="entityPage" :disabled="busy" layout="total,sizes,prev,pager,next,jumper" @current-change="findEntities" @size-change="changeEntitySize" />
        <section v-if="trend" class="trend-panel"><h2>{{ trend.entity.name }}</h2>
          <p>{{ trend.metric }} · 总计 {{ trend.total }} 条 · 缺少年份 {{ trend.unknownYearCount }} 条</p>
          <p>{{ trend.definition }}</p>
          <EntityTrendChart v-if="trend.series.length" :name="trend.entity.name" :series="trend.series"
                            @year="year=>showRecords(1,year)"/>
          <el-empty v-else description="没有可用年份，仍可查看下方成果记录"/>
          <el-button :loading="busy" @click="chooseEntity(selectedType,selected)">按当前筛选刷新趋势</el-button>
          <el-button @click="showRecords(1)">查看当前区间全部成果</el-button>
        </section>
        <section v-if="records" class="trend-panel"><h3>对应成果（{{ records.total }} 条）</h3>
          <p>年份：{{ records.fromYear || '不限' }} — {{ records.toYear || '不限' }}；点击折线点可查看该年。</p>
          <el-table :data="records.items" @row-click="row=>openDetail(row,selectedRequest)">
            <el-table-column prop="title" label="标题" min-width="250"/>
            <el-table-column label="来源数据库" min-width="170"><template #default="{row}">{{ sourceText(row) }}</template></el-table-column>
            <el-table-column prop="year" label="年份" width="90"/>
            <el-table-column prop="id" label="业务键" min-width="120"/>
          </el-table>
          <el-pagination :total="records.total" :page-size="10" :current-page="recordsPage"
                         layout="total,prev,pager,next"
                         @current-change="p=>showRecords(p,records.fromYear===records.toYear?records.fromYear:null)"/>
        </section>
      </el-tab-pane>
      <el-tab-pane label="服务接口说明" name="contracts"><p>接口统一返回
        code、message、data、timestamp；参数或业务错误使用相应HTTP状态和可读说明。</p>
        <el-table :data="contracts">
          <el-table-column prop="type" label="服务类型" width="180"/>
          <el-table-column prop="method" label="方法" width="80"/>
          <el-table-column prop="path" label="地址" min-width="240"/>
          <el-table-column prop="parameters" label="参数" min-width="220"/>
          <el-table-column prop="description" label="能力边界" min-width="280"/>
        </el-table>
        <p>鉴权按当前部署契约执行；工具接口提供目录和官方入口，不代表远端算法已运行。专利空数据需要后续真实样本验证。</p><a
            :href="openApiUrl" target="_blank" rel="noopener noreferrer">本机 OpenAPI 交互文档（后端默认8080端口）</a>
      </el-tab-pane>
    </el-tabs>
    <el-drawer v-model="detailOpen" title="详情与关联导航" size="min(850px,96vw)">
      <template v-if="detail?.record"><h2>{{ hitTitle(detail.record) }}</h2>
        <p>{{ detail.record.id }} · {{ labels[detail.record.kind] }} · {{ detail.record.year || '年份未知' }}</p><a
            v-if="safeExternalUrl(detail.record.url)" :href="safeExternalUrl(detail.record.url)" target="_blank"
            rel="noopener noreferrer">访问原始来源</a>
        <RecordMetadataPanel :detail="detail" :source-names="detail.sourceNames || options.sources || {}" />
        <h3>来源记录</h3>
        <el-select v-model="relationSource" value-key="selectionKey">
          <el-option v-for="source in detail.sources" :key="source.selectionKey"
                     :label="`${source.sourceCode} · ${source.sourceKey}`" :value="source"/>
        </el-select>
        <el-button :loading="relationBusy" @click="openRelated">查询关联文献</el-button>
        <el-table :data="detail.sources">
          <el-table-column label="来源数据库"><template #default="{row}">{{ row.sourceName || row.sourceCode }}</template></el-table-column>
          <el-table-column prop="sourceKey" label="来源唯一值"/>
        </el-table>
        <template v-if="related"><h3>关联文献</h3>
          <el-empty v-if="!related.items?.length" description="该来源当前没有已采集的关联关系"/>
          <div v-for="row in related.items" :key="row.identifierValue" class="knowledge-hit">
            <strong>{{ row.title || row.identifierValue }}</strong>
            <p>{{ row.pmid || row.doi || row.identifierValue }}</p><a
              v-if="safeExternalUrl(row.pmid?`https://pubmed.ncbi.nlm.nih.gov/${row.pmid}/`:row.sourceUrl)"
              :href="safeExternalUrl(row.pmid?`https://pubmed.ncbi.nlm.nih.gov/${row.pmid}/`:row.sourceUrl)"
              target="_blank" rel="noopener noreferrer">访问关联文献</a></div>
        </template>
      </template>
      </el-drawer>
  </div>
</template>

<style scoped>
.knowledge-page {
  padding: 28px 36px
}

.knowledge-heading {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  align-items: center
}

.knowledge-heading h1 {
  font-size: 28px
}

.knowledge-heading p, .scope-note, .trend-panel p {
  color: var(--text-muted, #98afb6)
}

.eyebrow {
  color: #73d5bb;
  font-size: 11px;
  letter-spacing: 2px
}

.knowledge-filters {
  display: grid;
  grid-template-columns:repeat(4, minmax(130px, 1fr));
  gap: 16px;
  margin: 24px 0
}

.knowledge-filters label {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px
}

.knowledge-filters .el-select, .knowledge-filters :deep(.el-date-editor) {
  width: 100%
}

.search-bar {
  display: flex;
  gap: 12px;
  margin: 15px 0
}

.search-bar .el-input {
  flex: 1
}

.search-bar .el-select {
  width: 160px;
  flex-shrink: 0
}

.facet-bar, .term-list, .page-actions {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
  margin: 14px 0
}

.knowledge-hit {
  padding: 18px 0;
  border-bottom: 1px solid var(--border, #354447)
}

.knowledge-hit p {
  color: #98afb6;
  font-size: 13px
}

.hit-title {
  font: inherit;
  text-align: left;
  color: inherit;
  background: none;
  border: 0;
  cursor: pointer;
  margin-left: 12px;
  font-size: 17px
}

.knowledge-page a {
  color: #73d5bb
}

.entity-chip {
  display: inline-flex;
  flex-direction: column;
  gap: 8px;
  margin: 0 12px 12px 0;
  padding: 14px;
  text-align: left;
  background: var(--surface, #18282b);
  border: 1px solid #3b6660;
  color: inherit;
  border-radius: 8px;
  cursor: pointer
}

.entity-chip {
  max-width: 100%;
  overflow-wrap: anywhere
}

.knowledge-hit p {
  overflow-wrap: anywhere
}

.hit-title {
  display: block;
  margin: 10px 0;
  max-width: 100%;
  overflow-wrap: anywhere
}

.entity-chip span {
  font-size: 12px;
  color: #98afb6
}

.trend-panel {
  margin: 24px 0;
  padding: 22px;
  border: 1px solid var(--border, #354447);
  border-radius: 8px
}

@media (max-width: 900px) {
  .knowledge-page {
    padding: 20px
  }

  .knowledge-filters {
    grid-template-columns:repeat(2, minmax(120px, 1fr))
  }

  .search-bar {
    flex-wrap: wrap
  }

  .search-bar .el-input {
    flex-basis: 100%
  }

  .knowledge-heading {
    align-items: start;
    flex-direction: column
  }

  .knowledge-heading h1 {
    font-size: 24px
  }
}
</style>
