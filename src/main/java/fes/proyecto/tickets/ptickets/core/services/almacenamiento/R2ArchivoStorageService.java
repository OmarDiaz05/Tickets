package fes.proyecto.tickets.ptickets.core.services.almacenamiento;

import java.io.IOException;
import java.io.InputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Almacenamiento en Cloudflare R2 (STORAGE_TIPO=r2) con el SDK de AWS S3 v2.
 * El bucket es privado: los archivos se descargan a través de la aplicación, que valida el acceso;
 * nunca se generan URLs públicas ni prefirmadas.
 */
public class R2ArchivoStorageService implements ArchivoStorageService, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(R2ArchivoStorageService.class);

    private final S3Client s3;
    private final String bucket;

    public R2ArchivoStorageService(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public ArchivoGuardado guardarArchivo(MultipartFile archivo, int ticketId) {
        ValidacionArchivo.ArchivoValidado validado = ValidacionArchivo.validar(archivo);
        String clave = ValidacionArchivo.claveObjeto(ticketId, validado.extension());

        PutObjectRequest solicitud = PutObjectRequest.builder()
                .bucket(bucket)
                .key(clave)
                .contentType(validado.mimeType())
                .contentLength(validado.tamano())
                .build();
        try (InputStream in = archivo.getInputStream()) {
            s3.putObject(solicitud, RequestBody.fromInputStream(in, validado.tamano()));
        } catch (IOException | SdkException ex) {
            throw new IllegalStateException("Error al guardar el archivo en el almacenamiento: " + ex.getClass().getSimpleName(), ex);
        }
        return new ArchivoGuardado(validado.nombreOriginal(), clave, validado.mimeType(), validado.tamano());
    }

    @Override
    public Resource cargarComoRecurso(String rutaRelativa) {
        if (!ValidacionArchivo.esClaveValida(rutaRelativa)) {
            throw new SolicitudInvalidaException("Ruta de archivo inválida.");
        }
        try {
            byte[] contenido = s3.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(rutaRelativa)
                    .build()).asByteArray();
            return new ByteArrayResource(contenido);
        } catch (NoSuchKeyException ex) {
            throw new RecursoNoEncontradoException("El archivo físico no se encuentra disponible en el servidor.");
        } catch (SdkException ex) {
            throw new IllegalStateException("Error al leer el archivo del almacenamiento: " + ex.getClass().getSimpleName(), ex);
        }
    }

    @Override
    public void eliminar(String rutaRelativa) {
        if (!ValidacionArchivo.esClaveValida(rutaRelativa)) {
            log.warn("No se eliminó el archivo: clave con formato inválido.");
            return;
        }
        try {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(rutaRelativa).build());
        } catch (SdkException ex) {
            log.warn("No se pudo eliminar el archivo {} del almacenamiento: {}", rutaRelativa, ex.getClass().getSimpleName());
        }
    }

    @Override
    public void close() {
        s3.close();
    }
}
