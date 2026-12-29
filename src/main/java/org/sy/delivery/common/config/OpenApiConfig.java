package org.sy.delivery.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        String scheme = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("배달 주문 서비스 API")
                        .description("주문·결제·재고 동시성·Kafka Outbox 포트폴리오")
                        .version("v1"))
                // 모든 API에 JWT 자물쇠 표시
                .addSecurityItem(new SecurityRequirement().addList(scheme))
                // Authorize 버튼에서 토큰을 넣는 방식: Authorization: Bearer {토큰}
                .components(new Components().addSecuritySchemes(scheme,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}