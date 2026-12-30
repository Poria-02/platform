package cn.poria.common.data.conver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

/** 字段转换的查询配置和待匹配的键。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConverReq {

    /** 用于匹配的数据库字段。 */
    private String keyField;

    /** 返回字段或按键聚合的 MAX(字段)。 */
    private String valueField;

    /** 查询表名。 */
    private String table;

    /** 去重后的匹配值。 */
    private Set<String> keys;

    /** 可选的单个等值条件。 */
    private String condition;
}
