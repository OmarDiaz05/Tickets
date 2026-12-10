package fes.proyecto.tickets.ptickets.core.services;

import java.util.Set;

import org.springframework.core.io.Resource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Almacenamiento de archivos adjuntos (del ticket y de los comentarios). La implementación se elige
 * con STORAGE_TIPO (ver AlmacenamientoConfig): "local" (disco, UPLOAD_DIR) o "r2" (Cloudflare R2).
 * La clave de cada archivo la arma el servidor: ticket-&lt;id&gt;/&lt;UUID&gt;.&lt;extensión&gt;; el nombre
 * original solo se guarda en la base para mostrarlo y como nombre de descarga.
 */
public interface ArchivoStorageService {

    long TAMANO_MAXIMO_BYTES = 5L * 1024L * 1024L; // 5 MB

    record ArchivoGuardado(String nombreOriginal, String rutaRelativa, String mimeType, long tamano) {
    }

    /** Valida tipo y tamaño, y guarda el archivo con una clave generada en el servidor. */
    ArchivoGuardado guardarArchivo(MultipartFile archivo, int ticketId);

    /** Contenido del archivo para descargarlo a través de la aplicación (nunca con una URL pública). */
    Resource cargarComoRecurso(String rutaRelativa);

    /** Elimina el archivo. No lanza excepciones: un fallo se registra en el log. */
    void eliminar(String rutaRelativa);

    /**
     * Si la transacción actual se revierte (por ejemplo, falla el guardado en la base después de
     * subir el archivo), elimina el archivo para no dejar basura en el almacenamiento.
     */
    default void eliminarSiSeRevierte(String rutaRelativa) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    eliminar(rutaRelativa);
                }
            }
        });
    }

    static boolean esImagen(String extension) {
        return Set.of("jpg", "jpeg", "png", "gif", "webp").contains(extension.toLowerCase());
    }
}
