import test from "node:test";
import assert from "node:assert/strict";
import { effectiveRecordMode, recordModeLabel, nonPaperMode, recordModes } from "../src/modules/knowledge/utils/recordModes.js";

test("legacy snapshots keep their paper or mixed meaning", () => {
  assert.equal(effectiveRecordMode({ includeResources: false }), "PAPER");
  assert.equal(effectiveRecordMode({ includeResources: true }), "PAPER_RESOURCE");
  assert.equal(nonPaperMode({ includeResources: false }), false);
});
test("resource-only and patent-only modes override the legacy checkbox", () => {
  assert.equal(recordModeLabel({ recordMode: "RESOURCE", includeResources: false }), "仅资源（科研数据成果）");
  assert.equal(nonPaperMode({ recordMode: "PATENT", includeResources: false }), true);
  assert.equal(recordModes.length, 5);
});
