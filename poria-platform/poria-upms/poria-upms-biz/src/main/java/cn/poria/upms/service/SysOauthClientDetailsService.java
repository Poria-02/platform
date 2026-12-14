package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.vo.response.client.OAuthClientVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * OAuth 客户端注册信息管理。管理端查询使用只读视图，认证内部接口保留完整实体。
 */
public interface SysOauthClientDetailsService extends IService<SysOauthClientDetails> {

    /** 认证中心专用，读取当前有效的注册配置及其对应版本。 */
    SysOauthClientDetails getRegistration(String clientId);

    /** 按客户端 ID 精确查找，保留原接口的列表响应结构。 */
    List<OAuthClientVO> listByClientId(String clientId);

    /** 按客户端 ID 关键字分页查询，按主键倒序展示。 */
    IPage<OAuthClientVO> pageClients(long current, long size, String clientId);

    /** 校验授权方式、登录渠道并保存新客户端。 */
    @Override
    boolean save(SysOauthClientDetails clientDetails);

    /** 按客户端 ID 删除并使该客户端已有的授权失效。 */
    Boolean removeByClientId(String clientId);

    /** 更新客户端可编辑配置，机密客户端未填写新密钥时保留旧值。 */
    Boolean updateClientById(SysOauthClientDetails clientDetails);
}
