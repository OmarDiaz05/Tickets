package fes.proyecto.tickets.ptickets.core.services.correo;

/**
 * Canal de entrega de correos. La implementación se elige con MAIL_PROVEEDOR (ver CorreoConfig):
 * "smtp" (Gmail, desarrollo local) o "brevo" (API HTTPS, despliegue sin SMTP).
 * Un fallo se informa con una excepción; EmailService la registra y continúa.
 */
public interface ProveedorCorreo {

    /** Nombre del proveedor para el log ("smtp" o "brevo"). */
    String nombre();

    void enviar(String destinatario, String asunto, String contenidoHtml, String respaldoTexto);
}
