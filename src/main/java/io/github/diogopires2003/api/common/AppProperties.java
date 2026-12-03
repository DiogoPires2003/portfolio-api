package io.github.diogopires2003.api.common;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(List<String> allowedOrigins) {
}
