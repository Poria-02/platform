package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysPublicParam;
import cn.poria.upms.service.SysPublicParamService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@RestController
@RequestMapping("/param")
@Tag(name = "param", description = "公共参数配置")
public class SysPublicParamController {

    private final SysPublicParamService sysPublicParamService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('admin_syspublicparam_page')")
    @Operation(summary = "分页查询公共参数", description = "权限：admin_syspublicparam_page")
    public R<IPage<SysPublicParam>> getSysPublicParamPage(Page<SysPublicParam> page, SysPublicParam sysPublicParam) {
        return R.ok(this.sysPublicParamService.page(page, Wrappers.query(sysPublicParam)));
    }

    @GetMapping("/{publicId}")
    @PreAuthorize("@pms.hasPermission('admin_syspublicparam_get')")
    @Operation(summary = "按 ID 查询公共参数", description = "权限：admin_syspublicparam_get")
    public R<SysPublicParam> getById(@PathVariable("publicId") Long publicId) {
        return R.ok(this.sysPublicParamService.getById(publicId));
    }

    @SysLog("新增公共参数")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('admin_syspublicparam_add')")
    @Operation(summary = "新增公共参数", description = "权限：admin_syspublicparam_add")
    public R<Boolean> save(@RequestBody @Valid SysPublicParam sysPublicParam) {
        return R.ok(this.sysPublicParamService.saveParam(sysPublicParam));
    }

    @SysLog("修改公共参数")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('admin_syspublicparam_edit')")
    @Operation(summary = "修改公共参数", description = "权限：admin_syspublicparam_edit")
    public R<Boolean> updateById(@RequestBody @Valid SysPublicParam sysPublicParam) {
        return R.ok(this.sysPublicParamService.updateParam(sysPublicParam));
    }

    @SysLog("删除公共参数")
    @DeleteMapping("/{publicId}")
    @PreAuthorize("@pms.hasPermission('admin_syspublicparam_del')")
    @Operation(summary = "删除公共参数", description = "权限：admin_syspublicparam_del")
    public R<Boolean> removeById(@PathVariable Long publicId) {
        return R.ok(this.sysPublicParamService.removeParam(publicId));
    }
}
