package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ExcelLine;
import cn.poria.common.excel.kit.Validators;
import cn.poria.common.excel.vo.ErrorMessage;
import jakarta.validation.ConstraintViolation;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.exception.ExcelDataConvertException;
import org.apache.fesod.sheet.metadata.Head;
import org.apache.fesod.sheet.metadata.property.ExcelContentProperty;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 逐行校验导入数据，分别收集通过校验的行和带行号的错误信息。
 *
 * @author L.cm
 * @date 2021/4/16
 */
@Slf4j
public class DefaultAnalysisEventListener extends ListAnalysisEventListener<Object> {

    @Getter
    private final List<Object> list = new ArrayList<>();

    @Getter
    private final List<ErrorMessage> errors = new ArrayList<>();

    private List<Field> lineFields;

    @Override
    public void invoke(Object row, AnalysisContext context) {
        long line = context.readRowHolder().getRowIndex() + 1L;
        Set<ConstraintViolation<Object>> violations = Validators.validate(row);
        if (!violations.isEmpty()) {
            Map<Integer, Head> heads = context.readSheetHolder().getExcelReadHeadProperty().getHeadMap();
            Set<String> messages = new LinkedHashSet<>();
            for (ConstraintViolation<Object> violation : violations) {
                String field = violation.getPropertyPath().toString();
                String column = heads.values().stream()
                    .filter(head -> field.equals(head.getFieldName()))
                    .map(head -> "第 " + (head.getColumnIndex() + 1) + " 列，")
                    .findFirst()
                    .orElse("");
                messages.add(column + violation.getMessage());
            }
            errors.add(new ErrorMessage(line, messages));
            return;
        }

        // 每次导入只查找一次行号字段，兼容定义在父类中的 @ExcelLine。
        if (lineFields == null) {
            lineFields = new ArrayList<>();
            ReflectionUtils.doWithFields(row.getClass(), field -> {
                ReflectionUtils.makeAccessible(field);
                lineFields.add(field);
            }, field -> field.getType() == Long.class && field.isAnnotationPresent(ExcelLine.class));
        }
        for (Field field : lineFields) {
            ReflectionUtils.setField(field, row, line);
        }
        list.add(row);
    }

    @Override
    public void onException(Exception exception, AnalysisContext context) throws Exception {
        if (!(exception instanceof ExcelDataConvertException error)) {
            throw exception;
        }
        ExcelContentProperty property = error.getExcelContentProperty();
        String message = "第 " + (error.getColumnIndex() + 1) + " 列格式错误";
        if (property != null && property.getField() != null) {
            message += "，无法转换为 " + property.getField().getType().getSimpleName();
        }
        errors.add(new ErrorMessage(error.getRowIndex() + 1L, Set.of(message)));
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        log.debug("Excel 导入完成，校验通过 {} 行，失败 {} 行", list.size(), errors.size());
    }
}
