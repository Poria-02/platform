package cn.poria.common.core.util;

import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * 按现有代理链的优先级读取客户端地址，多个地址取第一个。
 *
 * @author zhangchunlei
 * @date 2021年07月29日 8:25 下午
 */
public class IPUtils {

    private static final Logger logger = LoggerFactory.getLogger(IPUtils.class);

    // 经 WAF 转发时，原始客户端地址优先于回源地址。
    private static final String[] PROXY_HEADERS = {
            "X-Original-Forwarded-For", "X-Forwarded-For", "Proxy-Client-IP",
            "WL-Proxy-Client-IP", "HTTP_CLIENT_IP", "HTTP_X_FORWARDED_FOR"
    };

    public static String getIpAddr(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String address = null;
        try {
            for (String header : PROXY_HEADERS) {
                String value = request.getHeader(header);
                if (StrUtil.isNotEmpty(value) && !"unknown".equalsIgnoreCase(value)) {
                    address = value;
                    break;
                }
            }
            if (address == null) {
                address = request.getRemoteAddr();
                if ("127.0.0.1".equals(address) || "0:0:0:0:0:0:0:1".equals(address)) {
                    return InetAddress.getLocalHost().getHostAddress();
                }
            }
        } catch (UnknownHostException | RuntimeException e) {
            logger.warn("无法解析客户端 IP，保留已取得的地址", e);
        }
        int comma = StrUtil.indexOf(address, ',');
        return comma > 0 ? address.substring(0, comma) : address;
    }
}
