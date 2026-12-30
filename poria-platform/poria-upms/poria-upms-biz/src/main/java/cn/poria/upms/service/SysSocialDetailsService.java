package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysSocialDetails;
import cn.poria.upms.api.vo.request.social.SocialDetailsModel;
import cn.poria.upms.api.vo.request.social.SocialDetailsQueryModel;
import cn.poria.upms.api.vo.response.social.SocialDetailsVo;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface SysSocialDetailsService extends IService<SysSocialDetails> {

    /** 分页查询第三方账号，密钥仅返回是否已配置。 */
    IPage<SocialDetailsVo> pageAccounts(SocialDetailsQueryModel model);

    /** 按账号类型、AppId 和备注筛选账号，按 ID 升序返回。 */
    List<SocialDetailsVo> listAccounts(SocialDetailsQueryModel model);

    /** 按类型和可选的 AppId 查询账号。未匹配或匹配到多个账号时抛出业务异常。 */
    SocialDetailsVo selectAccount(SocialDetailsQueryModel model);

    /** 新增账号时，同一类型下的 AppId 必须唯一。 */
    boolean addAccount(SocialDetailsModel model);

    /** 修改账号配置，密钥留空时保留原值。 */
    boolean updateAccount(SocialDetailsModel model);
}
