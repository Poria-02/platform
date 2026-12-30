package cn.poria.upms.service;

import cn.poria.upms.api.dto.SensitiveInfo;
import cn.poria.upms.api.entity.SysSensitiveLog;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysSensitiveLogService extends IService<SysSensitiveLog> {

    /** 以当前登录账号为操作人，保存敏感信息访问记录。 */
    void saveSensitiveLog(SensitiveInfo sensitiveInfo);
}
