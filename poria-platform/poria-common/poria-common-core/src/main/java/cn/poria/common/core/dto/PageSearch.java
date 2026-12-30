package cn.poria.common.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 承载分页查询的当前页和每页大小，默认查询第 1 页的 10 条记录。
 *
 * @Date 2020/5/10 6:01 下午
 */
@Data
public class PageSearch {

    @NotNull(message = "第N页不能为空")
    @Schema(description = "第N页")
    private Integer current = 1;
    @NotNull(message = "每页N条不能为空")
    @Schema(description = "每页N条")
    private Integer size = 10;
}
