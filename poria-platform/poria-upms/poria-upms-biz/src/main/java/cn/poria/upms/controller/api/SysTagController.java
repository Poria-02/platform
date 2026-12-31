package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysTag;
import cn.poria.upms.service.SysTagService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "标签分类管理")
@RequestMapping("/tag")
public class SysTagController {

    @Resource
    private SysTagService sysTagService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('admin_tag_page')")
    @Operation(summary = "分页查询标签分类", description = "权限：admin_tag_page")
    public R<IPage<SysTag>> getTagPage(Page<SysTag> page, SysTag sysTag) {
        return R.ok(this.sysTagService.page(page, new QueryWrapper<>(sysTag)));
    }

    @GetMapping("/list")
    @PreAuthorize("@pms.hasPermission('admin_tag_list')")
    @Operation(summary = "查询标签分类列表", description = "权限：admin_tag_list")
    public R<List<SysTag>> list() {
        return R.ok(this.sysTagService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('admin_tag_get')")
    @Operation(summary = "按 ID 查询标签分类", description = "权限：admin_tag_get")
    public R<SysTag> getTagById(@PathVariable String id) {
        return R.ok(this.sysTagService.getById(id));
    }

    @SysLog("新增标签分类")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('admin_tag_add')")
    @Operation(summary = "新增标签分类", description = "权限：admin_tag_add")
    public R<SysTag> saveTag(@RequestBody @Validated SysTag sysTag) {
        return R.ok(this.sysTagService.saveTag(sysTag));
    }

    @SysLog("修改标签分类")
    @CacheEvict(value = CacheConstants.TAG_ITEMS, allEntries = true, condition = "#result.data")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('admin_tag_edit')")
    @Operation(summary = "修改标签分类", description = "权限：admin_tag_edit")
    public R<Boolean> updateTag(@RequestBody @Validated SysTag sysTag) {
        return R.ok(this.sysTagService.updateById(sysTag));
    }

    @SysLog("通过id删除标签分类")
    @CacheEvict(value = CacheConstants.TAG_ITEMS, allEntries = true, condition = "#result.data")
    @DeleteMapping("{id}")
    @PreAuthorize("@pms.hasPermission('admin_tag_del')")
    @Operation(summary = "删除标签分类", description = "权限：admin_tag_del")
    public R<Boolean> removeTagById(@PathVariable String id) {
        return R.ok(this.sysTagService.removeById(id));
    }
}
