package fes.proyecto.tickets.ptickets.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import fes.proyecto.tickets.ptickets.core.services.correo.CorreoPendienteEvent;
import fes.proyecto.tickets.ptickets.core.services.correo.ProveedorCorreo;

/**
 * Los valores escritos por usuarios (nombres, motivos, comentarios) se escapan en el HTML del correo,
 * así que una etiqueta se muestra como texto; el texto plano conserva el valor original.
 */
class EmailServicePlantillasTest {

    private static final String MALICIOSO = "<script>alert('x')</script><a href=\"https://phishing.example\">Clic</a>";

    private ApplicationEventPublisher publisher;
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        publisher = mock(ApplicationEventPublisher.class);
        emailService = new EmailService(publisher, mock(ProveedorCorreo.class), true);
    }

    private CorreoPendienteEvent correoPublicado() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishEvent(captor.capture());
        return (CorreoPendienteEvent) captor.getValue();
    }

    private static void assertSinEtiquetasInyectadas(String html) {
        assertThat(html)
                .doesNotContain("<script>")
                .doesNotContain("<a href=\"https://phishing.example\">")
                .contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;")
                .contains("&lt;a href=&quot;https://phishing.example&quot;&gt;Clic&lt;/a&gt;");
    }

    @Test
    void comentario_EscapaTextoYAutorEnElHtml_YConservaElTextoPlano() {
        emailService.enviarNotificacionNuevoComentario("admin@aragon.unam.mx", "Admin Laura", "FESA-2026-00A",
                "Autor <b>falso</b>", MALICIOSO + "\nSegunda línea");

        CorreoPendienteEvent correo = correoPublicado();
        assertSinEtiquetasInyectadas(correo.contenidoHtml());
        assertThat(correo.contenidoHtml())
                .contains("Autor &lt;b&gt;falso&lt;/b&gt;")
                .contains("<br>Segunda línea");
        assertThat(correo.respaldoTexto()).contains(MALICIOSO).contains("Autor <b>falso</b>");
    }

    @Test
    void cambioDeEstado_EscapaMotivoYNombre() {
        emailService.enviarNotificacionCambioEstado("cliente@aragon.unam.mx", MALICIOSO, "FESA-2026-00B",
                "En proceso", "En pausa", MALICIOSO);

        CorreoPendienteEvent correo = correoPublicado();
        assertSinEtiquetasInyectadas(correo.contenidoHtml());
        assertThat(correo.contenidoHtml()).contains("En pausa");
    }

    @Test
    void asignacion_EscapaNombreYMotivo() {
        emailService.enviarNotificacionAsignacion("admin@aragon.unam.mx", MALICIOSO, "FESA-2026-00C",
                "Abierto", MALICIOSO);

        assertSinEtiquetasInyectadas(correoPublicado().contenidoHtml());
    }

    @Test
    void codigoDeVerificacion_EscapaElNombreDelUsuario() {
        emailService.enviarCodigoVerificacion("nuevo@aragon.unam.mx", MALICIOSO, "123456");

        CorreoPendienteEvent correo = correoPublicado();
        assertSinEtiquetasInyectadas(correo.contenidoHtml());
        assertThat(correo.contenidoHtml()).contains("123456");
    }

    @Test
    void comentarioConEmojis_LlegaIntactoAlHtmlYAlTextoPlano() {
        String texto = "Ya quedó 👍🏽 gracias 🙏 familia 👨‍👩‍👧 ✅ ⚠️ 🇲🇽";
        emailService.enviarNotificacionNuevoComentario("admin@aragon.unam.mx", "Admin 😊", "FESA-2026-00D",
                "Cliente 🙂", texto);

        CorreoPendienteEvent correo = correoPublicado();
        // El escape HTML no convierte los emojis en entidades ni los parte
        assertThat(correo.contenidoHtml()).contains(texto).contains("Admin 😊").contains("Cliente 🙂");
        assertThat(correo.respaldoTexto()).contains(texto);
    }

    @Test
    void correoGenerico_EscapaElCuerpoYConservaAcentos() {
        emailService.enviarCorreo("x@aragon.unam.mx", "Aviso", "Prioridad Crítica & urgente\n" + MALICIOSO);

        CorreoPendienteEvent correo = correoPublicado();
        assertSinEtiquetasInyectadas(correo.contenidoHtml());
        assertThat(correo.contenidoHtml()).contains("Prioridad Crítica &amp; urgente<br>");
    }
}
