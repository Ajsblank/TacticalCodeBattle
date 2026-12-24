package com.asap.server.domain;

import com.asap.server.global.type.CodeLanguage;

public record SubmissionContents(CodeLanguage language, String code) {
}
