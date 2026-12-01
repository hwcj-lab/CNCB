package com.example.bioplatform.research.collection.common.service.relation;

import java.io.IOException;

/** 上游请求失败；区别于数据库和业务错误，允许关联作业记录当前条目失败后继续。 */
public class RelationRequestException extends IOException {
    /** 保留地址、尝试次数和原始异常，便于补采定位。 */
    public RelationRequestException(String message, Throwable cause) {
        super(message, cause);
    }
}
