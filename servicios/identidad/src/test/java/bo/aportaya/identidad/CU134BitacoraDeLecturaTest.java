package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D9 (decisiones de Pablo, 2026-12-08) · la bitacora de LECTURAS de datos sensibles la escribe el SERVIDOR
 * (regla 90.2.7), separada de la de escritura, y sin el contenido leido. Contra PostgreSQL real, sobre la ficha de
 * participante de CU-134 (el camino que el backoffice usa para ver telefono y correo de una persona).
 *
 * <p>Tres propiedades, cada una con su caso correcto y su caso invalido:
 * <ul>
 *   <li>quien leyo sale de la sesion, no de lo que mande el cliente;
 *   <li>el rastro NO contiene el dato leido (ni el correo ni el telefono) y NO toca la bitacora de escritura;
 *   <li>si el rastro no se puede escribir, la lectura no ocurre.
 * </ul>
 */
class CU134BitacoraDeLecturaTest extends EscenarioDeCU134 {

    private static final String CORREO = "d9.lectura@ejemplo.bo";

    private long filas(String tabla) {
        return siembra.fetchCount(DSL.table(tabla));
    }

    @Test
    @DisplayName(
            "Dado un operador que abre la ficha de un participante · Cuando la lectura se sirve · Entonces el rastro queda a nombre del operador de la sesión · Y el rastro no contiene el correo ni el teléfono leídos")
    void rastroSinContenido() {
        UUID operador = persona();
        UUID participante = persona();
        siembra.execute("UPDATE identidad.usuario SET correo = ? WHERE id = ?", CORREO, participante);
        String telefono = telefonoDe(participante);

        var ficha = transaccion.execute(e -> consulta.ficha(
                participante, "Ticket de soporte D9 por cobro duplicado", null, "10.0.0.7", como(operador)));
        assertThat(ficha).isPresent();

        var fila = siembra.fetchOne(
                """
                SELECT row_to_json(r)::text AS j, usuario_consultor_id, tipo_dato, operacion, cantidad_registros
                  FROM comun.registro_acceso_datos r
                 WHERE usuario_afectado_id = ? AND justificacion = ?
                """,
                participante,
                "Ticket de soporte D9 por cobro duplicado");
        assertThat(fila).isNotNull();
        assertThat(fila.get("usuario_consultor_id", UUID.class)).isEqualTo(operador);
        assertThat(fila.get("operacion", String.class)).isEqualTo("LECTURA");
        String registro = fila.get("j", String.class);
        assertThat(registro).doesNotContain(CORREO).doesNotContain(telefono);
        assertThat(registro).doesNotContain(CORREO.substring(0, CORREO.indexOf('@')));
    }

    @Test
    @DisplayName(
            "Dado un operador que abre la ficha de un participante · Cuando la lectura se sirve · Entonces no se escribe nada en la bitácora de escritura")
    void separadaDeLaBitacoraDeEscritura() {
        UUID operador = persona();
        UUID participante = persona();
        long escrituraAntes = filas("comun.bitacora_evento");
        long lecturaAntes = siembra.fetchCount(
                DSL.table("comun.registro_acceso_datos"),
                DSL.field("usuario_afectado_id").eq(participante));

        transaccion.execute(e -> consulta.ficha(
                participante, "Ticket de soporte D9 separacion de bitacoras", null, "10.0.0.7", como(operador)));

        assertThat(filas("comun.bitacora_evento")).isEqualTo(escrituraAntes);
        assertThat(siembra.fetchCount(
                        DSL.table("comun.registro_acceso_datos"),
                        DSL.field("usuario_afectado_id").eq(participante)))
                .isEqualTo(lecturaAntes + 1);
    }

    @Test
    @DisplayName(
            "Dado un operador con una justificación insuficiente · Cuando abre la ficha de un participante · Entonces no se devuelve la ficha ni queda rastro")
    void sinRastroNoHayLectura() {
        UUID operador = persona();
        UUID participante = persona();
        long antes = siembra.fetchCount(
                DSL.table("comun.registro_acceso_datos"),
                DSL.field("usuario_afectado_id").eq(participante));

        assertThatThrownBy(() -> transaccion.execute(
                        e -> consulta.ficha(participante, "corta", null, "10.0.0.7", como(operador))))
                .isInstanceOf(RuntimeException.class);

        assertThat(siembra.fetchCount(
                        DSL.table("comun.registro_acceso_datos"),
                        DSL.field("usuario_afectado_id").eq(participante)))
                .isEqualTo(antes);
    }
}
