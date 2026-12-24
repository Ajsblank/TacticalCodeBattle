package com.asap.server.domain;

import java.time.LocalDateTime;

import com.asap.server.global.type.ContestStatus;
import lombok.Builder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.asap.server.global.type.QueueStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "contest_swiss_round")
@Getter
@Setter
@NoArgsConstructor
public class ContestSwissRound {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "session_id")
  private ContestSwissSession session;

  @Column(name = "round_number")
  private Integer roundNumber;

  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Enumerated(EnumType.STRING)
  @Column(name = "status")
  private ContestStatus status;

  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Enumerated(EnumType.STRING)
  @Column(name = "queue_status")
  private QueueStatus queueStatus = QueueStatus.PENDING;

  @Column(name = "started_at")
  private LocalDateTime startedAt;
  @Column(name = "finished_at")
  private LocalDateTime finishedAt;

  @Builder
  public ContestSwissRound(ContestSwissSession session, Integer roundNumber, ContestStatus status) {
    this.session = session;
    this.roundNumber = roundNumber;
    this.status = status;
  }
}
