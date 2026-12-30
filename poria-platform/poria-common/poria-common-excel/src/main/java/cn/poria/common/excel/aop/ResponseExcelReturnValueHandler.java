package cn.poria.common.excel.aop;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.handler.SheetWriteHandler;
import cn.poria.common.excel.kit.ExcelException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.util.Assert;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.List;

/**
 * 按返回值结构选择写出处理器，由处理器将 Excel 写入 HTTP 响应。
 */
@RequiredArgsConstructor
public class ResponseExcelReturnValueHandler implements HandlerMethodReturnValueHandler {

    private final List<SheetWriteHandler> sheetWriteHandlerList;

    @Override
    public boolean supportsReturnType(MethodParameter parameter) {
        return parameter.hasMethodAnnotation(ResponseExcel.class);
    }

    @Override
    public void handleReturnValue(Object data, MethodParameter parameter, ModelAndViewContainer container,
            NativeWebRequest webRequest) {
        HttpServletResponse response = webRequest.getNativeResponse(HttpServletResponse.class);
        Assert.state(response != null, "Excel 导出需要 HTTP 响应");
        ResponseExcel excel = parameter.getMethodAnnotation(ResponseExcel.class);
        Assert.state(excel != null, "缺少 @ResponseExcel 注解");
        container.setRequestHandled(true);

        // 空工作表没有首行可供推断，按 List<T> 或 List<List<T>> 取出声明的行类型。
        ResolvableType element = ResolvableType.forMethodParameter(parameter).as(List.class).getGeneric(0);
        Class<?> rowType = element.resolve();
        boolean multiple = rowType != null && List.class.isAssignableFrom(rowType);
        if (multiple) {
            rowType = element.as(List.class).getGeneric(0).resolve();
        }
        for (SheetWriteHandler handler : sheetWriteHandlerList) {
            if (handler.support(data)) {
                handler.export(data, rowType, response, excel);
                return;
            }
        }

        if (!(data instanceof List<?> rows) || !rows.isEmpty()) {
            throw new ExcelException("@ResponseExcel 需要返回行列表或按工作表分组的列表，行数据不能为空对象");
        }
        if (multiple) {
            throw new ExcelException("多工作表导出需要为每个工作表提供一组数据，空表请传空列表");
        }
        if (rowType == null || rowType == Object.class) {
            throw new ExcelException("导出空表时请在 List 中声明具体行类型");
        }
        for (SheetWriteHandler handler : sheetWriteHandlerList) {
            if (handler.exportEmpty(rowType, response, excel)) {
                return;
            }
        }
        throw new ExcelException("没有支持该空表的 Excel 写入处理器");
    }
}
