package cn.poria.common.excel.handler;

import cn.poria.common.excel.vo.ErrorMessage;
import org.apache.fesod.sheet.event.AnalysisEventListener;

import java.util.List;

/**
 * 分别提供 Excel 导入结果和逐行校验错误。
 *
 * @author L.cm
 */
public abstract class ListAnalysisEventListener<T> extends AnalysisEventListener<T> {

    /** 返回交给业务方法处理的数据行。 */
    public abstract List<T> getList();

    /** 按行收集校验和类型转换错误。 */
    public abstract List<ErrorMessage> getErrors();
}
