package fes.proyecto.tickets.ptickets.core.services.almacenamiento;

import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;

/**
 * Reglas comunes a todos los almacenamientos: tipos y tamaño permitidos, clave del objeto
 * generada en el servidor y nombre de descarga saneado.
 */
public final class ValidacionArchivo {

    private static final Set<String> MIME_PERMITIDOS = Set.of(
            "image/jpeg",
            "image/png",
            "image/gif",
            "image/webp",
            "application/pdf",
            "text/plain"
    );

    private static final Set<String> EXTENSIONES_PERMITIDAS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "pdf", "txt", "cfg", "conf", "log"
    );

    /** ticket-&lt;id&gt;/&lt;UUID&gt;.&lt;extensión&gt; */
    private static final Pattern CLAVE_VALIDA = Pattern.compile(
            "^ticket-\\d+/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[a-z0-9]{1,5}$");

    private static final int LARGO_MAXIMO_NOMBRE_DESCARGA = 150;

    private ValidacionArchivo() {
    }

    public record ArchivoValidado(String nombreOriginal, String extension, String mimeType, long tamano) {
    }

    /** Valida presencia, tamaño (5 MB), nombre, extensión y tipo MIME; mismas reglas que antes. */
    public static ArchivoValidado validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new SolicitudInvalidaException("Debes seleccionar un archivo para subir.");
        }

        if (archivo.getSize() > ArchivoStorageService.TAMANO_MAXIMO_BYTES) {
            throw new SolicitudInvalidaException("El archivo excede el tamaño máximo permitido de 5 MB.");
        }

        String nombreLimpio = StringUtils.cleanPath(
                archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "archivo");
        if (nombreLimpio.contains("..")) {
            throw new SolicitudInvalidaException("Nombre de archivo inválido.");
        }

        String extension = obtenerExtension(nombreLimpio);
        String mimeType = archivo.getContentType() != null ? archivo.getContentType().toLowerCase() : "";

        boolean extensionValida = EXTENSIONES_PERMITIDAS.contains(extension);
        boolean mimeValido = MIME_PERMITIDOS.contains(mimeType)
                || ("application/octet-stream".equals(mimeType) && Set.of("cfg", "conf", "log", "txt").contains(extension));

        if (!extensionValida || !mimeValido) {
            throw new SolicitudInvalidaException(
                    "Tipo de archivo no permitido. Solo se aceptan imágenes (JPG, PNG, WEBP, GIF), PDF y archivos de configuración (.txt, .cfg, .log).");
        }

        String mimeNormalizado = ArchivoStorageService.esImagen(extension)
                ? ("jpg".equals(extension) ? "image/jpeg" : "image/" + extension)
                : ("pdf".equals(extension) ? "application/pdf" : "text/plain");

        return new ArchivoValidado(nombreLimpio, extension, mimeNormalizado, archivo.getSize());
    }

    /** Clave del objeto generada en el servidor; nunca usa el nombre original. */
    public static String claveObjeto(int ticketId, String extension) {
        return "ticket-" + ticketId + "/" + UUID.randomUUID() + "." + extension;
    }

    public static boolean esClaveValida(String clave) {
        return clave != null && CLAVE_VALIDA.matcher(clave).matches();
    }

    /**
     * Nombre para Content-Disposition: solo el último segmento, sin caracteres de control ni
     * separadores de ruta o caracteres reservados, y con un largo máximo; "archivo" si queda vacío.
     */
    public static String nombreParaDescarga(String nombre) {
        if (nombre == null) {
            return "archivo";
        }
        String base = nombre.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", "")
                .replaceAll("[\"*:<>?|;]", "")
                .trim();
        while (base.startsWith(".")) {
            base = base.substring(1);
        }
        if (base.length() > LARGO_MAXIMO_NOMBRE_DESCARGA) {
            int punto = base.lastIndexOf('.');
            String ext = punto > 0 && base.length() - punto <= 6 ? base.substring(punto) : "";
            base = base.substring(0, LARGO_MAXIMO_NOMBRE_DESCARGA - ext.length()) + ext;
        }
        return base.isBlank() ? "archivo" : base;
    }

    private static String obtenerExtension(String filename) {
        int punto = filename.lastIndexOf('.');
        if (punto < 0 || punto == filename.length() - 1) {
            return "";
        }
        return filename.substring(punto + 1).toLowerCase();
    }
}
