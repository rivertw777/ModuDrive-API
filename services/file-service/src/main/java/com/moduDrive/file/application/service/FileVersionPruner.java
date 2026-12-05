package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.DeleteFileVersionsPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.application.port.out.LockCommittedBlocksPort;
import com.moduDrive.file.application.port.out.ReleaseBlocksPort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/** A separate bean so each file's prune goes through the transactional proxy. */
@Component
@RequiredArgsConstructor
class FileVersionPruner {

    private final FindFilePort findFilePort;
    private final FindFileVersionsPort findFileVersionsPort;
    private final LockCommittedBlocksPort lockCommittedBlocksPort;
    private final ReleaseBlocksPort releaseBlocksPort;
    private final DeleteFileVersionsPort deleteFileVersionsPort;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    int prune(FileId fileId, LocalDateTime cutoff, int keep) {
        List<FileVersion> candidates = findFileVersionsPort.findVersionsToPrune(fileId, cutoff, keep);
        if (candidates.isEmpty()) {
            return 0;
        }
        // Blocks first, then the file row: a commit's order, so the two can't deadlock.
        candidates.stream()
                .collect(Collectors.groupingBy(FileVersion::getOwnerId, TreeMap::new,
                        Collectors.flatMapping(version -> version.getHashes().stream(),
                                Collectors.toCollection(TreeSet::new))))
                .forEach(lockCommittedBlocksPort::lockCommittedBlocks);
        // Drop only versions both reads picked: a version picked only now has unlocked blocks.
        if (findFilePort.lockById(fileId).isEmpty()) {
            return 0;
        }
        Set<UUID> picked = candidates.stream().map(FileVersion::getId).collect(Collectors.toSet());
        List<FileVersion> versions = findFileVersionsPort.findVersionsToPrune(fileId, cutoff, keep).stream()
                .filter(version -> picked.contains(version.getId()))
                .toList();
        if (versions.isEmpty()) {
            return 0;
        }
        releaseBlocksPort.releaseBlocks(versions);
        deleteFileVersionsPort.deleteFileVersions(versions);
        return versions.size();
    }
}
