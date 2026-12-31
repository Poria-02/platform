package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.feign.RemoteTokenService;
import cn.poria.upms.api.vo.response.token.TokenVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RequiredArgsConstructor
@RestController
@RequestMapping("/token")
@Tag(name = "token", description = "令牌管理模块")
public class SysTokenController {

    private final RemoteTokenService remoteTokenService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_token_get')")
    @Operation(summary = "分页查询有效授权", description = "返回有效授权的摘要信息 (权限：sys_token_get)")
    public R<Page<TokenVo>> getTokenPage(@RequestParam Map<String, Object> params) {
        R<Page<TokenVo>> result = this.remoteTokenService.getTokenPage(params, SecurityConstants.FROM_IN);
        if (result == null || (result.isSuccess() && result.getData() == null)) {
            return R.failed("认证服务未返回令牌分页数据");
        }
        return result;
    }

    @SysLog("删除用户token")
    @DeleteMapping("/{token}")
    @PreAuthorize("@pms.hasPermission('sys_token_del')")
    @Operation(summary = "按授权 ID 强制下线", description = "撤销对应的登录会话或服务授权 (权限：sys_token_del)")
    public R<Boolean> removeTokenById(@PathVariable("token") String authorizationId) {
        return this.remoteTokenService.removeTokenById(authorizationId, SecurityConstants.FROM_IN);
    }
}
