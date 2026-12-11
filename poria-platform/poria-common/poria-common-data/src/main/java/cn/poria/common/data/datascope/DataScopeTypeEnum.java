package cn.poria.common.data.datascope;

/**
 * @deprecated 请使用 {@link cn.poria.common.core.constant.enums.DataScopeTypeEnum}。
 */
@Deprecated
public enum DataScopeTypeEnum {

    ALL, CUSTOM, OWN_LEVEL, DEPT_LEVEL;

    private final cn.poria.common.core.constant.enums.DataScopeTypeEnum scope =
            cn.poria.common.core.constant.enums.DataScopeTypeEnum.valueOf(name());

    public int getType() {
        return scope.getType();
    }

    public String getDescription() {
        return scope.getLabel();
    }
}
