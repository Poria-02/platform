package cn.poria.common.data.conver;

/**
 * 区分结果转换所用的普通列表字典和分级字典。
 */
public enum DictType {

	ITEM (1,"普通列表字典"),
	TREE (2,"分级字典"),

;
	DictType(int code,String value){

		this.code = code;
		this.value = value;
	}

	private int code ;

	private String value;

}
