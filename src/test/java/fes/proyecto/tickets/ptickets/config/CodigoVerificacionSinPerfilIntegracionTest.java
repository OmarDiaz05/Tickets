package fes.proyecto.tickets.ptickets.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import fes.proyecto.tickets.ptickets.businessLayer.VerificacionCorreoBusinessLayer;

/**
 * Con la aplicación completa y sin el perfil "pruebas", definir el código fijo no tiene efecto:
 * la verificación de correo sigue usando códigos aleatorios.
 */
@SpringBootTest(properties = "app.pruebas.codigo-verificacion=246810")
class CodigoVerificacionSinPerfilIntegracionTest {

    @Autowired
    private VerificacionCorreoBusinessLayer verificacion;

    @Autowired
    private Environment environment;

    @Test
    void sinPerfilPruebas_NoUsaElCodigoFijo() {
        assertThat(environment.getActiveProfiles()).doesNotContain("pruebas");
        assertThat(verificacion.usaCodigoFijo()).isFalse();
    }
}
