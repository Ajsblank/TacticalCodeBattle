package com.asap.server.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CodeSubmitResponse {
    private boolean success;
    private String message;
    private Long submissionId;

    public CodeSubmitResponse(boolean success, String message) {
        this(success, message, null);
    }
}
