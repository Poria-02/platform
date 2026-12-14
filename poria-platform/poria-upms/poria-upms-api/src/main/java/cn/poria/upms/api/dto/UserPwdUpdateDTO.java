package cn.poria.upms.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/** 密码过期时的改密请求。用户未建立登录会话，每次提交都需要新的图片验证码。 */
@Data
@ToString(onlyExplicitlyIncluded = true)
public class UserPwdUpdateDTO {

    @Schema(description = "用户名")
    @NotBlank(message = "用户名不能为空")
    @Size(max = 2048, message = "用户名格式错误")
    private String username;

    @Schema(description = "原密码")
    @NotBlank(message = "原密码不能为空")
    @Size(max = 2048, message = "原密码格式错误")
    private String password;

    @Schema(description = "新密码")
    @NotBlank(message = "新密码不能为空")
    @Size(max = 2048, message = "新密码格式错误")
    private String newpassword1;

    @Schema(description = "图片验证码标识")
    @NotBlank(message = "请重新获取验证码")
    @Size(max = 128, message = "请重新获取验证码")
    private String randomStr;

    @Schema(description = "图片验证码")
    @NotBlank(message = "请输入验证码")
    @Size(max = 16, message = "验证码格式错误")
    private String verifyCode;
}
