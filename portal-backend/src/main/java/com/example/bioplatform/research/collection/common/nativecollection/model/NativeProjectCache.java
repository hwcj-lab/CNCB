package com.example.bioplatform.research.collection.common.nativecollection.model;

import lombok.Data;

/** 同作业内项目响应缓存：成功保留出版与基金原文，失败保留原因供续传重试。 */
@Data
public class NativeProjectCache {
    /** 经裁剪的项目公开业务JSON，不含无关联系人或嵌套项目对象。 */
    private String payload;
    /** 非空表示该项目本轮读取失败，不重复对同项目的每个样本发请求。 */
    private String lastError;
}
