package cn.poria.upms.service.impl;

import cn.poria.common.core.dto.RouteDto;
import cn.poria.upms.api.entity.SysRouteConf;
import cn.poria.upms.api.vo.response.route.RouteVo;
import cn.poria.upms.mapper.SysRouteConfMapper;
import cn.poria.upms.service.SysRouteConfService;
import cn.poria.upms.support.RouteSnapshotStore;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SysRouteConfServiceImpl extends ServiceImpl<SysRouteConfMapper, SysRouteConf>
        implements SysRouteConfService {

    @Resource
    private RouteSnapshotStore routeSnapshotStore;

    @Override
    public void refresh() {
        this.routeSnapshotStore.replace(() -> {
            List<SysRouteConf> routes = this.list();
            return routes.stream().map(route -> {
                RouteDto routeDto = new RouteDto();
                BeanUtils.copyProperties(route, routeDto);
                return routeDto;
            }).toList();
        });
        log.info("网关路由快照刷新完成");
    }

    @Override
    public String publishAfterChange(boolean changed) {
        if (!changed) {
            return null;
        }
        try {
            this.refresh();
            return null;
        } catch (RuntimeException e) {
            log.warn("路由配置已变更，快照发布失败", e);
            return "配置已变更，但路由发布失败，请手动重试发布";
        }
    }

    @Override
    public List<RouteVo> queryList() {
        return this.list().stream().map((sysRouteConf) -> {
            RouteVo routeVo = new RouteVo();
            BeanUtils.copyProperties(sysRouteConf, routeVo);
            return routeVo;
        }).collect(Collectors.toList());
    }
}
