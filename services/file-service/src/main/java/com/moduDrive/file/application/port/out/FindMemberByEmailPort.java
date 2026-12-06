package com.moduDrive.file.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface FindMemberByEmailPort {

    Optional<UUID> findMemberIdByEmail(String email);
}
