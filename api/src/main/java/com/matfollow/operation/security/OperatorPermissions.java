package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.shared.security.Permission;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * {@link com.matfollow.shared.security.RequiresPermission}의 판정(F-15). {@link ActiveOperatorFilter}가
 * 이 요청에서 DB로 읽은 운영자의 권한을 본다. 소유자는 그때 모든 권한을 받는다. 요청 안에서는 한 번만 읽는다.
 */
@Component("operatorPermissions")
public class OperatorPermissions {

  /** 이 요청의 운영자가 권한을 가졌는지. 운영자가 아니면 거짓. */
  public boolean has(String permission) {
    Permission required = Permission.valueOf(permission);
    RequestAttributes request = RequestContextHolder.getRequestAttributes();
    if (request == null) {
      return false;
    }
    return request.getAttribute(
                ActiveOperatorFilter.CURRENT_OPERATOR, RequestAttributes.SCOPE_REQUEST)
            instanceof OperatorProfile operator
        && operator.permissions().contains(required.value());
  }
}
