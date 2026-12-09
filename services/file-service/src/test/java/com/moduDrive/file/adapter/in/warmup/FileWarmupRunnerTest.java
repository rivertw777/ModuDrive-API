package com.moduDrive.file.adapter.in.warmup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FileWarmupRunnerTest {

    private static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);

    private static final String SELF = "http://localhost:8080";
    private static final String STORAGE = "http://storage:10013";
    private static final String S3 = "https://bucket.s3.test/block?X-Amz-Signature=abc";
    private static final String[] LISTS = {"/api/v1/directories?path=/", "/api/v1/files/usage",
            "/api/v1/files/recent", "/api/v1/files/favorites", "/api/v1/files/shared-with-me",
            "/api/v1/files/trash", "/api/v1/files/search?query=warmup"};
    private static final String NEED_BLOCKS = """
            {"status":"OK","data":{"results":[{"needBlocks":["hash"]}],"directories":[]}}""";
    private static final String FAILED = """
            {"status":"OK","data":{"results":[{"error":{"status":503,"message":"down"}}],"directories":[]}}""";

    private final UUID warmupMemberId = UUID.randomUUID();
    private final UUID fileId = UUID.randomUUID();
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("local.server.port", "8080")
            .withProperty("clients.storage-service.url", STORAGE);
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
        @DisplayName("목록을 읽고, 새 블록을 S3에 올려 파일을 만든 뒤 쓰고 영구 삭제한다")
        void uploadsUsesAndPurgesFiles() {
            expectLeftovers("[]");
            expectLists();
            expectUploads(FileWarmupRunner.UPLOADS);
            server.expect(times(FileWarmupRunner.UPLOADS), requestTo(SELF + "/api/v1/files/" + fileId + "/shares"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(jsonPath("$.email").value("warmup@example.com"))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST));
            server.expect(times(FileWarmupRunner.UPLOADS), requestTo(SELF + "/api/v1/files/" + fileId + "/shares"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess());

            new FileWarmupRunner(builder, environment, warmupMemberId, "warmup@example.com", NO_RETRY).run(null);

            server.verify();
        }

        @Test
        @DisplayName("계정 이메일이 자리표시 값이면 공유 요청은 건너뛴다")
        void skipsSharingWithoutAnAddress() {
            expectLeftovers("[]");
            expectLists();
            expectUploads(FileWarmupRunner.UPLOADS);
            server.expect(never(), requestTo(SELF + "/api/v1/files/" + fileId + "/shares")).andExpect(method(HttpMethod.POST));
            server.expect(times(FileWarmupRunner.UPLOADS), requestTo(SELF + "/api/v1/files/" + fileId + "/shares"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess());

            new FileWarmupRunner(builder, environment, warmupMemberId, "set-by-hand", NO_RETRY).run(null);

            server.verify();
        }

        @Test
        @DisplayName("이전 웜업이 남긴 파일만 지우고 영구 삭제한다")
        void removesOnlyItsOwnLeftovers() {
            UUID plain = UUID.randomUUID();
            UUID renamed = UUID.randomUUID();
            UUID otherName = UUID.randomUUID();
            UUID directory = UUID.randomUUID();
            UUID recent = UUID.randomUUID();
            String old = LocalDateTime.now().minusHours(1).toString();
            String now = LocalDateTime.now().toString();
            expectLeftovers("[%s,%s,%s,%s,%s]".formatted(
                    leftover(plain, "warmup-" + UUID.randomUUID() + ".txt", false, old),
                    leftover(renamed, "renamed-warmup-" + UUID.randomUUID() + ".txt", false, old),
                    leftover(otherName, "warmup-notes.txt", false, old),
                    leftover(directory, "warmup-" + UUID.randomUUID() + ".txt", true, old),
                    leftover(recent, "warmup-" + UUID.randomUUID() + ".txt", false, now)));
            for (UUID removed : List.of(plain, renamed)) {
                server.expect(once(), requestTo(SELF + "/api/v1/files/" + removed)).andExpect(method(HttpMethod.DELETE))
                        .andRespond(withSuccess());
                server.expect(once(), requestTo(SELF + "/api/v1/files/" + removed + "/purge")).andRespond(withSuccess());
            }
            for (UUID kept : List.of(otherName, directory, recent)) {
                server.expect(never(), requestTo(startsWith(SELF + "/api/v1/files/" + kept)));
            }
            expectLists();
            expectUploads(FileWarmupRunner.UPLOADS);
            server.expect(times(FileWarmupRunner.UPLOADS), requestTo(SELF + "/api/v1/files/" + fileId + "/shares"))
                    .andRespond(withSuccess());

            new FileWarmupRunner(builder, environment, warmupMemberId, null, NO_RETRY).run(null);

            server.verify();
        }

        @Test
        @DisplayName("커밋이 실패하면 블록을 올리지 않고 멈춘다")
        void stopsWhenTheCommitFails() {
            expectLeftovers("[]");
            for (String list : LISTS) {
                server.expect(times(FileWarmupRunner.ROUNDS), requestTo(SELF + list)).andRespond(withSuccess());
            }
            server.expect(once(), requestTo(SELF + "/api/v1/files/batch")).andRespond(withSuccess());
            server.expect(once(), requestTo(SELF + "/api/v1/files/commit"))
                    .andRespond(withSuccess(FAILED, MediaType.APPLICATION_JSON));
            server.expect(never(), requestTo(STORAGE + "/api/v1/storage/blocks/upload-urls"));

            assertThatCode(() -> new FileWarmupRunner(builder, environment, warmupMemberId, null, NO_RETRY).run(null))
                    .doesNotThrowAnyException();

            server.verify();
        }
    }

    @Nested
    @DisplayName("웜업 계정이 없을 때")
    class WhenAccountIsNotSet {

        @Test
        @DisplayName("없는 회원의 드라이브 목록만 읽는다")
        void onlyListsAnUnknownMember() {
            server.expect(times(FileWarmupRunner.ROUNDS), requestTo(SELF + "/api/v1/directories?path=/"))
                    .andRespond(withStatus(HttpStatus.NOT_FOUND));
            server.expect(never(), requestTo(SELF + "/api/v1/files/commit"));

            new FileWarmupRunner(builder, environment, null, "warmup@example.com", NO_RETRY).run(null);

            server.verify();
        }
    }

    private static String leftover(UUID id, String name, boolean directory, String updatedAt) {
        return """
                {"fileId":"%s","name":"%s","directory":%s,"updatedAt":"%s"}""".formatted(id, name, directory, updatedAt);
    }

    private void expectLeftovers(String files) {
        server.expect(once(), requestTo(SELF + "/api/v1/files/search?query=warmup-"))
                .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                .andRespond(withSuccess("""
                        {"status":"OK","data":%s}""".formatted(files), MediaType.APPLICATION_JSON));
    }

    // Favorites and trash are read again around every upload.
    private void expectLists() {
        for (String list : LISTS) {
            int count = switch (list) {
                case "/api/v1/files/favorites", "/api/v1/files/trash" -> FileWarmupRunner.ROUNDS + FileWarmupRunner.UPLOADS;
                default -> FileWarmupRunner.ROUNDS;
            };
            server.expect(times(count), requestTo(SELF + list))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess());
        }
    }

    private void expectUploads(int uploads) {
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/batch"))
                .andExpect(jsonPath("$.items[0].relativePath").value(startsWith("warmup-")))
                .andRespond(withSuccess());
        AtomicInteger commits = new AtomicInteger();
        // The first commit of each file asks for the block, the second saves the file.
        ResponseCreator commitAnswer = request -> withSuccess(commits.getAndIncrement() % 2 == 0 ? NEED_BLOCKS : """
                {"status":"OK","data":{"results":[{"fileId":"%s"}],"directories":[]}}""".formatted(fileId),
                MediaType.APPLICATION_JSON).createResponse(request);
        server.expect(times(uploads * 2), requestTo(SELF + "/api/v1/files/commit"))
                .andExpect(jsonPath("$.files[0].blocklist[0]").value(matchesPattern("[0-9a-f]{64}")))
                .andRespond(commitAnswer);
        server.expect(times(uploads), requestTo(STORAGE + "/api/v1/storage/blocks/upload-urls"))
                .andRespond(withSuccess("""
                        {"status":"OK","data":{"urls":["%s"]}}""".formatted(S3), MediaType.APPLICATION_JSON));
        server.expect(times(uploads), requestTo(S3))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("If-None-Match", "*"))
                .andExpect(header("x-amz-checksum-sha256", matchesPattern("[A-Za-z0-9+/]{43}=")))
                .andExpect(headerDoesNotExist("X_USER_ID"))
                .andRespond(withSuccess());
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/" + fileId)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(times(uploads), requestTo(SELF + "/internal/files/" + fileId + "/revisions?userId=" + warmupMemberId
                + "&limit=1&markAccessed=true"))
                .andExpect(headerDoesNotExist("X_USER_ID"))
                .andRespond(withSuccess());
        server.expect(times(uploads * 2), requestTo(SELF + "/internal/files/archive"))
                .andExpect(jsonPath("$.userId").value(warmupMemberId.toString()))
                .andExpect(jsonPath("$.fileIds[0]").value(fileId.toString()))
                .andRespond(withSuccess());
        server.expect(never(), requestTo(startsWith(STORAGE + "/api/v1/storage/view/")));
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/" + fileId + "/name"))
                .andRespond(withSuccess());
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/" + fileId + "/favorite"))
                .andExpect(jsonPath("$.favorite").value(true))
                .andRespond(withSuccess());
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/" + fileId)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());
        server.expect(times(uploads), requestTo(SELF + "/api/v1/files/" + fileId + "/purge"))
                .andRespond(withSuccess());
    }
}
