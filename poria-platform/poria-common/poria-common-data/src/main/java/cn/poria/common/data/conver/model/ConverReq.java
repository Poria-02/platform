package cn.poria.common.data.conver.model;

import lombok.Data;

import java.util.Set;

/**
 * 承载批量字段转换请求中的待转换键和查询配置。
 */
@Data
public class ConverReq {

	private String keyField;
	private String valueField;

	private String table;
	private Set<String> keys;
	private String condition;

	public ConverReq() {

	}

	public ConverReq(String keyField, String valueField, String table, Set<String> keys,String condition) {
		this.keyField = keyField;
		this.valueField = valueField;
		this.table = table;
		this.keys = keys;
		this.condition = condition;
	}
}
