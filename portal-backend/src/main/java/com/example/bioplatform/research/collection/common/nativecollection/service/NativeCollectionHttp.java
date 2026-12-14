package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.service.impl.CollectionHttpTransport;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** 单作业HTTP会话、限速和有限重试；BioSample会话不与其他采集器共享。 */
public class NativeCollectionHttp {
    /** 固定公共站点白名单；请求参数不能指定其他主机。 */
    private static final Set<String> HOSTS = Set.of("ngdc.cncb.ac.cn", "eutils.ncbi.nlm.nih.gov");
    /** Cookie用于原站浏览分页，不持久化、不输出会话标识。 */
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30))
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    /** 用户本轮配置的请求间隔和尝试次数。 */
    private final long delayMs;
    private final int attempts;
    /** 任务停止回调。 */
    private final BooleanSupplier stopped;
    /** 已建立会话的页面，避免每次翻页重新读第一页。 */
    private final Set<String> sessions = new HashSet<>();
    /** 当前作业内下次允许请求的时间。 */
    private long nextRequest;

    public NativeCollectionHttp(long delayMs, int attempts, BooleanSupplier stopped) {
        this.delayMs = delayMs; this.attempts = attempts; this.stopped = stopped;
    }

    /** 只在本轮第一次使用时读取浏览首页，建立服务器会话。 */
    public void session(String url) throws Exception { if (sessions.add(url)) get(url); }

    /** 单响应最多24MiB，容纳OMIX完整HTML；网络错误不会被当成无文章。 */
    public String get(String url) throws Exception {
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme()) || !HOSTS.contains(uri.getHost())) throw new IllegalArgumentException("未允许的采集地址");
        IOException last = null;
        for (int i = 1; i <= attempts; i++) {
            check(); pause(Math.max(0, nextRequest - System.currentTimeMillis()));
            nextRequest = System.currentTimeMillis() + delayMs;
            try {
                var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90))
                        .header("User-Agent", "Mozilla/5.0 BioPortalPublicationCollector/1.0")
                        .header("Accept", "application/json,text/html,application/xml;q=0.9,*/*;q=0.8").GET().build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                // 接收完整响应后才返回，使请求超时覆盖响应体读取，避免流式正文无限等待。
                {
                    if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + "：" + url);
                    check();
                    if (response.body().length > 24 * 1024 * 1024) throw new IOException("原库响应超过24MiB上限");
                    return new String(response.body(), StandardCharsets.UTF_8);
                }
            } catch (IOException e) { last = e; if (i < attempts) pause(delayMs * i); }
        }
        throw last == null ? new IOException("请求失败") : last;
    }

    /** 将同一会话传输接到现有公共PMID补全组件，不复制作者机构基金解析代码。 */
    public CollectionHttpTransport metadataTransport() {
        return new CollectionHttpTransport() {
            @Override public String text(String url, int ignoredAttempts, BooleanSupplier stop, java.util.function.Consumer<String> progress) throws Exception {
                if (stop.getAsBoolean()) throw new InterruptedException("采集停止");
                return get(url);
            }
        };
    }

    /** 停止请求及退避等待；不吞掉线程中断。 */
    private void check() throws InterruptedException {
        if (stopped.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedException("采集停止");
    }
    private void pause(long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) { check(); Thread.sleep(Math.min(200, Math.max(1, end - System.currentTimeMillis()))); }
    }
}
