package cn.poria.common.data.conver.model;

import lombok.Data;

/**
 * 承载一条字段转换查询返回的键及对应值。
 */
@Data
public class ConverResult {

    private String key;

    private String value;
}
