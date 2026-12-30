package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.upms.api.entity.SysLog;
import cn.poria.upms.api.vo.request.log.PreLogModel;
import cn.poria.upms.service.SysLogService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/log")
@Tag(name = "log", description = "日志管理模块")
public class SysLogController {

    private final SysLogService sysLogService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_log_get')")
    @Operation(summary = "分页查询系统日志", description = "权限：sys_log_get")
    public R<IPage<SysLog>> getLogPage(Page<SysLog> page, SysLog sysLog) {
        return R.ok(this.sysLogService.page(page, Wrappers.query(sysLog)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_log_del')")
    @Operation(summary = "删除系统日志", description = "权限：sys_log_del")
    public R<Boolean> removeLogById(@PathVariable Long id) {
        return R.ok(this.sysLogService.removeById(id));
    }

    @PostMapping("/logs")
    @PreAuthorize("@pms.hasPermission('sys_log_insert')")
    @Operation(summary = "批量保存前端异常日志", description = "权限：sys_log_insert")
    public R<Boolean> saveBatchLogs(@RequestBody List<PreLogModel> preLogModels) {
        return R.ok(this.sysLogService.saveBatchLogs(preLogModels));
    }
}
