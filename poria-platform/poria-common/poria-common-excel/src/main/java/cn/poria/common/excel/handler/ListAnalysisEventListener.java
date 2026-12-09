package cn.poria.common.excel.handler;

import org.apache.fesod.sheet.event.AnalysisEventListener;
import cn.poria.common.excel.vo.ErrorMessage;

import java.util.List;

/**
 * list analysis EventListener
 * 约定导入监听器如何提供读取后的行数据和行校验错误。
 *
 * @author L.cm
 */
public abstract class ListAnalysisEventListener<T> extends AnalysisEventListener<T> {

	/**
	 * 获取 excel 解析的对象列表
	 * @return 集合
	 */
	public abstract List<T> getList();

	/**
	 * 获取异常校验结果
	 * @return 集合
	 */
	public abstract List<ErrorMessage> getErrors();

}
