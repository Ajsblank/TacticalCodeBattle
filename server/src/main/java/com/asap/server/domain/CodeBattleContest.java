package com.asap.server.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.asap.server.dto.request.UpdateContestRequest;
import com.asap.server.dto.response.SampleCodeResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.Language;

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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "code_battle_contest")
@Getter
@Setter
@NoArgsConstructor
public class CodeBattleContest {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(length = 255, nullable = false)
  private String title;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String description;

  @Column(name = "time_limit_sec", nullable = false)
  private int timeLimitSec;

  @Column(name = "memory_limit_mb", nullable = false)
  private int memoryLimitMB;

  @Column(name = "visualization_html_url", columnDefinition = "TEXT")
  private String visualizationHtml;

  @Column(name = "solo_play_html_url", columnDefinition = "TEXT")
  private String soloPlayHtml;

  // PostgreSQL enum(status)와 Java enum 간 바인딩 타입을 명시한다.
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, name = "status", columnDefinition = "status")
  private ContestStatus status;

  @Column(name="is_certified",nullable = false)
  private Boolean isCertified; // 인증 여부

  @Column(columnDefinition = "TEXT", name = "judge_code")
  private String judgeCode;

  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Enumerated(EnumType.STRING)
  @Column(name = "judge_language", columnDefinition = "language", nullable = false)
  private Language judgeLanguage = Language.CPP;

  @Column(name = "max_participants", nullable = false)
  private int maxParticipants;

  @Column(name = "start_date")
  private LocalDateTime startDate;

  @Column(name = "end_date")
  private LocalDateTime endDate;

  @Column(nullable = false, name = "created_at")
  private LocalDateTime createdAt;

  @Column(nullable = false, name = "updated_at")
  private LocalDateTime updatedAt;

  @Column(name = "deleted_at")
  private LocalDateTime deletedAt;

  @ManyToOne
  @JoinColumn(name = "creator_id", foreignKey = @ForeignKey(name = "fk_contest_user"))
  private Users creator;

  public void update(UpdateContestRequest request) {
    this.title = keep(this.title, request.getTitle());
    this.description = keep(this.description, request.getDescription());
    this.timeLimitSec = keep(this.timeLimitSec, request.getTimeLimitSec());
    this.memoryLimitMB = keep(this.memoryLimitMB, request.getMemoryLimitMb());
    this.maxParticipants = keep(this.maxParticipants, request.getMaxParticipants());
    this.judgeCode = keep(this.judgeCode, request.getJudgeCode());
    this.judgeLanguage = keep(this.judgeLanguage, request.getJudgeLanguage());
    this.soloPlayHtml = keep(this.soloPlayHtml, request.getSoloPlayHtml());
    this.visualizationHtml = keep(this.visualizationHtml, request.getVisualizationHtml());
  }
  private static <T> T keep(T original, T updated) {
    return updated != null ? updated : original;
  }

  @Builder
  private CodeBattleContest(String title, String description, ContestStatus status, Boolean isCertified,
      Integer timeLimitSec, Integer memoryLimitMB, String judgeCode, Language judgeLanguage,
      Integer maxParticipants, LocalDateTime startDate, LocalDateTime endDate,
      String visualizationHtml, String soloPlayHtml, Users creator) {
    this.title = title;
    this.description = description;
    this.status = status;
    this.isCertified = isCertified;
    this.timeLimitSec = timeLimitSec;
    this.memoryLimitMB = memoryLimitMB;
    this.judgeCode = judgeCode;
    this.judgeLanguage = judgeLanguage;
    this.maxParticipants = maxParticipants;
    this.startDate = startDate;
    this.endDate = endDate;
    this.visualizationHtml = visualizationHtml;
    this.soloPlayHtml = soloPlayHtml;
    this.creator = creator;
  }

  public void updateStatusAndSchedule(ContestStatus status, LocalDateTime startDate, LocalDateTime endDate) {
    this.status = status;
    this.startDate = startDate;
    this.endDate = endDate;
  }

  @PrePersist
  protected void onCreate() {
    createdAt = LocalDateTime.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  protected void onUpdate() {
    updatedAt = LocalDateTime.now();
  }

}
