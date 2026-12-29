<script setup>
import { ref, watch, onMounted, onBeforeUnmount, nextTick } from "vue";
import * as echarts from "echarts/core";
import { LineChart } from "echarts/charts";
import { GridComponent, TooltipComponent } from "echarts/components";
import { CanvasRenderer } from "echarts/renderers";
echarts.use([LineChart, GridComponent, TooltipComponent, CanvasRenderer]);
const props = defineProps({ series: { type: Array, default: () => [] }, name: String });
const emit = defineEmits(["year"]);
const host = ref(null);
let chart, observer, disposed = false;
// 使用发表/发布年份作为横轴；折线点可穿透到同条件下的实际成果。
async function render() {
  await nextTick();
  if (disposed || !host.value) return;
  if (!chart) {
    chart = echarts.init(host.value);
    chart.on("click", (event) => emit("year", Number(event.name)));
    observer = new ResizeObserver(() => chart?.resize()); observer.observe(host.value);
  }
  chart.setOption({
    tooltip: { trigger: "axis" }, grid: { left: 50, right: 24, top: 25, bottom: 40 },
    xAxis: { type: "category", data: props.series.map((v) => String(v.year)), axisLabel: { color: "#617c80" } },
    yAxis: { type: "value", minInterval: 1, axisLabel: { color: "#617c80" } },
    series: [{ name: props.name || "年度产出", type: "line", data: props.series.map((v) => v.count), symbolSize: 9, itemStyle: { color: "#287e70" } }],
  }, { notMerge: true });
}
onMounted(render); watch(() => props.series, render, { deep: true });
onBeforeUnmount(() => { disposed = true; observer?.disconnect(); chart?.dispose(); });
</script>
<template><div ref="host" class="entity-trend" role="img" :aria-label="`${name || '对象'}的年度去重产出量`"></div></template>
<style scoped>.entity-trend{width:100%;height:330px;min-width:0}</style>
