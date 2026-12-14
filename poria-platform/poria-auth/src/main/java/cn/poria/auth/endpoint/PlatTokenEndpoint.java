package cn.poria.auth.endpoint;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.TemporalAccessorUtil;
import cn.hutool.core.map.MapUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.security.annotation.Inner;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.service.PlatUser;
import cn.poria.upms.api.vo.response.token.TokenVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** UPMS 内部令牌管理。使用独立授权 ID 分页和下线，浏览器和管理日志不接触其他用户的令牌。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/token")
public class PlatTokenEndpoint {

    private final PlatRedisOAuth2AuthorizationService authorizationService;
    private final RedisTemplate<String, Object> redisTemplate;

    @Inner
    @DeleteMapping("/{id}")
    @Operation(summary = "按授权 ID 撤销登录会话或服务授权")
    public R<Boolean> removeToken(@PathVariable String id) {
        OAuth2Authorization grant = authorizationService.findById(id);
        if (grant == null || grant.getAccessToken() == null) {
            return R.ok(false);
        }
        if (grant.getAttribute(Principal.class.getName()) instanceof Authentication identity
                && identity.getPrincipal() instanceof PlatUser user) {
            authorizationService.revokeSession(user);
        }
        authorizationService.remove(grant);
        return R.ok(true);
    }

    @Inner
    @PostMapping("/page")
    @Operation(summary = "分页读取有效授权摘要")
    public R<Page<TokenVo>> tokenList(@RequestBody Map<String, Object> params) {
        int current = Math.max(1, MapUtil.getInt(params, CommonConstants.CURRENT, 1));
        int size = Math.clamp(MapUtil.getInt(params, CommonConstants.SIZE, 10), 1, 200);
        String key = CacheConstants.PROJECT_OAUTH_ACCESS + "::*";
        Set<String> keys = new LinkedHashSet<>();
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions().match(key).count(100).build())) {
            cursor.forEachRemaining(keys::add);
        }
        long offset = ((long) current - 1) * size;
        long total = 0;
        List<TokenVo> records = new ArrayList<>();
        for (List<String> batch : ListUtil.partition(new ArrayList<>(keys), 100)) {
            for (OAuth2Authorization grant : authorizationService.findActiveAccessTokens(batch)) {
                if (total >= offset && records.size() < size) {
                    OAuth2AccessToken token = grant.getAccessToken().getToken();
                    TokenVo item = new TokenVo();
                    item.setClientId(PlatRedisOAuth2AuthorizationService.publicClientId(grant.getRegisteredClientId()));
                    item.setId(grant.getId());
                    item.setUsername(grant.getPrincipalName());
                    if (grant.getAttribute(Principal.class.getName()) instanceof Authentication identity
                            && identity.getPrincipal() instanceof PlatUser user) {
                        item.setUsername(user.getName());
                    }
                    item.setIssuedAt(TemporalAccessorUtil.format(token.getIssuedAt(), DatePattern.NORM_DATETIME_PATTERN));
                    item.setExpiresAt(TemporalAccessorUtil.format(token.getExpiresAt(), DatePattern.NORM_DATETIME_PATTERN));
                    records.add(item);
                }
                total++;
            }
        }
        Page<TokenVo> page = new Page<>(current, size, total);
        page.setRecords(records);
        return R.ok(page);
    }
}
