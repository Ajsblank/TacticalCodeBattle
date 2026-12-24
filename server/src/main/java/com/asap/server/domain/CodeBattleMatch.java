package com.asap.server.domain;

import java.time.LocalDateTime;

import com.asap.server.global.type.QueueStatus;
import com.asap.server.global.type.ResultType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "code_battle_match")
@Getter
@Setter
@NoArgsConstructor
public class CodeBattleMatch implements MatchResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "contest_id", foreignKey = @ForeignKey(name = "fk_match_contest"))
    private CodeBattleContest contest;

    @ManyToOne
    @JoinColumn(name = "user1_id", foreignKey = @ForeignKey(name = "fk_match_user1"))
    private Users user1;

    @ManyToOne
    @JoinColumn(name = "user2_id", foreignKey = @ForeignKey(name = "fk_match_user2"))
    private Users user2;

    @ManyToOne
    @JoinColumn(name = "user1_submission_id", foreignKey = @ForeignKey(name = "fk_match_user1_submission"))
    private CodeBattleSubmission user1Submission;

    @ManyToOne
    @JoinColumn(name = "user2_submission_id", foreignKey = @ForeignKey(name = "fk_match_user2_submission"))
    private CodeBattleSubmission user2Submission;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private QueueStatus status = QueueStatus.PENDING;

    @ManyToOne
    @JoinColumn(name = "winner_id", foreignKey = @ForeignKey(name = "fk_match_winner"))
    private Users winner;

    @Column(columnDefinition = "TEXT")
    private String log;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false)
    private ResultType result;

    @Column(nullable = false)
    private LocalDateTime created_at;

    @Column(name = "ai_order")
    private Long aiOrder;

    @Builder
    public CodeBattleMatch(CodeBattleContest contest, Users user1, Users user2, Users winner, String log,
                           Long aiOrder, CodeBattleSubmission user1Submission,
                           CodeBattleSubmission user2Submission, ResultType result) {
        this.contest = contest;
        this.user1 = user1;
        this.user2 = user2;
        this.winner = winner;
        this.log = log;
        this.aiOrder = aiOrder;
        this.user1Submission = user1Submission;
        this.user2Submission = user2Submission;
        this.result = result != null ? result : ResultType.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        created_at = LocalDateTime.now();
    }
}
