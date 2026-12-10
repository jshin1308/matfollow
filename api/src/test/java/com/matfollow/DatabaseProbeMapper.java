package com.matfollow;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 시험 전용 매퍼: MyBatis가 Spring Boot 4.2에서 시험 DB에 붙는지 확인한다. */
@Mapper
interface DatabaseProbeMapper {

  @Select("select current_setting('server_version_num')::int")
  int serverVersionNum();

  @Select("select default_version from pg_available_extensions where name = 'postgis'")
  String availablePostgisVersion();
}
