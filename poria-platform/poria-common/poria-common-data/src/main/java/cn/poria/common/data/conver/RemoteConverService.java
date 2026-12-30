package cn.poria.common.data.conver;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.model.ConverReq;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.net.URI;
import java.util.Map;

/** 远程字段转换。Feign 使用注解指定的服务地址覆盖默认地址。 */
@FeignClient(name = "remoteConverService", url = ServiceNameConstants.UPMS_SERVICE)
public interface RemoteConverService {

    @PostMapping(value = "/inner/converData", headers = SecurityConstants.HEADER_FROM_IN)
    R<Map<String, String>> convert(URI serviceUri, @RequestBody ConverReq request);
}
