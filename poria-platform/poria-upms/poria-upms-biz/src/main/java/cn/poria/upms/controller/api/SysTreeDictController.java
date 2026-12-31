package cn.poria.upms.controller.api;

import cn.poria.common.core.util.Assert;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.constant.DictionaryType;
import cn.poria.upms.api.entity.SysTreeDict;
import cn.poria.upms.api.vo.request.treeDict.DictQueryModel;
import cn.poria.upms.api.vo.request.treeDict.TreeDictModel;
import cn.poria.upms.api.vo.request.treeDict.TreeDictSaveModel;
import cn.poria.upms.api.vo.response.treeDict.TreeDictVO;
import cn.poria.upms.service.SysTreeDictService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@RestController
@Tag(name = "分级字典管理")
@RequestMapping("/treedict")
public class SysTreeDictController {

    @Resource
    private SysTreeDictService sysTreeDictService;

    @GetMapping("/types")
    @PreAuthorize("@pms.hasPermission('sys_treedict_types')")
    @Operation(summary = "查询分级字典类型", description = "权限：sys_treedict_types")
    public R<List<DictionaryType>> types() {
        return R.ok(this.sysTreeDictService.getAllType());
    }

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_treedict_page')")
    @Operation(summary = "分页查询分级字典", description = "权限：sys_treedict_page")
    public R<IPage<TreeDictVO>> page(@Validated DictQueryModel queryModel) {
        IPage<SysTreeDict> page = this.sysTreeDictService.page(queryModel);
        IPage<TreeDictVO> beanPage = page.convert((dict) -> {
            TreeDictVO treeDictVo = new TreeDictVO();
            BeanUtils.copyProperties(dict, treeDictVo);
            treeDictVo.setTypeName(DictionaryType.getName(dict.getType()));
            treeDictVo.setIsTree(dict.getIsTree() != 0);
            return treeDictVo;
        });
        return R.ok(beanPage);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_treedict_get')")
    @Operation(summary = "按 ID 查询分级字典", description = "权限：sys_treedict_get")
    public R<TreeDictVO> find(@PathVariable("id") @NotBlank(message = "字典ID不能为空") String id) {
        Optional<SysTreeDict> dictOpt = this.sysTreeDictService.findById(id);
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        TreeDictVO treeDictVo = new TreeDictVO();
        BeanUtils.copyProperties(dictOpt.get(), treeDictVo);
        treeDictVo.setTypeName(DictionaryType.getName(dictOpt.get().getType()));
        treeDictVo.setIsTree(dictOpt.get().getIsTree() != 0);
        return R.ok(treeDictVo);
    }

    @SysLog("保存字典")
    @PostMapping("/save")
    @PreAuthorize("@pms.hasPermission('sys_treedict_add')")
    @Operation(summary = "新增分级字典", description = "权限：sys_treedict_add")
    public R<String> save(@Validated @RequestBody @NotNull(message = "字典不能为空") TreeDictSaveModel bean) {
        bean.setType(DictionaryType.CUSTOMER.getId());
        Optional<SysTreeDict> sysTreeDict = this.sysTreeDictService.findByCode(bean.getCode());
        Assert.isTrue(sysTreeDict.isEmpty(), String.format("字典编码%s已存在", bean.getCode()));
        SysTreeDict dict = new SysTreeDict();
        BeanUtils.copyProperties(bean, dict);
        dict.setIsTree(bean.getIsTree() ? 1 : 0);
        dict.setCreateBy(SecurityUtils.getUser().getId());
        dict.setCreateTime(new Date());
        Assert.isTrue(this.sysTreeDictService.save(dict), "分级字典新增失败");
        return R.ok(dict.getId());
    }

    @SysLog("修改字典")
    @PostMapping("/update")
    @PreAuthorize("@pms.hasPermission('sys_treedict_edit')")
    @Operation(summary = "修改分级字典", description = "权限：sys_treedict_edit")
    public R<Boolean> updateDict(@Validated @RequestBody TreeDictModel req) {
        Optional<SysTreeDict> dictOpt = this.sysTreeDictService.findById(req.getId());
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        Assert.isTrue(dictOpt.get().getType() == DictionaryType.CUSTOMER.getId(), "系统字典不允许修改");
        dictOpt = this.sysTreeDictService.findUserDictById(req.getId());
        Assert.isTrue(dictOpt.isPresent(), "字典不存在或不在可操作范围内");
        SysTreeDict old = dictOpt.get();
        old.setName(req.getName());
        old.setRemark(req.getRemark());
        old.setUpdateBy(SecurityUtils.getUser().getId());
        old.setUpdateTime(new Date());
        return R.ok(this.sysTreeDictService.updateById(old));
    }

    @SysLog("删除字典")
    @DeleteMapping("/del/{id}")
    @PreAuthorize("@pms.hasPermission('sys_treedict_del')")
    @Operation(summary = "删除分级字典", description = "权限：sys_treedict_del")
    public R<Boolean> removeDictById(@PathVariable @NotBlank(message = "字典ID不能为空") String id) {
        Optional<SysTreeDict> dictOpt = this.sysTreeDictService.findById(id);
        Assert.isTrue(dictOpt.isPresent(), "字典不存在");
        Assert.isTrue(dictOpt.get().getType() == DictionaryType.CUSTOMER.getId(), "系统字典不允许删除");
        dictOpt = this.sysTreeDictService.findUserDictById(id);
        Assert.isTrue(dictOpt.isPresent(), "字典不存在或不在可操作范围内");
        return R.ok(this.sysTreeDictService.removeDictById(id));
    }
}
