package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.service.PlatAuthorizationVersionService;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.vo.response.client.OAuthClientVO;
import cn.poria.upms.mapper.SysOauthClientDetailsMapper;
import cn.poria.upms.service.SysOauthClientDetailsService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 管理 OAuth 客户端的注册配置。写入前使用 Auth 相同的策略校验，更新时锁定原记录，
 * 只允许修改表单字段。客户端密钥只保存 BCrypt 摘要，管理查询不会回传摘要或私有扩展。
 */
@RequiredArgsConstructor
@Service
public class SysOauthClientDetailsServiceImpl extends ServiceImpl<SysOauthClientDetailsMapper, SysOauthClientDetails>
        implements SysOauthClientDetailsService {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private final PlatAuthorizationVersionService versionService;

    /** MySQL 共享锁允许并发鉴权，阻止配置在读取版本前被修改。未知 ID 和无效配置不创建版本键。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysOauthClientDetails getRegistration(String clientId) {
        if (StrUtil.isBlank(clientId)) {
            return null;
        }
        SysOauthClientDetails client = getOne(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, clientId)
                .last("LOCK IN SHARE MODE"));
        // 数据库排序规则可能忽略大小写，OAuth 的客户端标识必须精确匹配。
        if (client == null || !clientId.equals(client.getClientId())) {
            return null;
        }
        try {
            OAuthClientPolicy policy = OAuthClientPolicy.validate(client);
            if (!policy.isPublicClient() && !StrUtil.startWith(client.getClientSecret(), "{bcrypt}")) {
                return null;
            }
        } catch (ServiceException e) {
            return null;
        }
        String version = versionService.getClientVersion(clientId);
        if (StrUtil.isBlank(version)) {
            return null;
        }
        client.setClientVersion(version);
        return client;
    }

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
    public boolean save(SysOauthClientDetails clientDetails) {
        SysOauthClientDetails record = prepareRegistration(clientDetails, null);
        if (count(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, record.getClientId())) > 0) {
            throw new ServiceException("客户端 ID 已存在");
        }
        try {
            if (!super.save(record)) {
                return false;
            }
        } catch (DuplicateKeyException e) {
            throw new ServiceException("客户端 ID 已被使用，请更换其他 ID");
        }
        versionService.changeClientVersion(record.getClientId());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean removeByClientId(String clientId) {
        SysOauthClientDetails existing = getOne(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getClientId, clientId)
                .last("FOR UPDATE"));
        if (existing == null || !existing.getClientId().equals(clientId)) {
            throw new ServiceException("客户端不存在");
        }
        if (!removeById(existing.getId())) {
            return false;
        }
        versionService.changeClientVersion(existing.getClientId());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateClientById(SysOauthClientDetails clientDetails) {
        if (clientDetails.getId() == null) {
            throw new ServiceException("缺少客户端主键");
        }
        SysOauthClientDetails existing = getOne(Wrappers.<SysOauthClientDetails>lambdaQuery()
                .eq(SysOauthClientDetails::getId, clientDetails.getId())
                .last("FOR UPDATE"));
        if (existing == null || !existing.getClientId().equals(clientDetails.getClientId())) {
            throw new ServiceException("客户端不存在或客户端 ID 已改变，请刷新后重试");
        }
        SysOauthClientDetails record = prepareRegistration(clientDetails, existing);
        boolean updated = update(record, Wrappers.<SysOauthClientDetails>lambdaUpdate()
                .eq(SysOauthClientDetails::getId, existing.getId())
                .set(record.getRefreshTokenValidity() == null, SysOauthClientDetails::getRefreshTokenValidity, null));
        if (updated && securityChanged(existing, record)) {
            versionService.changeClientVersion(existing.getClientId());
        }
        return updated;
    }

    /** 只比较实际生效的安全配置，不因集合顺序、扩展字段、默认值或未启用的选项撤销授权。 */
    private boolean securityChanged(SysOauthClientDetails previous, SysOauthClientDetails current) {
        OAuthClientPolicy before;
        try {
            before = OAuthClientPolicy.validate(previous);
        } catch (ServiceException e) {
            // 从未启用的旧协议或无效配置恢复时，不允许沿用历史授权。
            return true;
        }
        OAuthClientPolicy after = OAuthClientPolicy.parse(current.getAdditionalInformation());
        Set<String> grants = csvValues(current.getAuthorizedGrantTypes());
        if (!grants.equals(csvValues(previous.getAuthorizedGrantTypes()))
                || !csvValues(previous.getScope()).equals(csvValues(current.getScope()))
                || !Objects.equals(Objects.requireNonNullElse(previous.getAccessTokenValidity(), 900),
                        current.getAccessTokenValidity())
                || !before.clientType().equals(after.clientType())
                || (!after.isPublicClient()
                        && !Objects.equals(previous.getClientSecret(), current.getClientSecret()))) {
            return true;
        }
        if (grants.contains("client_credentials")) {
            return false;
        }
        return !csvValues(previous.getWebServerRedirectUri()).equals(csvValues(current.getWebServerRedirectUri()))
                || !Objects.equals(previous.getAutoapprove(), current.getAutoapprove())
                || (grants.contains("refresh_token") && !Objects.equals(
                        Objects.requireNonNullElse(previous.getRefreshTokenValidity(), 604800),
                        current.getRefreshTokenValidity()))
                || !before.allowedLoginTypes().equals(after.allowedLoginTypes())
                || !before.loginPolicy().equals(after.loginPolicy())
                || ("LIMITED".equals(after.loginPolicy()) && before.maxSessions() != after.maxSessions())
                || before.idleTimeout() != after.idleTimeout()
                || before.maxSessionTime() != after.maxSessionTime()
                || before.ssoEnabled() != after.ssoEnabled()
                || before.returnUserInfo() != after.returnUserInfo();
    }

    private Set<String> csvValues(String value) {
        return Set.copyOf(Arrays.asList(value.split(",")));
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
            record.setRefreshTokenValidity(
                    input.getRefreshTokenValidity() == null ? 604800 : input.getRefreshTokenValidity());
        }
        record.setAdditionalInformation(
                policy.mergeWith(existing == null ? null : existing.getAdditionalInformation()));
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
        // BCrypt 每次编码都会生成新盐，重复输入相同密钥时保留原摘要，避免误判为轮换。
        if (existing != null && StrUtil.startWith(existing.getClientSecret(), "{bcrypt}")
                && ENCODER.matches(raw, existing.getClientSecret().substring("{bcrypt}".length()))) {
            return existing.getClientSecret();
        }
        return "{bcrypt}" + ENCODER.encode(raw);
    }
}
