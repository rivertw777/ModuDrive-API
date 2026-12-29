package com.moduDrive.file.adapter.out.client.member;

import com.moduDrive.common.api.dto.member.FindMembersRequest;
import com.moduDrive.common.api.dto.member.MemberResponse;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.common.infrastructure.resilience4j.FeignFallbackUtils;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "member-service", url = "${clients.member-service.url}")
interface MemberClient {

    @GetMapping("/internal/v1/member/by-email")
    @CircuitBreaker(name = "memberServiceCircuitBreaker")
    @Retry(name = "memberServiceRetry", fallbackMethod = "findMemberByEmailFallback")
    ApiResponse<MemberResponse> findMemberByEmail(@RequestParam("email") String email);

    default ApiResponse<MemberResponse> findMemberByEmailFallback(String email, Throwable cause) {
        return FeignFallbackUtils.handleFallback(cause);
    }

    @GetMapping("/internal/v1/member/{memberId}")
    @CircuitBreaker(name = "memberServiceCircuitBreaker")
    @Retry(name = "memberServiceRetry", fallbackMethod = "findMemberByIdFallback")
    ApiResponse<MemberResponse> findMemberById(@PathVariable("memberId") String memberId);

    default ApiResponse<MemberResponse> findMemberByIdFallback(String memberId, Throwable cause) {
        return FeignFallbackUtils.handleFallback(cause);
    }

    @PostMapping("/internal/v1/member/by-ids")
    @CircuitBreaker(name = "memberServiceCircuitBreaker")
    @Retry(name = "memberServiceRetry", fallbackMethod = "findMembersByIdsFallback")
    ApiResponse<List<MemberResponse>> findMembersByIds(@RequestBody FindMembersRequest request);

    default ApiResponse<List<MemberResponse>> findMembersByIdsFallback(FindMembersRequest request, Throwable cause) {
        return FeignFallbackUtils.handleFallback(cause);
    }
}
