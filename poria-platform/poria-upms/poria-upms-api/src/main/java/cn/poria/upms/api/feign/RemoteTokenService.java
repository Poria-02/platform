package cn.poria.upms.api.feign;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.upms.api.vo.response.token.TokenVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.Map;

@FeignClient(name = "remoteTokenService", url = ServiceNameConstants.AUTH_SERVICE)
public interface RemoteTokenService {

    @PostMapping("/token/page")
    R<Page<TokenVo>> getTokenPage(
            @RequestBody Map<String, Object> params,
            @RequestHeader(SecurityConstants.FROM) String from);

    @DeleteMapping("/token/{token}")
    R<Boolean> removeTokenById(
            @PathVariable("token") String authorizationId,
            @RequestHeader(SecurityConstants.FROM) String from);
}
