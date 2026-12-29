package com.moduDrive.common.api.dto.member;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

public record FindMembersRequest(
        @NotEmpty List<UUID> ids
) {
}
