package cn.poria.common.core.validate;

import cn.hutool.core.util.IdcardUtil;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** 空值按 {@link IdCard#nullAllowed()} 处理，非空值先检查字符范围，再按配置校验身份证号码。 */
public class IdCardValidator implements ConstraintValidator<IdCard, Object> {

    private boolean nullAllowed;
    private boolean isIdentityCard;

    @Override
    public void initialize(IdCard constraintAnnotation) {
        this.isIdentityCard = constraintAnnotation.isIdentityCard();
        this.nullAllowed = constraintAnnotation.nullAllowed();
    }

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        if (value == null) {
            return nullAllowed;
        }
        String idCard = value.toString();
        if (!idCard.matches("^[0-9A-Z_]+$")) {
            return false;
        }
        if (isIdentityCard) {
            return IdcardUtil.isValidCard(idCard);
        }
        return true;
    }
}
