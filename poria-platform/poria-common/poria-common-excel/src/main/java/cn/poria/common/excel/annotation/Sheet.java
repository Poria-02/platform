package cn.poria.common.excel.annotation;

import cn.poria.common.excel.head.HeadGenerator;

import java.lang.annotation.*;

/**
 * 声明导出工作簿中单个 Sheet 的序号、名称、字段筛选选项和表头生成器。
 *
 * @author Yakir
 * @Topic Sheet
 * @Description
 * @date 2021/4/29 15:03
 * @Version 1.0
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Sheet {

	/** 工作表编号从 0 开始，模板未指定编号时按声明顺序填充。 */
	int sheetNo() default -1;

	/**
	 * 工作表名称，使用模板时沿用模板中的名称。
	 */
	String sheetName();

	/**
	 * 包含字段
	 */
	String[] includes() default {};

	/**
	 * 排除字段
	 */
	String[] excludes() default {};

	/**
	 * 头生成器
	 */
	Class<? extends HeadGenerator> headGenerateClass() default HeadGenerator.class;

}
