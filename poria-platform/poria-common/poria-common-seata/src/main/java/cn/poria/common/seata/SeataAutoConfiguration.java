package cn.poria.common.seata;

import cn.poria.common.core.factory.YamlPropertySourceFactory;
import org.apache.seata.spring.boot.autoconfigure.SeataCoreAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.PropertySource;

/**
 * 在 Seata 绑定客户端参数前加载项目默认配置，服务自身的配置优先。
 */
@AutoConfiguration(before = SeataCoreAutoConfiguration.class)
@ConditionalOnProperty(prefix = "seata", name = "enabled", havingValue = "true", matchIfMissing = true)
@PropertySource(value = "classpath:seata-config.yml", factory = YamlPropertySourceFactory.class)
public class SeataAutoConfiguration {

    //接口加入 @GlobalTransactional(rollbackFor = Exception.class)  全局事务
}
