package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** 根据来源编码选择独立列表适配器；表名白名单不来自请求字符串拼接。 */
@Component
public class NativeSourceFactory {
    /** Spring发现的来源实现，新增适配器时任务流程无需增加if分支。 */
    private final Map<String,NativeCollectionSource> sources;
    public NativeSourceFactory(List<NativeCollectionSource> sources) {
        this.sources=sources.stream().collect(Collectors.toUnmodifiableMap(NativeCollectionSource::code,v->v));
    }
    /** 非已接入来源返回明确业务错误。 */
    public NativeCollectionSource require(String code) {
        var source=sources.get(code==null?"":code.trim().toUpperCase(Locale.ROOT));
        if(source==null) throw new BusinessException(HttpStatus.BAD_REQUEST,"NATIVE_SOURCE_UNSUPPORTED","未接入该独立采集来源");
        return source;
    }
}
