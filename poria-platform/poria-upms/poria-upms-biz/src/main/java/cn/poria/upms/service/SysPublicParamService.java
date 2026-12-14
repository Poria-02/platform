package cn.poria.upms.service;

import cn.poria.common.core.util.R;
import cn.poria.upms.api.entity.SysPublicParam;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysPublicParamService extends IService<SysPublicParam> {

   String getSysPublicParamKeyToValue(String publicKey);

   /** 直接读取已启用的管理台密码有效期，供登录策略初始化和过期改密使用。 */
   int getPasswordValidDays();

   R updateParam(SysPublicParam sysPublicParam);

   R removeParam(Long publicId);

   R saveParam(SysPublicParam sysPublicParam);
}
