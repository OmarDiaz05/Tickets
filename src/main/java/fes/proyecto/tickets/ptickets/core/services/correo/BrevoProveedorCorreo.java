package fes.proyecto.tickets.ptickets.core.services.correo;

import fes.proyecto.tickets.ptickets.config.CorreoConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Envío por la API HTTPS transaccional de Brevo (POST /v3/smtp/email), para hostings que bloquean SMTP.
 * Usa BREVO_API_KEY, MAIL_REMITENTE (remitente verificado en Brevo) y MAIL_REMITENTE_NOMBRE.
 */
public class BrevoProveedorCorreo implements ProveedorCorreo {

    public static final String URL_API = "https://api.brevo.com/v3/smtp/email";

    private final RestClient restClient;
    private final String url;
    private final String apiKey;
    private final String remitente;
    private final String nombreRemitente;

    public BrevoProveedorCorreo(RestClient.Builder restClientBuilder, String url, String apiKey,
                                String remitente, String nombreRemitente) {
        this.restClient = restClientBuilder.build();
        this.url = url;
        this.apiKey = apiKey;
        this.remitente = remitente;
        this.nombreRemitente = nombreRemitente;
    }

    @Override
    public String nombre() {
        return CorreoConfig.PROVEEDOR_BREVO;
    }

    @Override
    public void enviar(String destinatario, String asunto, String contenidoHtml, String respaldoTexto) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Falta la variable BREVO_API_KEY.");
        }
        if (remitente == null || remitente.isBlank()) {
            throw new IllegalStateException("Falta la variable MAIL_REMITENTE.");
        }

        Map<String, Object> remitenteJson = new LinkedHashMap<>();
        remitenteJson.put("email", remitente);
        if (nombreRemitente != null && !nombreRemitente.isBlank()) {
            remitenteJson.put("name", nombreRemitente);
        }

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("sender", remitenteJson);
        cuerpo.put("to", List.of(Map.of("email", destinatario)));
        cuerpo.put("subject", asunto);
        cuerpo.put("htmlContent", contenidoHtml);
        cuerpo.put("textContent", respaldoTexto);

        // Una respuesta 4xx/5xx lanza RestClientResponseException; EmailService la registra
        restClient.post()
                .uri(url)
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(cuerpo)
                .retrieve()
                .toBodilessEntity();
    }
}
