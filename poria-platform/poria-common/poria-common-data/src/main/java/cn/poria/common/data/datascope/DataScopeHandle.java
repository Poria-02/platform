package cn.poria.common.data.datascope;

/**
 * 定义计算用户数据范围的契约，由实现类判断查询是否需要过滤并设置允许范围。
 */
public interface DataScopeHandle {

	/**
	 * 计算用户数据权限
	 * @param dataScope 数据权限设置
	 * @return 返回true表示无需进行数据过滤处理，返回false表示需要进行数据过滤
	 */
	Boolean calcScope(DataScope dataScope);

}
