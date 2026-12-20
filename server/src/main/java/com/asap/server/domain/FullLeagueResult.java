package com.asap.server.domain;

import java.time.LocalDateTime;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.asap.server.dto.record.FinalResult;

import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "full_league_result")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FullLeagueResult {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "contest_id", nullable = false, unique = true)
  private Long contestId;
  
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name ="final_result", nullable = false)
  private FinalResult result;

  @Column(name = "created_at", insertable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  public static FullLeagueResult of(Long contestId) {
    FullLeagueResult r = new FullLeagueResult();
    r.contestId = contestId;
    return r;
  }

  public void update(FinalResult result) {
    this.result = result;
    this.updatedAt = LocalDateTime.now();
  }
}