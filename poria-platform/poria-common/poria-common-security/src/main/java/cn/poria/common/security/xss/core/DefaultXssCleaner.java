package cn.poria.common.security.xss.core;

import cn.hutool.http.HtmlUtil;
import cn.poria.common.security.xss.config.MicaXssProperties.Mode;
import cn.poria.common.security.xss.config.MicaXssProperties;
import cn.poria.common.security.xss.utils.XssFilterUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

/**
 * 默认的 xss 清理器
 *
 * @author L.cm
 */
@Slf4j
public class DefaultXssCleaner implements XssCleaner {

    private final MicaXssProperties properties;

    public DefaultXssCleaner(MicaXssProperties properties) {
        this.properties = properties;
    }

    @Override
    public String clean(String name, String bodyHtml, XssType type) {
        if (!StringUtils.hasText(bodyHtml)) {
            return bodyHtml;
        }
        Mode mode = properties.getMode();
        if (mode == Mode.ESCAPE) {
            return HtmlUtils.htmlEscape(bodyHtml, StandardCharsets.UTF_8.name());
        }
        if (mode == Mode.VALIDATE) {
            if (XssFilterUtil.containsXss(bodyHtml)) {
                throw new XssValidationException();
            }
            return bodyHtml;
        }

        String cleaned = XssFilterUtil.filterXss(bodyHtml);
        return properties.isEnableEscape() ? HtmlUtil.escape(cleaned) : cleaned;
    }
}
