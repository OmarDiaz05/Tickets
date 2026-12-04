package fes.proyecto.tickets.ptickets.core.services;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
/*  Clase para el manejo del almacenamiento de archivos */
@Service
public class ArchivoStorageService {

    public static final long TAMANO_MAXIMO_BYTES = 5L * 1024L * 1024L; // 5 MB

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

    private final Path directorioRaiz;

    public ArchivoStorageService(@Value("${app.storage.upload-dir:uploads}") String uploadDir) {
        this.directorioRaiz = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directorioRaiz);
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo inicializar el directorio de cargas: " + this.directorioRaiz, ex);
        }
    }

    public record ArchivoGuardado(String nombreOriginal, String rutaRelativa, String mimeType, long tamano) {
    }

    public ArchivoGuardado guardarArchivo(MultipartFile archivo, int ticketId) {
        if (archivo == null || archivo.isEmpty()) {
            throw new SolicitudInvalidaException("Debes seleccionar un archivo para subir.");
        }

        if (archivo.getSize() > TAMANO_MAXIMO_BYTES) {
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

        String mimeNormalizado = esImagen(extension)
                ? ("jpg".equals(extension) ? "image/jpeg" : "image/" + extension)
                : ("pdf".equals(extension) ? "application/pdf" : "text/plain");

        try {
            Path carpetaTicket = directorioRaiz.resolve("ticket-" + ticketId).normalize();
            Files.createDirectories(carpetaTicket);

            String nombreUnico = UUID.randomUUID() + "." + extension;
            Path destino = carpetaTicket.resolve(nombreUnico).normalize();

            if (!destino.startsWith(directorioRaiz)) {
                throw new SolicitudInvalidaException("Ruta de almacenamiento no válida.");
            }

            try (InputStream in = archivo.getInputStream()) {
                Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
            }

            String rutaRelativa = "ticket-" + ticketId + "/" + nombreUnico;
            return new ArchivoGuardado(nombreLimpio, rutaRelativa, mimeNormalizado, archivo.getSize());
        } catch (IOException ex) {
            throw new IllegalStateException("Error al guardar el archivo en el servidor: " + ex.getMessage(), ex);
        }
    }

    public Resource cargarComoRecurso(String rutaRelativa) {
        try {
            Path archivoPath = directorioRaiz.resolve(rutaRelativa).normalize();
            if (!archivoPath.startsWith(directorioRaiz)) {
                throw new SolicitudInvalidaException("Ruta de archivo inválida.");
            }
            Resource resource = new UrlResource(archivoPath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new RecursoNoEncontradoException("El archivo físico no se encuentra disponible en el servidor.");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new RecursoNoEncontradoException("No se pudo leer la ruta del archivo adjunto.");
        }
    }

    public static boolean esImagen(String extension) {
        return Set.of("jpg", "jpeg", "png", "gif", "webp").contains(extension.toLowerCase());
    }

    private String obtenerExtension(String filename) {
        int punto = filename.lastIndexOf('.');
        if (punto < 0 || punto == filename.length() - 1) {
            return "";
        }
        return filename.substring(punto + 1).toLowerCase();
    }
}