package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysPublicParam;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysPublicParamService extends IService<SysPublicParam> {

    /** 普通参数不存在时返回 {@code null}，密码有效期单独读取并校验启用状态。 */
    String getSysPublicParamKeyToValue(String publicKey);

    /** 读取管理端密码有效天数，要求恰好一条启用配置且值为正整数。 */
    int getPasswordValidDays();

    /** 更新参数。密码有效期变化或重新启用时同步更新登录策略版本。 */
    boolean updateParam(SysPublicParam sysPublicParam);

    /** 系统内置参数和管理端密码有效期参数均禁止删除。 */
    boolean removeParam(Long publicId);

    /** 返回实际写入结果，参数键重复时抛出业务异常。 */
    boolean saveParam(SysPublicParam sysPublicParam);
}
