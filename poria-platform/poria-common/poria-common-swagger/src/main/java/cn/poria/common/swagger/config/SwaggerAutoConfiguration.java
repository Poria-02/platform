package cn.poria.common.swagger.config;

import cn.poria.common.swagger.support.SwaggerProperties;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * 由 {@code @EnablePaltDoc} 导入的 Swagger 配置。
 *
 * <p>{@code swagger.enabled} 默认开启，设为 {@code false} 时跳过此配置类。
 * 业务服务通过 {@code springdoc.api-docs.enabled} 控制接口文档端点。</p>
 */
@RequiredArgsConstructor
@ConditionalOnProperty(name = "swagger.enabled", matchIfMissing = true)
public class SwaggerAutoConfiguration {

	private final SwaggerProperties swaggerProperties;

//	@Bean
//	public OpenAPI springOpenAPI() {
//		OpenAPI openAPI = new OpenAPI().info(new Info().title(swaggerProperties.getTitle()));
//		// oauth2.0 password
//		openAPI.schemaRequirement(HttpHeaders.AUTHORIZATION, this.securityScheme());
//		// servers
//		List<Server> serverList = new ArrayList<>();
////		String path = swaggerProperties.getServices().get(serviceInstance.getServiceId());
////		serverList.add(new Server().url(swaggerProperties.getGateway() + "/" + path));
//		openAPI.servers(serverList);
//		return openAPI;
//	}

	private SecurityScheme securityScheme() {
		OAuthFlow clientCredential = new OAuthFlow();
		clientCredential.setTokenUrl(swaggerProperties.getTokenUrl());
		clientCredential.setScopes(new Scopes().addString(swaggerProperties.getScope(), swaggerProperties.getScope()));
		OAuthFlows oauthFlows = new OAuthFlows();
		oauthFlows.password(clientCredential);
		SecurityScheme securityScheme = new SecurityScheme();
		securityScheme.setType(SecurityScheme.Type.OAUTH2);
		securityScheme.setFlows(oauthFlows);
		return securityScheme;
	}

}
