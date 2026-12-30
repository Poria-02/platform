package cn.poria.common.core.util;

import cn.hutool.core.util.StrUtil;
import org.springframework.util.CollectionUtils;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 替换模板中的占位符。参数集合为空时保留模板，缺失的变量替换为空字符串。
 */
public class TemplateUtil {

    private static final String REGEX = "\\$\\{(.+?)\\}";

    public static String process(String template, Map<String, String> param) {
        return process(template, REGEX, param);
    }

    /** 自定义正则的第一个捕获组为参数名。 */
    public static String process(String template, String regex, Map<String, String> param) {
        if (StrUtil.isBlank(template)) {
            return null;
        }
        if (CollectionUtils.isEmpty(param)) {
            return template;
        }
        Matcher matcher = Pattern.compile(regex).matcher(template);
        return matcher.replaceAll(match -> Matcher.quoteReplacement(StrUtil.nullToEmpty(param.get(match.group(1)))));
    }
}
