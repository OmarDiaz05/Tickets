package fes.proyecto.tickets.ptickets.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;

import fes.proyecto.tickets.ptickets.businessLayer.VerificacionCorreoBusinessLayer;
import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.entities.CodigoVerificacion;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICodigoVerificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/** El código fijo de verificación y el perfil "pruebas" solo aplican cuando ese perfil está activo. */
class PerfilPruebasTest {

    private static final String CODIGO_FIJO = "246810";

    private List<String> codigosGenerados(MockEnvironment entorno, String codigoConfigurado, int veces) {
        ICodigoVerificacionRepository repo = mock(ICodigoVerificacionRepository.class);
        when(repo.findByUsuarioIdAndUsadoFalse(anyInt())).thenReturn(List.of());
        VerificacionCorreoBusinessLayer verificacion = new VerificacionCorreoBusinessLayer(
                repo, mock(IUsuarioRepository.class), mock(EmailService.class), entorno, codigoConfigurado);

        Usuario usuario = new Usuario();
        usuario.setId(7);
        usuario.setNombre("Cliente");
        usuario.setEmail("cliente@aragon.unam.mx");
        for (int i = 0; i < veces; i++) {
            verificacion.generarYEnviarCodigo(usuario);
        }
        ArgumentCaptor<CodigoVerificacion> captor = ArgumentCaptor.forClass(CodigoVerificacion.class);
        verify(repo, times(veces)).save(captor.capture());
        return captor.getAllValues().stream().map(CodigoVerificacion::getCodigo).toList();
    }

    @Test
    void sinPerfilPruebas_ElCodigoNoEsElFijoAunqueLaVariableExista() {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles("default");

        List<String> codigos = codigosGenerados(entorno, CODIGO_FIJO, 5);

        assertThat(codigos).allMatch(c -> c.matches("\\d{6}")).doesNotContain(CODIGO_FIJO);
    }

    @Test
    void enProduccion_ElCodigoNoEsElFijo() {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles("prod");

        assertThat(codigosGenerados(entorno, CODIGO_FIJO, 3)).doesNotContain(CODIGO_FIJO);
    }

    @Test
    void conPerfilPruebas_UsaElCodigoFijo() {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles("pruebas");

        assertThat(codigosGenerados(entorno, CODIGO_FIJO, 2)).containsOnly(CODIGO_FIJO);
    }

    @Test
    void conPerfilPruebasYCodigoInvalido_UsaCodigoAleatorio() {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles("pruebas");

        assertThat(codigosGenerados(entorno, "12ab", 3)).allMatch(c -> c.matches("\\d{6}")).doesNotContain("12ab");
    }

    @Test
    void perfilPruebasJuntoConProd_NoArranca() {
        new ApplicationContextRunner()
                .withUserConfiguration(PerfilPruebasConfig.class)
                .withPropertyValues("spring.profiles.active=pruebas,prod")
                .run(ctx -> assertThat(ctx.getStartupFailure()).rootCause()
                        .hasMessage("El perfil 'pruebas' no puede activarse junto con 'prod'."));
    }

    @Test
    void perfilPruebasSolo_Arranca() {
        new ApplicationContextRunner()
                .withUserConfiguration(PerfilPruebasConfig.class)
                .withPropertyValues("spring.profiles.active=pruebas")
                .run(ctx -> assertThat(ctx).hasNotFailed().hasSingleBean(PerfilPruebasConfig.class));
    }
}
