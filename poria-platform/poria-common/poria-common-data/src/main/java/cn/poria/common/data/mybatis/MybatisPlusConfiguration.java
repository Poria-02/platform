package cn.poria.common.data.mybatis;

import cn.poria.common.data.datascope.DataScopeHandle;
import cn.poria.common.data.datascope.DataScopeInnerInterceptor;
import cn.poria.common.data.datascope.DataScopeInterceptor;
import cn.poria.common.data.datascope.DataScopeSqlInjector;
import cn.poria.common.data.datascope.PlatDefaultDatascopeHandle;
import cn.poria.common.data.handler.EncryptTypeHandler;
import cn.poria.common.data.handler.PlatMetaObjectHandler;
import cn.poria.common.security.service.PlatUser;
import cn.poria.upms.api.feign.RemoteDataScopeService;
import cn.poria.upms.api.feign.RemoteDeptService;
import com.baomidou.mybatisplus.core.incrementer.DefaultIdentifierGenerator;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.apache.ibatis.mapping.VendorDatabaseIdProvider;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

import javax.sql.DataSource;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Properties;

/**
 * 装配 Mapper 扫描、数据权限、分页和公共字段填充。
 */
@AutoConfiguration(after = DataSourceAutoConfiguration.class)
@ConditionalOnClass({MapperScan.class, MybatisPlusInterceptor.class})
@ConditionalOnBean(DataSource.class)
@MapperScan(basePackages = "cn.poria", annotationClass = Mapper.class)
public class MybatisPlusConfiguration {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(DataScopeInterceptor dataScopeInterceptor) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 先限定数据范围，再对可见数据计数和分页。
        interceptor.addInnerInterceptor(dataScopeInterceptor);
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor();
        pagination.setMaxLimit(1000L);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(PlatUser.class)
    public DataScopeInterceptor dataScopeInterceptor(DataScopeHandle dataScopeHandle) {
        DataScopeInnerInterceptor interceptor = new DataScopeInnerInterceptor();
        interceptor.setDataScopeHandle(dataScopeHandle);
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(PlatUser.class)
    public DataScopeHandle dataScopeHandle(@Lazy RemoteDataScopeService dataScopeService,
                                           @Lazy RemoteDeptService deptService) {
        return new PlatDefaultDatascopeHandle(dataScopeService, deptService);
    }

    @Bean
    @ConditionalOnBean(DataScopeInterceptor.class)
    public DataScopeSqlInjector dataScopeSqlInjector() {
        return new DataScopeSqlInjector();
    }

    @Bean
    public PlatMetaObjectHandler platMetaObjectHandler() {
        return new PlatMetaObjectHandler();
    }

    @Bean
    public DatabaseIdProvider databaseIdProvider() {
        VendorDatabaseIdProvider provider = new VendorDatabaseIdProvider();
        Properties properties = new Properties();
        properties.setProperty("SQL Server", "mssql");
        provider.setProperties(properties);
        return provider;
    }

    @Bean
    public EncryptTypeHandler encryptTypeHandler() {
        return new EncryptTypeHandler();
    }

    @Bean
    public IdentifierGenerator idGenerator() throws UnknownHostException {
        return new DefaultIdentifierGenerator(InetAddress.getLocalHost());
    }
}
