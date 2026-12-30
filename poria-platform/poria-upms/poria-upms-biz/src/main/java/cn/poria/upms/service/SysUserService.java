package cn.poria.upms.service;

import cn.poria.upms.api.dto.AdminSendCodeDTO;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.dto.UserInfo;
import cn.poria.upms.api.dto.UserPwdUpdateDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.vo.request.user.UserProfileUpdateModel;
import cn.poria.upms.api.vo.response.role.RoleScopeVo;
import cn.poria.upms.api.vo.response.user.UserProfileVO;
import cn.poria.upms.api.vo.response.user.UserVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/** 提供登录身份、个人资料和管理端用户维护，管理端操作受部门数据范围约束。 */
public interface SysUserService extends IService<SysUser> {

    /**
     * 组装登录时的账号、角色、权限和版本快照。
     *
     * @param sysUser 认证时查到的账号
     * @param userType 用于筛选菜单权限的平台标识
     * @return 登录快照，密码策略不可用或复核时账号、角色不一致则返回 {@code null}
     */
    UserInfo findUserInfo(SysUser sysUser, String userType);

    /** 仅返回登录时持有且当前仍有效的角色数据范围。 */
    List<RoleScopeVo> listCurrentUserScopes();

    /** 按可见部门分页查询用户，补充当前页的角色和可编辑、可删除标记。 */
    IPage<UserVO> getUsersWithRolePage(Page<UserVO> page, UserDTO userDto);

    /** 删除账号及其角色关联，并使该账号的管理端会话失效。 */
    Boolean deleteUserById(Long userId);

    /** 仅修改当前登录账号的资料，改密时必须同时提交原密码和新密码。 */
    boolean updateUserInfo(UserProfileUpdateModel model);

    /** 校验图片验证码和原密码，仅允许修改已过期的管理端密码。 */
    boolean updateUserPwd(UserPwdUpdateDTO userDto);

    /** 修改用户资料和授权。未提交角色列表时保留原授权，提交空列表表示清空角色。 */
    Boolean updateUser(UserDTO userDto);

    /** 查询可见用户的详情，仅在允许编辑时返回可选部门。 */
    UserVO selectUserVoById(Integer id);

    /** 按用户名查询管理端可见的账号，账号不存在或超出范围时拒绝访问。 */
    SysUser getAdminUserByUsername(String username);

    /** 查询个人资料，包含部门名称和去重后的角色名称。 */
    UserProfileVO getUserProfile(String userId);

    /** 只查直接上级部门的可见用户，无上级部门时返回空列表。 */
    List<SysUser> listAncestorUsers(String username);

    /** 在可管理的部门下创建账号，至少分配一个角色。 */
    Boolean saveUser(UserDTO userDto);

    /**
     * 校验图片验证码后申请发送管理端短信。
     *
     * @param adminSendCodeDto 手机号、短信类型和图片验证码信息
     * @param request 用于获取来源 IP 和 User-Agent
     * @return 发送成功或命中来源限流时返回 {@code true}，限流时不重复发送
     */
    boolean sendSmsCode(AdminSendCodeDTO adminSendCodeDto, HttpServletRequest request);
}
