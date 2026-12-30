package cn.poria.upms.controller.api;

import cn.hutool.json.JSONUtil;
import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.entity.SysRouteConf;
import cn.poria.upms.api.vo.response.route.RouteVo;
import cn.poria.upms.service.SysRouteConfService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/route")
@Tag(name = "route", description = "动态路由管理模块")
@Slf4j
public class SysRouteConfController {

    private final SysRouteConfService sysRouteConfService;

    @GetMapping("list")
    @PreAuthorize("@pms.hasPermission('sys_route_get')")
    @Operation(summary = "查询路由列表", description = "权限：sys_route_get")
    public R<List<RouteVo>> queryList() {
        return R.ok(this.sysRouteConfService.queryList());
    }

    @GetMapping("/detail/{id}")
    @PreAuthorize("@pms.hasPermission('sys_route_detail')")
    @Operation(summary = "按 ID 查询路由", description = "权限：sys_route_detail")
    public R<RouteVo> getDetail(@PathVariable("id") Integer id) {
        SysRouteConf sysRouteConf = this.sysRouteConfService.getById(id);
        RouteVo routeVo = new RouteVo();
        if (null != sysRouteConf) {
            BeanUtils.copyProperties(sysRouteConf, routeVo);
        }

        return R.ok(routeVo);
    }

    @PutMapping("refresh")
    @PreAuthorize("@pms.hasPermission('sys_route_edit')")
    @Operation(summary = "刷新网关路由", description = "发布路由快照并通知网关刷新 (权限：sys_route_edit)")
    public R<Boolean> refresh() {
        this.sysRouteConfService.refresh();
        return R.ok(true);
    }

    @SysLog("保存或修改路由设置")
    @PostMapping("/addOrUpdate")
    @PreAuthorize("@pms.hasPermission('sys_route_insert')")
    @Operation(summary = "新增或修改路由", description = "权限：sys_route_insert")
    public R<Boolean> addOrUpdate(@RequestBody @Valid RouteDto routeDto) {
        log.info("修改路由信息：{}", JSONUtil.toJsonStr(routeDto));
        SysRouteConf sysRouteConf = new SysRouteConf();
        BeanUtils.copyProperties(routeDto, sysRouteConf);
        boolean saved = this.sysRouteConfService.saveOrUpdate(sysRouteConf);
        String warning = this.sysRouteConfService.publishAfterChange(saved);
        return R.ok(saved, warning);
    }

    @SysLog("删除路由信息")
    @DeleteMapping("delete/{id}")
    @PreAuthorize("@pms.hasPermission('sys_route_del')")
    @Operation(summary = "删除路由", description = "权限：sys_route_del")
    public R<Boolean> remove(@PathVariable("id") Integer id) {
        boolean removed = this.sysRouteConfService.removeById(id);
        String warning = this.sysRouteConfService.publishAfterChange(removed);
        return R.ok(removed, warning);
    }
}
