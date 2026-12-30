package cn.poria.upms.api.feign;

import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.upms.api.entity.SysDeptRelation;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.vo.response.role.RoleScopeVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "remoteDataScopeService", url = ServiceNameConstants.UPMS_SERVICE)
public interface RemoteDataScopeService {

    /** 透传登录令牌，由 UPMS 核对当前用户的有效角色和所属部门。 */
    @GetMapping("/role/data-scope")
    R<List<RoleScopeVo>> getCurrentUserScopes();

    @PostMapping("/role/getRoleList")
    R<List<SysRole>> getRoleList(@RequestBody List<String> roleIdList);

    @GetMapping("/dept/getDescendantList/{deptId}")
    R<List<SysDeptRelation>> getDescendantList(@PathVariable("deptId") Long deptId);

    @PostMapping("/dept/batch/getDescendantList")
    R<List<SysDeptRelation>> getDescendantListBatch(@RequestParam("deptIds") List<Long> deptIds);
}
