package com.asap.server.domain;

import com.asap.server.global.type.ResultType;

public interface MatchResult {
    Long getId();
    Users getUser1();
    Users getUser2();
    Users getWinner();
    ResultType getResult();
}
