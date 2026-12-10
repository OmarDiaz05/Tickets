package fes.proyecto.tickets.ptickets.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.INumeroEmpleadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * DataInitializer solo carga números de empleado y usuarios fijos de prueba;
 * los catálogos los carga Flyway (V2__catalogos.sql).
 */
@ExtendWith(MockitoExtension.class)
class DataInitializerTest {
    @Mock
    private INumeroEmpleadoRepository numeroEmpleadoRepository;

    @Mock
    private IUsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private DataInitializer dataInitializer;

    @BeforeEach
    void setUp() {
        dataInitializer = new DataInitializer(
            numeroEmpleadoRepository,
            usuarioRepository,
            passwordEncoder,
            "clave-cliente-prueba",
            "clave-admin-prueba");
    }

    @Test
    void run_SinVariablesDeContrasena_NoCreaUsuariosPeroCargaNumerosEmpleado() {
        DataInitializer sinPasswords = new DataInitializer(
            numeroEmpleadoRepository,
            usuarioRepository,
            passwordEncoder,
            "",
            null);
        when(numeroEmpleadoRepository.count()).thenReturn(0L);
        when(usuarioRepository.existsByEmail(anyString())).thenReturn(false);

        sinPasswords.run();

        verify(numeroEmpleadoRepository, times(1)).saveAll(anyList());
        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void run_ConVariables_CodificaLaContrasenaDelEntorno() {
        when(numeroEmpleadoRepository.count()).thenReturn(5L);
        when(usuarioRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed_pass");

        dataInitializer.run();

        verify(passwordEncoder).encode("clave-cliente-prueba");
        verify(passwordEncoder).encode("clave-admin-prueba");
    }

    @Test
    void run_TablaVacia_CargaNumerosYUsuariosDePrueba() {
        when(numeroEmpleadoRepository.count()).thenReturn(0L);
        when(usuarioRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed_pass");

        dataInitializer.run();

        verify(numeroEmpleadoRepository, times(1)).saveAll(anyList());
        verify(usuarioRepository, times(2)).save(any(Usuario.class));
    }

    @Test
    void run_ConLasCuatroVariables_CreaCuatroUsuariosVerificados() {
        DataInitializer conCuatro = new DataInitializer(
            numeroEmpleadoRepository,
            usuarioRepository,
            passwordEncoder,
            "clave-cliente-prueba",
            "clave-admin-prueba",
            "clave-cliente2-prueba",
            "clave-admin2-prueba");
        when(numeroEmpleadoRepository.count()).thenReturn(7L);
        when(usuarioRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed_pass");

        conCuatro.run();

        org.mockito.ArgumentCaptor<Usuario> captor = org.mockito.ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository, times(4)).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getAllValues())
            .extracting(Usuario::getEmail)
            .containsExactly("cliente.fijo@aragon.unam.mx", "admin.fijo@aragon.unam.mx",
                    "cliente2.fijo@aragon.unam.mx", "admin2.fijo@aragon.unam.mx");
        org.assertj.core.api.Assertions.assertThat(captor.getAllValues()).allMatch(Usuario::isVerificado);
        verify(passwordEncoder).encode("clave-cliente2-prueba");
        verify(passwordEncoder).encode("clave-admin2-prueba");
    }

    @Test
    void run_DatosExistentes_NoDuplicaRegistros() {
        when(numeroEmpleadoRepository.count()).thenReturn(5L);
        when(usuarioRepository.existsByEmail(anyString())).thenReturn(true);

        dataInitializer.run();
        verify(numeroEmpleadoRepository, never()).saveAll(anyList());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void run_ExcepcionBaseDeDatos_NoLanzaExcepcion() {
        when(numeroEmpleadoRepository.count()).thenThrow(new RuntimeException("Error simulado de conexión a BD"));

        // No debe propagar la excepción hacia el arranque de la app
        dataInitializer.run();
        verify(numeroEmpleadoRepository, never()).saveAll(anyList());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }
}
