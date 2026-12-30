package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.file.application.port.in.command.CommitDirectoryCommand;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.domain.model.FileVersion;

import java.util.List;
import java.util.UUID;

public interface CommitFileUploadUseCase {

    /** 파일마다 따로 성공하거나 실패하며, 빠진 블록이 있으면 그 목록을 답한다 */
    List<CommitResult> commit(List<CommitFileUploadCommand> commands);

    /** 빈 폴더처럼 파일 커밋으로 생기지 않는 폴더에 쓴다 */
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
