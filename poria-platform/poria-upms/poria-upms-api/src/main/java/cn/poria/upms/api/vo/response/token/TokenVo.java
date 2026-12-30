package cn.poria.upms.api.vo.response.token;

import lombok.Data;

/** 管理台可见的授权摘要，id 是授权记录编号。 */
@Data
public class TokenVo {

    private String id;

    private Long userId;

    private String clientId;

    private String username;

    private String issuedAt;

    private String expiresAt;
}
