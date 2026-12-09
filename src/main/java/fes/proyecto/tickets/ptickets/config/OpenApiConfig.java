package fes.proyecto.tickets.ptickets.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ticketsOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("API Sistema de Tickets de Fallas de Redes - FES Aragón")
                        .description("API REST para registro, seguimiento, ciclo de vida con auditoría, adjuntos, comentarios, encuestas de satisfacción, métricas y reportes técnicos de fallas de red.")
                        .version("v1"));
    }
}
