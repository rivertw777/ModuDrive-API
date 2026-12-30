package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ListDirectoryCommand extends SelfValidating<ListDirectoryCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FilePath path;

    @NotNull
    private final DirectorySort sort;

    /** 첫 페이지면 null이다 */
    private final String cursor;

    @NotNull
    private final PageLimit limit;

    public ListDirectoryCommand(CallerId callerId, FilePath path, DirectorySort sort, String cursor, PageLimit limit) {
        this.callerId = callerId;
        this.path = path;
        this.sort = sort;
        this.cursor = cursor;
        this.limit = limit;
        this.validateSelf();
    }
}
