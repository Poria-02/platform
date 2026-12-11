package cn.poria.upms.api.vo.request.user;

import cn.hutool.core.annotation.PropIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.ToString;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "当前账号个人资料修改参数")
public class UserProfileUpdateModel {

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "头像地址")
    private String avatar;

    @ToString.Exclude
    @PropIgnore
    @Schema(description = "修改密码时的原密码密文")
    private String password;

    @ToString.Exclude
    @PropIgnore
    @Schema(description = "新密码密文")
    private String newpassword1;
}
