package kahlua.KahluaProject.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsMvcConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry corsRegistry) {

        corsRegistry.addMapping("/**")
                .allowedOrigins("http://localhost:3000", "https://kahluaband.co.kr",
                        "https://www.kahluaband.co.kr", "https://kahluabandver20-caminobelllos-projects.vercel.app",
                        "https://api.kahluaband.co.kr");
    }
}