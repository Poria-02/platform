package cn.poria.upms.service.impl;

import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.core.util.R;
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
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SysRouteConfServiceImpl extends ServiceImpl<SysRouteConfMapper, SysRouteConf> implements SysRouteConfService {

    @Resource
    private RouteSnapshotStore routeSnapshotStore;

    @Override
    public Mono<Void> refresh() {
        this.routeSnapshotStore.replace(() -> {
            List<SysRouteConf> routes = this.list();
            return routes.stream().map(route -> {
                RouteDto routeDto = new RouteDto();
                BeanUtils.copyProperties(route, routeDto);
                return routeDto;
            }).toList();
        });
        log.info("网关路由快照刷新完成");
        return Mono.empty();
    }

    @Override
    public R<Boolean> publishAfterChange(R<Boolean> result) {
        if (result.isSuccess() && Boolean.TRUE.equals(result.getData())) {
            try {
                this.refresh();
            } catch (RuntimeException e) {
                log.warn("路由配置已变更，快照发布失败", e);
                return R.ok(Boolean.TRUE, "配置已变更，但路由发布失败，请手动重试发布");
            }
        }
        return result;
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
