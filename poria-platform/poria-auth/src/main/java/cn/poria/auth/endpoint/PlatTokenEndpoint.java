package cn.poria.auth.endpoint;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.TemporalAccessorUtil;
import cn.poria.common.core.dto.PageSearch;
import cn.poria.common.core.util.R;
import cn.poria.common.security.annotation.Inner;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.service.PlatSessionRegistry;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.vo.response.token.TokenVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** UPMS 内部令牌管理。使用独立授权 ID 分页和下线，浏览器和管理日志不接触其他用户的令牌。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/token")
public class PlatTokenEndpoint {

    private final PlatRedisOAuth2AuthorizationService authorizationService;
    private final PlatSessionRegistry sessions;

    @Inner
    @DeleteMapping("/{id}")
    @Operation(summary = "按授权 ID 撤销登录会话或服务授权")
    public R<Boolean> removeToken(@PathVariable("id") String authorizationId) {
        OAuth2Authorization grant = authorizationService.findById(authorizationId);
        if (grant == null || grant.getAccessToken() == null) {
            return R.ok(false);
        }
        PlatUser user = SecurityUtils.getLoginUser(grant);
        if (user != null) {
            sessions.revokeSession(user);
        }
        authorizationService.remove(grant);
        return R.ok(true);
    }

    @Inner
    @PostMapping("/page")
    @Operation(summary = "分页读取有效授权摘要")
    public R<Page<TokenVo>> tokenList(@RequestBody PageSearch params) {
        int current = Math.max(1, Objects.requireNonNullElse(params.getCurrent(), 1));
        int size = Math.clamp(Objects.requireNonNullElse(params.getSize(), 10), 1, 200);
        org.springframework.data.domain.Page<OAuth2Authorization> grants =
                authorizationService.findActiveAccessTokens(PageRequest.of(current - 1, size));

        List<TokenVo> records = new ArrayList<>();
        for (OAuth2Authorization grant : grants) {
            PlatUser user = SecurityUtils.getLoginUser(grant);
            OAuth2AccessToken token = grant.getAccessToken().getToken();
            TokenVo item = new TokenVo();
            item.setClientId(PlatRedisOAuth2AuthorizationService.publicClientId(grant.getRegisteredClientId()));
            item.setId(grant.getId());
            item.setUsername(user == null ? grant.getPrincipalName() : user.getName());
            item.setIssuedAt(TemporalAccessorUtil.format(token.getIssuedAt(), DatePattern.NORM_DATETIME_PATTERN));
            item.setExpiresAt(TemporalAccessorUtil.format(token.getExpiresAt(), DatePattern.NORM_DATETIME_PATTERN));
            records.add(item);
        }
        Page<TokenVo> page = new Page<>(current, size, grants.getTotalElements());
        page.setRecords(records);
        return R.ok(page);
    }
}
