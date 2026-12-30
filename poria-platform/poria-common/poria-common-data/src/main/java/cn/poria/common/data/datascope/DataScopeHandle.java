package cn.poria.common.data.datascope;

/** 根据当前身份计算部门数据范围，供 SQL 过滤和写入校验共用。 */
public interface DataScopeHandle {

    /**
     * 计算本次查询的可见范围。
     *
     * @param dataScope 输入筛选条件，计算结果写回同一对象
     * @return {@code true} 表示无需权限过滤，{@code false} 表示需要追加过滤条件
     */
    Boolean calcScope(DataScope dataScope);
}
