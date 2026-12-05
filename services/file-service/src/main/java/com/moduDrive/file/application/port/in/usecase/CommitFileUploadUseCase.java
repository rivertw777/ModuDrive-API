package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.file.application.port.in.command.CommitDirectoryCommand;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.domain.model.FileVersion;

import java.util.List;
import java.util.UUID;

public interface CommitFileUploadUseCase {

    /** Commits each file whose blocks are all stored; otherwise answers which blocks to upload.
     * Files succeed or fail on their own. */
    List<CommitResult> commit(List<CommitFileUploadCommand> commands);

    /** For folders no file commit creates (empty ones, or ones whose files all failed). */
    List<DirectoryResult> commitDirectories(List<CommitDirectoryCommand> commands);

    record DirectoryResult(UUID fileId, ExceptionCase error) {

        public static DirectoryResult created(UUID fileId) {
            return new DirectoryResult(fileId, null);
        }

        public static DirectoryResult failed(ExceptionCase error) {
            return new DirectoryResult(null, error);
        }
    }

    record CommitResult(List<String> needBlocks, FileVersion version, ExceptionCase error) {

        public static CommitResult need(List<String> needBlocks) {
            return new CommitResult(needBlocks, null, null);
        }

        public static CommitResult committed(FileVersion version) {
            return new CommitResult(List.of(), version, null);
        }

        public static CommitResult failed(ExceptionCase error) {
            return new CommitResult(null, null, error);
        }
    }
}
