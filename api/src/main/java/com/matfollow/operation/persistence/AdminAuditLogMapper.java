package com.matfollow.operation.persistence;

import org.apache.ibatis.annotations.Mapper;

/** 관리자 활동 기록({@code app.admin_audit_logs}) 쓰기. 기록은 넣기만 하고 고치지 않는다(F-16). */
@Mapper
public interface AdminAuditLogMapper {

  int insert(AdminAuditLogEntry entry);
}
