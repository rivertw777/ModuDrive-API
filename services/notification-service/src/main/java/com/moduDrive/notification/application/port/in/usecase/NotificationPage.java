package com.moduDrive.notification.application.port.in.usecase;

import com.moduDrive.notification.domain.model.Notification;

import java.util.List;

public record NotificationPage(List<Notification> content, int number, boolean last, long totalElements) {
}
