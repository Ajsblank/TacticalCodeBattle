package com.asap.server.domain;

import com.asap.server.global.type.QueueStatus;
import com.asap.server.global.type.ResultType;
import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// 인덱스 추가
@Entity
@Table(name = "full_league_match")
@Getter
@Setter
@NoArgsConstructor
public class FullLeagueMatch implements MatchResult {
    // 캡슐화
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contest_id")
    private CodeBattleContest contest;
    @JoinColumn(name = "user1_id")
    private Users user1;
    @ManyToOne
    @JoinColumn(name = "user2_id")
    private Users user2;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user1_submission_id")
    private ContestSubmission user1Submission;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user2_submission_id")
    private ContestSubmission user2Submission;
    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private QueueStatus status = QueueStatus.PENDING;
    @Enumerated(EnumType.STRING)
    @Column
    private ResultType result = ResultType.PENDING;
    @Column(columnDefinition = "text")
    private String log;
    @Column(nullable = false)
    private LocalDateTime createdAt;
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
    @Builder
    public FullLeagueMatch(CodeBattleContest contest, Users user1, Users user2, ContestSubmission user1Submission, ContestSubmission user2Submission) {
        this.contest = contest;
        this.user1 = user1;
        this.user2 = user2;
        this.user1Submission = user1Submission;
        this.user2Submission = user2Submission;
}
}
