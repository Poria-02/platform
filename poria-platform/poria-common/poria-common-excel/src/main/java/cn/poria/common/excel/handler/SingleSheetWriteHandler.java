package cn.poria.common.excel.handler;

import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.converters.Converter;
import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.kit.ExcelException;
import org.springframework.beans.factory.ObjectProvider;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;

/**
 * 处理单层数据列表的导出，根据配置直接写表或填充模板。
 *
 * @author L.cm
 * @date 2020/3/29
 * <p>
 * 处理单sheet 页面
 */
public class SingleSheetWriteHandler extends AbstractSheetWriteHandler {

	public SingleSheetWriteHandler(ExcelConfigProperties configProperties,
			ObjectProvider<List<Converter<?>>> converterProvider, WriterBuilderEnhancer excelWriterBuilderEnhance) {
		super(configProperties, converterProvider, excelWriterBuilderEnhance);
	}

	/**
	 * obj 是List 且list不为空同时list中的元素不是是List 才返回true
	 * @param obj 返回对象
	 * @return boolean
	 */
	@Override
	public boolean support(Object obj) {
		if (obj instanceof List) {
			List<?> objList = (List<?>) obj;
			return !objList.isEmpty() && !(objList.getFirst() instanceof List);
		}
		else {
			throw new ExcelException("@ResponseExcel 返回值必须为List类型");
		}
	}

	@Override
	public void write(Object obj, HttpServletResponse response, ResponseExcel responseExcel) {
		writeRows((List<?>) obj, null, response, responseExcel);
	}

	@Override
	public boolean exportEmpty(Class<?> rowType, HttpServletResponse response, ResponseExcel responseExcel) {
		if (rowType == null || List.class.isAssignableFrom(rowType)) {
			return false;
		}
		prepareResponse(response, responseExcel);
		writeRows(List.of(), rowType, response, responseExcel);
		return true;
	}

	private void writeRows(List<?> rows, Class<?> emptyRowType, HttpServletResponse response, ResponseExcel responseExcel) {
		try (ExcelWriter excelWriter = getExcelWriter(response, responseExcel)) {
			writeSheet(excelWriter, responseExcel.sheets()[0], rows, emptyRowType, responseExcel);
		}
	}

}
