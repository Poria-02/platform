package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysRouteConf;
import cn.poria.upms.api.vo.response.route.RouteVo;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface SysRouteConfService extends IService<SysRouteConf> {

    /** 同步发布路由快照，发布失败时抛出异常。 */
    void refresh();

    /**
     * 配置变更成功后同步发布路由快照。
     *
     * @param changed 本次保存或删除是否成功
     * @return 发布失败时返回重试提示，未发布或发布成功时返回 {@code null}
     */
    String publishAfterChange(boolean changed);

    List<RouteVo> queryList();
}
