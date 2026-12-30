package cn.poria.upms.service.impl;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.constant.enums.DictTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.service.PlatAuthorizationVersionService;
import cn.poria.upms.api.entity.SysPublicParam;
import cn.poria.upms.mapper.SysPublicParamMapper;
import cn.poria.upms.service.SysPublicParamService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 公共参数读写。管理台密码有效期使用独立的授权策略，避免普通参数缓存延迟影响会话判定。 */
@Service
@RequiredArgsConstructor
public class SysPublicParamServiceImpl extends ServiceImpl<SysPublicParamMapper, SysPublicParam>
        implements SysPublicParamService {

    private static final String PASSWORD_VALID_DAYS = "PWD_EXPIRE_DAY";
    private static final String ENABLED = "1";

    private final PlatAuthorizationVersionService versionService;

    @Override
    @Cacheable(value = CacheConstants.PARAMS_DETAILS, key = "#publicKey", unless = "#result == null",
            condition = "!#publicKey.strip().equalsIgnoreCase('" + PASSWORD_VALID_DAYS + "')")
    public String getSysPublicParamKeyToValue(String publicKey) {
        if (isPasswordPolicy(publicKey)) {
            return String.valueOf(getPasswordValidDays());
        }
        SysPublicParam sysPublicParam = this.baseMapper.selectOne(Wrappers.<SysPublicParam>lambdaQuery()
                .eq(SysPublicParam::getPublicKey, publicKey));
        return sysPublicParam != null ? sysPublicParam.getPublicValue() : null;
    }

    @Override
    public int getPasswordValidDays() {
        List<SysPublicParam> policies = this.list(Wrappers.<SysPublicParam>lambdaQuery()
                .select(SysPublicParam::getPublicId, SysPublicParam::getPublicValue)
                .eq(SysPublicParam::getPublicKey, PASSWORD_VALID_DAYS)
                .eq(SysPublicParam::getStatus, ENABLED)
                .last("LIMIT 2"));
        if (policies.size() != 1) {
            throw new ServiceException("密码有效期必须有且仅有一条启用配置");
        }
        return parseDays(policies.getFirst().getPublicValue());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.PARAMS_DETAILS, key = "#sysPublicParam.publicKey")
    public boolean updateParam(SysPublicParam sysPublicParam) {
        boolean policy = isPasswordPolicy(sysPublicParam.getPublicKey());
        // 对同一策略先锁定数据库记录再比较值，避免并发更新把旧天数发布到新版本。
        SysPublicParam param = this.getOne(Wrappers.<SysPublicParam>lambdaQuery()
                .eq(SysPublicParam::getPublicId, sysPublicParam.getPublicId())
                .last(policy, "FOR UPDATE"));
        if (param == null) {
            throw new ServiceException("公共参数不存在");
        }
        if (DictTypeEnum.SYSTEM.getType().equals(param.getSystem())) {
            throw new ServiceException("系统内置参数不能修改");
        }
        if (policy != isPasswordPolicy(param.getPublicKey())) {
            throw new ServiceException("不能更改密码有效期参数的键");
        }
        int days = 0;
        if (policy) {
            days = preparePasswordPolicy(sysPublicParam);
            sysPublicParam.setSystem(param.getSystem());
        }
        SysPublicParam one = this.getOne(new LambdaQueryWrapper<SysPublicParam>()
                .eq(SysPublicParam::getPublicKey, sysPublicParam.getPublicKey()));
        if (one != null && !one.getPublicId().equals(param.getPublicId())) {
            throw new ServiceException("键重复，请核对后添加");
        }
        boolean updated = this.updateById(sysPublicParam);
        if (updated && policy && (!sysPublicParam.getPublicValue().equals(param.getPublicValue())
                || !ENABLED.equals(param.getStatus()))) {
            versionService.changeAdminPasswordPolicy(days);
        }
        return updated;
    }

    @Override
    @CacheEvict(value = CacheConstants.PARAMS_DETAILS, allEntries = true)
    public boolean removeParam(Long publicId) {
        SysPublicParam param = this.getById(publicId);
        if (param == null) {
            throw new ServiceException("公共参数不存在");
        }
        if (isPasswordPolicy(param.getPublicKey())) {
            throw new ServiceException("密码有效期参数不能删除");
        }
        if (DictTypeEnum.SYSTEM.getType().equals(param.getSystem())) {
            throw new ServiceException("系统内置参数不能删除");
        }
        return this.removeById(publicId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveParam(SysPublicParam sysPublicParam) {
        boolean policy = isPasswordPolicy(sysPublicParam.getPublicKey());
        int days = policy ? preparePasswordPolicy(sysPublicParam) : 0;
        if (policy) {
            sysPublicParam.setDelFlag(CommonConstants.STATUS_NORMAL);
            sysPublicParam.setSystem(DictTypeEnum.BIZ.getType());
        }
        SysPublicParam one = this.getOne(new LambdaQueryWrapper<SysPublicParam>()
                .eq(SysPublicParam::getPublicKey, sysPublicParam.getPublicKey())
                .last(policy, "FOR UPDATE"));
        if (one != null) {
            throw new ServiceException("键重复，请核对后添加");
        }
        boolean saved = this.save(sysPublicParam);
        if (saved && policy) {
            versionService.changeAdminPasswordPolicy(days);
        }
        return saved;
    }

    private boolean isPasswordPolicy(String key) {
        return key != null && PASSWORD_VALID_DAYS.equalsIgnoreCase(key.strip());
    }

    private int preparePasswordPolicy(SysPublicParam param) {
        if (param.getStatus() != null && !ENABLED.equals(param.getStatus())) {
            throw new ServiceException("密码有效期参数不能停用");
        }
        int days = parseDays(param.getPublicValue());
        param.setPublicKey(PASSWORD_VALID_DAYS);
        param.setStatus(ENABLED);
        param.setPublicValue(String.valueOf(days));
        return days;
    }

    private int parseDays(String value) {
        try {
            int days = Integer.parseInt(value == null ? "" : value.strip());
            if (days > 0) {
                return days;
            }
        } catch (NumberFormatException ex) {
            throw new ServiceException("密码有效期必须是正整数天数");
        }
        throw new ServiceException("密码有效期必须是正整数天数");
    }
}
