package cn.poria.common.excel.kit;

import jakarta.validation.*;

import java.util.Set;

/**
 * 使用 Jakarta Bean Validation 校验导入行，校验通过时返回空集合。
 *
 * @author L.cm
 */
public final class Validators {

    private Validators() {
    }

    private static final Validator VALIDATOR;

    static {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        VALIDATOR = factory.getValidator();
    }

    public static <T> Set<ConstraintViolation<T>> validate(T object) {
        return VALIDATOR.validate(object);
    }
}
