package cn.poria.common.core.util;

/**
 * 定义从输入字符串提取所需内容及获取对应键的契约。
 *
 * @date 2020/9/29
 */
public interface KeyStrResolver {

	/**
	 * 字符串加工
	 * @param in 输入字符串
	 * @param split 分割符
	 * @return 输出字符串
	 */
	String extract(String in, String split);

	/**
	 * 字符串获取
	 * @return 模块返回字符串
	 */
	String key();

}
