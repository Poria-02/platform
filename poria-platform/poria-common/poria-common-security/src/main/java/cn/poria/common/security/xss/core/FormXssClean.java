package cn.poria.common.security.xss.core;

import cn.poria.common.security.xss.config.MicaXssProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.propertyeditors.CustomCollectionEditor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

import java.beans.PropertyEditorSupport;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;

/**
 * 表单 xss 处理
 *
 * @author L.cm
 */
@AutoIgnore
@ControllerAdvice
@ConditionalOnProperty(prefix = MicaXssProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class FormXssClean {

    private final MicaXssProperties properties;
    private final XssCleaner xssCleaner;

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        // 单个请求参数的名称来自 binder，表单对象按属性路径单独注册。
        boolean singleParameter = binder.getTarget() == null && binder.getTargetType() == null;
        if (!XssHolder.isEnabled() || (singleParameter && XssHolder.isIgnore(binder.getObjectName()))) {
            return;
        }

        binder.registerCustomEditor(String.class, new StringPropertiesEditor(xssCleaner, properties));
        XssIgnoreVo ignore = XssHolder.getIgnore();
        if (ignore != null && !singleParameter) {
            for (String field : ignore.getNames()) {
                binder.registerCustomEditor(String.class, field, new PropertyEditorSupport() {
                    @Override
                    public void setAsText(String text) {
                        setValue(text);
                    }
                });
            }
        }

        MicaXssProperties.FormConfig form = properties.getForm();
        if (form.isEnableInCollection()) {
            binder.registerCustomEditor(Collection.class, new CustomCollectionEditor(Collection.class));
            binder.registerCustomEditor(Set.class, new CustomCollectionEditor(Set.class));
            binder.registerCustomEditor(SortedSet.class, new CustomCollectionEditor(SortedSet.class));
            binder.registerCustomEditor(List.class, new CustomCollectionEditor(List.class));
        }
    }

    @Slf4j
    public static class StringPropertiesEditor extends PropertyEditorSupport {

        public StringPropertiesEditor(XssCleaner xssCleaner, MicaXssProperties properties) {
            this.xssCleaner = xssCleaner;
            this.properties = properties;
        }

        private final XssCleaner xssCleaner;
        private final MicaXssProperties properties;

        @Override
        public void setAsText(String text) {
            if (text == null || !XssHolder.isEnabled()) {
                setValue(text);
                return;
            }
            String value = properties.getForm().normalize(xssCleaner.clean(text, XssType.FORM));
            setValue(value);
            log.debug("Request parameter value:{} cleaned up by mica-xss, current value is:{}.", text, value);
        }
    }
}
