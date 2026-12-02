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
        var contenedor = BaseDePrueba.contenedor();
        Map<String, Object> configuracion = new HashMap<>();
        configuracion.put("server.port", "0");
        configuracion.put("spring.datasource.url", contenedor.getJdbcUrl());
        configuracion.put("spring.datasource.username", contenedor.getUsername());
        configuracion.put("spring.datasource.password", contenedor.getPassword());
        configuracion.put("spring.kafka.bootstrap-servers", "localhost:9092");
        configuracion.put("aportaya.jwt.jwks-uri", "http://identidad:8080/.well-known/jwks.json");
        configuracion.put("SEGURIDAD_PIMIENTA", "pimienta-de-prueba");
        configuracion.put("aportaya.entorno.descartable", "true");
        configuracion.put("INVITACIONES_CLAVE", "invitaciones-sinteticas-de-prueba-0000000000");
        configuracion.put("MFA_LLAVES", "1:llave-sintetica-de-prueba-de-32-caracteres-o-mas");
        configuracion.put("MFA_LLAVE_VIGENTE", "1");
        configuracion.put("ARCHIVOS_URL", "http://archivos-de-prueba:9000");
        configuracion.put("ARCHIVOS_USUARIO", "prueba");
        configuracion.put("ARCHIVOS_CLAVE", "prueba");

        assertThatThrownBy(() -> {
                    try (var contexto = new SpringApplicationBuilder(Aplicacion.class)
                            .properties(configuracion)
                            .run()) {
                        assertThat(contexto.isActive()).isFalse();
                    }
                })
                .rootCause()
                .hasMessageContaining("IDENTIDAD_STEP_UP_V1_HASTA");
    }
}
