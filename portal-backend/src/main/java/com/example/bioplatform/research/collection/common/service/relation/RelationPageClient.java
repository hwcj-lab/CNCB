package com.example.bioplatform.research.collection.common.service.relation;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 关联路径共享HTTP读取器；临时网络故障和限流自动退避重试，不触发采集任务。
 */
@Component
public class RelationPageClient {
    /**
     * client：用于访问上游的HTTP客户端实例。
     */
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).followRedirects(HttpClient.Redirect.NORMAL).build();

    /** 单次请求最长等待秒数，可按上游响应速度调整。 */
    @Value("${app.relation-http.timeout-seconds:90}")
    private int timeoutSeconds = 90;
    /** 包含首次请求的总尝试次数，默认失败后再试两次。 */
    @Value("${app.relation-http.max-attempts:3}")
    private int maxAttempts = 3;
    /** 退避基准毫秒数，第1、2次失败分别等待2、4秒。 */
    @Value("${app.relation-http.retry-delay-ms:2000}")
    private long retryDelayMs = 2000;

    /**
     * 读取指定地址的上游正文；网络、状态码及解析相关异常由调用方处理。
     * @param url 当前请求或资源的访问地址
     * @return 按上述规则计算或读取的String结果
     */
    public String get(String url) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(Math.max(1, timeoutSeconds))).header("Accept", "application/json,text/html;q=0.9,*/*;q=0.8").GET().build();
        int attempts = Math.max(1, maxAttempts);
        for (int attempt = 1; attempt <= attempts; attempt++) {
            boolean retryable = true;
            try {
                var response = send(request);
                if (response.statusCode() == 200) return response.body();
                int status = response.statusCode();
                retryable = status == 408 || status == 429 || status >= 500;
                throw new IOException("HTTP " + status + "：" + url);
            } catch (IOException e) {
                if (!retryable || attempt == attempts)
                    throw new RelationRequestException("上游请求失败（尝试" + attempt + "次）：" + url + "；" + e.getMessage(), e);
                pause(Math.max(0, retryDelayMs) * attempt);
            }
        }
        throw new IllegalStateException("请求重试未返回结果");
    }

    /** 执行一次请求；线程中断直接上抛，不作为网络故障重试。 */
    protected HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** 可中断的退避等待，不吞掉应用关闭或人工中断信号。 */
    protected void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
    }
}
