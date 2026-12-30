package cn.poria.upms.service.impl;

import cn.poria.common.data.datascope.DataScopeHandle;
import cn.poria.common.data.datascope.PlatDefaultDatascopeHandle;
import cn.poria.upms.service.SysDeptService;
import cn.poria.upms.service.SysUserService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/** UPMS 直接查询本地数据，避免通过 Feign 回调自身。 */
@Component
public class UpmsDataScopeRoleProvider {

    @Bean
    public DataScopeHandle upmsDataScopeHandle(@Lazy SysUserService userService, @Lazy SysDeptService deptService) {
        return new PlatDefaultDatascopeHandle(userService::listCurrentUserScopes, deptService::getDeptIdsWithChildren);
    }
}
