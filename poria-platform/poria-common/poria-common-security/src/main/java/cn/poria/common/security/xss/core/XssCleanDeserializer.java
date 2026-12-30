package cn.poria.common.security.xss.core;

import cn.poria.common.core.util.SpringContextHolder;
import cn.poria.common.security.xss.config.MicaXssProperties;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;

/**
 * jackson xss 处理
 *
 * @author L.cm
 */
@Slf4j
public class XssCleanDeserializer extends XssCleanDeserializerBase {

    @Override
    public String clean(String name, String text) throws IOException {
        if (text == null || XssHolder.isIgnore(name)) {
            return text;
        }
        MicaXssProperties properties = SpringContextHolder.getBean(MicaXssProperties.class);
        XssCleaner xssCleaner = SpringContextHolder.getBean(XssCleaner.class);
        String value = properties.getJackson().normalize(xssCleaner.clean(name, text, XssType.JACKSON));
        log.debug("Json property name:{} value:{} cleaned up by mica-xss, current value is:{}.", name, text, value);
        return value;
    }
}
