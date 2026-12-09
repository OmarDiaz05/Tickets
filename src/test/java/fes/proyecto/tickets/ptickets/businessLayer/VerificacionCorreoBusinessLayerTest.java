package fes.proyecto.tickets.ptickets.businessLayer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.entities.CodigoVerificacion;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.ICodigoVerificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Apartado 7.5 — Pruebas unitarias de verificación de correo electrónico (Puntos 6.2, 6.3 y 6.4).
 */
@ExtendWith(MockitoExtension.class)
class VerificacionCorreoBusinessLayerTest {

    @Mock
    private ICodigoVerificacionRepository codigoRepository;

    @Mock
    private IUsuarioRepository usuarioRepository;

    @Mock
    private EmailService emailService;

    private VerificacionCorreoBusinessLayer verificacionBusinessLayer;

    @BeforeEach
    void setUp() {
        verificacionBusinessLayer = new VerificacionCorreoBusinessLayer(
                codigoRepository, usuarioRepository, emailService);
    }

    private Usuario cliente(int id, String email, boolean verificado) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombre("Cliente Prueba");
        u.setEmail(email);
        u.setRol("CLIENTE");
        u.setVerificado(verificado);
        u.setActivo(true);
        return u;
    }

    @Test
    @DisplayName("7.5 — Genera código de 6 dígitos, invalida previos y envía correo")
    void generarYEnviarCodigo_InvalidaPreviosYEnviaNuevoDe6Digitos() {
        Usuario u = cliente(1, "nuevo@aragon.unam.mx", false);
        CodigoVerificacion previo = new CodigoVerificacion();
        previo.setId(1);
        previo.setUsado(false);

        when(codigoRepository.findByUsuarioIdAndUsadoFalse(1)).thenReturn(List.of(previo));

        verificacionBusinessLayer.generarYEnviarCodigo(u);

        assertTrue(previo.isUsado(), "Los códigos anteriores deben invalidarse");
        verify(codigoRepository).saveAll(anyList());

        ArgumentCaptor<CodigoVerificacion> captor = ArgumentCaptor.forClass(CodigoVerificacion.class);
        verify(codigoRepository).save(captor.capture());
        CodigoVerificacion guardado = captor.getValue();
        assertTrue(guardado.getCodigo().matches("\\d{6}"), "El código debe tener exactamente 6 dígitos");
        assertFalse(guardado.isUsado());
        assertEquals(0, guardado.getIntentos());
        assertTrue(guardado.getVencimiento().isAfter(LocalDateTime.now()));
        verify(emailService).enviarCodigoVerificacion(eq("nuevo@aragon.unam.mx"), eq("Cliente Prueba"), eq(guardado.getCodigo()));
    }

    @Test
    @DisplayName("7.5 — Verificar código válido marca verificado y usado")
    void verificarCodigo_Correcto_MarcaVerificadoYUsado() {
        Usuario u = cliente(2, "ana@aragon.unam.mx", false);
        CodigoVerificacion reg = new CodigoVerificacion();
        reg.setId(10);
        reg.setUsuario(u);
        reg.setCodigo("482913");
        reg.setVencimiento(LocalDateTime.now().plusMinutes(5));
        reg.setIntentos(0);
        reg.setUsado(false);

        when(usuarioRepository.findByEmail("ana@aragon.unam.mx")).thenReturn(Optional.of(u));
        when(codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(2)).thenReturn(Optional.of(reg));

        IdDto res = verificacionBusinessLayer.verificarCodigo(" ANA@aragon.unam.mx ", "482913");

        assertEquals(2, res.getId());
        assertTrue(u.isVerificado());
        assertTrue(reg.isUsado());
        verify(usuarioRepository).save(u);
        verify(codigoRepository).save(reg);
    }

    @Test
    @DisplayName("7.5 — Formato inválido de correo o código lanza 400 SolicitudInvalidaException")
    void verificarCodigo_FormatoInvalido_LanzaSolicitudInvalida() {
        assertThrows(SolicitudInvalidaException.class, () -> verificacionBusinessLayer.verificarCodigo(" ", "123456"));
        assertThrows(SolicitudInvalidaException.class, () -> verificacionBusinessLayer.verificarCodigo("a@b.com", "123"));
        assertThrows(SolicitudInvalidaException.class, () -> verificacionBusinessLayer.verificarCodigo("a@b.com", "ABCDEF"));
    }

    @Test
    @DisplayName("7.5 — Usuario inexistente lanza 404 RecursoNoEncontradoException")
    void verificarCodigo_UsuarioInexistente_LanzaNoEncontrado() {
        when(usuarioRepository.findByEmail("nadie@aragon.unam.mx")).thenReturn(Optional.empty());
        assertThrows(RecursoNoEncontradoException.class,
                () -> verificacionBusinessLayer.verificarCodigo("nadie@aragon.unam.mx", "123456"));
    }

    @Test
    @DisplayName("7.5 — Código expirado se invalida y lanza 409 ReglaNegocioException")
    void verificarCodigo_Expirado_LanzaReglaNegocio() {
        Usuario u = cliente(3, "exp@aragon.unam.mx", false);
        CodigoVerificacion reg = new CodigoVerificacion();
        reg.setUsuario(u);
        reg.setCodigo("111111");
        reg.setVencimiento(LocalDateTime.now().minusMinutes(1));
        reg.setUsado(false);

        when(usuarioRepository.findByEmail("exp@aragon.unam.mx")).thenReturn(Optional.of(u));
        when(codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(3)).thenReturn(Optional.of(reg));

        assertThrows(ReglaNegocioException.class,
                () -> verificacionBusinessLayer.verificarCodigo("exp@aragon.unam.mx", "111111"));
        assertTrue(reg.isUsado());
        assertFalse(u.isVerificado());
    }

    @Test
    @DisplayName("7.5 — Código incorrecto acumula intentos y bloquea en el 5.º intento fallido")
    void verificarCodigo_QuintoIntentoFallido_BloqueaEInvalidaCodigo() {
        Usuario u = cliente(4, "intentos@aragon.unam.mx", false);
        CodigoVerificacion reg = new CodigoVerificacion();
        reg.setUsuario(u);
        reg.setCodigo("654321");
        reg.setVencimiento(LocalDateTime.now().plusMinutes(8));
        reg.setIntentos(4);
        reg.setUsado(false);

        when(usuarioRepository.findByEmail("intentos@aragon.unam.mx")).thenReturn(Optional.of(u));
        when(codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(4)).thenReturn(Optional.of(reg));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                () -> verificacionBusinessLayer.verificarCodigo("intentos@aragon.unam.mx", "000000"));
        assertTrue(ex.getMessage().contains("5 intentos"));
        assertEquals(5, reg.getIntentos());
        assertTrue(reg.isUsado());
        assertFalse(u.isVerificado());
    }

    @Test
    @DisplayName("7.5 — Reenvío respeta espera mínima de 60 segundos y bloqueo temporal de 5 minutos")
    void reenviarCodigo_RespetaEsperaYBloqueo() {
        Usuario u = cliente(5, "reenvio@aragon.unam.mx", false);
        when(usuarioRepository.findByEmail("reenvio@aragon.unam.mx")).thenReturn(Optional.of(u));

        // Emitido hace 10 segundos -> debe rechazar por espera de 60 s
        CodigoVerificacion reciente = new CodigoVerificacion();
        reciente.setIntentos(0);
        reciente.setVencimiento(LocalDateTime.now().plusMinutes(VerificacionCorreoBusinessLayer.MINUTOS_VIGENCIA).minusSeconds(10));
        when(codigoRepository.findTopByUsuarioIdOrderByIdDesc(5)).thenReturn(Optional.of(reciente));
        assertThrows(ReglaNegocioException.class, () -> verificacionBusinessLayer.reenviarCodigo("reenvio@aragon.unam.mx"));

        // 5 intentos fallidos hace 2 minutos -> sigue bloqueado por ventana de 5 minutos
        CodigoVerificacion bloqueado = new CodigoVerificacion();
        bloqueado.setIntentos(5);
        bloqueado.setVencimiento(LocalDateTime.now().plusMinutes(VerificacionCorreoBusinessLayer.MINUTOS_VIGENCIA - 2));
        when(codigoRepository.findTopByUsuarioIdOrderByIdDesc(5)).thenReturn(Optional.of(bloqueado));
        ReglaNegocioException exBloqueo = assertThrows(ReglaNegocioException.class,
                () -> verificacionBusinessLayer.reenviarCodigo("reenvio@aragon.unam.mx"));
        assertTrue(exBloqueo.getMessage().contains("bloqueada"));

        // Emitido hace 2 minutos sin bloqueo -> permite reenvío
        CodigoVerificacion pasado = new CodigoVerificacion();
        pasado.setIntentos(1);
        pasado.setVencimiento(LocalDateTime.now().plusMinutes(VerificacionCorreoBusinessLayer.MINUTOS_VIGENCIA - 2));
        when(codigoRepository.findTopByUsuarioIdOrderByIdDesc(5)).thenReturn(Optional.of(pasado));
        when(codigoRepository.findByUsuarioIdAndUsadoFalse(5)).thenReturn(List.of());

        IdDto reenviado = verificacionBusinessLayer.reenviarCodigo("reenvio@aragon.unam.mx");
        assertEquals(5, reenviado.getId());
        verify(emailService).enviarCodigoVerificacion(eq("reenvio@aragon.unam.mx"), anyString(), anyString());
    }
}
