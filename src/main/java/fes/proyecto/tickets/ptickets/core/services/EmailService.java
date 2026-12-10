
package fes.proyecto.tickets.ptickets.core.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
// Clase para el manejo del envío de correos electrónicos con soporte para HTML y formato bonito
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@aragon.unam.mx}")
    private String remitente;

    @Value("${app.mail.habilitado:false}")
    private boolean mailHabilitado;

    public EmailService(@Autowired(required = false) JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void enviarCorreoHtml(String destinatario, String asunto, String contenidoHtml, String respaldoTexto) {
        if (!mailHabilitado || mailSender == null) {
            log.info("[MODO LOCAL CORREO] Para: {} | Asunto: {} | Mensaje: {}", destinatario, asunto, respaldoTexto);
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(remitente);
            helper.setTo(destinatario);
            helper.setSubject(asunto);
            helper.setText(respaldoTexto, contenidoHtml);

            mailSender.send(mimeMessage);
            log.info("Correo HTML enviado correctamente a {}", destinatario);
        } catch (MessagingException | RuntimeException ex) {
            log.error("No se pudo enviar el correo a {}: {}", destinatario, ex.getMessage());
        }
    }

    public void enviarCorreo(String destinatario, String asunto, String cuerpoTexto) {
        String html = "<div style='font-family: Arial, sans-serif; color: #333; line-height: 1.5;'>"
                + "<p>" + cuerpoTexto.replace("\n", "<br>") + "</p>"
                + "</div>";
        enviarCorreoHtml(destinatario, asunto, html, cuerpoTexto);
    }

    public void enviarCodigoVerificacion(String destinatario, String nombreUsuario, String codigo) {
        String asunto = "Código de verificación: " + codigo + " - Sistema de Tickets de Redes";
        String respaldoTexto = String.format(
                "Hola %s,\n\nTu código de verificación de 6 dígitos es: %s\nEste código vence en 10 minutos.",
                nombreUsuario, codigo);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 520px; margin: 0 auto; border: 1px solid #e0e0e0; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #0d6efd; color: #ffffff; padding: 20px; text-align: center;">
                        <h2 style="margin: 0; font-size: 20px;">Sistema de Atención a Fallas de Redes</h2>
                        <p style="margin: 4px 0 0; font-size: 13px; opacity: 0.9;">FES Aragón — Soporte Técnico</p>
                    </div>
                    <div style="padding: 28px 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p>Gracias por registrarte. Usa el siguiente código de seguridad para verificar tu correo electrónico y activar la creación de tickets:</p>
                        <div style="background-color: #f8f9fa; border: 2px dashed #0d6efd; border-radius: 8px; padding: 16px; text-align: center; margin: 24px 0;">
                            <span style="font-family: monospace; font-size: 32px; font-weight: bold; letter-spacing: 8px; color: #0d6efd;">%s</span>
                        </div>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Este código es válido durante <strong>10 minutos</strong>. Si no solicitaste este registro, puedes ignorar este mensaje.
                        </p>
                    </div>
                    <div style="background-color: #f1f3f5; padding: 12px 24px; text-align: center; font-size: 12px; color: #6c757d;">
                        Notificación automática — Por favor no respondas a este correo.
                    </div>
                </div>
                """.formatted(nombreUsuario, codigo);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    }
    public void enviarNotificacionCambioEstado(
            String destinatario,
            String nombreCliente,
            String folio,
            String estadoAnterior,
            String estadoNuevo,
            String motivo) {

        String asunto = "Actualización de Ticket " + folio + ": ahora está en " + estadoNuevo;
        String detalleMotivo = (motivo != null && !motivo.isBlank()) ? motivo : "Sin observaciones adicionales.";
        String respaldoTexto = String.format(
                "Hola %s,\n\nTu ticket %s cambió de estado '%s' a '%s'.\nObservaciones: %s",
                nombreCliente, folio, estadoAnterior, estadoNuevo, detalleMotivo);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; border: 1px solid #dee2e6; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #0d6efd; color: #ffffff; padding: 18px 24px;">
                        <h3 style="margin: 0;">Actualización de Estado — %s</h3>
                    </div>
                    <div style="padding: 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p>El estado de tu reporte de falla ha sido actualizado:</p>
                        <div style="background-color: #f8f9fa; border-left: 4px solid #0d6efd; padding: 12px 16px; margin: 16px 0;">
                            <p style="margin: 0 0 6px;"><strong>Estado anterior:</strong> %s</p>
                            <p style="margin: 0 0 6px;"><strong>Nuevo estado:</strong> <span style="color: #0d6efd; font-weight: bold;">%s</span></p>
                            <p style="margin: 0;"><strong>Detalle / Motivo:</strong> %s</p>
                        </div>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Ingresa al Sistema de Tickets de Redes para dar seguimiento o revisar el historial completo.
                        </p>
                    </div>
                </div>
                """.formatted(folio, nombreCliente, estadoAnterior, estadoNuevo, detalleMotivo);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    }

    public void enviarNotificacionNuevoComentario(
            String destinatario,
            String nombreDestinatario,
            String folio,
            String autorComentario,
            String textoComentario) {

        String asunto = "Nuevo comentario en Ticket " + folio;
        String respaldoTexto = String.format(
                "Hola %s,\n\n%s agregó un comentario en el ticket %s:\n\"%s\"",
                nombreDestinatario, autorComentario, folio, textoComentario);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; border: 1px solid #dee2e6; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #198754; color: #ffffff; padding: 18px 24px;">
                        <h3 style="margin: 0;">Nuevo Mensaje en Ticket %s</h3>
                    </div>
                    <div style="padding: 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p><strong>%s</strong> escribió un nuevo comentario en el hilo de seguimiento:</p>
                        <blockquote style="background-color: #f8f9fa; border-left: 4px solid #198754; margin: 16px 0; padding: 12px 16px; color: #333;">
                            %s
                        </blockquote>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Puedes responder directamente desde el detalle del ticket en la plataforma.
                        </p>
                    </div>
                </div>
                """.formatted(folio, nombreDestinatario, autorComentario, textoComentario);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    }

    /** Aviso al administrador que recibe un ticket por asignación automática o por reasignación. */
    public void enviarNotificacionAsignacion(
            String destinatario,
            String nombreAdmin,
            String folio,
            String estadoActual,
            String motivo) {

        String asunto = "Se te asignó el Ticket " + folio;
        String respaldoTexto = String.format(
                "Hola %s,\n\nSe te asignó el ticket %s (estado actual: %s).\nMotivo: %s",
                nombreAdmin, folio, estadoActual, motivo);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; border: 1px solid #dee2e6; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #0d6efd; color: #ffffff; padding: 18px 24px;">
                        <h3 style="margin: 0;">Ticket Asignado — %s</h3>
                    </div>
                    <div style="padding: 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p>Ahora eres el administrador responsable de este ticket:</p>
                        <div style="background-color: #f8f9fa; border-left: 4px solid #0d6efd; padding: 12px 16px; margin: 16px 0;">
                            <p style="margin: 0 0 6px;"><strong>Folio:</strong> %s</p>
                            <p style="margin: 0 0 6px;"><strong>Estado actual:</strong> %s</p>
                            <p style="margin: 0;"><strong>Motivo:</strong> %s</p>
                        </div>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Ingresa al Sistema de Tickets de Redes para dar seguimiento a la falla.
                        </p>
                    </div>
                </div>
                """.formatted(folio, nombreAdmin, folio, estadoActual, motivo);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    }
}

// ============================= CODIGO ANTERIOR PARA ENVIAR CORREOS SOLO PARA PRUEBAS EN TERMINAL
/* 
package fes.proyecto.tickets.ptickets.core.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
/*  Clase para el manejo del envío de correos electrónicos 
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@aragon.unam.mx}")
    private String remitente;

    @Value("${app.mail.habilitado:false}")
    private boolean mailHabilitado;

    public EmailService(@Autowired(required = false) JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void enviarCorreo(String destinatario, String asunto, String cuerpo) {
        if (!mailHabilitado || mailSender == null) {
            log.info("[MODO LOCAL CORREO] Para: {} | Asunto: {} | Mensaje: {}", destinatario, asunto, cuerpo);
            return;
        }

        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente);
            mensaje.setTo(destinatario);
            mensaje.setSubject(asunto);
            mensaje.setText(cuerpo);
            mailSender.send(mensaje);
            log.info("Correo enviado correctamente a {}", destinatario);
        } catch (Exception ex) {
            // Riesgo controlado: un fallo SMTP nunca debe bloquear la operación principal
            log.error("No se pudo enviar el correo a {}: {}", destinatario, ex.getMessage());
        }
    }

    public void enviarCodigoVerificacion(String destinatario, String nombreUsuario, String codigo) {
        String asunto = "Código de verificación - Sistema de Tickets de Redes";
        String cuerpo = String.format(
                "Hola %s,\n\nTu código de verificación de 6 dígitos es: %s\n"
                        + "Este código vence en 10 minutos.\n\n"
                        + "Sistema de Atención a Fallas de Redes - FES Aragón.",
                nombreUsuario, codigo);
        enviarCorreo(destinatario, asunto, cuerpo);
    }
}
*/
//=======================================  METODOS PARA ENVIAR CORREOS HTML CON FORMATO BONITO
/*public void enviarNotificacionCambioEstado(
            String destinatario,
            String nombreCliente,
            String folio,
            String estadoAnterior,
            String estadoNuevo,
            String motivo) {

        String asunto = "Actualización de Ticket " + folio + ": ahora está en " + estadoNuevo;
        String detalleMotivo = (motivo != null && !motivo.isBlank()) ? motivo : "Sin observaciones adicionales.";
        String respaldoTexto = String.format(
                "Hola %s,\n\nTu ticket %s cambió de estado '%s' a '%s'.\nObservaciones: %s",
                nombreCliente, folio, estadoAnterior, estadoNuevo, detalleMotivo);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; border: 1px solid #dee2e6; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #0d6efd; color: #ffffff; padding: 18px 24px;">
                        <h3 style="margin: 0;">Actualización de Estado — %s</h3>
                    </div>
                    <div style="padding: 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p>El estado de tu reporte de falla ha sido actualizado:</p>
                        <div style="background-color: #f8f9fa; border-left: 4px solid #0d6efd; padding: 12px 16px; margin: 16px 0;">
                            <p style="margin: 0 0 6px;"><strong>Estado anterior:</strong> %s</p>
                            <p style="margin: 0 0 6px;"><strong>Nuevo estado:</strong> <span style="color: #0d6efd; font-weight: bold;">%s</span></p>
                            <p style="margin: 0;"><strong>Detalle / Motivo:</strong> %s</p>
                        </div>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Ingresa al Sistema de Tickets de Redes para dar seguimiento o revisar el historial completo.
                        </p>
                    </div>
                </div>
                """.formatted(folio, nombreCliente, estadoAnterior, estadoNuevo, detalleMotivo);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    }

    public void enviarNotificacionNuevoComentario(
            String destinatario,
            String nombreDestinatario,
            String folio,
            String autorComentario,
            String textoComentario) {

        String asunto = "Nuevo comentario en Ticket " + folio;
        String respaldoTexto = String.format(
                "Hola %s,\n\n%s agregó un comentario en el ticket %s:\n\"%s\"",
                nombreDestinatario, autorComentario, folio, textoComentario);

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; border: 1px solid #dee2e6; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #198754; color: #ffffff; padding: 18px 24px;">
                        <h3 style="margin: 0;">Nuevo Mensaje en Ticket %s</h3>
                    </div>
                    <div style="padding: 24px; background-color: #ffffff; color: #212529;">
                        <p style="margin-top: 0;">Hola <strong>%s</strong>,</p>
                        <p><strong>%s</strong> escribió un nuevo comentario en el hilo de seguimiento:</p>
                        <blockquote style="background-color: #f8f9fa; border-left: 4px solid #198754; margin: 16px 0; padding: 12px 16px; color: #333;">
                            %s
                        </blockquote>
                        <p style="font-size: 13px; color: #6c757d; margin-bottom: 0;">
                            Puedes responder directamente desde el detalle del ticket en la plataforma.
                        </p>
                    </div>
                </div>
                """.formatted(folio, nombreDestinatario, autorComentario, textoComentario);

        enviarCorreoHtml(destinatario, asunto, html, respaldoTexto);
    } */


