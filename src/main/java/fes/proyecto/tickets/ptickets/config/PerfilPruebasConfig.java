package fes.proyecto.tickets.ptickets.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Perfil "pruebas": base PostgreSQL desechable en Docker para correr la colección de Postman.
 * Nunca debe convivir con "prod": si ambos están activos, la aplicación no arranca.
 */
@Configuration
@Profile("pruebas")
public class PerfilPruebasConfig {

    private static final Logger log = LoggerFactory.getLogger(PerfilPruebasConfig.class);

    public PerfilPruebasConfig(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("El perfil 'pruebas' no puede activarse junto con 'prod'.");
        }
        log.warn("Perfil 'pruebas' activo: correo solo en el log, almacenamiento local y código de verificación fijo. No usar en producción.");
    }
}
