package fes.proyecto.tickets.ptickets.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService.ArchivoGuardado;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.R2ArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.ValidacionArchivo;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** Almacenamiento en Cloudflare R2 con el cliente S3 simulado (sin red). */
class R2ArchivoStorageServiceTest {

    private static final String BUCKET = "tickets-adjuntos";
    private static final String PATRON_CLAVE =
            "^ticket-7/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.png$";

    private S3Client s3;
    private R2ArchivoStorageService r2;

    @BeforeEach
    void setUp() {
        s3 = mock(S3Client.class);
        r2 = new R2ArchivoStorageService(s3, BUCKET);
    }

    private static MockMultipartFile png(String nombre) {
        return new MockMultipartFile("archivo", nombre, "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3});
    }

    // ---------- Subir ----------

    @Test
    void subir_EnviaElObjetoAlBucketConClaveUuidYTipo() throws Exception {
        ArchivoGuardado guardado = r2.guardarArchivo(png("captura.png"), 7);

        ArgumentCaptor<PutObjectRequest> solicitud = ArgumentCaptor.forClass(PutObjectRequest.class);
        ArgumentCaptor<RequestBody> cuerpo = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3).putObject(solicitud.capture(), cuerpo.capture());

        assertThat(solicitud.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(solicitud.getValue().key()).matches(PATRON_CLAVE).isEqualTo(guardado.rutaRelativa());
        assertThat(solicitud.getValue().contentType()).isEqualTo("image/png");
        assertThat(solicitud.getValue().contentLength()).isEqualTo(7L);
        try (InputStream in = cuerpo.getValue().contentStreamProvider().newStream()) {
            assertArrayEquals(new byte[] {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3}, in.readAllBytes());
        }
        assertThat(guardado.nombreOriginal()).isEqualTo("captura.png");
        assertThat(guardado.mimeType()).isEqualTo("image/png");
    }

    @Test
    void subir_DosVecesElMismoNombre_GeneraClavesDistintas() {
        String primera = r2.guardarArchivo(png("captura.png"), 7).rutaRelativa();
        String segunda = r2.guardarArchivo(png("captura.png"), 7).rutaRelativa();
        assertThat(primera).isNotEqualTo(segunda);
    }

    @ParameterizedTest
    @ValueSource(strings = {"../../x.png", "..\\..\\x.png", "ticket-8/../../x.png"})
    void subir_NombreConSaltoDeDirectorio_SeRechazaSinLlamarAR2(String nombre) {
        assertThrows(SolicitudInvalidaException.class, () -> r2.guardarArchivo(png(nombre), 7));
        verifyNoInteractions(s3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/etc/cron.d/x.png", "C:\\Windows\\System32\\x.png", "ticket-1/otra-carpeta/x.png"})
    void subir_NombreConRutas_NoAfectaLaClave(String nombre) {
        ArchivoGuardado guardado = r2.guardarArchivo(png(nombre), 7);

        ArgumentCaptor<PutObjectRequest> solicitud = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3).putObject(solicitud.capture(), any(RequestBody.class));
        assertThat(solicitud.getValue().key()).matches(PATRON_CLAVE);
        // El nombre original solo sirve para mostrar y descargar, ya sin carpetas
        assertThat(ValidacionArchivo.nombreParaDescarga(guardado.nombreOriginal())).isEqualTo("x.png");
    }

    @Test
    void subir_TipoNoPermitidoOExcedido_SeRechazaSinLlamarAR2() {
        MockMultipartFile exe = new MockMultipartFile("archivo", "virus.exe", "application/octet-stream", new byte[] {1});
        assertThrows(SolicitudInvalidaException.class, () -> r2.guardarArchivo(exe, 7));

        byte[] grande = new byte[(int) ArchivoStorageService.TAMANO_MAXIMO_BYTES + 1];
        MockMultipartFile excedido = new MockMultipartFile("archivo", "grande.png", "image/png", grande);
        assertThrows(SolicitudInvalidaException.class, () -> r2.guardarArchivo(excedido, 7));
        verifyNoInteractions(s3);
    }

    @Test
    void subir_ErrorDeR2_LanzaErrorSinDatosSensibles() {
        when(s3.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(S3Exception.builder().message("Access Denied").statusCode(403).build());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> r2.guardarArchivo(png("captura.png"), 7));
        assertThat(ex.getMessage()).isEqualTo("Error al guardar el archivo en el almacenamiento: S3Exception");
    }

    // ---------- Descargar ----------

    @Test
    void descargar_LeeElObjetoDelBucket() throws Exception {
        String clave = ValidacionArchivo.claveObjeto(7, "txt");
        byte[] contenido = "interface Gi0/1".getBytes(StandardCharsets.UTF_8);
        when(s3.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), contenido));

        Resource recurso = r2.cargarComoRecurso(clave);

        ArgumentCaptor<GetObjectRequest> solicitud = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3).getObjectAsBytes(solicitud.capture());
        assertThat(solicitud.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(solicitud.getValue().key()).isEqualTo(clave);
        try (InputStream in = recurso.getInputStream()) {
            assertArrayEquals(contenido, in.readAllBytes());
        }
    }

    @Test
    void descargar_ObjetoInexistente_Lanza404() {
        when(s3.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("no existe").build());

        assertThrows(RecursoNoEncontradoException.class,
                () -> r2.cargarComoRecurso(ValidacionArchivo.claveObjeto(7, "pdf")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../../etc/passwd", "ticket-7/../../secreto.png", "otra-carpeta/archivo.png", "ticket-7/captura.png"})
    void descargar_ClaveConFormatoInvalido_SeRechazaSinLlamarAR2(String clave) {
        assertThrows(SolicitudInvalidaException.class, () -> r2.cargarComoRecurso(clave));
        verifyNoInteractions(s3);
    }

    // ---------- Eliminar ----------

    @Test
    void eliminar_BorraElObjetoDelBucket() {
        String clave = ValidacionArchivo.claveObjeto(7, "png");

        r2.eliminar(clave);

        ArgumentCaptor<DeleteObjectRequest> solicitud = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(solicitud.capture());
        assertThat(solicitud.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(solicitud.getValue().key()).isEqualTo(clave);
    }

    @Test
    void eliminar_ErrorDeR2_NoPropagaLaExcepcion() {
        when(s3.deleteObject(any(DeleteObjectRequest.class)))
                .thenThrow(S3Exception.builder().message("Internal Error").statusCode(500).build());

        assertDoesNotThrow(() -> r2.eliminar(ValidacionArchivo.claveObjeto(7, "png")));
    }

    @Test
    void eliminar_ClaveInvalida_NoLlamaAR2() {
        r2.eliminar("../../etc/passwd");
        verifyNoInteractions(s3);
    }

    // ---------- Nombre de descarga ----------

    @Test
    void nombreParaDescarga_QuitaCaracteresPeligrosos() {
        assertThat(ValidacionArchivo.nombreParaDescarga("reporte \"final\";v2.pdf")).isEqualTo("reporte finalv2.pdf");
        assertThat(ValidacionArchivo.nombreParaDescarga("linea\r\nInyectada: x.txt")).isEqualTo("lineaInyectada x.txt");
        assertThat(ValidacionArchivo.nombreParaDescarga("../../.oculto.cfg")).isEqualTo("oculto.cfg");
        assertThat(ValidacionArchivo.nombreParaDescarga("Configuración del switch.log")).isEqualTo("Configuración del switch.log");
        assertThat(ValidacionArchivo.nombreParaDescarga("\"\"")).isEqualTo("archivo");
        assertThat(ValidacionArchivo.nombreParaDescarga("a".repeat(300) + ".pdf")).hasSize(150).endsWith(".pdf");
    }
}
