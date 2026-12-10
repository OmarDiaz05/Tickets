package fes.proyecto.tickets.ptickets.controllers;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.almacenamiento.ValidacionArchivo;
import fes.proyecto.tickets.ptickets.businessLayer.AdjuntoBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.AdjuntoBusinessLayer.DescargaAdjunto;
import fes.proyecto.tickets.ptickets.dtos.AdjuntoTicketDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Adjuntos", description = "Subida, consulta y descarga de evidencias (imágenes, PDF, configuraciones)")
public class AdjuntoController {

    private final AdjuntoBusinessLayer adjuntoBusinessLayer;

    public AdjuntoController(AdjuntoBusinessLayer adjuntoBusinessLayer) {
        this.adjuntoBusinessLayer = adjuntoBusinessLayer;
    }

    @Operation(summary = "Subir archivo adjunto a un ticket",
            description = "Permite adjuntar imágenes (JPG, PNG, WEBP, GIF), PDF o archivos de configuración (.txt, .cfg, .log) de hasta 5 MB.")
    @PostMapping(value = "/tickets/{ticketId}/adjuntos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AdjuntoTicketDto> subirAdjunto(
            @PathVariable("ticketId") int ticketId,
            @RequestParam("archivo") MultipartFile archivo) {
        AdjuntoTicketDto creado = adjuntoBusinessLayer.subirAdjunto(ticketId, archivo);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @Operation(summary = "Listar adjuntos de un ticket")
    @GetMapping("/tickets/{ticketId}/adjuntos")
    public ResponseEntity<List<AdjuntoTicketDto>> listarAdjuntos(@PathVariable("ticketId") int ticketId) {
        return ResponseEntity.ok(adjuntoBusinessLayer.listarPorTicket(ticketId));
    }

    @Operation(summary = "Descargar archivo adjunto")
    @GetMapping("/adjuntos/{adjuntoId}/descargar")
    public ResponseEntity<Resource> descargarAdjunto(@PathVariable("adjuntoId") int adjuntoId) {
        return construirRespuestaArchivo(adjuntoId, true);
    }

    @Operation(summary = "Previsualizar archivo adjunto en navegador")
    @GetMapping("/adjuntos/{adjuntoId}/ver")
    public ResponseEntity<Resource> verAdjunto(@PathVariable("adjuntoId") int adjuntoId) {
        return construirRespuestaArchivo(adjuntoId, false);
    }

    private ResponseEntity<Resource> construirRespuestaArchivo(int adjuntoId, boolean forzarDescarga) {
        DescargaAdjunto descarga = adjuntoBusinessLayer.prepararDescarga(adjuntoId);
        MediaType mediaType = MediaType.parseMediaType(descarga.metadata().getTipo());

        ContentDisposition disposition = (forzarDescarga
                ? ContentDisposition.attachment()
                : ContentDisposition.inline())
                .filename(ValidacionArchivo.nombreParaDescarga(descarga.metadata().getNombre()), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(descarga.recurso());
    }
}