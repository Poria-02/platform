package cn.poria.common.core.validate;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * 声明身份证号校验约束，包括空值是否允许及是否启用号码校验。
 */
@Documented
@Target({ElementType.PARAMETER, ElementType.FIELD})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = IdCardValidator.class)
public @interface IdCard {

    /** 是否允许值为 {@code null}。 */
    boolean nullAllowed() default true;

    /** 是否校验身份证号码。关闭时仍只允许数字、大写字母和下划线。 */
    boolean isIdentityCard() default true;

    String message() default "身份证号码不合法";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
