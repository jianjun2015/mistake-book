package com.mistakebook.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j API文档配置
 * <p>
 * 仅在 app.docs.enabled=true 时生效；生产环境默认关闭。
 */
@Configuration
@ConditionalOnProperty(name = "app.docs.enabled", havingValue = "true")
public class Knife4jConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("错题本系统 API 文档")
                        .version("1.0.0")
                        .description("学生错题收录与复习系统后端接口")
                        .contact(new Contact().name("MistakeBook Team")));
    }
}
