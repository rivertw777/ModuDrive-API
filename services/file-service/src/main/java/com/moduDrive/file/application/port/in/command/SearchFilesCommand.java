package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.SearchQuery;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class SearchFilesCommand extends SelfValidating<SearchFilesCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final SearchQuery query;

    public SearchFilesCommand(CallerId callerId, SearchQuery query) {
        this.callerId = callerId;
        this.query = query;
        this.validateSelf();
    }
}
