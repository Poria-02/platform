package cn.poria.common.security.xss.config;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.security.xss.core.XssType;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;

import java.util.ArrayList;
import java.util.List;

/**
 * Xss配置类
 *
 * @author L.cm
 */
@Getter
@Setter
@RefreshScope
@ConfigurationProperties(MicaXssProperties.PREFIX)
public class MicaXssProperties {

    public static final String PREFIX = "mica.xss";

    /**
     * 开启xss
     */
    private boolean enabled = true;
    /**
     * 全局：{@link XssType#FORM}配置
     */
    private FormConfig form = new FormConfig();
    /**
     * 全局：{@link XssType#JACKSON}配置
     */
    private JacksonConfig jackson = new JacksonConfig();
    /**
     * 模式：CLEAR 清理（默认），ESCAPE 转义，VALIDATE 校验
     */
    private Mode mode = Mode.CLEAR;
    /**
     * [clear 专用] prettyPrint，默认关闭： 保留换行
     */
    private boolean prettyPrint = false;
    /**
     * [clear 专用] 使用转义，默认关闭
     */
    private boolean enableEscape = false;
    /**
     * 拦截的路由，默认为空
     */
    private List<String> pathPatterns = new ArrayList<>();
    /**
     * 放行的路由，默认为空
     */
    private List<String> pathExcludePatterns = new ArrayList<>();

    public enum Mode {

        /**
         * 清理
         */
        CLEAR,
        /**
         * 转义
         */
        ESCAPE,
        /**
         * 校验，抛出异常
         */
        VALIDATE
    }

    @Getter
    @Setter
    public static class FormConfig extends TextConfig {

        /** 表单集合元素也应用字符串规则。 */
        private boolean enableInCollection = false;
    }

    @Getter
    @Setter
    public static class JacksonConfig extends TextConfig {
    }

    /** 表单和 JSON 使用相同的处理顺序，各自保留独立的配置。 */
    @Getter
    @Setter
    public static class TextConfig {

        private boolean trimText = true;
        private String charsToDelete = "";
        private boolean emptyAsNull = false;

        public String normalize(String value) {
            if (value == null) {
                return null;
            }
            if (StrUtil.isNotEmpty(charsToDelete)) {
                value = StrUtil.removeAll(value, charsToDelete.toCharArray());
            }
            if (trimText) {
                value = value.trim();
            }
            return emptyAsNull && value.isEmpty() ? null : value;
        }
    }
}
