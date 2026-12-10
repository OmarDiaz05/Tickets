package fes.proyecto.tickets.ptickets.core.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import fes.proyecto.tickets.ptickets.config.AlmacenamientoConfig;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.LocalArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.almacenamiento.R2ArchivoStorageService;

/** Selección del almacenamiento con STORAGE_TIPO y validación de las variables de R2 al arrancar. */
class AlmacenamientoConfigTest {

    @TempDir
    Path tempDir;

    private ApplicationContextRunner contexto() {
        return new ApplicationContextRunner()
                .withUserConfiguration(AlmacenamientoConfig.class)
                .withPropertyValues("app.storage.upload-dir=" + tempDir);
    }

    @Test
    void sinVariable_UsaDiscoLocal() {
        contexto().run(ctx -> assertThat(ctx.getBean(ArchivoStorageService.class))
                .isInstanceOf(LocalArchivoStorageService.class));
    }

    @Test
    void storageTipoR2_ConTodasLasVariables_UsaR2() {
        contexto().withPropertyValues(
                        "app.storage.tipo=r2",
                        "app.storage.r2.account-id=0123456789abcdef",
                        "app.storage.r2.access-key-id=clave-acceso-prueba",
                        "app.storage.r2.secret-access-key=secreto-prueba",
                        "app.storage.r2.bucket=tickets-adjuntos")
                .run(ctx -> assertThat(ctx.getBean(ArchivoStorageService.class))
                        .isInstanceOf(R2ArchivoStorageService.class));
    }

    @Test
    void storageTipoR2_SinVariables_NoArrancaYNombraLasCuatro() {
        contexto().withPropertyValues("app.storage.tipo=r2")
                .run(ctx -> assertThat(ctx.getStartupFailure()).rootCause().hasMessage(
                        "STORAGE_TIPO=r2 requiere definir: R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET"));
    }

    @Test
    void storageTipoR2_FaltanAlgunas_NombraSoloEsasSinMostrarValores() {
        contexto().withPropertyValues(
                        "app.storage.tipo=R2",
                        "app.storage.r2.account-id=cuenta-que-no-debe-aparecer",
                        "app.storage.r2.secret-access-key=secreto-que-no-debe-aparecer",
                        "app.storage.r2.bucket=   ")
                .run(ctx -> {
                    Throwable causa = ctx.getStartupFailure();
                    assertThat(causa).rootCause()
                            .hasMessage("STORAGE_TIPO=r2 requiere definir: R2_ACCESS_KEY_ID, R2_BUCKET");
                    assertThat(causa).rootCause().message()
                            .doesNotContain("cuenta-que-no-debe-aparecer")
                            .doesNotContain("secreto-que-no-debe-aparecer");
                });
    }

    @Test
    void storageTipoDesconocido_NoArranca() {
        contexto().withPropertyValues("app.storage.tipo=s3-amazon")
                .run(ctx -> assertThat(ctx.getStartupFailure()).rootCause()
                        .hasMessageContaining("STORAGE_TIPO inválido: 's3-amazon'"));
    }
}
