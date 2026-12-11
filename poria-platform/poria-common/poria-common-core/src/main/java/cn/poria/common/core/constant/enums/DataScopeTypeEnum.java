package cn.poria.common.core.constant.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 角色数据权限类型，编码用于角色存储和部门范围计算。
 */
@Getter
@AllArgsConstructor
public enum DataScopeTypeEnum {

    ALL(0, "全部", "允许访问全部部门的数据。"),
    CUSTOM(1, "自定义", "允许访问指定部门的数据，需要在下方选择部门。"),
    OWN_LEVEL(2, "本级", "仅允许访问登录用户所属部门的数据，不包含下级部门。"),
    DEPT_LEVEL(3, "本级及以下", "允许访问登录用户所属部门及其所有下级部门的数据。");

    private final int type;
    private final String label;
    private final String description;

    public static DataScopeTypeEnum fromType(Integer type) {
        if (type != null) {
            for (DataScopeTypeEnum scope : values()) {
                if (scope.type == type) {
                    return scope;
                }
            }
        }
        return null;
    }
}
