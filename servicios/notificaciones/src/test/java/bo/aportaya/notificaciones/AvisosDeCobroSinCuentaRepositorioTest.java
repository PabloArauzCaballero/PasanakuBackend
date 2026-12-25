package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 170: a quien le toca cobrar y no tiene cuenta se le dice que falta, y deja de sonar cuando ya no es cierto. */
class AvisosDeCobroSinCuentaRepositorioTest extends BaseDeMovimientos {

    private static final String SIN_CUENTA = "entregas.cobro_sin_cuenta";
    private static final String ORDENADO = "entregas.desembolso_ordenado";
    private static final String REGISTRADA = "entregas.cuenta_destino_registrada";

    private static String cuerpo(UUID persona, String momento, String causa) {
        String desde = "EN_ESPERA".equals(causa) ? ",\"saleDesde\":\"2026-12-28T13:20:05Z\"" : "";
        return "{\"periodoId\":\"%s\",\"usuarioId\":\"%s\",\"momento\":\"%s\",\"causa\":\"%s\"%s}"
                .formatted(UUID.randomUUID(), persona, momento, causa, desde);
    }

    private Resultado avisa(UUID persona, UUID periodo, String momento, String causa) {
        return llega(SIN_CUENTA, UUID.randomUUID(), periodo, DE_NOCHE, cuerpo(persona, momento, causa));
    }

    /** Lo que todavia va a sonar por fuera de la app. */
    private int porSalir(UUID persona) {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.usuario_id = ? AND e.canal <> 'IN_APP'""",
                persona);
    }

    @ParameterizedTest
    @CsvSource({
        "ANTES,FALTA,Cargá tu cuenta de cobro,Se acerca tu turno",
        "RETENIDO,FALTA,Falta tu cuenta de cobro,todavía no tenés una lista",
        "RECORDATORIO,FALTA,Todavía falta tu cuenta de cobro,No te lo vamos a volver a recordar",
        "RETENIDO,SIN_VERIFICAR,Falta verificar tu cuenta de cobro,quede verificada",
        "RETENIDO,EN_ESPERA,Tu cuenta de cobro está en la espera de seguridad,desde el 28/12/2026 09:20. No tenés que hacer nada"
    })
    @DisplayName("cada caso dice lo suyo, una vez, sin importe; de noche queda en la app y suena a las 8:00")
    void cadaCaso(String momento, String causa, String titulo, String texto) {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID periodo = UUID.randomUUID();

        assertThat(avisa(persona, periodo, momento, causa)).isEqualTo(Resultado.AVISADO);
        avisa(persona, periodo, momento, causa); // el mismo hecho con otro evento

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith(titulo + " |")
                .contains(texto)
                .doesNotContain("BOB", "Bs");
        assertThat(porSalir(persona)).isEqualTo(1);
        assertThat(enviosPorPush(persona)).as("nada suena de noche").isZero();
    }

    @Test
    @DisplayName("si se cobra mientras el aviso estaba en cola, no suena; y si el aviso llega despues, no sale")
    void cobradoMientrasTanto() {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID periodo = UUID.randomUUID();
        UUID otroPeriodo = UUID.randomUUID();
        avisa(persona, periodo, "RETENIDO", "FALTA");
        avisa(persona, otroPeriodo, "RETENIDO", "FALTA");
        assertThat(porSalir(persona)).isEqualTo(2);

        llega(
                ORDENADO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                "{\"periodoId\":\"%s\",\"usuarioId\":\"%s\"}".formatted(periodo, persona));

        assertThat(porSalir(persona)).as("queda el del otro turno").isEqualTo(1);
        assertThat(avisa(persona, periodo, "RECORDATORIO", "FALTA")).isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(persona)).hasSize(2);
    }

    @Test
    @DisplayName("si carga la cuenta mientras estaba en cola, «te falta» no suena; el de otra persona sigue")
    void cuentaCargadaMientrasTanto() {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID otra = personaConTelefono();
        avisa(persona, UUID.randomUUID(), "ANTES", "FALTA");
        avisa(otra, UUID.randomUUID(), "ANTES", "FALTA");

        llega(
                REGISTRADA,
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                "{\"usuarioId\":\"%s\",\"numeroEnmascarado\":\"****5678\",\"entidad\":\"Banco de Prueba\"}"
                        .formatted(persona));

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE usuario_id = ? AND estado = 'CANCELADA'",
                        persona))
                .isPositive();
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE usuario_id = ? AND estado = 'CANCELADA'",
                        otra))
                .isZero();
        assertThat(porSalir(otra)).isEqualTo(1);
    }

    @Test
    @DisplayName("el ejemplo del pacto se avisa; un momento, una causa o una fecha fuera del pacto se rechazan")
    void pacto() throws Exception {
        UUID persona = fixtura.usuario();
        var ejemplo = (com.fasterxml.jackson.databind.node.ObjectNode) new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/entregas-notificaciones-cobro-sin-cuenta.json")
                        .normalize()))
                .path("ejemplo");
        ejemplo.put("usuarioId", persona.toString());
        assertThat(llega(SIN_CUENTA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, ejemplo.toString()))
                .isEqualTo(Resultado.AVISADO);
        for (var malo : List.of(
                ejemplo.deepCopy().put("momento", "OTRO"),
                ejemplo.deepCopy().put("causa", "OTRA"),
                ejemplo.deepCopy().put("saleDesde", "mañana"),
                ejemplo.deepCopy().without("saleDesde"))) {
            assertThatThrownBy(() -> llega(SIN_CUENTA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, malo.toString()))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
