import request from "../../../shared/api/request";

/** 新增能力集中调用knowledge接口，不启动采集、整理或后台轮询。 */
export const searchKnowledge = (params) => request.get("/knowledge/search", { params });
export const discoveryOptions = (snapshotId) => request.get("/knowledge/options", { params: { snapshotId } });
export const searchEntities = (type, params) => request.get(`/knowledge/entities/${type}`, { params });
export const entityTrend = (type, key, params) => request.get(`/knowledge/entities/${type}/${key}/trend`, { params });
export const entityRecords = (type, key, params) => request.get(`/knowledge/entities/${type}/${key}/records`, { params });
export const recordDetail = (id, params) => request.get(`/knowledge/records/${encodeURIComponent(id)}`, { params });
export const serviceContracts = () => request.get("/knowledge/contracts");
export const snapshots = () => request.get("/research-snapshots");
export const relatedRecords = (params) => request.get("/collection/publication-relations/publications", { params });
