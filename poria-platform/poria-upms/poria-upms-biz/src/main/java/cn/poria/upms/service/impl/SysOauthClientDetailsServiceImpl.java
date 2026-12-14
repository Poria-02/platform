package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.vo.response.client.OAuthClientVO;
import cn.poria.upms.mapper.SysOauthClientDetailsMapper;
import cn.poria.upms.service.SysOauthClientDetailsService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 管理 OAuth 客户端的注册配置。写入前使用 Auth 相同的策略校验，更新时锁定原记录，
 * 只允许修改表单字段。客户端密钥只保存 BCrypt 摘要，管理查询不会回传摘要或私有扩展。
 */
@Service
public class SysOauthClientDetailsServiceImpl extends ServiceImpl<SysOauthClientDetailsMapper, SysOauthClientDetails>
        implements SysOauthClientDetailsService {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    @Override
    public List<OAuthClientVO> listByClientId(String clientId) {
        return list(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, clientId))
                .stream().map(OAuthClientVO::new).toList();
    }

    @Override
    public IPage<OAuthClientVO> pageClients(long current, long size, String clientId) {
        if (current < 1 || size < 1 || size > 100) {
            throw new ServiceException("页码须为正数，每页最多查询 100 条记录");
        }
        Page<SysOauthClientDetails> page = page(new Page<>(current, size),
                Wrappers.<SysOauthClientDetails>lambdaQuery()
                        .like(StrUtil.isNotBlank(clientId), SysOauthClientDetails::getClientId, clientId)
                        .orderByDesc(SysOauthClientDetails::getId));
        return page.convert(OAuthClientVO::new);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.CLIENT_DETAILS_KEY, key = "#clientDetails.clientId")
    public boolean save(SysOauthClientDetails clientDetails) {
        SysOauthClientDetails record = prepareRegistration(clientDetails, null);
        if (count(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, record.getClientId())) > 0) {
            throw new ServiceException("客户端 ID 已存在");
        }
        try {
            return super.save(record);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("客户端 ID 已被使用，请更换其他 ID");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.CLIENT_DETAILS_KEY, key = "#clientId")
    public Boolean removeByClientId(String clientId) {
        SysOauthClientDetails existing = getOne(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, clientId).last("FOR UPDATE"));
        if (existing == null || !existing.getClientId().equals(clientId)) {
            throw new ServiceException("客户端不存在");
        }
        return removeById(existing.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.CLIENT_DETAILS_KEY, key = "#clientDetails.clientId")
    public Boolean updateClientById(SysOauthClientDetails clientDetails) {
        if (clientDetails.getId() == null) {
            throw new ServiceException("缺少客户端主键");
        }
        SysOauthClientDetails existing = getOne(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getId, clientDetails.getId()).last("FOR UPDATE"));
        if (existing == null || !existing.getClientId().equals(clientDetails.getClientId())) {
            throw new ServiceException("客户端不存在或客户端 ID 已改变，请刷新后重试");
        }
        SysOauthClientDetails record = prepareRegistration(clientDetails, existing);
        return update(record, Wrappers.<SysOauthClientDetails>lambdaUpdate()
                .eq(SysOauthClientDetails::getId, existing.getId())
                .set(record.getRefreshTokenValidity() == null, SysOauthClientDetails::getRefreshTokenValidity, null));
    }

    @Override
    @CacheEvict(value = CacheConstants.CLIENT_DETAILS_KEY, allEntries = true)
    public void clearClientCache() {
    }

    /** 重新构建写入实体，忽略请求中的主键、删除标记、支付参数和其他扩展字段。 */
    private SysOauthClientDetails prepareRegistration(SysOauthClientDetails input, SysOauthClientDetails existing) {
        OAuthClientPolicy policy = OAuthClientPolicy.validate(input);
        SysOauthClientDetails record = new SysOauthClientDetails();
        record.setClientId(input.getClientId());
        record.setScope(input.getScope());
        record.setAuthorizedGrantTypes(input.getAuthorizedGrantTypes());
        record.setWebServerRedirectUri(StrUtil.blankToDefault(input.getWebServerRedirectUri(), ""));
        record.setAutoapprove("true".equals(input.getAutoapprove()) ? "true" : "false");
        record.setAccessTokenValidity(input.getAccessTokenValidity() == null ? 900 : input.getAccessTokenValidity());
        if (input.getAuthorizedGrantTypes().contains("refresh_token")) {
            record.setRefreshTokenValidity(input.getRefreshTokenValidity() == null ? 604800 : input.getRefreshTokenValidity());
        }
        record.setAdditionalInformation(policy.mergeWith(existing == null ? null : existing.getAdditionalInformation()));
        record.setClientSecret(resolveSecret(policy, input.getClientSecret(), existing));
        return record;
    }

    /** 公开客户端无需密钥。机密客户端只保留旧摘要，历史明文在首次保存时转成 BCrypt。 */
    private String resolveSecret(OAuthClientPolicy policy, String raw, SysOauthClientDetails existing) {
        if (policy.isPublicClient()) {
            if (StrUtil.isNotEmpty(raw)) {
                throw new ServiceException("公开客户端请勿填写密钥");
            }
            return "";
        }
        if (StrUtil.isEmpty(raw)) {
            if (existing == null || StrUtil.isBlank(existing.getClientSecret())
                    || OAuthClientPolicy.parse(existing.getAdditionalInformation()).isPublicClient()) {
                throw new ServiceException("机密客户端必须配置密钥");
            }
            raw = existing.getClientSecret();
            if (raw.startsWith("{bcrypt}")) {
                return raw;
            }
            if (raw.getBytes(StandardCharsets.UTF_8).length > 72 || !raw.equals(raw.strip())) {
                throw new ServiceException("旧密钥无法安全迁移，请填写新密钥");
            }
            return "{bcrypt}" + ENCODER.encode(raw);
        }
        if (raw.length() < 16 || raw.getBytes(StandardCharsets.UTF_8).length > 72 || !raw.equals(raw.strip())) {
            throw new ServiceException("客户端密钥至少 16 个字符且不超过 72 字节，首尾不能有空格");
        }
        return "{bcrypt}" + ENCODER.encode(raw);
    }
}
