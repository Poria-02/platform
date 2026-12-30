package cn.poria.upms.api.feign;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.upms.api.entity.SysTagItem;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/** UPMS 标签项内部查询。 */
@FeignClient(name = "remoteTagService", url = ServiceNameConstants.UPMS_SERVICE)
public interface RemoteTagService {

    @GetMapping(value = "/tagItem/items/{tagKey}", headers = SecurityConstants.HEADER_FROM_IN)
    R<List<SysTagItem>> selectItemsByKeys(@PathVariable("tagKey") String tagKey);
}
