package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.upms.api.dto.SensitiveInfo;
import cn.poria.upms.api.entity.SysSensitiveLog;
import cn.poria.upms.service.SysSensitiveLogService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "敏感信息查询日志")
@RequestMapping("/sensitive/log")
public class SysSensitiveLogController {

    @Resource
    private SysSensitiveLogService sysSensitiveLogService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_sensitive_page')")
    @Operation(summary = "分页查询敏感信息访问日志", description = "权限：sys_sensitive_page")
    public R<IPage<SysSensitiveLog>> getSensitiveLogPage(Page<SysSensitiveLog> page, SysSensitiveLog sysSensitiveLog) {
        return R.ok(this.sysSensitiveLogService.page(page, new QueryWrapper<>(sysSensitiveLog)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_sensitive_get')")
    @Operation(summary = "按 ID 查询敏感信息访问日志", description = "权限：sys_sensitive_get")
    public R<SysSensitiveLog> getSensitiveLogById(@PathVariable String id) {
        return R.ok(this.sysSensitiveLogService.getById(id));
    }

    @Hidden
    @PostMapping
    @Operation(summary = "记录敏感信息访问日志")
    public R<Void> saveSensitiveLog(@RequestBody @Validated SensitiveInfo sensitiveInfo) {
        this.sysSensitiveLogService.saveSensitiveLog(sensitiveInfo);
        return R.ok();
    }
}
