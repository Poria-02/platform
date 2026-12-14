package cn.poria.common.security.service;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.SpringSecurityCoreVersion;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;

import java.io.Serial;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 登录渠道组装的用户主体。业务服务读取身份与权限，认证中心使用登录时的版本快照撤销旧会话。
 */
public class PlatUser extends User implements OAuth2AuthenticatedPrincipal {

    @Serial
    private static final long serialVersionUID = SpringSecurityCoreVersion.SERIAL_VERSION_UID;

    /**
     * 用户ID
     */
    @Getter
    private String id;

    /**
     * 部门ID
     */
    @Getter
    private Long orgId;

    /**
     * 手机号
     */
    @Getter
    private String phone;

    /**
     * 头像
     */
    @Getter
    private String avatar;

    //----------------------
    /**
     * 网易云信Token
     */
    @Getter
    @Setter
    private String imToken;

    /**
     * 医护ID
     */
    @Getter
    @Setter
    private String staffId;

    /**
     * 医护类型
     */
    @Getter
    @Setter
    private String staffType;


    @Setter
    @Getter
    private String name;

    @Setter
    @Getter
    private String loginType;

    /** 管理端登录时的冻结版本，刷新令牌时沿用登录快照。 */
    @JsonIgnore
    @Getter
    @Setter
    private String freezeVersion;

    /** 登录时由 UPMS 提供的密码版本，改密后随机更新，续期时沿用原快照。 */
    @JsonIgnore
    @Getter
    @Setter
    private String passwordVersion;

    /** 登录时的账号版本，删除用户、调整所属部门或重新分配角色后失效。 */
    @JsonIgnore
    @Getter
    @Setter
    private String userVersion;

    /** 按角色 ID 记录权限版本，任意一个角色变更都要求重新获取完整权限。 */
    @JsonIgnore
    @Getter
    @Setter
    private Map<String, String> permissionVersions;

    /** 上一次实际改密的时间戳，调整有效期时始终从改密时刻起算。 */
    @JsonIgnore
    @Getter
    @Setter
    private long passwordChangedAt;

    /** 登录时采用的策略版本，用于复核登录后是否曾超过密码有效期。 */
    @JsonIgnore
    @Getter
    @Setter
    private String passwordPolicyVersion;

    /** 登录时计算的初始到期时间戳，刷新令牌和静默续期不重置。 */
    @JsonIgnore
    @Getter
    @Setter
    private long passwordExpiresAt;

    /** 同一浏览器登录产生的多个授权共用该标识，重新换码不增加设备数量。 */
    @JsonIgnore
    @Getter
    @Setter
    private String sessionId;

    @Setter
    @Getter
    private Set<String> roles;

    /**
     * @param id                    用户ID
     * @param orgId                 机构id
     * @param phone                 手机号
     * @param avatar                头像
     * @param username              username
     * @param name                  姓名
     * @param password              密码
     * @param enabled               是否可用
     * @param accountNonExpired     账号是否过期
     * @param credentialsNonExpired 密码是否过期
     * @param accountNonLocked      账号是否锁定
     * @param authorities           权限列表
     * @param roles                 角色列表
     */
    public PlatUser(
            String id,
            Long orgId,
            String phone,
            String avatar,
            String username,
            String name,
            String password,
            String loginType,
            boolean enabled,
            boolean accountNonExpired,
            boolean credentialsNonExpired,
            boolean accountNonLocked,
            Collection<? extends GrantedAuthority> authorities,
            Set<String> roles
    ) {
        super(username, password, enabled, accountNonExpired, credentialsNonExpired, accountNonLocked, authorities);

        this.id = id;
        this.orgId = orgId;
        this.phone = phone;
        this.avatar = avatar;
        this.name = name;
        this.loginType = loginType;
        this.roles = roles;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return new HashMap<>();
    }
}
