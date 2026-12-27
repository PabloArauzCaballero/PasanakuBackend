package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D9 (H7.S5.M2 fila 13) contra PostgreSQL real: leer el expediente de medida de OTRA persona deja una fila de rastro,
 * en la misma transaccion; el titular que lee lo suyo no deja rastro ajeno; sin origen no se lee. Datos SINTETICOS.
 */
class CU134LecturaDeMedidaRastroTest extends EscenarioDeCU134 {

    private static int rastro(UUID consultor, UUID afectado) {
        return siembra.fetchCount(
                DSL.table("comun.registro_acceso_datos"),
                DSL.field("usuario_consultor_id")
                        .eq(consultor)
                        .and(DSL.field("usuario_afectado_id").eq(afectado))
                        .and(DSL.field("tipo_dato").eq("FICHA_PARTICIPANTE")));
    }

    private static UUID operadorDeSoporte() {
        UUID operador = persona();
        UUID rol = fixtura.rolGlobal("GU_RASTRO_" + UUID.randomUUID().toString().substring(0, 8));
        siembra.execute(
                """
                INSERT INTO identidad.permiso (codigo, descripcion, recurso, accion, nivel_riesgo)
                VALUES ('PARTICIPANTES_LEER', 'Leer participantes (CU-134)', 'usuario', 'LEER', 'MEDIO')
                ON CONFLICT (codigo) DO NOTHING
                """);
        siembra.execute(
                """
                INSERT INTO identidad.rol_permiso (rol_id, permiso_id)
                SELECT ?, id FROM identidad.permiso WHERE codigo = 'PARTICIPANTES_LEER'
                """,
                rol);
        fixtura.asignarRol(operador, rol);
        return operador;
    }

    @Test
    @DisplayName(
            "rechaza · correcto: un operador con PARTICIPANTES_LEER que abre el expediente de otra persona deja 1 fila de rastro")
    void operadorDejaRastro() {
        UUID analista = persona();
        UUID titular = persona();
        UUID expediente = proponer(analista, titular, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        UUID lector = operadorDeSoporte();

        var vista = transaccion.execute(e -> medidas.consultar(expediente, como(lector), "10.0.0.8"));

        assertThat(vista).isPresent();
        assertThat(rastro(lector, titular)).isEqualTo(1);
        assertThat(String.valueOf(siembra.fetchValue(
                        "SELECT ip_origen::text FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        lector)))
                .startsWith("10.0.0.8");
    }

    @Test
    @DisplayName("rechaza · limite: el titular que lee SU expediente no escribe rastro de lectura ajena")
    void titularNoDejaRastro() {
        UUID analista = persona();
        UUID titular = persona();
        UUID expediente = proponer(analista, titular, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();

        transaccion.execute(e -> medidas.consultar(expediente, como(titular), "10.0.0.8"));

        assertThat(rastro(titular, titular)).isZero();
    }

    @Test
    @DisplayName("rechaza · invalido: sin origen de la peticion el operador no lee y no queda rastro a medias")
    void sinOrigenNoSeLee() {
        UUID analista = persona();
        UUID titular = persona();
        UUID expediente = proponer(analista, titular, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        UUID lector = operadorDeSoporte();

        assertThatThrownBy(() -> transaccion.execute(e -> medidas.consultar(expediente, como(lector), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(rastro(lector, titular)).isZero();
    }
}
