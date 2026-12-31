package cn.poria.upms.api.util;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class PageSearch {

    @Schema(description = "第N页")
    @NotNull(message = "第N页不能为空")
    @Positive(message = "页码必须为正整数")
    private Integer current = 1;

    @Schema(description = "每页N条")
    @NotNull(message = "每页N条不能为空")
    @Positive(message = "每页条数必须为正整数")
    private Integer size = 10;
}
