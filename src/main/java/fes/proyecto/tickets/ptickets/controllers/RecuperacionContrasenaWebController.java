package fes.proyecto.tickets.ptickets.controllers;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import fes.proyecto.tickets.ptickets.businessLayer.RecuperacionContrasenaBusinessLayer;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;

/** Pantallas de "¿Olvidaste tu contraseña?": pedir el código y crear la nueva contraseña. */
@Controller
@RequestMapping("/recuperar-contrasena")
public class RecuperacionContrasenaWebController {

    private final RecuperacionContrasenaBusinessLayer recuperacionBusinessLayer;

    public RecuperacionContrasenaWebController(RecuperacionContrasenaBusinessLayer recuperacionBusinessLayer) {
        this.recuperacionBusinessLayer = recuperacionBusinessLayer;
    }

    @GetMapping
    public String mostrarSolicitud(
            @RequestParam(value = "email", required = false, defaultValue = "") String email,
            Model model) {
        model.addAttribute("email", email);
        return "recuperar-contrasena";
    }

    @PostMapping
    public String procesarSolicitud(@RequestParam("email") String email, Model model,
                                    RedirectAttributes redirectAttributes) {
        try {
            String mensaje = recuperacionBusinessLayer.solicitarCodigo(email).getMensaje();
            redirectAttributes.addFlashAttribute("mensajeExito", mensaje);
            return "redirect:/recuperar-contrasena/restablecer?email="
                    + URLEncoder.encode(email.trim().toLowerCase(), StandardCharsets.UTF_8);
        } catch (SolicitudInvalidaException ex) {
            model.addAttribute("email", email);
            model.addAttribute("mensajeError", ex.getMessage());
            return "recuperar-contrasena";
        }
    }

    @GetMapping("/restablecer")
    public String mostrarRestablecer(
            @RequestParam(value = "email", required = false, defaultValue = "") String email,
            Model model) {
        model.addAttribute("email", email);
        return "restablecer-contrasena";
    }

    @PostMapping("/restablecer")
    public String procesarRestablecer(
            @RequestParam("email") String email,
            @RequestParam("codigo") String codigo,
            @RequestParam("nuevaPassword") String nuevaPassword,
            @RequestParam("confirmarPassword") String confirmarPassword,
            Model model) {
        model.addAttribute("email", email);
        if (!nuevaPassword.equals(confirmarPassword)) {
            model.addAttribute("mensajeError", "Las contraseñas no coinciden.");
            return "restablecer-contrasena";
        }
        try {
            recuperacionBusinessLayer.restablecer(email, codigo, nuevaPassword);
            return "redirect:/login?restablecida";
        } catch (ReglaNegocioException | SolicitudInvalidaException ex) {
            model.addAttribute("mensajeError", ex.getMessage());
            return "restablecer-contrasena";
        }
    }
}
