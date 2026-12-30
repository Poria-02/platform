package cn.poria.upms.controller.inner;

import cn.poria.common.core.util.R;
import cn.poria.common.security.annotation.Inner;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.service.SysOauthClientDetailsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 向认证中心提供带版本的客户端注册信息，凭据只允许在服务内部传递。 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/client")
@Tag(name = "终端内部接口")
public class SysClientInnerController {

    @Resource
    private final SysOauthClientDetailsService clientDetailsService;

    @Inner
    @GetMapping("/getClientDetailsById/{clientId}")
    @Operation(summary = "按客户端 ID 查询 OAuth 注册信息")
    public R<SysOauthClientDetails> getClientDetailsById(@PathVariable String clientId) {
        return R.ok(clientDetailsService.getRegistration(clientId));
    }
}
