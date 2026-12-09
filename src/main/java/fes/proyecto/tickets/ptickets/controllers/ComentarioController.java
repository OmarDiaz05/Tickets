package fes.proyecto.tickets.ptickets.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.businessLayer.ComentarioBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.ComentarioTicketDto;
import fes.proyecto.tickets.ptickets.dtos.ComentarioTicketDtoIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Comentarios", description = "Hilo de comentarios y evidencias adjuntas en tiempo real (Puntos 6.9 y 6.10)")
public class ComentarioController {

    private final ComentarioBusinessLayer comentarioBusinessLayer;

    public ComentarioController(ComentarioBusinessLayer comentarioBusinessLayer) {
        this.comentarioBusinessLayer = comentarioBusinessLayer;
    }

    @Operation(summary = "Listar hilo de comentarios del ticket (Punto 6.9)",
            description = "Devuelve los comentarios ordenados cronológicamente junto con su archivo adjunto si existe.")
    @GetMapping("/tickets/{ticketId}/comentarios")
    public ResponseEntity<List<ComentarioTicketDto>> listarComentarios(@PathVariable("ticketId") int ticketId) {
        return ResponseEntity.ok(comentarioBusinessLayer.listarPorTicket(ticketId));
    }

    @Operation(summary = "Publicar comentario con archivo adjunto opcional (Puntos 6.9 y 6.10)",
            description = "Permite enviar un comentario y opcionalmente adjuntar una captura (ping, ipconfig) o PDF.")
    @PostMapping(value = "/tickets/{ticketId}/comentarios", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ComentarioTicketDto> crearComentarioConAdjunto(
            @PathVariable("ticketId") int ticketId,
            @RequestParam("texto") String texto,
            @RequestParam(value = "archivo", required = false) MultipartFile archivo) {
        ComentarioTicketDto creado = comentarioBusinessLayer.agregarComentario(ticketId, texto, archivo);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @Operation(summary = "Publicar comentario de texto (JSON)",
            description = "Alternativa JSON para publicar un comentario sin archivo adjunto.")
    @PostMapping(value = "/tickets/{ticketId}/comentarios", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ComentarioTicketDto> crearComentarioJson(
            @PathVariable("ticketId") int ticketId,
            @Valid @RequestBody ComentarioTicketDtoIn dtoIn) {
        ComentarioTicketDto creado = comentarioBusinessLayer.agregarComentario(ticketId, dtoIn.getTexto(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }
}