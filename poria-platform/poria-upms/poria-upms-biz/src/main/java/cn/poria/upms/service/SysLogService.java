package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysLog;
import cn.poria.upms.api.vo.request.log.PreLogModel;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface SysLogService extends IService<SysLog> {

    /** 将前端上报的异常批量保存为类型 9 的系统日志。 */
    Boolean saveBatchLogs(List<PreLogModel> preLogModels);
}
