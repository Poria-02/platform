package cn.poria.upms.controller.inner;

import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.annotation.Inner;
import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysDept;
import cn.poria.upms.service.SysDeptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/dept")
@Tag(name = "部门内部接口")
public class SysDeptInnerController {

    private final SysDeptService sysDeptService;

    @Inner(false)
    @GetMapping("/detail/{id}")
    @Operation(summary = "按 ID 查询部门")
    public R<SysDept> getById(@PathVariable Long id) {
        return R.ok(this.sysDeptService.getById(id));
    }

    @Inner(false)
    @GetMapping("/tree/{departId}")
    @Operation(summary = "查询指定部门的部门树")
    public R<List<DeptTree>> getTree(@PathVariable("departId") Long departId) {
        return R.ok(this.sysDeptService.selectTree(departId));
    }

    @Inner
    @GetMapping("/getOrgByDeptId/{deptId}")
    @Operation(summary = "查询部门所属机构")
    public R<SysDept> getOrgByDeptId(@PathVariable("deptId") Long deptId) {
        return R.ok(this.sysDeptService.getOrgByDeptId(deptId));
    }

    @Inner
    @GetMapping("/inner/descendants/{deptId}")
    @Operation(summary = "查询本部门及所有下级部门 ID")
    public R<List<Long>> getDeptIdsWithChildrenInner(@PathVariable("deptId") Long deptId) {
        return R.ok(this.sysDeptService.getDeptIdsWithChildren(deptId));
    }

    @SysLog("添加部门-内部接口")
    @Inner
    @PostMapping("inner/save")
    @Operation(summary = "新增部门")
    public R<SysDept> saveInner(@RequestBody @Valid SysDept sysDept) {
        return R.ok(this.sysDeptService.saveDeptInner(sysDept));
    }

    @SysLog("删除部门-内部接口")
    @Inner
    @DeleteMapping("inner/{id}")
    @Operation(summary = "删除部门")
    public R<Boolean> removeByIdInner(@PathVariable Long id) {
        return R.ok(this.sysDeptService.removeDeptByIdInner(id));
    }

    @SysLog("编辑部门-内部接口")
    @Inner
    @PutMapping("inner/update")
    @Operation(summary = "修改部门")
    public R<Boolean> updateInner(@RequestBody @Valid SysDept sysDept) {
        sysDept.setUpdateTime(LocalDateTime.now());
        return R.ok(this.sysDeptService.updateDeptByIdInner(sysDept));
    }
}
