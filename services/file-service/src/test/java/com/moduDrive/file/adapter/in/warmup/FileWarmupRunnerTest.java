package com.moduDrive.file.adapter.in.warmup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FileWarmupRunnerTest {

    private static final String LIST = "http://localhost:8080/api/v1/directories?path=/";
    private static final String USAGE = "http://localhost:8080/api/v1/files/usage";
    private static final String COMMIT = "http://localhost:8080/api/v1/files/commit";
    private static final String NEED_BLOCKS = """
            {"status":"OK","data":{"results":[{"needBlocks":["hash"]}],"directories":[]}}""";
    private static final String FAILED = """
            {"status":"OK","data":{"results":[{"error":{"status":503,"message":"down"}}],"directories":[]}}""";

    private final UUID warmupMemberId = UUID.randomUUID();
    private final MockEnvironment environment = new MockEnvironment().withProperty("local.server.port", "8080");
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
        void listsAndCommitsAnUnknownBlockEveryRound() {
            server.expect(times(FileWarmupRunner.ROUNDS), requestTo(LIST))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess());
            server.expect(times(FileWarmupRunner.ROUNDS), requestTo(USAGE)).andRespond(withSuccess());
            server.expect(times(FileWarmupRunner.ROUNDS), requestTo(COMMIT))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andExpect(jsonPath("$.files[0].blocklist[0]").value(matchesPattern("[0-9a-f]{64}")))
                    .andRespond(withSuccess(NEED_BLOCKS, MediaType.APPLICATION_JSON));

            new FileWarmupRunner(builder, environment, warmupMemberId).run(null);

            server.verify();
        }

        @Test
        void stopsWhenTheCommitFails() {
            server.expect(once(), requestTo(LIST)).andRespond(withSuccess());
            server.expect(once(), requestTo(USAGE)).andRespond(withSuccess());
            server.expect(once(), requestTo(COMMIT)).andRespond(withSuccess(FAILED, MediaType.APPLICATION_JSON));

            assertThatCode(() -> new FileWarmupRunner(builder, environment, warmupMemberId).run(null))
                    .doesNotThrowAnyException();

            server.verify();
        }
    }

    @Nested
    @DisplayName("웜업 계정이 없을 때")
    class WhenAccountIsNotSet {

        @Test
        void onlyListsAnUnknownMember() {
            server.expect(times(FileWarmupRunner.ROUNDS), requestTo(LIST)).andRespond(withStatus(HttpStatus.NOT_FOUND));
            server.expect(never(), requestTo(COMMIT));

            new FileWarmupRunner(builder, environment, null).run(null);

            server.verify();
        }
    }
}
