package cn.poria.common.log.util;

import cn.hutool.core.util.URLUtil;
import cn.hutool.http.HttpUtil;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.util.IPUtils;
import cn.poria.common.core.util.WebUtils;
import cn.poria.common.log.service.SysLog;
import jakarta.servlet.http.HttpServletRequest;
import lombok.experimental.UtilityClass;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 从当前登录用户和 HTTP 请求中提取操作日志信息。 */
@UtilityClass
public class SysLogUtils {

    public SysLog getSysLog() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String username = authentication == null ? null : authentication.getName();
        return getSysLog(WebUtils.getRequest(), username);
    }

    public SysLog getSysLog(HttpServletRequest request, String username) {
        SysLog sysLog = new SysLog();
        sysLog.setCreateBy(username);
        sysLog.setType(CommonConstants.STATUS_NORMAL);
        if (request == null) {
            return sysLog;
        }

        sysLog.setRemoteAddr(IPUtils.getIpAddr(request));
        sysLog.setRequestUri(URLUtil.getPath(request.getRequestURI()));
        sysLog.setMethod(request.getMethod());
        sysLog.setUserAgent(request.getHeader("user-agent"));
        sysLog.setParams(HttpUtil.toParams(request.getParameterMap()));
        return sysLog;
    }
}
