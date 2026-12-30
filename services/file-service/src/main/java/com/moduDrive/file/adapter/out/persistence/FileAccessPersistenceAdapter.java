package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.file.application.port.out.FindFileAccessPort;
import com.moduDrive.file.application.port.out.SaveFileAccessPort;
import com.moduDrive.file.domain.model.FileAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@PersistenceAdapter
@RequiredArgsConstructor
class FileAccessPersistenceAdapter implements SaveFileAccessPort, FindFileAccessPort {

    private final SpringDataFileAccessRepository fileAccessRepository;
    private final FileMapper fileMapper;

    @Override
    public void recordAccesses(UUID userId, List<UUID> fileIds, LocalDateTime accessedAt) {
        Map<UUID, FileAccessJpaEntity> existing = fileAccessRepository.findByUserIdAndFileIdIn(userId, fileIds)
                .stream()
                .collect(Collectors.toMap(FileAccessJpaEntity::getFileId, Function.identity()));
        fileAccessRepository.saveAll(fileIds.stream()
                .map(fileId -> {
                    FileAccessJpaEntity entity = existing.get(fileId);
                    if (entity == null) {
                        return new FileAccessJpaEntity(userId, fileId, accessedAt);
                    }
                    entity.touch(accessedAt);
                    return entity;
                })
                .toList());
    }

    @Override
    public void recordAccess(FileAccess fileAccess) {
        FileAccessJpaEntity entity = fileAccessRepository
                .findByUserIdAndFileId(fileAccess.getUserId(), fileAccess.getFileId())
                .map(existing -> {
                    existing.touch(fileAccess.getAccessedAt());
                    return existing;
                })
                .orElseGet(() -> new FileAccessJpaEntity(
                        fileAccess.getUserId(), fileAccess.getFileId(), fileAccess.getAccessedAt()));
        // 동시 삽입의 유니크 위반이 커밋이 아닌 여기서 나도록 flush한다
        fileAccessRepository.saveAndFlush(entity);
    }

    @Override
    public List<FileAccess> findByUserIdOrderByAccessedAtDesc(UUID userId, int limit) {
        return fileAccessRepository.findByUserIdOrderByAccessedAtDesc(userId, PageRequest.of(0, limit))
                .stream()
                .map(fileMapper::mapFileAccessToDomain)
                .toList();
    }
}
