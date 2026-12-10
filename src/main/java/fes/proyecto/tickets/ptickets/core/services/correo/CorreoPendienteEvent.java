package fes.proyecto.tickets.ptickets.core.services.correo;

/**
 * Correo listo para entregarse. EmailService lo publica y lo envía después de confirmar
 * la transacción (si la transacción se revierte, el correo no sale).
 */
public record CorreoPendienteEvent(String destinatario, String asunto, String contenidoHtml, String respaldoTexto) {
}
