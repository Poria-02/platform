package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysTagItem;
import cn.poria.upms.service.SysTagItemService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "标签项管理", description = "标签项管理")
@RequestMapping("/tagItem")
public class SysTagItemController {

    @Resource
    private SysTagItemService sysTagItemService;

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('admin_tagItem_page')")
    @Operation(summary = "分页查询标签项", description = "权限：admin_tagItem_page")
    public R<IPage<SysTagItem>> getTagItemPage(Page<SysTagItem> page, SysTagItem sysTagItem) {
        return R.ok(this.sysTagItemService.page(page, new QueryWrapper<>(sysTagItem)));
    }

    @Cacheable(value = CacheConstants.TAG_ITEMS, key = "#tagKey", unless = "#result.data.isEmpty()")
    @GetMapping("/list/{tagKey}")
    @PreAuthorize("@pms.hasPermission('admin_tagItem_key')")
    @Operation(summary = "按标签键查询标签项", description = "权限：admin_tagItem_key")
    public R<List<SysTagItem>> selectByKeys(@PathVariable("tagKey") String tagKey) {
        return R.ok(this.sysTagItemService.selectByKeys(tagKey));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('admin_tagItem_get')")
    @Operation(summary = "按 ID 查询标签项", description = "权限：admin_tagItem_get")
    public R<SysTagItem> getTagItemById(@PathVariable String id) {
        return R.ok(this.sysTagItemService.getById(id));
    }

    @SysLog("新增标签项")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('admin_tagItem_add')")
    @Operation(summary = "新增标签项", description = "权限：admin_tagItem_add")
    public R<SysTagItem> saveTagItem(@RequestBody @Validated SysTagItem sysTagItem) {
        return R.ok(this.sysTagItemService.saveTagItem(sysTagItem));
    }

    @SysLog("修改标签项")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('admin_tagItem_edit')")
    @Operation(summary = "修改标签项", description = "权限：admin_tagItem_edit")
    public R<Boolean> updateTagItem(@RequestBody @Validated SysTagItem sysTagItem) {
        return R.ok(this.sysTagItemService.updateTagItem(sysTagItem));
    }

    @SysLog("通过id删除标签项")
    @CacheEvict(value = CacheConstants.TAG_ITEMS, allEntries = true, condition = "#result.data")
    @DeleteMapping("{id}")
    @PreAuthorize("@pms.hasPermission('admin_tagItem_del')")
    @Operation(summary = "删除标签项", description = "权限：admin_tagItem_del")
    public R<Boolean> removeTagItemById(@PathVariable String id) {
        return R.ok(this.sysTagItemService.removeById(id));
    }
}
