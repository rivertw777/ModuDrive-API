package com.moduDrive.notification.adapter.in.web.dto;

import com.moduDrive.notification.application.port.in.usecase.NotificationPage;

import java.util.List;

/** 필드 이름이 Spring Data {@code Page}의 JSON과 같아야 한다 */
public record NotificationPageResponse(
        List<NotificationResponse> content,
        int number,
        boolean last,
        long totalElements
) {
    public static NotificationPageResponse from(NotificationPage page) {
        return new NotificationPageResponse(
                page.content().stream().map(NotificationResponse::from).toList(),
                page.number(), page.last(), page.totalElements());
    }
}
