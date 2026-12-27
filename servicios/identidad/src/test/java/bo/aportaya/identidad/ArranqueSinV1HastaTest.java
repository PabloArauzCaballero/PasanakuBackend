package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * REV-13 B7: la fecha de corte de la evidencia step-up v1 ({@code IDENTIDAD_STEP_UP_V1_HASTA}) es obligatoria. Antes,
 * {@code application.yml} le daba un valor por omision y un entorno sin la variable arrancaba con una fecha del
 * repositorio que solo Pablo decide (P-18). Regla 90.3.4: si falta, el proceso NO levanta y dice cual.
 *
 * <p>Se levanta el contexto REAL con la misma configuracion que {@link ArranqueTest} (que prueba el arranque con la
 * variable) menos la variable. La validacion de vacia, sin zona o ilegible esta en {@code EvidenciaDeStepUpJwtTest}.
 */
class ArranqueSinV1HastaTest {

    @Test
    @DisplayName("arranque: sin IDENTIDAD_STEP_UP_V1_HASTA el contexto no levanta y nombra la variable")
    void sinLaVariableNoArranca() {
        assertThat(System.getenv("IDENTIDAD_STEP_UP_V1_HASTA"))
                .as("la prueba exige un entorno SIN la variable")
                .isNull();
        String[] argumentos = argumentosSinLaFecha();

        assertThatThrownBy(() -> {
                    try (var contexto = new SpringApplicationBuilder(Aplicacion.class).run(argumentos)) {
                        assertThat(contexto.isActive()).isFalse();
                    }
                })
                .rootCause()
                .hasMessageContaining("IDENTIDAD_STEP_UP_V1_HASTA");
    }

    @Test
    @DisplayName("control: con los MISMOS argumentos mas IDENTIDAD_STEP_UP_V1_HASTA el contexto levanta")
    void conLaVariableArranca() {
        String[] sinFecha = argumentosSinLaFecha();
        String[] argumentos = java.util.Arrays.copyOf(sinFecha, sinFecha.length + 1);
        argumentos[sinFecha.length] = "--IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z";
        try (var contexto = new SpringApplicationBuilder(Aplicacion.class).run(argumentos)) {
            assertThat(contexto.isActive()).isTrue();
        }
    }

    /**
     * La configuracion de {@link ArranqueTest} sin la fecha. Como argumentos de linea de comando y no con
     * {@code .properties()}: esas son propiedades POR OMISION y {@code application.yml} ({@code ${BD_URL}}) les gana.
     */
    private static String[] argumentosSinLaFecha() {
        var contenedor = BaseDePrueba.contenedor();
        Map<String, Object> configuracion = new HashMap<>();
        configuracion.put("server.port", "0");
        configuracion.put("spring.datasource.url", contenedor.getJdbcUrl());
        configuracion.put("spring.datasource.username", contenedor.getUsername());
        configuracion.put("spring.datasource.password", contenedor.getPassword());
        configuracion.put("spring.datasource.hikari.connection-init-sql", "SET ROLE svc_identidad");
        configuracion.put("spring.kafka.bootstrap-servers", "localhost:9092");
        configuracion.put("aportaya.jwt.jwks-uri", "http://identidad:8080/.well-known/jwks.json");
        configuracion.put("SEGURIDAD_PIMIENTA", "pimienta-de-prueba");
        configuracion.put("DOCUMENTO_HUELLA_CLAVE", "");
        configuracion.put("aportaya.entorno.descartable", "true");
        configuracion.put("INVITACIONES_CLAVE", "invitaciones-sinteticas-de-prueba-0000000000");
        configuracion.put("MFA_LLAVES", "1:llave-sintetica-de-prueba-de-32-caracteres-o-mas");
        configuracion.put("MFA_LLAVE_VIGENTE", "1");
        configuracion.put("ARCHIVOS_URL", "http://archivos-de-prueba:9000");
        configuracion.put("ARCHIVOS_USUARIO", "prueba");
        configuracion.put("ARCHIVOS_CLAVE", "prueba");

        return configuracion.entrySet().stream()
                .map(e -> "--" + e.getKey() + "=" + e.getValue())
                .toArray(String[]::new);
    }
}
