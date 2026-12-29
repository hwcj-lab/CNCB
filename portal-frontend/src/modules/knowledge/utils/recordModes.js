/** 统计范围只在这里维护；缺少recordMode的旧快照继续按历史开关显示。 */
export const recordModes = [
  { value: "PAPER", label: "仅论文" },
  { value: "RESOURCE", label: "仅资源（科研数据成果）" },
  { value: "PATENT", label: "仅专利（暂无来源）" },
  { value: "ALL", label: "论文＋科研数据成果＋专利" },
];
export function effectiveRecordMode(snapshot) {
  return snapshot?.recordMode || (snapshot?.includeResources ? "PAPER_RESOURCE" : "PAPER");
}
export function recordModeLabel(snapshot) {
  return recordModes.find((item) => item.value === effectiveRecordMode(snapshot))?.label || "未知统计范围";
}
export function nonPaperMode(snapshot) { return effectiveRecordMode(snapshot) !== "PAPER"; }
