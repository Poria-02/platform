package cn.poria.common.excel.aop;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.handler.SheetWriteHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.util.Assert;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;

/**
 * 处理@ResponseExcel 返回值
 * 按返回值结构选择写出处理器，由处理器将 Excel 写入 HTTP 响应。
 *
 */
@Slf4j
@RequiredArgsConstructor
public class ResponseExcelReturnValueHandler implements HandlerMethodReturnValueHandler {

	private final List<SheetWriteHandler> sheetWriteHandlerList;

	/**
	 * 只处理@ResponseExcel 声明的方法
	 * @param parameter 方法签名
	 * @return 是否处理
	 */
	@Override
	public boolean supportsReturnType(MethodParameter parameter) {
		return parameter.getMethodAnnotation(ResponseExcel.class) != null;
	}

	/**
	 * 处理逻辑
	 * @param o 返回参数
	 * @param parameter 方法签名
	 * @param mavContainer 上下文容器
	 * @param nativeWebRequest 上下文
	 */
	@Override
	public void handleReturnValue(Object o, MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest nativeWebRequest) {
		/* check */
		HttpServletResponse response = nativeWebRequest.getNativeResponse(HttpServletResponse.class);
		Assert.state(response != null, "No HttpServletResponse");
		ResponseExcel responseExcel = parameter.getMethodAnnotation(ResponseExcel.class);
		Assert.state(responseExcel != null, "No @ResponseExcel");
		mavContainer.setRequestHandled(true);

		sheetWriteHandlerList.stream()
			.filter(handler -> handler.support(o))
			.findFirst()
			.ifPresentOrElse(handler -> handler.export(o, response, responseExcel),
				() -> exportEmptyList(o, parameter, response, responseExcel));
	}

	private void exportEmptyList(Object o, MethodParameter parameter, HttpServletResponse response,
			ResponseExcel responseExcel) {
		if (!(o instanceof List<?> rows) || !rows.isEmpty()) {
			return;
		}
		Class<?> rowType = ResolvableType.forMethodParameter(parameter).as(List.class).getGeneric(0).resolve();
		if (rowType == null) {
			return;
		}
		for (SheetWriteHandler handler : sheetWriteHandlerList) {
			if (handler.exportEmpty(rowType, response, responseExcel)) {
				return;
			}
		}
	}

}
