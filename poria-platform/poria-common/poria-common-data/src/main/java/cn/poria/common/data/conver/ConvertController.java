package cn.poria.common.data.conver;

import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.dao.ConverDao;
import cn.poria.common.data.conver.model.ConverReq;
import cn.poria.common.data.mybatis.MybatisPlusConfiguration;
import cn.poria.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 仅在启用本地 Mapper 扫描的服务中提供字段转换接口。 */
@Hidden
@RestController
@RequiredArgsConstructor
@AutoConfigureAfter(MybatisPlusConfiguration.class)
@ConditionalOnBean(MybatisPlusConfiguration.class)
public class ConvertController {

    private final ConverDao converDao;

    @Inner
    @PostMapping("/inner/converData")
    @Operation(summary = "批量查询字段转换结果")
    public R<Map<String, String>> convert(@RequestBody ConverReq request) {
        return R.ok(converDao.convertData(request));
    }
}
