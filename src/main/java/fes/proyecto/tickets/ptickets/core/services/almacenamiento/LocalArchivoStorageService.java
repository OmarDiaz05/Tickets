package fes.proyecto.tickets.ptickets.core.services.almacenamiento;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;

/** Almacenamiento en disco (STORAGE_TIPO=local, valor por defecto) dentro de UPLOAD_DIR. */
public class LocalArchivoStorageService implements ArchivoStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalArchivoStorageService.class);

    private final Path directorioRaiz;

    public LocalArchivoStorageService(String uploadDir) {
        this.directorioRaiz = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directorioRaiz);
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo inicializar el directorio de cargas: " + this.directorioRaiz, ex);
        }
    }

    @Override
    public ArchivoGuardado guardarArchivo(MultipartFile archivo, int ticketId) {
        ValidacionArchivo.ArchivoValidado validado = ValidacionArchivo.validar(archivo);
        String clave = ValidacionArchivo.claveObjeto(ticketId, validado.extension());

        try {
            Path destino = resolverDentroDeRaiz(clave);
            Files.createDirectories(destino.getParent());

            try (InputStream in = archivo.getInputStream()) {
                Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
            }

            return new ArchivoGuardado(validado.nombreOriginal(), clave, validado.mimeType(), validado.tamano());
        } catch (IOException ex) {
            throw new IllegalStateException("Error al guardar el archivo en el servidor: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Resource cargarComoRecurso(String rutaRelativa) {
        try {
            Path archivoPath = resolverDentroDeRaiz(rutaRelativa);
            Resource resource = new UrlResource(archivoPath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new RecursoNoEncontradoException("El archivo físico no se encuentra disponible en el servidor.");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new RecursoNoEncontradoException("No se pudo leer la ruta del archivo adjunto.");
        }
    }

    @Override
    public void eliminar(String rutaRelativa) {
        try {
            Files.deleteIfExists(resolverDentroDeRaiz(rutaRelativa));
        } catch (IOException | RuntimeException ex) {
            log.warn("No se pudo eliminar el archivo {}: {}", rutaRelativa, ex.getMessage());
        }
    }

    /** Ruta absoluta dentro de UPLOAD_DIR; rechaza cualquier ruta que intente salir de la carpeta. */
    private Path resolverDentroDeRaiz(String rutaRelativa) {
        Path ruta = directorioRaiz.resolve(rutaRelativa).normalize();
        if (!ruta.startsWith(directorioRaiz)) {
            throw new SolicitudInvalidaException("Ruta de archivo inválida.");
        }
        return ruta;
    }
}
