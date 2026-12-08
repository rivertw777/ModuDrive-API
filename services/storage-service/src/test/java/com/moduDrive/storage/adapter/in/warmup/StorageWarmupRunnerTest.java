package com.moduDrive.storage.adapter.in.warmup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StorageWarmupRunnerTest {

    private static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);

    private static final String SELF = "http://localhost:8080";
    private static final String FILE = "http://file:10012";
    private static final String S3 = "https://bucket.s3.test/block?X-Amz-Signature=abc";

    private final UUID warmupMemberId = UUID.randomUUID();
    private final UUID fileId = UUID.randomUUID();
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("local.server.port", "8080")
            .withProperty("clients.file-service.url", FILE);
    private RestClient.Builder builder;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
    }

    @Nested
    @DisplayName("웜업 계정이 설정돼 있을 때")
    class WhenAccountIsSet {

        @Test
        @DisplayName("새 블록을 S3에 올려 확인하고, 계정의 파일을 열고 내려받는다")
        void uploadsAndDownloads() {
            expectUploads();
            server.expect(once(), requestTo(FILE + "/api/v1/directories?path=/"))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess("""
                            {"status":"OK","data":{"content":[
                              {"fileId":"%s","name":"folder","directory":true,"status":"UPLOADED"},
                              {"fileId":"%s","name":"a.txt","directory":false,"status":"UPLOADED"}]}}"""
                            .formatted(UUID.randomUUID(), fileId), MediaType.APPLICATION_JSON));
            server.expect(times(StorageWarmupRunner.ROUNDS),
                            requestTo(SELF + "/api/v1/storage/view/" + fileId + "?fileName=a.txt"))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess());
            server.expect(times(StorageWarmupRunner.ROUNDS), requestTo(SELF + "/api/v1/storage/archive"))
                    .andExpect(jsonPath("$.fileIds[0]").value(fileId.toString()))
                    .andRespond(withSuccess("""
                            {"status":"OK","data":{"token":"tok"}}""", MediaType.APPLICATION_JSON));
            server.expect(times(StorageWarmupRunner.ROUNDS), requestTo(SELF + "/api/v1/storage/public/archive/tok"))
                    .andRespond(withSuccess());

            new StorageWarmupRunner(builder, environment, warmupMemberId, NO_RETRY).run(null);

            server.verify();
        }

        @Test
        @DisplayName("올린 파일이 없으면 열기와 내려받기는 건너뛴다")
        void skipsDownloadsWithoutAFile() {
            expectUploads();
            server.expect(once(), requestTo(FILE + "/api/v1/directories?path=/"))
                    .andRespond(withSuccess("""
                            {"status":"OK","data":{"content":[]}}""", MediaType.APPLICATION_JSON));
            server.expect(never(), requestTo(SELF + "/api/v1/storage/archive"));

            new StorageWarmupRunner(builder, environment, warmupMemberId, NO_RETRY).run(null);

            server.verify();
        }

        @Test
        @DisplayName("서버 오류가 나면 멈추고 기동은 계속한다")
        void stopsOnAServerError() {
            server.expect(once(), requestTo(SELF + "/api/v1/storage/blocks/upload-urls")).andRespond(withServerError());
            server.expect(never(), requestTo(S3));

            assertThatCode(() -> new StorageWarmupRunner(builder, environment, warmupMemberId, NO_RETRY).run(null))
                    .doesNotThrowAnyException();

            server.verify();
        }
    }

    @Test
    @DisplayName("웜업 계정이 없으면 아무것도 보내지 않는다")
    void doesNothingWithoutAnAccount() {
        server.expect(never(), anything());

        new StorageWarmupRunner(builder, environment, null, NO_RETRY).run(null);

        server.verify();
    }

    private void expectUploads() {
        server.expect(times(StorageWarmupRunner.UPLOADS), requestTo(SELF + "/api/v1/storage/blocks/upload-urls"))
                .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                .andExpect(jsonPath("$.blocks[0].hash").value(matchesPattern("[0-9a-f]{64}")))
                .andRespond(withSuccess("""
                        {"status":"OK","data":{"urls":["%s"]}}""".formatted(S3), MediaType.APPLICATION_JSON));
        server.expect(times(StorageWarmupRunner.UPLOADS), requestTo(S3))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("If-None-Match", "*"))
                .andExpect(headerDoesNotExist("X_USER_ID"))
                .andRespond(withSuccess());
        server.expect(times(StorageWarmupRunner.UPLOADS), requestTo(SELF + "/internal/storage/blocks/uploaded"))
                .andExpect(jsonPath("$.ownerId").value(warmupMemberId.toString()))
                .andRespond(withSuccess());
    }
}
