package fes.proyecto.tickets.ptickets.core.services;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService.ArchivoGuardado;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.LocalArchivoStorageService;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;

/**
 * Apartado 7.5 — Pruebas de almacenamiento físico, validaciones de tipo/tamaño y recuperación de archivos adjuntos.
 */
class ArchivoStorageYAdjuntosTest {

    @TempDir
    Path tempDir;

    private ArchivoStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new LocalArchivoStorageService(tempDir.toString());
    }

    @Test
    @DisplayName("7.5 — Guarda y recupera exactamente imágenes PNG, PDF y archivos de configuración .cfg")
    void guardarYRecuperarArchivosPermitidos() throws Exception {
        byte[] contenidoPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A};
        MockMultipartFile png = new MockMultipartFile("archivo", "captura_ping.png", "image/png", contenidoPng);
        ArchivoGuardado guardadoPng = storageService.guardarArchivo(png, 42);

        assertEquals("captura_ping.png", guardadoPng.nombreOriginal());
        assertEquals("image/png", guardadoPng.mimeType());
        assertTrue(guardadoPng.rutaRelativa().startsWith("ticket-42/"));
        Resource recPng = storageService.cargarComoRecurso(guardadoPng.rutaRelativa());
        assertTrue(recPng.exists());
        try (InputStream in = recPng.getInputStream()) {
            assertArrayEquals(contenidoPng, in.readAllBytes());
        }

        byte[] contenidoPdf = "%PDF-1.4 evidencia".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile pdf = new MockMultipartFile("archivo", "reporte.pdf", "application/pdf", contenidoPdf);
        ArchivoGuardado guardadoPdf = storageService.guardarArchivo(pdf, 42);
        assertEquals("application/pdf", guardadoPdf.mimeType());
        try (InputStream in = storageService.cargarComoRecurso(guardadoPdf.rutaRelativa()).getInputStream()) {
            assertArrayEquals(contenidoPdf, in.readAllBytes());
        }

        byte[] contenidoCfg = "ip route 192.168.1.0 255.255.255.0 10.0.0.2".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile cfg = new MockMultipartFile("archivo", "router.cfg", "application/octet-stream", contenidoCfg);
        ArchivoGuardado guardadoCfg = storageService.guardarArchivo(cfg, 42);
        assertEquals("text/plain", guardadoCfg.mimeType());
        try (InputStream in = storageService.cargarComoRecurso(guardadoCfg.rutaRelativa()).getInputStream()) {
            assertArrayEquals(contenidoCfg, in.readAllBytes());
        }
    }

    @Test
    @DisplayName("7.5 — Rechaza archivo vacío, mayor a 5 MB, tipo peligroso y path traversal")
    void guardarArchivo_CasosInvalidos_LanzaSolicitudInvalida() {
        MockMultipartFile vacio = new MockMultipartFile("archivo", "vacio.txt", "text/plain", new byte[0]);
        assertThrows(SolicitudInvalidaException.class, () -> storageService.guardarArchivo(vacio, 1));

        byte[] gigante = new byte[(int) ArchivoStorageService.TAMANO_MAXIMO_BYTES + 1];
        MockMultipartFile excedido = new MockMultipartFile("archivo", "grande.png", "image/png", gigante);
        assertThrows(SolicitudInvalidaException.class, () -> storageService.guardarArchivo(excedido, 1));

        MockMultipartFile ejecutable = new MockMultipartFile("archivo", "script.exe", "application/octet-stream", "MZ".getBytes());
        assertThrows(SolicitudInvalidaException.class, () -> storageService.guardarArchivo(ejecutable, 1));

        MockMultipartFile traversal = new MockMultipartFile("archivo", "../secreto.txt", "text/plain", "hola".getBytes());
        assertThrows(SolicitudInvalidaException.class, () -> storageService.guardarArchivo(traversal, 1));

        assertThrows(SolicitudInvalidaException.class, () -> storageService.cargarComoRecurso("../../etc/passwd"));
    }

    @Test
    @DisplayName("7.5 — Consultar archivo físico inexistente lanza 404 RecursoNoEncontradoException")
    void cargarComoRecurso_Inexistente_LanzaNoEncontrado() {
        assertThrows(RecursoNoEncontradoException.class,
                () -> storageService.cargarComoRecurso("ticket-99/no-existe.png"));
    }
}
