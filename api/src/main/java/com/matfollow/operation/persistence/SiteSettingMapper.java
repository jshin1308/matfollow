package com.matfollow.operation.persistence;

import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 운영 설정({@code app.site_settings}) 읽기. */
@Mapper
public interface SiteSettingMapper {

  /** 주어진 키의 설정만 키 순서로 읽는다. 키가 없으면 빈 목록. */
  List<SiteSettingRow> findByKeys(@Param("keys") Collection<String> keys);
}
