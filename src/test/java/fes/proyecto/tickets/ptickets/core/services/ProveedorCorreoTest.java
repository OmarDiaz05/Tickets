package fes.proyecto.tickets.ptickets.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import fes.proyecto.tickets.ptickets.config.CorreoConfig;
import fes.proyecto.tickets.ptickets.core.services.correo.BrevoProveedorCorreo;
import fes.proyecto.tickets.ptickets.core.services.correo.CorreoPendienteEvent;
import fes.proyecto.tickets.ptickets.core.services.correo.ProveedorCorreo;
import fes.proyecto.tickets.ptickets.core.services.correo.SmtpProveedorCorreo;

/** Selección del proveedor con MAIL_PROVEEDOR y envío por la API de Brevo con el cliente HTTP simulado. */
class ProveedorCorreoTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(CorreoConfig.class)
            .withBean(JavaMailSender.class, JavaMailSenderImpl::new);

    // ---------- Selección según MAIL_PROVEEDOR ----------

    @Test
    void sinVariable_UsaSmtp() {
        contexto.run(ctx -> assertThat(ctx.getBean(ProveedorCorreo.class)).isInstanceOf(SmtpProveedorCorreo.class));
    }

    @Test
    void mailProveedorSmtp_UsaSmtp() {
        contexto.withPropertyValues("app.mail.proveedor=smtp")
                .run(ctx -> assertThat(ctx.getBean(ProveedorCorreo.class)).isInstanceOf(SmtpProveedorCorreo.class));
    }

    @Test
    void mailProveedorBrevo_UsaBrevo() {
        contexto.withPropertyValues("app.mail.proveedor= Brevo ", "app.mail.brevo.api-key=clave-de-prueba")
                .run(ctx -> assertThat(ctx.getBean(ProveedorCorreo.class)).isInstanceOf(BrevoProveedorCorreo.class));
    }

    @Test
    void mailProveedorDesconocido_NoArrancaYExplicaElError() {
        contexto.withPropertyValues("app.mail.proveedor=sendgrid")
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .rootCause()
                        .hasMessageContaining("MAIL_PROVEEDOR inválido: 'sendgrid'"));
    }

    // ---------- Brevo con el cliente HTTP simulado ----------

    @Test
    void brevo_EnviaPostConApiKeyYCuerpoJson() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo(BrevoProveedorCorreo.URL_API))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "clave-de-prueba"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"sender": {"email": "soporte@aragon.unam.mx", "name": "Mesa de Ayuda"},
                         "to": [{"email": "cliente@aragon.unam.mx"}],
                         "subject": "Asunto de prueba",
                         "htmlContent": "<p>Hola</p>",
                         "textContent": "Hola"}
                        """))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON).body("{\"messageId\":\"<abc@brevo>\"}"));

        BrevoProveedorCorreo brevo = new BrevoProveedorCorreo(builder, BrevoProveedorCorreo.URL_API,
                "clave-de-prueba", "soporte@aragon.unam.mx", "Mesa de Ayuda");
        brevo.enviar("cliente@aragon.unam.mx", "Asunto de prueba", "<p>Hola</p>", "Hola");

        servidor.verify();
    }

    @Test
    void brevo_ErrorDelServidor_LanzaExcepcionYEmailServiceLaAbsorbe() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo(BrevoProveedorCorreo.URL_API)).andRespond(withServerError());
        servidor.expect(requestTo(BrevoProveedorCorreo.URL_API)).andRespond(withServerError());

        BrevoProveedorCorreo brevo = new BrevoProveedorCorreo(builder, BrevoProveedorCorreo.URL_API,
                "clave-de-prueba", "soporte@aragon.unam.mx", "Mesa de Ayuda");
        assertThrows(RestClientException.class,
                () -> brevo.enviar("cliente@aragon.unam.mx", "Asunto", "<p>x</p>", "x"));

        EmailService emailService = new EmailService(mock(ApplicationEventPublisher.class), brevo, true);
        assertDoesNotThrow(() -> emailService.entregar(
                new CorreoPendienteEvent("cliente@aragon.unam.mx", "Asunto", "<p>x</p>", "x")));
        servidor.verify();
    }

    @Test
    void brevo_SinApiKey_FallaSinLlamarALaApi() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        BrevoProveedorCorreo brevo = new BrevoProveedorCorreo(builder, BrevoProveedorCorreo.URL_API,
                "", "soporte@aragon.unam.mx", "Mesa de Ayuda");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> brevo.enviar("cliente@aragon.unam.mx", "Asunto", "<p>x</p>", "x"));
        assertThat(ex.getMessage()).contains("BREVO_API_KEY");
        servidor.verify();
    }

    @Test
    void correoDeshabilitado_SoloRegistraEnElLog() {
        ProveedorCorreo proveedor = mock(ProveedorCorreo.class);
        EmailService emailService = new EmailService(mock(ApplicationEventPublisher.class), proveedor, false);

        emailService.entregar(new CorreoPendienteEvent("cliente@aragon.unam.mx", "Asunto", "<p>x</p>", "x"));

        verify(proveedor, never()).enviar(anyString(), anyString(), anyString(), anyString());
    }
}
