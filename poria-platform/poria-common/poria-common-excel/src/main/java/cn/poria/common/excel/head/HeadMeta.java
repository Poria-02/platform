package cn.poria.common.excel.head;

import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 保存动态表头的各列标题层级和导出时应忽略的字段。
 *
 * @author Yakir
 * @date 2021/4/26 10:58
 */
@Data
public class HeadMeta {

	/**
	 * <p>
	 * 自定义头部信息
	 * </p>
	 * 实现类根据数据的class信息，定制Excel头<br/>
	 * 具体方法使用参考：https://fesod.apache.org/zh-cn/docs/sheet/write/head/
	 */
	private List<List<String>> head;

	/**
	 * 忽略头对应字段名称
	 */
	private Set<String> ignoreHeadFields;

}
