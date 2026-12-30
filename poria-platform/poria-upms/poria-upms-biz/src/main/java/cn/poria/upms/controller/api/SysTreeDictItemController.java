package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.Assert;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.constant.DictionaryType;
import cn.poria.upms.api.entity.SysTreeDict;
import cn.poria.upms.api.entity.SysTreeDictItem;
import cn.poria.upms.api.vo.request.dict.ExportDictModel;
import cn.poria.upms.api.vo.request.treeDict.TreeDictItemModel;
import cn.poria.upms.api.vo.response.treeDict.TreeDictItemVo;
import cn.poria.upms.service.SysTreeDictItemService;
import cn.poria.upms.service.SysTreeDictService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@Tag(name = "分级字典管理")
@RequestMapping("/treedict/item")
public class SysTreeDictItemController {

    @Resource
    private SysTreeDictService treeDictService;

    @Resource
    private SysTreeDictItemService treeDictItemService;

    @CacheEvict(value = {CacheConstants.TREE_DICT_DETAILS_LIST, CacheConstants.TREE_DICT_DETAILS_TREE},
            allEntries = true)
    @PostMapping("/add")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_add')")
    @Operation(summary = "新增分级字典项", description = "权限：sys_treedict_item_add")
    public R<SysTreeDictItem> add(@Validated @RequestBody TreeDictItemModel model) {
        Optional<SysTreeDict> dictOpt = this.treeDictService.findById(model.getDictId());
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        Assert.isTrue(dictOpt.get().getType() == DictionaryType.CUSTOMER.getId(), "系统字典不允许修改");
        SysTreeDictItem local = this.treeDictItemService.getOne(new QueryWrapper<SysTreeDictItem>()
                .eq("dict_id", model.getDictId())
                .eq("value", model.getValue()));
        Assert.isNull(local, "该字典项已存在:" + model.getValue());
        SysTreeDictItem item = this.toDictItem(model);
        item.setCreateBy(SecurityUtils.getUser().getId());
        item.setCreateTime(new Date());
        this.treeDictService.saveItem(item);
        return R.ok(item);
    }

    @CacheEvict(value = {CacheConstants.TREE_DICT_DETAILS_LIST, CacheConstants.TREE_DICT_DETAILS_TREE},
            allEntries = true)
    @PutMapping("/update")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_edit')")
    @Operation(summary = "修改分级字典项", description = "权限：sys_treedict_item_edit")
    public R<Boolean> updateItem(@Validated @RequestBody TreeDictItemModel req) {
        Optional<SysTreeDict> dictOpt = this.treeDictService.findById(req.getDictId());
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        Assert.isTrue(dictOpt.get().getType() == DictionaryType.CUSTOMER.getId(), "系统字典不允许修改");
        Optional<SysTreeDictItem> itemOpt = this.treeDictService.findItem(req.getId());
        Assert.isTrue(itemOpt.isPresent(), "不存在");
        SysTreeDictItem old = itemOpt.get();
        old.setName(req.getName());
        old.setSimpleName(req.getSimpleName());
        old.setRemark(req.getRemark());
        if (!old.getValue().equals(req.getValue())) {
            SysTreeDictItem local = this.treeDictItemService.getOne(new QueryWrapper<SysTreeDictItem>()
                    .eq("dict_id", req.getDictId())
                    .eq("value", req.getValue()));
            Assert.isNull(local, "该字典项已存在:" + req.getValue());
            old.setValue(req.getValue());
        }

        old.setExt1(req.getExt1());
        old.setUpdateTime(new Date());
        old.setUpdateBy(SecurityUtils.getUser().getId());
        old.setSort(req.getSort());
        this.treeDictService.updateItem(old);
        return R.ok(Boolean.TRUE);
    }

    @CacheEvict(value = {CacheConstants.TREE_DICT_DETAILS_LIST, CacheConstants.TREE_DICT_DETAILS_TREE},
            allEntries = true)
    @DeleteMapping("/del/{itemId}")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_del')")
    @Operation(summary = "删除分级字典项", description = "权限：sys_treedict_item_del")
    public R<Boolean> removeItemById(@PathVariable("itemId") String itemId) {
        Optional<SysTreeDictItem> itemOpt = this.treeDictService.findItem(itemId);
        Assert.isTrue(itemOpt.isPresent(), "字典项不存在");
        Optional<SysTreeDict> dictOpt = this.treeDictService.findById(itemOpt.get().getDictId());
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        Assert.isTrue(dictOpt.get().getType() == DictionaryType.CUSTOMER.getId(), "系统字典不允许修改");
        this.treeDictItemService.removeTreeItemsById(itemOpt.get().getId());
        return R.ok(Boolean.TRUE);
    }

    @GetMapping("/find_tree_items/{code}/{pid}")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_tree')")
    @Operation(summary = "按字典编码和父节点查询子项", description = "权限：sys_treedict_item_tree")
    public R<List<TreeDictItemVo>> getTreeItems(
            @Parameter(description = "字典编码") @PathVariable("code") String code,
            @Parameter(description = "父节点 ID，0 表示查询一级节点") @PathVariable("pid") String pid) {
        Optional<SysTreeDict> dictOpt = this.treeDictService.findByCode(code);
        Assert.isTrue(dictOpt.isPresent(), "不存在");
        List<SysTreeDictItem> items = this.treeDictService.findItemsByPid(dictOpt.get().getId(), pid);
        List<TreeDictItemVo> beans = items.stream().map(this::toDictItemBean).collect(Collectors.toList());
        return R.ok(beans);
    }

    @Cacheable(CacheConstants.TREE_DICT_DETAILS_CITY)
    @GetMapping("/cityList")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_city')")
    @Operation(summary = "查询城市列表", description = "权限：sys_treedict_item_city")
    public R<List<TreeDictItemVo>> cityList() {
        List<SysTreeDictItem> cities = this.treeDictItemService.list(new QueryWrapper<SysTreeDictItem>()
                .eq("dict_id", "china_positon")
                .eq("simple_name", "市"));
        return R.ok(cities.stream().map(this::toDictItemBean).collect(Collectors.toList()));
    }

    private TreeDictItemVo toDictItemBean(SysTreeDictItem item) {
        TreeDictItemVo bean = new TreeDictItemVo();
        BeanUtils.copyProperties(item, bean);
        return bean;
    }

    private SysTreeDictItem toDictItem(TreeDictItemModel model) {
        SysTreeDictItem item = new SysTreeDictItem();
        BeanUtils.copyProperties(model, item);
        return item;
    }

    @SysLog("导出字典")
    @PostMapping("/export")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_export')")
    @Operation(summary = "导出分级字典项", description = "权限：sys_treedict_item_export")
    public void exportDict(
            @RequestBody ExportDictModel exportDictModel,
            HttpServletResponse response) throws IOException {
        this.treeDictItemService.exportDict(exportDictModel, response);
    }

    @SysLog("导入字典")
    @PostMapping("/import")
    @PreAuthorize("@pms.hasPermission('sys_treedict_item_import')")
    @Operation(summary = "导入分级字典项", description = "权限：sys_treedict_item_import")
    public R<Void> importDict(@RequestParam("file") MultipartFile file) throws IOException {
        this.treeDictItemService.importDict(file);
        return R.ok();
    }
}
