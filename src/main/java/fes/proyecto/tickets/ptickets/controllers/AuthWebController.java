package fes.proyecto.tickets.ptickets.controllers;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import fes.proyecto.tickets.ptickets.businessLayer.UsuarioBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.VerificacionCorreoBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDtoIn;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import jakarta.validation.Valid;

@Controller
public class AuthWebController {

    private final UsuarioBusinessLayer usuarioBusinessLayer;
    private final VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer;

    @Autowired
    public AuthWebController(
            UsuarioBusinessLayer usuarioBusinessLayer,
            @Nullable VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer) {
        this.usuarioBusinessLayer = usuarioBusinessLayer;
        this.verificacionCorreoBusinessLayer = verificacionCorreoBusinessLayer;
    }

    // Constructor de compatibilidad para pruebas unitarias existentes
    public AuthWebController(UsuarioBusinessLayer usuarioBusinessLayer) {
        this(usuarioBusinessLayer, null);
    }

    @GetMapping("/")
    public String inicio(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UsuarioAutenticado) {
            boolean esAdmin = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            return esAdmin ? "redirect:/tickets/admin" : "redirect:/tickets/mis-tickets";
        }
        return "redirect:/login";
    }

    @GetMapping("/login")
    public String mostrarLogin(
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "logout", required = false) String logout,
            @RequestParam(value = "registrado", required = false) String registrado,
            @RequestParam(value = "restablecida", required = false) String restablecida,
            Model model) {
        if (error != null) {
            model.addAttribute("mensajeError", "Correo o contraseña incorrectos, o cuenta deshabilitada.");
        }
        if (logout != null) {
            model.addAttribute("mensajeInfo", "Has cerrado sesión correctamente.");
        }
        if (restablecida != null) {
            model.addAttribute("mensajeExito", "Tu contraseña se actualizó correctamente. Inicia sesión con la nueva contraseña.");
        }
        if ("verificado".equals(registrado)) {
            model.addAttribute("mensajeExito", "Correo verificado correctamente. Ya puedes iniciar sesión.");
        } else if (registrado != null) {
            model.addAttribute("mensajeExito", "Cuenta creada correctamente. Ya puedes iniciar sesión.");
        }
        return "login";
    }

    // Registro de Cliente (Puntos 4.4, 4.9 y 6.6)

    @GetMapping("/registro/cliente")
    public String mostrarRegistroCliente(Model model) {
        UsuarioDtoIn dto = new UsuarioDtoIn();
        dto.setRol("CLIENTE");
        dto.setGuid(UUID.randomUUID().toString());
        model.addAttribute("usuario", dto);
        return "registro-cliente";
    }

    @PostMapping("/registro/cliente")
    public String procesarRegistroCliente(
            @Valid @ModelAttribute("usuario") UsuarioDtoIn dtoIn,
            BindingResult result,
            Model model) {
        dtoIn.setRol("CLIENTE");
        if (dtoIn.getGuid() == null || dtoIn.getGuid().isBlank()) {
            dtoIn.setGuid(UUID.randomUUID().toString());
        }

        if (result.hasErrors()) {
            return "registro-cliente";
        }

        try {
            usuarioBusinessLayer.agregar(dtoIn);
            return "redirect:/verificar-correo?email=" + URLEncoder.encode(
                    dtoIn.getEmail().trim().toLowerCase(), StandardCharsets.UTF_8);
        } catch (ReglaNegocioException | SolicitudInvalidaException ex) {
            model.addAttribute("mensajeError", ex.getMessage());
            return "registro-cliente";
        }
    }

    // Verificación de correo electrónico (Apartado 6.6)

    @GetMapping("/verificar-correo")
    public String mostrarVerificarCorreo(
            @RequestParam(value = "email", required = false, defaultValue = "") String email,
            Model model) {
        model.addAttribute("email", email);
        return "verificar-correo";
    }

    @PostMapping("/verificar-correo")
    public String procesarVerificarCorreo(
            @RequestParam("email") String email,
            @RequestParam("codigo") String codigo,
            Model model) {
        if (verificacionCorreoBusinessLayer == null) {
            model.addAttribute("email", email);
            model.addAttribute("mensajeError", "El servicio de verificación de correo no está disponible.");
            return "verificar-correo";
        }
        try {
            verificacionCorreoBusinessLayer.verificarCodigo(email, codigo);
            return "redirect:/login?registrado=verificado";
        } catch (ReglaNegocioException | SolicitudInvalidaException | RecursoNoEncontradoException ex) {
            model.addAttribute("email", email);
            model.addAttribute("mensajeError", ex.getMessage());
            return "verificar-correo";
        }
    }

    @PostMapping("/verificar-correo/reenviar")
    public String procesarReenviarCodigo(@RequestParam("email") String email, Model model) {
        if (verificacionCorreoBusinessLayer == null) {
            model.addAttribute("email", email);
            model.addAttribute("mensajeError", "El servicio de verificación de correo no está disponible.");
            return "verificar-correo";
        }
        try {
            IdDto res = verificacionCorreoBusinessLayer.reenviarCodigo(email);
            model.addAttribute("email", email);
            model.addAttribute("mensajeExito", res.getMensaje());
        } catch (ReglaNegocioException | SolicitudInvalidaException | RecursoNoEncontradoException ex) {
            model.addAttribute("email", email);
            model.addAttribute("mensajeError", ex.getMessage());
        }
        return "verificar-correo";
    }

    // Registro de Administrador (Puntos 4.5 y 4.9)

    @GetMapping("/registro/admin")
    public String mostrarRegistroAdmin(Model model) {
        UsuarioDtoIn dto = new UsuarioDtoIn();
        dto.setRol("ADMIN");
        dto.setGuid(UUID.randomUUID().toString());
        model.addAttribute("usuario", dto);
        return "registro-admin";
    }

    @PostMapping("/registro/admin")
    public String procesarRegistroAdmin(
            @Valid @ModelAttribute("usuario") UsuarioDtoIn dtoIn,
            BindingResult result,
            Model model) {
        dtoIn.setRol("ADMIN");
        if (dtoIn.getGuid() == null || dtoIn.getGuid().isBlank()) {
            dtoIn.setGuid(UUID.randomUUID().toString());
        }

        if (result.hasErrors()) {
            return "registro-admin";
        }

        try {
            usuarioBusinessLayer.agregar(dtoIn);
            return "redirect:/login?registrado=admin";
        } catch (ReglaNegocioException | AccesoDenegadoException | SolicitudInvalidaException ex) {
            model.addAttribute("mensajeError", ex.getMessage());
            return "registro-admin";
        }
    }

    // Redirección hacia las vistas de tickets por rol (Punto 4.10 + Fase 5)

    @GetMapping("/cliente/tickets")
    public String vistaTicketsCliente() {
        return "redirect:/tickets/mis-tickets";
    }

    @GetMapping("/admin/panel")
    public String vistaPanelAdmin() {
        return "redirect:/tickets/admin";
    }
}