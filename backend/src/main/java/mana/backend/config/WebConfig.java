package mana.backend.config;

import mana.backend.common.web.MobileClientHeadersInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfig implements WebMvcConfigurer {

    private final MobileClientHeadersInterceptor mobileClientHeaders;

    WebConfig(MobileClientHeadersInterceptor mobileClientHeaders) {
        this.mobileClientHeaders = mobileClientHeaders;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(mobileClientHeaders).addPathPatterns("/api/mobile/**");
    }
}
