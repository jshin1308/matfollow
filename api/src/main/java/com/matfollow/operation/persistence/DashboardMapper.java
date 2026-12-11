package com.matfollow.operation.persistence;

import org.apache.ibatis.annotations.Mapper;

/** 대시보드 집계(FR-ADMIN-23). 여러 모듈의 표를 읽기만 하는 보고용 질의 하나다(결정 기록 0035). 쓰기는 각 모듈이 맡는다. */
@Mapper
public interface DashboardMapper {

  DashboardRow summary();
}
