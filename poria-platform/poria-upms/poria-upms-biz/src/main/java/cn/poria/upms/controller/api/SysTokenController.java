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
@RequestMapping({"/token"})
@Tag(name = "token", description = "令牌管理模块")
public class SysTokenController {

    private final RemoteTokenService remoteTokenService;

    @GetMapping({"/page"})
    @Operation(summary = "分页token信息", description = "分页token信息(sys_token_get)")
    @PreAuthorize("@pms.hasPermission('sys_token_get')")
    public R<Page<TokenVo>> getTokenPage(@RequestParam Map<String, Object> params) {
        return this.remoteTokenService.getTokenPage(params, SecurityConstants.FROM_IN);
    }

    @SysLog("删除用户token")
    @DeleteMapping({"/{token}"})
    @PreAuthorize("@pms.hasPermission('sys_token_del')")
    @Operation(summary = "删除用户token", description = "删除用户token(sys_token_del)")
    public R<Boolean> removeById(@PathVariable String token) {
        return this.remoteTokenService.removeTokenById(token, SecurityConstants.FROM_IN);
    }
}
