package cn.poria.upms.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.Mode;
import cn.hutool.crypto.Padding;
import cn.hutool.crypto.digest.MD5;
import cn.hutool.crypto.symmetric.AES;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.IPUtils;
import cn.poria.common.core.util.R;
import cn.poria.common.data.datascope.DataScope;
import cn.poria.common.security.component.AuthConfigProperties;
import cn.poria.common.security.component.PermissionService;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.service.VerifyCodeService;
import cn.poria.common.security.util.AdminPasswordExpiry;
import cn.poria.common.security.util.AdminPasswordPolicy;
import cn.poria.common.security.util.AuthConstant;
import cn.poria.common.security.util.PwdLockUtil;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.dto.AdminSendCodeDTO;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.dto.UserInfo;
import cn.poria.upms.api.dto.UserPwdUpdateDTO;
import cn.poria.upms.api.entity.*;
import cn.poria.upms.api.util.ParamResolver;
import cn.poria.upms.api.vo.request.user.UserProfileUpdateModel;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import cn.poria.upms.api.vo.response.user.UserProfileVO;
import cn.poria.upms.api.vo.response.user.UserVO;
import cn.poria.upms.mapper.SysUserMapper;
import cn.poria.upms.service.*;
import cn.poria.upms.support.AdminRoleGuard;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final String DUMMY_PASSWORD_HASH = ENCODER.encode(RandomUtil.randomString(32));
    private static final Duration SMS_CODE_TTL = Duration.ofMinutes(5);
    private static final int PASSWORD_MIN_LENGTH = 8;
    private static final int PASSWORD_MAX_LENGTH = 20;
    // 与浏览器一致，长度按 UTF-16 计算，空白字符包括 Unicode 分隔符和 BOM。
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9])[^\\s\\p{Z}\\uFEFF]+", Pattern.DOTALL);
    private static final String USER_PAGE = "sys_user_page";
    private static final String USER_GET = "sys_user_get";
    private static final String USER_ADD = "sys_user_add";
    private static final String USER_EDIT = "sys_user_edit";
    private static final String USER_DELETE = "sys_user_del";
    private static final String USER_QUERY = "sys_user_query";
    private static final String USER_PARENT = "sys_user_parent";

    @Resource
    private AuthConfigProperties authConfigProperties;

    @Resource
    private VerifyCodeService verifyCodeService;

    @Resource
    private PwdLockUtil pwdLockUtil;

    @Resource
    private SysPublicParamService sysPublicParamService;

    @Resource(name = "pms")
    private PermissionService permissionService;

    @Resource
    private AdminRoleGuard adminRoleGuard;

    @Resource
    private SysMenuService sysMenuService;

    @Resource
    private SysRoleService sysRoleService;

    @Resource
    private SysDeptService sysDeptService;

    @Resource
    private SysUserRoleService sysUserRoleService;

    @Resource
    private SysDeptRelationService sysDeptRelationService;

    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate redisTemplate;

    @Resource
    private PlatRedisOAuth2AuthorizationService authorizationService;

    @Resource
    private CacheManager cacheManager;

    @Value("#{'${write.mobiles}'.split(',')}")
    private List<String> writeMobiles;

    @Value(ServiceNameConstants.MESSAGE_SERVICE)
    private String messageServiceUrl;

    @Transactional(rollbackFor = {Exception.class})
    public Boolean saveUser(UserDTO userDto) {
        checkUserPermission(USER_ADD);
        if (CollectionUtil.isEmpty(userDto.getRole())) {
            throw new ServiceException("请选择角色");
        }
        this.adminRoleGuard.load(true).checkAssignment(userDto.getRole());
        Long deptId = userDto.getDeptId();
        DataScope scope = new DataScope();
        if (deptId == null || this.baseMapper.lockDepartmentForCreate(deptId, scope) == null
                || !scope.allows(deptId)) {
            throw new AccessDeniedException("目标部门不存在或不在可新增范围内");
        }
        if (StrUtil.isBlank(userDto.getPassword())) {
            throw new ServiceException("请填写密码");
        }
        AES aes = new AES(
                Mode.CFB, Padding.NoPadding,
                new SecretKeySpec(this.authConfigProperties.getEncodeKey().getBytes(), "AES"),
                new IvParameterSpec(this.authConfigProperties.getEncodeKey().getBytes()));
        String password = aes.decryptStr(userDto.getPassword());
        this.checkNewPassword(password);

        SysUser one = this.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, userDto.getPhone()));
        if (null != one) {
            throw new ServiceException("手机号已注册");
        } else {
            SysUser sysUser = new SysUser();
            BeanUtils.copyProperties(userDto, sysUser, "userId", "password");
            sysUser.setDelFlag(CommonConstants.STATUS_NORMAL);
            sysUser.setPassword(ENCODER.encode(password));
            sysUser.setLastPwdUpdateTime(new Date());
            this.baseMapper.insert(sysUser);
            List<SysUserRole> userRoleList = userDto.getRole().stream().map((roleId) -> {
                SysUserRole userRole = new SysUserRole();
                userRole.setUserId(sysUser.getUserId());
                userRole.setRoleId(roleId);
                return userRole;
            }).collect(Collectors.toList());
            if (!this.sysUserRoleService.saveBatch(userRoleList)) {
                throw new ServiceException("用户角色保存失败");
            }
            return Boolean.TRUE;
        }
    }

    public Boolean bindYXToken(Integer userId, String yxToken) {
        SysUser sysUser = this.getById(userId);
        if (sysUser == null) {
            return false;
        } else {
            sysUser.setYxToken(yxToken);
            return this.updateById(sysUser);
        }
    }

    public UserInfo findUserInfo(SysUser sysUser, String userType) {
        AdminPasswordPolicy policy = authorizationService.getAdminPasswordPolicy(sysPublicParamService::getPasswordValidDays);
        if (policy == null) {
            return null;
        }
        UserInfo userInfo = new UserInfo();
        userInfo.setPasswordPolicyVersion(policy.version());
        userInfo.setPasswordValidDays(policy.days());
        String id = sysUser.getUserId().toString();
        userInfo.setUserVersion(authorizationService.getAdminUserVersion(id));
        userInfo.setFreezeVersion(authorizationService.getAdminFreezeVersion(id));
        userInfo.setPasswordVersion(authorizationService.getAdminPasswordVersion(id));
        // 先取版本再核对当前账号，避免登录与改密、删号或调部门并发时沿用旧身份。
        SysUser current = getById(sysUser.getUserId());
        if (current == null || !Objects.equals(current.getUsername(), sysUser.getUsername())) {
            return null;
        }
        userInfo.setSysUser(current);
        List<Long> roleIds = this.sysRoleService.findRolesByUserId(sysUser.getUserId()).stream()
                .map(SysRole::getRoleId)
                .collect(Collectors.toList());
        userInfo.setPermissionVersions(authorizationService.getRolePermissionVersions(roleIds));
        // 角色本身可能在读取版本前被删除，此时不可签发携带旧角色的身份。
        if (!roleIds.isEmpty() && !new HashSet<>(roleIds).equals(this.sysRoleService.findRolesByUserId(current.getUserId())
                .stream().map(SysRole::getRoleId).collect(Collectors.toSet()))) {
            return null;
        }
        userInfo.setRoles(ArrayUtil.toArray(roleIds, Long.class));
        List<MenuVO> menus = this.sysMenuService.findMenusByRoleIds(roleIds, userType);
        Set<String> permissions = menus.stream()
                .map(MenuVO::getPermission)
                .filter(StrUtil::isNotEmpty)
                .collect(Collectors.toSet());
        userInfo.setPermissions(ArrayUtil.toArray(permissions, String.class));
        return userInfo;
    }

    /** 接口由 Controller 的 @PreAuthorize 鉴权。这里复核撤权，按钮权限取登录态与当前授权的交集。 */
    private Set<String> checkUserPermission(String required, String... buttons) {
        PlatUser user = SecurityUtils.getUser();
        if (user == null || CollectionUtil.isEmpty(user.getRoles())) {
            throw new AccessDeniedException("无权执行该操作");
        }
        List<String> permissions = new ArrayList<>();
        permissions.add(required);
        for (String button : buttons) {
            if (this.permissionService.hasPermission(button)) {
                permissions.add(button);
            }
        }
        Set<String> granted = this.baseMapper.listAdminPermissions(user.getId(), user.getRoles(), permissions);
        if (!granted.contains(required)) {
            throw new AccessDeniedException("操作权限已变更，请重新登录");
        }
        return granted;
    }

    @Transactional(readOnly = true)
    public IPage<UserVO> getUsersWithRolePage(Page page, UserDTO userDTO) {
        Set<String> permissions = checkUserPermission(USER_PAGE, USER_GET, USER_EDIT, USER_DELETE);
        IPage<UserVO> users = this.baseMapper.getUserVosPage(page, userDTO, new DataScope());
        if (users.getRecords().isEmpty()) {
            return users;
        }
        // 仅加载当前页可见用户的角色，避免多角色关联影响分页总数。
        List<Long> userIds = users.getRecords().stream().map(UserVO::getUserId).toList();
        Map<Long, UserVO> rolesByUser = this.baseMapper.listRolesByUserIds(userIds);
        boolean canEdit = permissions.contains(USER_GET) && permissions.contains(USER_EDIT);
        boolean canDelete = permissions.contains(USER_DELETE);
        AdminRoleGuard.Access access = this.adminRoleGuard.load(false);
        for (UserVO user : users.getRecords()) {
            UserVO roles = rolesByUser.get(user.getUserId());
            user.setRoleList(roles == null ? new ArrayList<>() : roles.getRoleList());
            boolean manageable = access.canEdit(user.getUserId());
            user.setLastAdministrator(access.isLast(user.getUserId()));
            user.setCanEdit(canEdit && manageable);
            user.setCanDelete(canDelete && manageable && !user.isLastAdministrator());
        }
        return users;
    }

    @Transactional(readOnly = true)
    public UserVO selectUserVoById(Integer id) {
        Set<String> permissions = checkUserPermission(USER_GET, USER_EDIT);
        UserVO user = this.baseMapper.getUserVoById(id, new DataScope());
        if (user == null) {
            throw new AccessDeniedException("用户不存在或不在可查看范围内");
        }
        AdminRoleGuard.Access access = this.adminRoleGuard.load(false);
        user.setLastAdministrator(access.isLast(user.getUserId()));
        user.setCanEdit(permissions.contains(USER_EDIT) && access.canEdit(user.getUserId()));
        if (user.isCanEdit()) {
            user.setEditableDepartments(this.sysDeptService.selectTree());
        }
        return user;
    }

    @Override
    public SysUser getAdminUserByUsername(String username) {
        checkUserPermission(USER_QUERY);
        SysUser user = this.baseMapper.getAdminUserByUsername(username, new DataScope());
        if (user == null) {
            throw new AccessDeniedException("用户不存在或不在可查看范围内");
        }
        return user;
    }

    @Override
    public UserProfileVO getUserProfile(String userId) {
        SysUser user = this.getById(userId);
        if (user == null) {
            throw new ServiceException("当前账号不存在");
        }
        UserProfileVO profile = new UserProfileVO();
        profile.setUserId(user.getUserId());
        profile.setUsername(user.getUsername());
        profile.setPhone(user.getPhone());
        profile.setAvatar(user.getAvatar());
        profile.setLockFlag(user.getLockFlag());
        profile.setCreateTime(user.getCreateTime());
        profile.setUpdateTime(user.getUpdateTime());
        if (user.getDeptId() != null) {
            SysDept dept = this.sysDeptService.getById(user.getDeptId());
            if (dept != null) {
                profile.setDeptName(dept.getName());
            }
        }
        profile.setRoles(this.sysRoleService.findRolesByUserId(user.getUserId()).stream()
                .map(SysRole::getRoleName).filter(StrUtil::isNotBlank).distinct().toList());
        return profile;
    }

    @Transactional(rollbackFor = {Exception.class})
    public Boolean deleteUserById(Long userId) {
        checkUserPermission(USER_DELETE);
        AdminRoleGuard.Access access = this.adminRoleGuard.load(true);
        DataScope scope = new DataScope();
        SysUser sysUser = this.baseMapper.lockUserForDelete(userId, scope);
        if (sysUser == null || !scope.allows(sysUser.getDeptId())) {
            throw new AccessDeniedException("用户不存在或不在可删除范围内");
        }
        access.checkDelete(sysUser.getUserId());
        this.sysUserRoleService.deleteByUserId(sysUser.getUserId());
        if (!this.removeById(sysUser.getUserId())) {
            throw new ServiceException("用户删除失败");
        }
        authorizationService.changeAdminIdentity(sysUser.getUserId().toString());
        new TransactionAwareCacheDecorator(Objects.requireNonNull(this.cacheManager.getCache(CacheConstants.USER_DETAILS)))
                .evict(sysUser.getUsername());
        return Boolean.TRUE;
    }

    @Transactional(rollbackFor = {Exception.class})
    public R<Boolean> updateUserInfo(UserProfileUpdateModel model) {
        PlatUser principal = SecurityUtils.getUser();
        if (principal == null) {
            throw new AccessDeniedException("请先使用平台账号登录");
        }
        SysUser current = this.getById(principal.getId());
        if (current == null) {
            throw new ServiceException("当前账号不存在");
        }

        boolean changePhone = StrUtil.isNotEmpty(model.getPhone());
        boolean changePassword = StrUtil.isNotBlank(model.getNewpassword1());
        if (changePassword != StrUtil.isNotBlank(model.getPassword())) {
            return R.failed("修改密码时请同时填写原密码和新密码");
        }
        if (!changePhone && !changePassword && model.getAvatar() == null) {
            return R.failed("请填写要修改的个人资料");
        }
        if (changePhone) {
            this.verifyPhone(current.getPhone(), model.getPhone());
        }

        LambdaUpdateWrapper<SysUser> update = Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getUserId, current.getUserId())
                .set(changePhone, SysUser::getPhone, model.getPhone())
                .set(model.getAvatar() != null, SysUser::getAvatar, model.getAvatar());
        String encodedPassword = null;
        if (changePassword) {
            AES aes = new AES(
                    Mode.CFB, Padding.NoPadding,
                    new SecretKeySpec(this.authConfigProperties.getEncodeKey().getBytes(), "AES"),
                    new IvParameterSpec(this.authConfigProperties.getEncodeKey().getBytes()));
            String oldPassword = aes.decryptStr(model.getPassword());
            String newPassword = aes.decryptStr(model.getNewpassword1());
            if (!ENCODER.matches(oldPassword, current.getPassword())) {
                return R.failed("原密码错误，修改失败");
            }
            if (StrUtil.equals(oldPassword, newPassword)) {
                return R.failed("新密码与原密码相同，修改失败");
            }
            this.checkNewPassword(newPassword);
            encodedPassword = ENCODER.encode(newPassword);
            update.eq(SysUser::getPassword, current.getPassword())
                    .set(SysUser::getPassword, encodedPassword)
                    .set(SysUser::getLastPwdUpdateTime, new Date());
        }

        if (!this.update(update)) {
            return R.failed("个人资料已变更，请刷新后重试");
        }
        if (changePassword) {
            this.authorizationService.revokeAdminSessions(current.getUserId().toString());
        }
        new TransactionAwareCacheDecorator(Objects.requireNonNull(this.cacheManager.getCache(CacheConstants.USER_DETAILS)))
                .evict(current.getUsername());
        return R.ok(true);
    }

    private void verifyPhone(String oldPhone, String phone) {
        if (!StrUtil.equals(oldPhone, phone)) {
            SysUser phoneUser = this.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, phone));
            if (null != phoneUser) {
                throw new ServiceException("手机号已注册");
            }
        }

    }

    @Transactional(rollbackFor = {Exception.class})
    @CacheEvict(value = CacheConstants.USER_DETAILS, key = "#userDto.username", condition = "#result.success")
    public R<Boolean> updateUserPwd(UserPwdUpdateDTO userDto) {
        try {
            this.verifyCodeService.checkVerifyCode(userDto.getRandomStr(), userDto.getVerifyCode());
        } catch (BadCredentialsException ex) {
            return R.failed("验证码错误或已失效");
        }

        String errorMsg = "账号或原密码错误，或当前无法修改密码";
        String username = userDto.getUsername();
        String password = userDto.getPassword();
        String newPassword = userDto.getNewpassword1();
        if (this.authConfigProperties.isEnable()) {
            try {
                byte[] key = this.authConfigProperties.getEncodeKey().getBytes(StandardCharsets.UTF_8);
                AES aes = new AES(Mode.CFB, Padding.NoPadding, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
                username = aes.decryptStr(username);
                password = aes.decryptStr(password);
                newPassword = aes.decryptStr(newPassword);
            } catch (RuntimeException ex) {
                return R.failed(errorMsg);
            }
        }
        if (StrUtil.isBlank(username) || StrUtil.isBlank(password) || StrUtil.isBlank(newPassword)) {
            return R.failed(errorMsg);
        }

        SysUser current = this.getOne(Wrappers.<SysUser>lambdaQuery()
                .select(SysUser::getUserId, SysUser::getUsername, SysUser::getPassword, SysUser::getLastPwdUpdateTime)
                .eq(SysUser::getUsername, username)
                .eq(SysUser::getLockFlag, CommonConstants.STATUS_NORMAL));
        if (current == null || StrUtil.isBlank(current.getPassword())) {
            // 账号不存在、已删除或被冻结时仍执行一次 BCrypt，减少按响应时长识别账号的差异。
            ENCODER.matches(password, DUMMY_PASSWORD_HASH);
            return R.failed(errorMsg);
        }

        String lockKey = AuthConstant.ADMIN_PWD_LIMIT_KEY + current.getUserId();
        try {
            this.pwdLockUtil.preProcessing(lockKey);
            this.pwdLockUtil.postProcessing(password, current.getPassword(), lockKey);
        } catch (BadCredentialsException ex) {
            return R.failed(errorMsg);
        }
        int validDays = this.sysPublicParamService.getPasswordValidDays();
        Date lastUpdate = current.getLastPwdUpdateTime();
        if (!AdminPasswordExpiry.isExpired(lastUpdate, validDays)) {
            return R.failed(errorMsg);
        }
        if (ENCODER.matches(newPassword, current.getPassword())) {
            return R.failed("新密码不能与原密码相同");
        }
        String error = this.newPasswordError(newPassword);
        if (error != null) {
            return R.failed(error);
        }

        // 再次限制账号状态、密码和更新时间，避免校验期间的冻结或其他改密被覆盖。
        String encodedPassword = ENCODER.encode(newPassword);
        boolean updated = this.update(Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getUserId, current.getUserId())
                .eq(SysUser::getUsername, current.getUsername())
                .eq(SysUser::getLockFlag, CommonConstants.STATUS_NORMAL)
                .eq(SysUser::getPassword, current.getPassword())
                .isNull(lastUpdate == null, SysUser::getLastPwdUpdateTime)
                .eq(lastUpdate != null, SysUser::getLastPwdUpdateTime, lastUpdate)
                .set(SysUser::getPassword, encodedPassword)
                .set(SysUser::getLastPwdUpdateTime, new Date()));
        if (!updated) {
            return R.failed(errorMsg);
        }
        this.authorizationService.revokeAdminSessions(current.getUserId().toString());
        userDto.setUsername(current.getUsername());
        return R.ok(true);
    }

    @Transactional(rollbackFor = {Exception.class})
    @CacheEvict(value = CacheConstants.USER_DETAILS, key = "#userDto.username")
    public Boolean updateUser(UserDTO userDto) {
        checkUserPermission(USER_EDIT);
        AdminRoleGuard.Access access = this.adminRoleGuard.load(true);
        DataScope scope = new DataScope();
        SysUser one = this.baseMapper.lockUserForEdit(userDto.getUserId(), scope);
        if (one == null || !scope.allows(one.getDeptId())) {
            throw new AccessDeniedException("用户不存在或不在可编辑范围内");
        }
        access.checkEdit(one.getUserId(), userDto.getRole(), userDto.getLockFlag());
        Long targetDept = userDto.getDeptId();
        if (targetDept != null && !targetDept.equals(one.getDeptId())
                && (!scope.allows(targetDept) || this.baseMapper.lockDepartmentForCreate(targetDept, scope) == null)) {
            throw new AccessDeniedException("目标部门不在可编辑范围内");
        }
        if (null != userDto.getPhone() && !userDto.getPhone().isEmpty()) {
            this.verifyPhone(one.getPhone(), userDto.getPhone());
        }

        SysUser sysUser = new SysUser();
        BeanUtils.copyProperties(userDto, sysUser, "password", "lastPwdUpdateTime", "delFlag");
        sysUser.setUpdateTime(LocalDateTime.now());
        if (StrUtil.isNotBlank(userDto.getPassword())) {
            AES aes = new AES(
                    Mode.CFB, Padding.NoPadding,
                    new SecretKeySpec(this.authConfigProperties.getEncodeKey().getBytes(), "AES"),
                    new IvParameterSpec(this.authConfigProperties.getEncodeKey().getBytes()));
            String password = aes.decryptStr(userDto.getPassword());
            this.checkNewPassword(password);
            if (ENCODER.matches(password, one.getPassword())) {
                throw new ServiceException("新密码不能与原密码相同");
            }
            sysUser.setPassword(ENCODER.encode(password));
            sysUser.setLastPwdUpdateTime(new Date());
            this.redisTemplate.delete(AuthConstant.ADMIN_PWD_LIMIT_KEY + sysUser.getUserId());
        }

        if (!this.updateById(sysUser)) {
            return false;
        }
        boolean identityChanged = targetDept != null && !targetDept.equals(one.getDeptId())
                || StrUtil.isNotBlank(userDto.getUsername()) && !userDto.getUsername().equals(one.getUsername());
        if (userDto.getRole() != null) {
            Set<Long> previousRoles = sysUserRoleService.list(Wrappers.<SysUserRole>lambdaQuery()
                            .select(SysUserRole::getRoleId).eq(SysUserRole::getUserId, userDto.getUserId()))
                    .stream().map(SysUserRole::getRoleId).collect(Collectors.toSet());
            identityChanged |= !previousRoles.equals(new HashSet<>(userDto.getRole()));
            this.sysUserRoleService.remove(Wrappers.<SysUserRole>lambdaUpdate()
                    .eq(SysUserRole::getUserId, userDto.getUserId()));
            userDto.getRole().forEach((roleId) -> {
                SysUserRole userRole = new SysUserRole();
                userRole.setUserId(sysUser.getUserId());
                userRole.setRoleId(roleId);
                if (!userRole.insert()) {
                    throw new ServiceException("用户角色保存失败");
                }
            });
        }
        if (identityChanged) {
            authorizationService.changeAdminIdentity(sysUser.getUserId().toString());
        }
        if (sysUser.getPassword() != null) {
            this.authorizationService.revokeAdminSessions(sysUser.getUserId().toString());
        }
        if (sysUser.getLockFlag() != null) {
            boolean frozen = CommonConstants.STATUS_LOCK.equals(sysUser.getLockFlag());
            if (frozen != CommonConstants.STATUS_LOCK.equals(one.getLockFlag())) {
                this.authorizationService.changeAdminFreezeState(sysUser.getUserId().toString(), frozen);
            }
        }
        return Boolean.TRUE;
    }

    @Transactional(readOnly = true)
    public List<SysUser> listAncestorUsers(String username) {
        checkUserPermission(USER_PARENT);
        SysUser sysUser = this.baseMapper.getAdminUserByUsername(username, new DataScope());
        if (sysUser == null || sysUser.getDeptId() == null) {
            return List.of();
        }
        SysDept sysDept = this.sysDeptService.getById(sysUser.getDeptId());
        if (sysDept == null || sysDept.getParentId() == null || sysDept.getParentId() <= 0) {
            return List.of();
        }
        return this.baseMapper.listUsersByDept(sysDept.getParentId(), new DataScope());
    }

    private List<Long> getChildDepts() {
        Long deptId = SecurityUtils.getUser().getOrgId();
        return this.sysDeptRelationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                        .eq(SysDeptRelation::getAncestor, deptId)).stream()
                .map(SysDeptRelation::getDescendant)
                .collect(Collectors.toList());
    }

    private void checkNewPassword(String password) {
        String error = this.newPasswordError(password);
        if (error != null) {
            throw new ServiceException(error);
        }
    }

    private String newPasswordError(String password) {
        if (password == null || password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH
                || !PASSWORD_PATTERN.matcher(password).matches()) {
            return "密码需包含大小写字母、数字和特殊符号，长度为 " + PASSWORD_MIN_LENGTH + "–" + PASSWORD_MAX_LENGTH + " 位";
        }
        String weakCipher = ParamResolver.getStr("WEAK_CIPHER");
        if (StrUtil.isNotBlank(weakCipher) && ArrayUtil.contains(weakCipher.split(","), password)) {
            return "系统验证为弱密码,请重新修改";
        }
        return null;
    }

    @Override
    public R sendSmsCode(AdminSendCodeDTO model, HttpServletRequest request) {
        this.verifyCodeService.checkImageCodeForSms(model.getRandomStr(), model.getVerifyCode());

        String mobile = model.getMobile();
        String ip = IPUtils.getIpAddr(request);
        String userAgent = request.getHeader("user-agent");
        log.info("ip:{},agent:{}", ip, userAgent);
        String limitKey = CacheConstants.SMS_LIMIT_KEY + MD5.create().digestHex16(ip + userAgent);
        if (!this.writeMobiles.contains(mobile) && Boolean.TRUE.equals(this.redisTemplate.hasKey(limitKey))) {
            log.info("同ip发送短信访问限制");
            return R.ok(Boolean.TRUE);
        }

        SysUser user = this.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, mobile));
        if (user == null) {
            log.info("手机号未注册:{}", mobile);
            return R.failed(Boolean.FALSE, "请联系管理员");
        }

        String redisKey = CacheConstants.smsCodeKey(model.getType(), mobile);
        if (Boolean.TRUE.equals(this.redisTemplate.hasKey(redisKey))) {
            return R.failed(Boolean.FALSE, "验证码发送过频繁");
        }

        String code = RandomUtil.randomNumbers(4);
        String body = HttpUtil.createPost(StrUtil.removeSuffix(messageServiceUrl, "/") + "/inner/sms/send")
                .body(JSONUtil.createObj()
                        .set("key", "VERIFY_CODE")
                        .set("phones", mobile)
                        .set("param", Map.of("code", code))
                        .toString())
                .header("from", "Y")
                .execute()
                .body();
        JSONObject bodyJson = JSONUtil.parseObj(body);
        if (bodyJson.getInt("code") != 0) {
            return R.failed("验证码发送失败！");
        }

        this.redisTemplate.opsForValue().set(redisKey, code, SMS_CODE_TTL);
        this.redisTemplate.opsForValue().set(limitKey, code, SMS_CODE_TTL);
        return R.ok(Boolean.TRUE);
    }
}
