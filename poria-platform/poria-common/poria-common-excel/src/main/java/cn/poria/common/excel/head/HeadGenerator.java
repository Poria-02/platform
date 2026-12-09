package cn.poria.common.excel.head;

/**
 * Excel头生成器，用于自定义生成头部信息
 * 根据行数据类型生成动态表头和需要忽略的字段，供写出处理器使用。
 *
 * @author Hccake 2020/10/27
 * @version 1.0
 */
public interface HeadGenerator {

	/**
	 * <p>
	 * 自定义头部信息
	 * </p>
	 * 实现类根据数据的class信息，定制Excel头<br/>
	 * 具体方法使用参考：https://fesod.apache.org/zh-cn/docs/sheet/write/head/
	 * @param clazz 当前sheet的数据类型
	 * @return List<List<String>> Head头信息
	 */
	HeadMeta head(Class<?> clazz);

}
