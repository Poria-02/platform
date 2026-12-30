package cn.poria.common.excel.aop;

import cn.poria.common.excel.ExcelHandlerConfiguration;
import cn.poria.common.excel.annotation.RequestExcel;
import cn.poria.common.excel.handler.ListAnalysisEventListener;
import cn.poria.common.excel.kit.ExcelException;
import cn.poria.common.excel.vo.ErrorMessage;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.exception.ExcelAnalysisException;
import org.apache.fesod.sheet.exception.ExcelCommonException;
import org.apache.fesod.sheet.read.builder.ExcelReaderBuilder;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.springframework.beans.BeanUtils;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartRequest;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * 将请求中 Excel 的首个工作表映射为目标 DTO 列表，并通过 {@code BindingResult} 提供行校验明细。
 *
 * @author L.cm
 * @date 2021/4/16
 */
public class RequestExcelArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(RequestExcel.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) throws Exception {
        RequestExcel excel = parameter.getParameterAnnotation(RequestExcel.class);
        Assert.state(excel != null, "缺少 @RequestExcel 注解");
        Assert.isTrue(excel.headRowNumber() >= 0, "Excel 表头行数不能为负数");
        Class<?> rowType = ResolvableType.forMethodParameter(parameter).getGeneric(0).resolve();
        if (parameter.getParameterType() != List.class || rowType == null || rowType == Object.class
                || Modifier.isAbstract(rowType.getModifiers())) {
            throw new IllegalArgumentException("@RequestExcel 参数必须是 List<具体行类型>");
        }

        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        Assert.state(request != null, "Excel 导入需要 HTTP 请求");
        ListAnalysisEventListener<?> listener = BeanUtils.instantiateClass(excel.readListener());
        try {
            readExcel(request, excel, rowType, listener);
        } catch (ExcelException | IOException | ExcelAnalysisException | ExcelCommonException ex) {
            String message = ex instanceof ExcelException ? ex.getMessage() : "Excel 文件读取失败，请检查文件是否损坏或已加密";
            BindingResult result = new BeanPropertyBindingResult(null, "excel");
            result.addError(new FieldError("excel", excel.fileName(), message));
            MethodArgumentNotValidException error = new MethodArgumentNotValidException(parameter, result);
            error.initCause(ex);
            throw error;
        }

        // 保留 getTarget() 中的逐行明细，同时让 hasErrors() 与实际校验结果一致。
        List<ErrorMessage> errors = listener.getErrors();
        BindingResult result = binderFactory.createBinder(webRequest, errors, "excel").getBindingResult();
        for (ErrorMessage error : errors) {
            String line = error.getLineNum() == null ? "" : "第 " + error.getLineNum() + " 行，";
            result.addError(new FieldError("excel", excel.fileName(), line + String.join("；", error.getErrors())));
        }

        Class<?>[] parameters = parameter.getExecutable().getParameterTypes();
        int next = parameter.getParameterIndex() + 1;
        boolean acceptsErrors = next < parameters.length && Errors.class.isAssignableFrom(parameters[next]);
        if (result.hasErrors() && !acceptsErrors) {
            throw new MethodArgumentNotValidException(parameter, result);
        }
        container.getModel().put(BindingResult.MODEL_KEY_PREFIX + "excel", result);
        return listener.getList();
    }

    private void readExcel(HttpServletRequest request, RequestExcel excel, Class<?> rowType,
                           ListAnalysisEventListener<?> listener) throws IOException {
        MultipartFile file = null;
        if (request instanceof MultipartRequest multipart) {
            file = multipart.getFile(excel.fileName());
            if (file == null || file.isEmpty()) {
                throw new ExcelException("请上传非空的 Excel 文件");
            }
        }

        try (BufferedInputStream input = new BufferedInputStream(
                file == null ? request.getInputStream() : file.getInputStream())) {
            ExcelTypeEnum type = resolveExcelType(input, file, request.getContentType());
            ExcelReaderBuilder reader = FesodSheet.read(input, rowType, listener)
                    .excelType(type)
                    .autoCloseStream(false)
                    .ignoreEmptyRow(excel.ignoreEmptyRow());
            ExcelHandlerConfiguration.DEFAULT_CONVERTERS.forEach(reader::registerConverter);
            reader.sheet().headRowNumber(excel.headRowNumber()).doRead();
        }
    }

    private ExcelTypeEnum resolveExcelType(BufferedInputStream input, MultipartFile file, String contentType)
            throws IOException {
        input.mark(1);
        if (input.read() == -1) {
            throw new ExcelException("请上传非空的 Excel 文件");
        }
        input.reset();

        // Fesod 会将无法识别的文件当作 CSV，只有明确上传 CSV 时才按文本解析。
        String extension = file == null ? null : StringUtils.getFilenameExtension(file.getOriginalFilename());
        boolean csv = file == null ? StringUtils.startsWithIgnoreCase(contentType, "text/csv")
                : "csv".equalsIgnoreCase(extension);
        ExcelTypeEnum type = switch (FileMagic.valueOf(input)) {
            case OLE2 -> ExcelTypeEnum.XLS;
            case OOXML -> ExcelTypeEnum.XLSX;
            case UNKNOWN -> csv ? ExcelTypeEnum.CSV : null;
            default -> null;
        };
        if (type == null || (extension != null && !type.name().equalsIgnoreCase(extension))) {
            throw new ExcelException("文件格式不正确，请上传 XLS、XLSX 或 CSV 文件");
        }
        return type;
    }

}
