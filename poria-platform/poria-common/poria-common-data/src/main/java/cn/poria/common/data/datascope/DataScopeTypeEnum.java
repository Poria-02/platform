package cn.poria.common.data.datascope;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 定义数据范围计算使用的全部、自定义、本级和本级及下级四种权限类型。
 *
 * @date 2018/12/26
 */
@Getter
@AllArgsConstructor
public enum DataScopeTypeEnum {

	/**
	 * 查询全部数据
	 */
	ALL(0, "全部"),

    /**
     * 自定义
     */
    CUSTOM(1, "自定义"),

	/**
	 * 本级
	 */
	OWN_LEVEL(2, "本级"),

	/** 本部门及所有下级部门。 */
	DEPT_LEVEL(3, "本级及以下");

	/**
	 * 类型
	 */
	private final int type;

	/**
	 * 描述
	 */
	private final String description;

}
