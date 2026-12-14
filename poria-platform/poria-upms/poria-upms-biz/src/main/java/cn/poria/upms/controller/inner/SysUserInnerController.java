package cn.poria.upms.controller.inner;

import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.annotation.Inner;
import cn.poria.upms.api.dto.AdminSendCodeDTO;
import cn.poria.upms.api.dto.UserPwdUpdateDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.service.SysUserService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/user")
@Tag(name = "用户内部接口")
public class SysUserInnerController {

    @Resource
    private final SysUserService userService;

    @Inner
    @GetMapping("/session/frozen/{userId}")
    @Operation(summary = "查询管理端账号冻结状态")
    public R<Boolean> isFrozen(@PathVariable Long userId) {
        return R.ok(this.userService.exists(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUserId, userId).eq(SysUser::getLockFlag, CommonConstants.STATUS_LOCK)));
    }

    @Inner
    @GetMapping({"/info/{username}", "/info/{username}/{userType}"})
    public R info(@PathVariable String username, @PathVariable(required = false) String userType) {
        SysUser user = this.userService.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        return user == null ? R.failed(null, String.format("用户信息为空 %s", username)) : R.ok(this.userService.findUserInfo(user, userType));
    }

    @Inner
    @GetMapping({"/mobile/{mobile}"})
    public R mobile(@PathVariable String mobile) {
        SysUser user = this.userService.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, mobile));
        return user == null ? R.failed(null, String.format("用户信息为空 %s", mobile)) : R.ok(user);
    }

    @Inner(false)
    @SysLog("过期密码修改")
    @PutMapping({"/pwd/update"})
    @Operation(summary = "使用原密码和图片验证码修改已过期的管理台密码")
    public R<Boolean> updateUserPwd(@RequestBody @Valid UserPwdUpdateDTO userDto) {
        try {
            return this.userService.updateUserPwd(userDto);
        } catch (RuntimeException ex) {
            log.warn("过期改密暂时不可用，异常类型 {}", ex.getClass().getSimpleName());
            return R.failed("暂时无法修改密码，请稍后重试");
        } finally {
            // 日志切面在方法退出后读取参数，避免账号、密码或验证码进入审计记录。
            userDto.setUsername(null);
            userDto.setPassword(null);
            userDto.setNewpassword1(null);
            userDto.setRandomStr(null);
            userDto.setVerifyCode(null);
        }
    }

    @Inner
    @GetMapping({"/yxtoken/{userId}/{token}"})
    public R bindYXToken(@PathVariable Integer userId, @PathVariable String token) {
        return R.ok(this.userService.bindYXToken(userId, token));
    }

    @Inner
    @GetMapping({"/info/mobile/{mobile}/{userType}"})
    public R infoByMobile(@PathVariable String mobile, @PathVariable String userType) {
        SysUser user = this.userService.getOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPhone, mobile));
        return user == null ? R.failed(null, String.format("用户信息为空 %s", mobile)) : R.ok(this.userService.findUserInfo(user, userType));
    }

    @Inner(false)
    @Operation(summary = "管理端图片验证码校验", description = "管理端图片验证码校验")
    @PostMapping({"/mobile"})
    public R sendSmsCode(HttpServletRequest request, @RequestBody @Validated AdminSendCodeDTO adminSendCodeDTO) {
        return this.userService.sendSmsCode(adminSendCodeDTO, request);
    }
}
