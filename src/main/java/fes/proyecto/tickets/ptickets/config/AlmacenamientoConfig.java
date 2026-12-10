package fes.proyecto.tickets.ptickets.config;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.LocalArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.R2ArchivoStorageService;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Elige el almacenamiento de adjuntos con STORAGE_TIPO (app.storage.tipo): "local" (por defecto)
 * o "r2". Con "r2", si falta alguna variable la aplicación no arranca e indica cuáles faltan
 * (solo los nombres, nunca los valores).
 */
@Configuration
public class AlmacenamientoConfig {

    public static final String TIPO_LOCAL = "local";
    public static final String TIPO_R2 = "r2";

    private static final Logger log = LoggerFactory.getLogger(AlmacenamientoConfig.class);

    @Bean
    public ArchivoStorageService archivoStorageService(
            @Value("${app.storage.tipo:local}") String tipo,
            @Value("${app.storage.upload-dir:uploads}") String uploadDir,
            @Value("${app.storage.r2.account-id:}") String accountId,
            @Value("${app.storage.r2.access-key-id:}") String accessKeyId,
            @Value("${app.storage.r2.secret-access-key:}") String secretAccessKey,
            @Value("${app.storage.r2.bucket:}") String bucket) {

        String elegido = tipo == null || tipo.isBlank() ? TIPO_LOCAL : tipo.trim().toLowerCase(Locale.ROOT);

        switch (elegido) {
            case TIPO_LOCAL -> {
                log.info("Almacenamiento de adjuntos: disco local.");
                return new LocalArchivoStorageService(uploadDir);
            }
            case TIPO_R2 -> {
                Map<String, String> requeridas = new LinkedHashMap<>();
                requeridas.put("R2_ACCOUNT_ID", accountId);
                requeridas.put("R2_ACCESS_KEY_ID", accessKeyId);
                requeridas.put("R2_SECRET_ACCESS_KEY", secretAccessKey);
                requeridas.put("R2_BUCKET", bucket);
                List<String> faltantes = new ArrayList<>();
                requeridas.forEach((nombre, valor) -> {
                    if (valor == null || valor.isBlank()) {
                        faltantes.add(nombre);
                    }
                });
                if (!faltantes.isEmpty()) {
                    throw new IllegalStateException(
                            "STORAGE_TIPO=r2 requiere definir: " + String.join(", ", faltantes));
                }
                log.info("Almacenamiento de adjuntos: Cloudflare R2 (bucket privado).");
                return new R2ArchivoStorageService(
                        crearClienteR2(accountId.trim(), accessKeyId.trim(), secretAccessKey.trim()), bucket.trim());
            }
            default -> throw new IllegalStateException(
                    "STORAGE_TIPO inválido: '" + tipo + "'. Valores permitidos: local o r2.");
        }
    }

    /** Cliente S3 para R2: endpoint de la cuenta, región "auto" y path-style. */
    static S3Client crearClienteR2(String accountId, String accessKeyId, String secretAccessKey) {
        return S3Client.builder()
                .endpointOverride(URI.create("https://" + accountId + ".r2.cloudflarestorage.com"))
                .region(Region.of("auto"))
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                // R2 no admite todas las sumas de verificación que el SDK agrega por defecto
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
    }
}
