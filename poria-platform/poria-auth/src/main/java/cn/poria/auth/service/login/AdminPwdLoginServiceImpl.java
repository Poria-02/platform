package cn.poria.auth.service.login;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.Mode;
import cn.hutool.crypto.Padding;
import cn.hutool.crypto.symmetric.AES;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.security.component.AuthConfigProperties;
import cn.poria.common.security.constant.PlatLoginType;
import cn.poria.common.security.service.PlatLoginModel;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.service.PlatUserLoginService;
import cn.poria.common.security.service.VerifyCodeService;
import cn.poria.common.security.util.AdminPasswordExpiry;
import cn.poria.common.security.util.AuthConstant;
import cn.poria.common.security.util.PwdLockUtil;
import cn.poria.upms.api.dto.UserInfo;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.feign.RemoteUserService;
import jakarta.annotation.Resource;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.stereotype.Service;

import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.util.*;

/**
 * 管理台账号密码渠道。验证码、连续失败锁定和密码过期检查都在建立浏览器会话前完成。
 */
@Service(PlatUserLoginService.SERVICE_ID + PlatLoginType.ADMIN_PASSWORD)
public class AdminPwdLoginServiceImpl implements PlatUserLoginService {

    @Resource
    private RemoteUserService remoteUserService;

    @Resource
    private VerifyCodeService verifyCodeService;

    @Resource
    private PwdLockUtil pwdLockUtil;

    @Resource
    private AuthConfigProperties authConfigProperties;

    @Override
    public PlatUser authenticate(PlatLoginModel model) {
        verifyCodeService.checkVerifyCode(model.getRandomStr(), model.getVerifyCode());
        String username = decode(model.getUsername());
        String password = decode(model.getPassword());
        R<UserInfo> result = remoteUserService.info(username, SecurityConstants.FROM_IN);
        if (result == null || result.getCode() != CommonConstants.SUCCESS || result.getData() == null
                || result.getData().getSysUser() == null) {
            throw new BadCredentialsException("用户名或密码错误");
        }
        UserInfo info = result.getData();
        SysUser user = info.getSysUser();
        if (!CommonConstants.STATUS_NORMAL.equals(user.getLockFlag())) {
            throw new LockedException("用户名或密码错误");
        }

        String lockKey = AuthConstant.ADMIN_PWD_LIMIT_KEY + user.getUserId();
        pwdLockUtil.preProcessing(lockKey);
        pwdLockUtil.postProcessing(password, user.getPassword(), lockKey);
        // 有效天数和版本必须来自同一份策略，避免登录途中再次查询参数读到另一版本。
        if (info.getPasswordValidDays() <= 0 || StrUtil.isBlank(info.getPasswordPolicyVersion())) {
            throw new AuthenticationServiceException("密码策略暂不可用，请稍后重试");
        }
        long passwordExpiresAt = AdminPasswordExpiry.expiresAt(user.getLastPwdUpdateTime(), info.getPasswordValidDays());
        if (passwordExpiresAt <= System.currentTimeMillis()) {
            throw new CredentialsExpiredException("账号密码已过期，请修改");
        }

        Set<String> permissions = new HashSet<>();
        Set<String> roles = new HashSet<>();
        if (ArrayUtil.isNotEmpty(info.getRoles())) {
            Arrays.stream(info.getRoles()).forEach(roleId -> {
                permissions.add(SecurityConstants.ROLE + roleId);
                roles.add(String.valueOf(roleId));
            });
            if (info.getPermissions() != null) {
                permissions.addAll(Arrays.asList(info.getPermissions()));
            }
        }
        Collection<? extends GrantedAuthority> authorities = AuthorityUtils.createAuthorityList(permissions.toArray(String[]::new));
        String id = user.getUserId().toString();
        PlatUser principal = new PlatUser(id, user.getDeptId(), user.getPhone(), user.getAvatar(), id, user.getUsername(),
                user.getPassword(), model.getLoginType(), true, true, true, true, authorities, roles);
        principal.setFreezeVersion(info.getFreezeVersion());
        principal.setPasswordVersion(info.getPasswordVersion());
        principal.setUserVersion(info.getUserVersion());
        principal.setPermissionVersions(info.getPermissionVersions());
        principal.setPasswordChangedAt(user.getLastPwdUpdateTime().getTime());
        principal.setPasswordPolicyVersion(info.getPasswordPolicyVersion());
        principal.setPasswordExpiresAt(passwordExpiresAt);
        return principal;
    }

    private String decode(String value) {
        if (StrUtil.isBlank(value) || value.length() > 2048) {
            throw new BadCredentialsException("用户名或密码错误");
        }
        if (!authConfigProperties.isEnable()) {
            return value;
        }
        try {
            byte[] key = authConfigProperties.getEncodeKey().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            AES aes = new AES(Mode.CFB, Padding.NoPadding, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
            return aes.decryptStr(value);
        } catch (RuntimeException exception) {
            throw new BadCredentialsException("用户名或密码错误");
        }
    }
}
