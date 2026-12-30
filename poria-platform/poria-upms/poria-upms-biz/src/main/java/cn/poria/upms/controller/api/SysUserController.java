package cn.poria.upms.controller.api;

import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.vo.request.user.UserProfileUpdateModel;
import cn.poria.upms.api.vo.response.user.UserProfileVO;
import cn.poria.upms.api.vo.response.user.UserVO;
import cn.poria.upms.service.SysUserService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/user")
@Tag(name = "用户管理模块")
public class SysUserController {

    @Resource
    private final SysUserService userService;

    @GetMapping("/me")
    @PreAuthorize("@pms.hasPermission('sys_user_profile')")
    @Operation(summary = "查看个人信息", description = "仅返回当前登录用户的资料 (权限：sys_user_profile)")
    public R<UserProfileVO> currentProfile() {
        PlatUser user = SecurityUtils.getUser();
        if (user == null) {
            throw new AccessDeniedException("请先使用平台账号登录");
        }
        return R.ok(this.userService.getUserProfile(user.getId()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_user_get')")
    @Operation(summary = "按 ID 查询用户", description = "权限：sys_user_get")
    public R<UserVO> getUserById(@PathVariable Integer id) {
        return R.ok(this.userService.selectUserVoById(id));
    }

    @GetMapping("/details/{username}")
    @PreAuthorize("@pms.hasPermission('sys_user_query')")
    @Operation(summary = "按用户名查询用户", description = "权限：sys_user_query")
    public R<SysUser> getUserByUsername(@PathVariable String username) {
        return R.ok(this.userService.getAdminUserByUsername(username));
    }

    @SysLog("删除用户信息")
    @DeleteMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_user_del')")
    @Operation(summary = "删除用户", description = "权限：sys_user_del")
    public R<Boolean> removeUserById(@PathVariable Long id) {
        return R.ok(this.userService.deleteUserById(id));
    }

    @SysLog("添加用户")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_user_add')")
    @Operation(summary = "新增用户", description = "权限：sys_user_add")
    public R<Boolean> saveUser(@RequestBody @Validated UserDTO userDto) {
        return R.ok(this.userService.saveUser(userDto));
    }

    @SysLog("更新用户信息")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_user_edit')")
    @Operation(summary = "修改用户", description = "权限：sys_user_edit")
    public R<Boolean> updateUser(@RequestBody @Valid UserDTO userDto) {
        return R.ok(this.userService.updateUser(userDto));
    }

    @GetMapping("/page")
    @PreAuthorize("@pms.hasPermission('sys_user_page')")
    @Operation(summary = "分页查询用户", description = "权限：sys_user_page")
//   @ConverDatas({@ConverData(table = "user_login_info", serviceId = "${PORIA_LOG:http://poria-log:8046}", key = "userId", value = "lastLoginTimeManager", dbKey = "username", dbValue = "max(login_time)", condition = "client='' group by username"),
//           @ConverData(table = "user_login_info", serviceId = "${PORIA_LOG:http://poria-log:8046}", key = "userId", value = "lastLoginTimeOperate", dbKey = "username", dbValue = "max(login_time)", condition = "client='operate' group by username")})
    public R<IPage<UserVO>> getUserPage(Page<UserVO> page, UserDTO userDto) {
        return R.ok(this.userService.getUsersWithRolePage(page, userDto));
    }

    @SysLog("修改个人信息")
    @PutMapping("/edit")
    @PreAuthorize("@pms.hasPermission('sys_user_profile_edit')")
    @Operation(summary = "修改个人信息", description = "仅修改当前登录用户的资料 (权限：sys_user_profile_edit)")
    public R<Boolean> updateUserInfo(@RequestBody @Valid UserProfileUpdateModel model) {
        return R.ok(this.userService.updateUserInfo(model));
    }

    @GetMapping("/ancestor/{username}")
    @PreAuthorize("@pms.hasPermission('sys_user_parent')")
    @Operation(summary = "查询上级部门用户列表", description = "权限：sys_user_parent")
    public R<List<SysUser>> listAncestorUsers(@PathVariable String username) {
        return R.ok(this.userService.listAncestorUsers(username));
    }
}
