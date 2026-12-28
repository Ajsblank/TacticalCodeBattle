package com.asap.server.domain;

import java.time.LocalDateTime;

import com.asap.server.global.type.QueueStatus;
import jakarta.persistence.*;
import lombok.Builder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.asap.server.global.type.ResultType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "swiss_match")
@Getter
@Setter
@NoArgsConstructor
public class SwissMatch implements MatchResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "round_id")
    private SwissRound round;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user1_id")
    private Users user1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user2_id")
    private Users user2;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false)
    private ResultType result = ResultType.PENDING;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private QueueStatus status = QueueStatus.PENDING;

    @Column(columnDefinition = "text")
    private String log;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @Builder
    public SwissMatch(SwissRound round, Users user1, Users user2, ResultType result) {
        this.round = round;
        this.user1 = user1;
        this.user2 = user2;
        this.result = result;
    }
}
