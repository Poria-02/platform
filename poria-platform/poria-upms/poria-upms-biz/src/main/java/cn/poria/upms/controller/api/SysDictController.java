package cn.poria.upms.controller.api;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysDict;
import cn.poria.upms.api.entity.SysDictItem;
import cn.poria.upms.api.vo.request.dict.ExportDictModel;
import cn.poria.upms.service.SysDictItemService;
import cn.poria.upms.service.SysDictService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RequiredArgsConstructor
@RestController
@RequestMapping("/dict")
@Tag(name = "dict", description = "字典管理模块")
public class SysDictController {

    private final SysDictService sysDictService;

    private final SysDictItemService sysDictItemService;

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_dict_get')")
    @Operation(summary = "按 ID 查询字典", description = "权限：sys_dict_get")
    public R<SysDict> getDictById(@PathVariable String id) {
        return R.ok(this.sysDictService.getById(id));
    }

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_dict_page')")
    @Operation(summary = "分页查询字典", description = "权限：sys_dict_page")
    public R<IPage<SysDict>> getDictPage(Page<SysDict> page, SysDict sysDict) {
        return R.ok(this.sysDictService.page(page, Wrappers.query(sysDict).orderByDesc("create_time")));
    }

    @SysLog("添加字典")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_dict_add')")
    @Operation(summary = "新增字典", description = "权限：sys_dict_add")
    public R<Boolean> saveDict(@RequestBody @Valid SysDict sysDict) {
        return R.ok(this.sysDictService.save(sysDict));
    }

    @SysLog("删除字典")
    @DeleteMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_dict_del')")
    @Operation(summary = "删除字典", description = "权限：sys_dict_del")
    public R<Void> removeDictById(@PathVariable String id) {
        this.sysDictService.removeDict(id);
        return R.ok();
    }

    @SysLog("修改字典")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_dict_edit')")
    @Operation(summary = "修改字典", description = "权限：sys_dict_edit")
    public R<Boolean> updateDict(@RequestBody @Valid SysDict sysDict) {
        return R.ok(this.sysDictService.updateDict(sysDict));
    }

    @GetMapping("/item/page")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_page')")
    @Operation(summary = "分页查询字典项", description = "权限：sys_dict_item_page")
    public R<IPage<SysDictItem>> getDictItemPage(Page<SysDictItem> page, SysDictItem sysDictItem) {
        page.addOrder(OrderItem.desc("sort"));
        return R.ok(this.sysDictItemService.page(page, new LambdaQueryWrapper<SysDictItem>()
                .eq(sysDictItem.getDictId() != null, SysDictItem::getDictId, sysDictItem.getDictId())
                .eq(StrUtil.isNotBlank(sysDictItem.getType()), SysDictItem::getType, sysDictItem.getType())
                .like(StrUtil.isNotBlank(sysDictItem.getLabel()), SysDictItem::getLabel, sysDictItem.getLabel())));
    }

    @GetMapping("/api/item/{dictCode}/{value}")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_value')")
    @Operation(summary = "按字典编码和值查询字典项", description = "权限：sys_dict_item_value")
    public R<SysDictItem> findDictItem(@PathVariable("dictCode") String dictCode, @PathVariable("value") String value) {
        return R.ok(this.sysDictItemService.findDictItem(dictCode, value));
    }

    @GetMapping("/item/{id}")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_get')")
    @Operation(summary = "按 ID 查询字典项", description = "权限：sys_dict_item_get")
    public R<SysDictItem> getDictItemById(@PathVariable("id") String id) {
        return R.ok(this.sysDictItemService.getById(id));
    }

    @SysLog("新增字典项")
    @CacheEvict(value = CacheConstants.DICT_DETAILS, allEntries = true)
    @PostMapping("/item")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_add')")
    @Operation(summary = "新增字典项", description = "权限：sys_dict_item_add")
    public R<Boolean> saveDictItem(@RequestBody @Valid SysDictItem sysDictItem) {
        return R.ok(this.sysDictItemService.save(sysDictItem));
    }

    @SysLog("修改字典项")
    @PutMapping("/item")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_edit')")
    @Operation(summary = "修改字典项", description = "权限：sys_dict_item_edit")
    public R<Boolean> updateDictItem(@RequestBody @Valid SysDictItem sysDictItem) {
        return R.ok(this.sysDictItemService.updateDictItem(sysDictItem));
    }

    @SysLog("删除字典项")
    @DeleteMapping("/item/{id}")
    @PreAuthorize("@pms.hasPermission('sys_dict_item_del')")
    @Operation(summary = "删除字典项", description = "权限：sys_dict_item_del")
    public R<Boolean> removeDictItemById(@PathVariable String id) {
        return R.ok(this.sysDictItemService.removeDictItem(id));
    }

    @SysLog("导出字典")
    @PostMapping("/export")
    @PreAuthorize("@pms.hasPermission('sys_dict_export')")
    @Operation(summary = "导出字典", description = "权限：sys_dict_export")
    public void exportDict(
            @RequestBody ExportDictModel exportDictModel,
            HttpServletResponse response) throws IOException {
        this.sysDictService.exportDict(exportDictModel, response);
    }

    @SysLog("导入字典")
    @PostMapping("/import")
    @PreAuthorize("@pms.hasPermission('sys_dict_import')")
    @Operation(summary = "导入字典", description = "权限：sys_dict_import")
    public R<Void> importDict(@RequestParam("file") MultipartFile file) throws IOException {
        this.sysDictService.importDict(file);
        return R.ok();
    }
}
