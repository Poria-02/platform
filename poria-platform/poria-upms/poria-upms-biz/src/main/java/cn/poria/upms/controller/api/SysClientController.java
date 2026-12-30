package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.vo.response.client.OAuthClientVO;
import cn.poria.upms.service.SysOauthClientDetailsService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 提供管理员使用的 OAuth 客户端接口，每个操作同时检查管理员身份与对应按钮权限。
 * Auth 查询凭据仍走独立的内部接口。
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/client")
@Tag(name = "客户端管理模块", description = "客户端管理模块")
public class SysClientController {

    @Resource
    private final SysOauthClientDetailsService clientDetailsService;

    @GetMapping("/{clientId}")
    @PreAuthorize("@pms.hasPermission('sys_client_get') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "按客户端 ID 查询 OAuth 客户端", description = "仅限系统管理员 (权限：sys_client_get)")
    public R<List<OAuthClientVO>> getByClientId(@PathVariable String clientId) {
        return R.ok(clientDetailsService.listByClientId(clientId));
    }

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_client_page') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "分页查询 OAuth 客户端", description = "仅限系统管理员 (权限：sys_client_page)")
    public R<IPage<OAuthClientVO>> getOauthClientDetailsPage(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String clientId) {
        return R.ok(clientDetailsService.pageClients(current, size, clientId));
    }

    @SysLog("添加终端")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_client_add') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "新增 OAuth 客户端", description = "仅限系统管理员 (权限：sys_client_add)")
    public R<Boolean> add(@RequestBody @Valid SysOauthClientDetails sysOauthClientDetails) {
        try {
            return R.ok(clientDetailsService.save(sysOauthClientDetails));
        } finally {
            removeSensitiveArguments(sysOauthClientDetails);
        }
    }

    @SysLog("删除终端")
    @DeleteMapping("/{clientId}")
    @PreAuthorize("@pms.hasPermission('sys_client_delete') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "删除 OAuth 客户端", description = "仅限系统管理员 (权限：sys_client_delete)")
    public R<Boolean> removeById(@PathVariable String clientId) {
        return R.ok(this.clientDetailsService.removeByClientId(clientId));
    }

    @SysLog("编辑终端")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_client_edit') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "修改 OAuth 客户端", description = "仅限系统管理员 (权限：sys_client_edit)")
    public R<Boolean> update(@RequestBody @Valid SysOauthClientDetails sysOauthClientDetails) {
        try {
            return R.ok(clientDetailsService.updateClientById(sysOauthClientDetails));
        } finally {
            removeSensitiveArguments(sysOauthClientDetails);
        }
    }

    // 保留旧版页面的固定路径，避免请求落入 DELETE /{clientId} 误删名为 cache 的客户端。
    @Deprecated
    @SysLog("拒绝旧版客户端清缓存请求")
    @ResponseStatus(HttpStatus.GONE)
    @DeleteMapping("/cache")
    @PreAuthorize("@pms.hasPermission('sys_client_del') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "拒绝旧版客户端缓存清理请求", hidden = true)
    public R<Void> rejectLegacyCacheRequest() {
        return R.failed("客户端缓存清理已停用，请刷新页面");
    }

    /** 无论请求是否成功，都清除原始凭据和私有扩展，避免后续日志记录敏感参数。 */
    private void removeSensitiveArguments(SysOauthClientDetails client) {
        client.setClientSecret(null);
        client.setPaySecret(null);
        client.setAdditionalInformation(null);
    }
}
