package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysDept;
import cn.poria.upms.api.entity.SysDeptRelation;
import cn.poria.upms.service.SysDeptRelationService;
import cn.poria.upms.service.SysDeptService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/dept")
@Tag(name = "dept", description = "部门管理模块")
public class SysDeptController {

    private final SysDeptService sysDeptService;

    @Resource
    private final SysDeptRelationService relationService;

    @GetMapping("/tree")
    @PreAuthorize("@pms.hasPermission('sys_dept_tree')")
    @Operation(summary = "查询部门树", description = "权限：sys_dept_tree")
    public R<List<DeptTree>> getTree() {
        return R.ok(this.sysDeptService.selectTree());
    }

    @GetMapping("/parent-options")
    @PreAuthorize("@pms.hasPermission('sys_dept_add', 'sys_dept_edit')")
    @Operation(summary = "查询当前账号可选择的上级部门", description = "任一权限：sys_dept_add、sys_dept_edit")
    public R<List<DeptTree>> parentOptions() {
        return R.ok(this.sysDeptService.selectParentOptions());
    }

    @SysLog("添加部门")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_dept_add')")
    @Operation(summary = "新增部门", description = "权限：sys_dept_add")
    public R<SysDept> save(@RequestBody @Valid SysDept sysDept) {
        return R.ok(this.sysDeptService.saveDept(sysDept));
    }

    @SysLog("删除部门")
    @DeleteMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_dept_del')")
    @Operation(summary = "删除部门", description = "权限：sys_dept_del")
    public R<Boolean> removeById(@PathVariable Long id) {
        return R.ok(this.sysDeptService.removeDeptById(id));
    }

    @SysLog("编辑部门")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_dept_edit')")
    @Operation(summary = "修改部门", description = "权限：sys_dept_edit")
    public R<Boolean> update(@RequestBody @Valid SysDept sysDept) {
        sysDept.setUpdateTime(LocalDateTime.now());
        return R.ok(this.sysDeptService.updateDeptById(sysDept));
    }

    @GetMapping("/getDescendantList/{deptId}")
    @PreAuthorize("@pms.hasPermission('sys_dept_descendants')")
    @Operation(summary = "查询下级部门关系", description = "权限：sys_dept_descendants")
    public R<List<SysDeptRelation>> getDescendantList(@PathVariable Long deptId) {
        return R.ok(this.relationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                .eq(SysDeptRelation::getAncestor, deptId)));
    }

    @PostMapping("/batch/getDescendantList")
    @PreAuthorize("@pms.hasPermission('sys_dept_descendants_batch')")
    @Operation(summary = "批量查询下级部门关系", description = "权限：sys_dept_descendants_batch")
    public R<List<SysDeptRelation>> getDescendantListBatch(@RequestParam("deptIds") List<Long> deptIds) {
        return R.ok(this.relationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                .in(SysDeptRelation::getAncestor, deptIds)));
    }
}
