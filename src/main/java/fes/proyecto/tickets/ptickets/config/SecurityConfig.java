package fes.proyecto.tickets.ptickets.config;

import java.util.function.Supplier;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.util.matcher.RequestMatcher;

import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Autenticación por sesión de servidor (cookie JSESSIONID), sin JWT.
 * Soporta tanto vistas Thymeleaf (navegador) como API REST (Postman/Swagger).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            NoAutenticadoEntryPoint noAutenticadoEntryPoint,
            AccesoDenegadoHandler accesoDenegadoHandler,
            RespuestaJson respuestaJson) throws Exception {

        RequestMatcher esPeticionHtml = request -> {
            String accept = request.getHeader("Accept");
            return accept != null && accept.contains("text/html") && !request.getRequestURI().startsWith("/api/");
        };

        http
            .authorizeHttpRequests(auth -> auth
                // Documentación interactiva de Swagger y OpenAPI
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()

                // Pantallas públicas de login, registro, verificación de correo y recursos estáticos (Puntos 4.8, 4.9 y 6.6)
                .requestMatchers("/", "/login", "/registro/**", "/verificar-correo/**", "/css/**", "/js/**", "/images/**", "/error").permitAll()
                // Recuperación de contraseña sin sesión (pantallas y API)
                .requestMatchers("/recuperar-contrasena", "/recuperar-contrasena/**").permitAll()

                // Registro público de usuarios y verificación de correo por API (Puntos 6.3 y 6.4)
                .requestMatchers(HttpMethod.POST,
                        "/api/v1/usuarios",
                        "/api/v1/usuarios/verificar-correo",
                        "/api/v1/usuarios/reenviar-codigo",
                        "/api/v1/usuarios/recuperar-contrasena",
                        "/api/v1/usuarios/restablecer-contrasena").permitAll()

                // Vistas protegidas por rol (Punto 4.10) y módulo de tickets
                .requestMatchers("/cliente/**").hasRole("CLIENTE")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/tickets/admin/**").hasRole("ADMIN")
                .requestMatchers("/tickets/crear", "/tickets/mis-tickets").hasRole("CLIENTE")
                .requestMatchers("/tickets/**").hasAnyRole("CLIENTE", "ADMIN")

                // Apartado 4.3 - Permisos por rol en API:
                .requestMatchers(HttpMethod.DELETE, "/api/v1/usuarios/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/usuarios/*/activar").hasRole("ADMIN")
                // Solo ADMIN lista usuarios; un CLIENTE solo consulta su propio id (lo valida UsuarioBusinessLayer)
                .requestMatchers(HttpMethod.GET, "/api/v1/usuarios").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/usuarios/*").hasAnyRole("ADMIN", "CLIENTE")
                .requestMatchers(HttpMethod.PUT, "/api/v1/usuarios/*").hasAnyRole("ADMIN", "CLIENTE")

                // Punto 5.2 - Solo los clientes levantan tickets
                .requestMatchers(HttpMethod.POST, "/api/v1/tickets").hasRole("CLIENTE")

                // Punto 7.2 - Métricas para gráficas del panel administrador
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets/metricas/**").hasRole("ADMIN")

                // Punto 5.3 al 5.11 - Gestión y ciclo de vida de tickets
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets", "/api/v1/tickets/*").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets/mis-tickets").hasRole("CLIENTE")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/tickets/*/estado").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets/*/historial").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets/*/reporte").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/tickets/*/aceptar-solucion").hasRole("CLIENTE")
                .requestMatchers(HttpMethod.POST, "/api/v1/tickets/*/rechazar-solucion").hasRole("CLIENTE")

                // Punto 6.8 - Adjuntos de tickets
                .requestMatchers("/api/v1/tickets/*/adjuntos/**").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/adjuntos/**").hasAnyRole("CLIENTE", "ADMIN")

                // Puntos 6.9 y 6.10 - Hilo de comentarios de tickets
                .requestMatchers("/api/v1/tickets/*/comentarios/**").hasAnyRole("CLIENTE", "ADMIN")

                // Puntos 6.13 y 6.14 - Encuesta de satisfacción y promedios de calidad
                .requestMatchers(HttpMethod.POST, "/api/v1/tickets/*/encuesta").hasRole("CLIENTE")
                .requestMatchers(HttpMethod.GET, "/api/v1/tickets/*/encuesta").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/encuestas/**").hasRole("ADMIN")

                // Campana de notificaciones: siempre sobre el usuario de la sesión
                .requestMatchers("/api/v1/notificaciones", "/api/v1/notificaciones/**").hasAnyRole("CLIENTE", "ADMIN")

                .anyRequest().authenticated())

            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(new CsrfTokenEnCookieRequestHandler()))

            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .usernameParameter("username")
                .passwordParameter("password")
                .successHandler((request, response, authentication) -> {
                    UsuarioAutenticado usuario = (UsuarioAutenticado) authentication.getPrincipal();
                    if (esPeticionHtml.matches(request)) {
                        boolean esAdmin = authentication.getAuthorities().stream()
                                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
                        response.sendRedirect(esAdmin ? "/tickets/admin" : "/tickets/mis-tickets");
                    } else {
                        respuestaJson.escribir(response, HttpStatus.OK,
                                new IdDto(usuario.getId(), "Inicio de sesión exitoso"));
                    }
                })
                .failureHandler((request, response, exception) -> {
                    if (esPeticionHtml.matches(request)) {
                        response.sendRedirect("/login?error=true");
                    } else {
                        respuestaJson.escribir(response, HttpStatus.UNAUTHORIZED,
                                new ErrorDto(HttpStatus.UNAUTHORIZED.value(), "Correo o contraseña incorrectos"));
                    }
                }))

            .logout(logout -> logout
                .logoutUrl("/logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> {
                    if (esPeticionHtml.matches(request)) {
                        response.sendRedirect("/login?logout=true");
                    } else {
                        int id = authentication != null && authentication.getPrincipal() instanceof UsuarioAutenticado u
                                ? u.getId() : 0;
                        respuestaJson.escribir(response, HttpStatus.OK, new IdDto(id, "Sesión cerrada correctamente"));
                    }
                }))

            .exceptionHandling(ex -> ex
                .defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"), esPeticionHtml)
                .defaultAuthenticationEntryPointFor(
                        noAutenticadoEntryPoint, request -> true)
                .accessDeniedHandler(accesoDenegadoHandler))

            .requestCache(cache -> cache.requestCache(new NullRequestCache()));

        return http.build();
    }

    static final class CsrfTokenEnCookieRequestHandler extends CsrfTokenRequestAttributeHandler {
        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                Supplier<CsrfToken> csrfToken) {
            super.handle(request, response, csrfToken);
            csrfToken.get();
        }
    }
}