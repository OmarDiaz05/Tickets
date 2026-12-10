package fes.proyecto.tickets.ptickets.core.services.correo;

import fes.proyecto.tickets.ptickets.config.CorreoConfig;
import java.io.UnsupportedEncodingException;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/** Envío por SMTP (Gmail con contraseña de aplicación: MAIL_USERNAME y MAIL_PASSWORD). */
public class SmtpProveedorCorreo implements ProveedorCorreo {

    private final JavaMailSender mailSender;
    private final String remitente;
    private final String nombreRemitente;

    public SmtpProveedorCorreo(JavaMailSender mailSender, String remitente, String nombreRemitente) {
        this.mailSender = mailSender;
        this.remitente = remitente;
        this.nombreRemitente = nombreRemitente;
    }

    @Override
    public String nombre() {
        return CorreoConfig.PROVEEDOR_SMTP;
    }

    @Override
    public void enviar(String destinatario, String asunto, String contenidoHtml, String respaldoTexto) {
        if (mailSender == null) {
            throw new IllegalStateException("No hay un servidor SMTP configurado (spring.mail.host).");
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            if (nombreRemitente != null && !nombreRemitente.isBlank()) {
                helper.setFrom(remitente, nombreRemitente);
            } else {
                helper.setFrom(remitente);
            }
            helper.setTo(destinatario);
            helper.setSubject(asunto);
            helper.setText(respaldoTexto, contenidoHtml);
            mailSender.send(mimeMessage);
        } catch (MessagingException | UnsupportedEncodingException ex) {
            throw new IllegalStateException("No se pudo armar el correo: " + ex.getMessage(), ex);
        }
    }
}
