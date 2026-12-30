package cn.poria.common.security.xss.utils;

import org.springframework.web.util.HtmlUtils;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 仅处理约定的 HTML 标签和属性，普通文本保持原样。 */
public class XssFilterUtil {

    private static final Set<String> ALLOWED_TAGS = Set.of(
            "a", "b", "blockquote", "br", "caption", "cite", "code", "col",
            "colgroup", "dd", "div", "dl", "dt", "em", "h1", "h2", "h3",
            "h4", "h5", "h6", "i", "img", "li", "ol", "p", "pre", "q",
            "small", "strike", "strong", "sub", "sup", "table", "tbody",
            "td", "tfoot", "th", "thead", "tr", "u", "ul"
    );

    private static final Set<String> ALLOWED_ATTRIBUTES = Set.of(
            "align", "alt", "axis", "bgcolor", "border", "cellpadding",
            "cellspacing", "class", "color", "cols", "colspan", "datetime",
            "dir", "height", "href", "id", "lang", "longdesc", "name",
            "noshade", "nowrap", "rel", "rev", "rows", "rowspan", "rules",
            "scope", "size", "span", "src", "start", "style", "summary",
            "tabindex", "target", "title", "type", "valign", "value", "width"
    );

    private static final Set<String> URL_ATTRIBUTES = Set.of("href", "src", "longdesc");
    private static final Set<String> SAFE_PROTOCOLS = Set.of("http", "https", "mailto", "ftp", "tel", "sms");

    private static final Pattern SCRIPT = Pattern.compile("(?is)<script(?=[\\s/>])[^>]*+>.*?</script\\s*+>");
    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z][\\w:-]*+)([^<>]*+)>");
    // 只接受连续、带引号的属性，遇到无法识别的内容就停止读取该标签的属性。
    private static final Pattern ATTRIBUTE = Pattern.compile("\\G\\s++([\\w:-]++)\\s*+=\\s*+(\"[^\"]*+\"|'[^']*+')");

    public static String filterXss(String input) {
        if (input == null || input.indexOf('<') < 0) {
            return input;
        }
        String html = SCRIPT.matcher(input).replaceAll("");
        return TAG.matcher(html).replaceAll(tag -> Matcher.quoteReplacement(cleanTag(tag)));
    }

    /** 只要清理会改变原文，校验模式就拒绝该值。 */
    public static boolean containsXss(String input) {
        return !Objects.equals(input, filterXss(input));
    }

    private static String cleanTag(MatchResult tag) {
        String name = tag.group(2);
        if (!ALLOWED_TAGS.contains(name.toLowerCase(Locale.ROOT))) {
            return "";
        }
        String attributes = tag.group(3);
        if (attributes.isBlank()) {
            return tag.group();
        }
        if (!tag.group(1).isEmpty()) {
            return "</" + name + ">";
        }

        StringBuilder result = new StringBuilder("<").append(name);
        Matcher attribute = ATTRIBUTE.matcher(attributes);
        int end = 0;
        while (attribute.find()) {
            end = attribute.end();
            String key = attribute.group(1).toLowerCase(Locale.ROOT);
            if (!ALLOWED_ATTRIBUTES.contains(key)) {
                continue;
            }
            if (URL_ATTRIBUTES.contains(key) && !isSafeUrl(attribute.group(2))) {
                continue;
            }
            // 保留原来的引号、大小写和空格，避免合法格式被判为违规。
            result.append(attribute.group());
        }
        String tail = attributes.substring(end);
        if (tail.isBlank() || "/".equals(tail.strip())) {
            result.append(tail);
        }
        return result.append('>').toString();
    }

    private static boolean isSafeUrl(String quotedValue) {
        String url = HtmlUtils.htmlUnescape(quotedValue.substring(1, quotedValue.length() - 1)).strip();
        if (url.isEmpty()) {
            return false;
        }
        int colon = url.indexOf(':');
        return colon < 0 || SAFE_PROTOCOLS.contains(url.substring(0, colon).toLowerCase(Locale.ROOT));
    }
}
