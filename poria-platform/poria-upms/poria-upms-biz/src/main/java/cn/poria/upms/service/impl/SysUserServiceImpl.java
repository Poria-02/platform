package cn.poria.upms.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjectUtil;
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
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.IPUtils;
import cn.poria.common.core.util.R;
import cn.poria.common.data.datascope.DataScope;
import cn.poria.common.security.component.AuthConfigProperties;
import cn.poria.common.security.component.PermissionService;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.util.AuthConstant;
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
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private final AuthConfigProperties authConfigProperties;
    private final PermissionService permissionService;
    private final AdminRoleGuard adminRoleGuard;

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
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

    private final SysMenuService sysMenuService;

    private final SysRoleService sysRoleService;

    private final SysDeptService sysDeptService;

    private final SysUserRoleService sysUserRoleService;

    private final SysDeptRelationService sysDeptRelationService;

    private final StringRedisTemplate redisTemplate;

    private final PlatRedisOAuth2AuthorizationService authorizationService;

    private final CacheManager cacheManager;

    @Value("#{'${write.mobiles}'.split(',')}")
    private List<String> writeMobiles;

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
        UserInfo userInfo = new UserInfo();
        userInfo.setSysUser(sysUser);
        List<Long> roleIds = this.sysRoleService.findRolesByUserId(sysUser.getUserId()).stream()
                .map(SysRole::getRoleId)
                .collect(Collectors.toList());
        userInfo.setRoles(ArrayUtil.toArray(roleIds, Long.class));
        Set<String> permissions = new HashSet<>();
        roleIds.forEach((roleId) -> {
            List<String> permissionList = this.sysMenuService.findMenuByRoleId(roleId, userType).stream()
                    .map(MenuVO::getPermission)
                    .filter(StrUtil::isNotEmpty)
                    .toList();
            permissions.addAll(permissionList);
        });
        userInfo.setPermissions(ArrayUtil.toArray(permissions, String.class));
        return userInfo;
    }

    /** 复核登录后是否已撤权。接口和按钮权限不参与部门范围计算。 */
    private Set<String> checkUserPermission(String required, String... buttons) {
        PlatUser user = SecurityUtils.getUser();
        if (user == null || CollectionUtil.isEmpty(user.getRoles()) || !this.permissionService.hasPermission(required)) {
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
        boolean canEdit = permissions.contains(USER_GET) && permissions.contains(USER_EDIT);
        boolean canDelete = permissions.contains(USER_DELETE);
        AdminRoleGuard.Access access = this.adminRoleGuard.load(false);
        for (UserVO user : users.getRecords()) {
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
            this.authorizationService.revokeAdminSessions(current.getUserId().toString(), encodedPassword);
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
    @CacheEvict(value = CacheConstants.USER_DETAILS, key = "#userDto.username")
    public R<Boolean> updateUserPwd(UserPwdUpdateDTO userDto) {
        AES aes = new AES(
                Mode.CFB, Padding.NoPadding,
                new SecretKeySpec(this.authConfigProperties.getEncodeKey().getBytes(), "AES"),
                new IvParameterSpec(this.authConfigProperties.getEncodeKey().getBytes()));
        userDto.setUsername(aes.decryptStr(userDto.getUsername()));
        userDto.setPassword(aes.decryptStr(userDto.getPassword()));
        userDto.setNewpassword1(aes.decryptStr(userDto.getNewpassword1()));
        UserVO existUser = this.baseMapper.getUserVoByUsername(userDto.getUsername());
        if (existUser == null) {
            return R.failed("未查询到用户信息");
        } else if (!StrUtil.isBlank(userDto.getPassword()) && !StrUtil.isBlank(userDto.getNewpassword1())) {
            if (!ENCODER.matches(userDto.getPassword(), existUser.getPassword())) {
                return R.failed("原密码错误，修改失败");
            } else if (ENCODER.matches(userDto.getNewpassword1(), existUser.getPassword())) {
                return R.failed("新密码不能与原密码相同");
            } else {
                String error = this.newPasswordError(userDto.getNewpassword1());
                if (error != null) {
                    return R.failed(error);
                }
                String encodedPassword = ENCODER.encode(userDto.getNewpassword1());
                boolean updated = this.update(new LambdaUpdateWrapper<SysUser>()
                        .set(SysUser::getPassword, encodedPassword)
                        .set(SysUser::getLastPwdUpdateTime, new Date())
                        .eq(SysUser::getUserId, existUser.getUserId())
                        .eq(SysUser::getPassword, existUser.getPassword()));
                if (!updated) {
                    return R.failed("密码已变更，请重新登录");
                }
                this.authorizationService.revokeAdminSessions(existUser.getUserId().toString(), encodedPassword);
                return R.ok(true);
            }
        } else {
            return R.failed("参数错误");
        }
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
            sysUser.setPassword(ENCODER.encode(password));
            sysUser.setLastPwdUpdateTime(new Date());
            this.redisTemplate.delete(AuthConstant.ADMIN_PWD_LIMIT_KEY + sysUser.getUserId());
        }

        if (!this.updateById(sysUser)) {
            return false;
        }
        if (userDto.getRole() != null) {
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
        if (sysUser.getPassword() != null) {
            this.authorizationService.revokeAdminSessions(sysUser.getUserId().toString(), sysUser.getPassword());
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

    public R sendSmsCode(AdminSendCodeDTO model, HttpServletRequest request) {
        if (this.checkCode(model)) {
            String ip = IPUtils.getIpAddr(request);
            String userAgent = request.getHeader("user-agent");
            log.info("ip:{},agent:{}", ip, userAgent);
            String limitKey = CacheConstants.SMS_LIMIT_KEY + MD5.create().digestHex16(ip + userAgent);
            if (!this.writeMobiles.contains(model.getMobile())) {
                Object blackLimit = this.redisTemplate.opsForValue().get(limitKey);
                if (blackLimit != null) {
                    log.info("同ip发送短信访问限制");
                    return R.ok(Boolean.TRUE);
                }
            }

            SysUser user = this.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, model.getMobile()));
            if (null == user) {
                log.info("手机号未注册:{}", model.getMobile());
                return R.failed(Boolean.FALSE, "请联系管理员");
            } else {
                String redisKey = CacheConstants.smsCodeKey(model.getType(), model.getMobile());
                Object codeObj = this.redisTemplate.opsForValue().get(redisKey);
                if (codeObj != null) {
                    log.info("手机号验证码未过期:{}，{}", model.getMobile(), codeObj);
                    return R.failed(Boolean.FALSE, "验证码发送过频繁");
                } else {
                    String code = RandomUtil.randomNumbers(Integer.parseInt("4"));
                    log.debug("手机号生成验证码成功:{},{}, {}", model.getMobile(), code, model.getType());
                    String body = HttpUtil.createPost("http://poria-message:8001/inner/sms/send")
                            .body(JSONUtil.createObj()
                                    .set("key", "VERIFY_CODE")
                                    .set("phones", model.getMobile())
                                    .set("param", MapUtil.builder("code", code).build())
                                    .toString())
                            .header("from", "Y")
                            .execute()
                            .body();
                    log.info("发送短信，手机号： {},验证码： {}, 响应结果：{}", model.getMobile(), code, body);
                    JSONObject bodyJson = JSONUtil.parseObj(body);
                    if (bodyJson.getInt("code") != 0) {
                        return R.failed("验证码发送失败！");
                    } else {
                        this.redisTemplate.opsForValue().set(redisKey, code, 300L, TimeUnit.SECONDS);
                        this.redisTemplate.opsForValue().set(limitKey, code, 300L, TimeUnit.SECONDS);
                        return R.ok(Boolean.TRUE);
                    }
                }
            }
        } else {
            return R.failed("验证码发送失败！");
        }
    }

    private Boolean checkCode(AdminSendCodeDTO model) {
        String key = CacheConstants.DEFAULT_CODE_KEY + model.getRandomStr();
        log.info("验证码key:{}", key);
        Object codeObj = this.redisTemplate.opsForValue().get(key);
        if (ObjectUtil.isEmpty(codeObj)) {
            throw new ServiceException("验证码已发送，五分钟之内不能重复发送！");
        } else if (!model.getVerifyCode().equals(codeObj)) {
            throw new ServiceException("验证码不合法");
        } else {
            this.redisTemplate.delete(key);
            return true;
        }
    }

    public SysUserServiceImpl(
            final AuthConfigProperties authConfigProperties,
            final PermissionService permissionService,
            final AdminRoleGuard adminRoleGuard,
            final SysMenuService sysMenuService,
            final SysRoleService sysRoleService,
            final SysDeptService sysDeptService,
            final SysUserRoleService sysUserRoleService,
            final SysDeptRelationService sysDeptRelationService,
            final StringRedisTemplate redisTemplate,
            final PlatRedisOAuth2AuthorizationService authorizationService,
            final CacheManager cacheManager,
            final List<String> writeMobiles) {
        this.authConfigProperties = authConfigProperties;
        this.permissionService = permissionService;
        this.adminRoleGuard = adminRoleGuard;
        this.sysMenuService = sysMenuService;
        this.sysRoleService = sysRoleService;
        this.sysDeptService = sysDeptService;
        this.sysUserRoleService = sysUserRoleService;
        this.sysDeptRelationService = sysDeptRelationService;
        this.redisTemplate = redisTemplate;
        this.authorizationService = authorizationService;
        this.cacheManager = cacheManager;
        this.writeMobiles = writeMobiles;
    }
}
