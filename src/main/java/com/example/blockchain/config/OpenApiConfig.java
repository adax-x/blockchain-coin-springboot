package com.example.blockchain.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger 文档配置。
 * <p>Swagger UI 默认地址：<a href="http://localhost:8080/swagger-ui.html">/swagger-ui.html</a>，
 * OpenAPI JSON：/v3/api-docs。</p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("基于 Spring Boot 的简化数字货币交易系统 API")
                        .description("账户模型、数字签名与链式账本 —— 账户 / 交易 / 区块 / 链校验接口")
                        .version("1.0.0"));
    }
}
