package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · ADR-059 · El orden de cobro por la calificacion, asignado al iniciar el grupo, contra PostgreSQL real con el
 * rol de produccion: el criterio (mejor primero, empate por ingreso, sin historial al final, el organizador sin
 * posicion especial), la foto inmutable y el reintento. {@code transparencia} en el nivel correcto y limite del
 * contrato; el invalido esta en {@link CU137FallosYPrivacidadTest}. Datos sinteticos.
 */
class CU137AsignarOrdenPorCalificacionTest extends BaseDeCU137 {

    @Test
    @DisplayName("Dado un grupo listo para iniciar con puntajes distintos · Cuando el organizador lo inicia · "
            + "Entonces el mejor puntaje cobra primero y cada turno queda con criterio REPUTACION")
    void mejorPuntajePrimero() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones
                .conPuntaje(u.get(0), "610.00")
                .conPuntaje(u.get(1), "720.50")
                .conPuntaje(u.get(2), "455.00")
                .conPuntaje(u.get(3), "698.25");

        iniciarConRolReal(grupo, UUID.randomUUID());

        assertThat(grupo(grupo)).containsEntry("estado", "CONFORMADO");
        assertThat(ordenDeCobro(grupo))
                .containsExactlyElementsOf(enOrden("REPUTACION", u.get(1), u.get(3), u.get(0), u.get(2)));
        // Un turno por periodo, en orden: el turno 1 cobra en el periodo 1.
        assertThat(contar(
                        """
                        SELECT count(*) FROM grupos.turno t JOIN grupos.periodo p ON p.id = t.periodo_id
                         WHERE t.grupo_id = ? AND p.numero = t.orden_asignado
                        """,
                        grupo))
                .isEqualTo(4);
        assertThat(dslFixtura
                        .fetchOne("SELECT modalidad_turnos FROM grupos.grupo WHERE id = ?", grupo)
                        .get(0, String.class))
                .isEqualTo("POR_REPUTACION");
        assertThat(calificaciones.vecesPreguntado()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado dos integrantes con el mismo puntaje · Cuando se inicia el grupo · "
            + "Entonces cobra antes quien ingreso primero al grupo")
    void empatePorFechaDeIngreso() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        ingresoDe(grupo, 1, "2026-11-01T10:00:00Z");
        ingresoDe(grupo, 2, "2026-11-03T10:00:00Z");
        ingresoDe(grupo, 3, "2026-11-02T10:00:00Z");
        ingresoDe(grupo, 4, "2026-11-04T10:00:00Z");
        calificaciones
                .conPuntaje(u.get(0), "500.00")
                .conPuntaje(u.get(1), "650.00")
                .conPuntaje(u.get(2), "650.00")
                .conPuntaje(u.get(3), "650.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        // 650 ingresado el 2, 650 el 3, 650 el 4 y al final el 500.
        assertThat(ordenDeCobro(grupo))
                .containsExactlyElementsOf(enOrden("REPUTACION", u.get(2), u.get(1), u.get(3), u.get(0)));
    }

    @Test
    @DisplayName("Dado integrantes sin historial · Cuando se inicia el grupo · "
            + "Entonces van al final, entre ellos en el orden del sorteo verificable")
    void sinHistorialAlFinal() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        ingresoDe(grupo, 1, "2026-11-05T10:00:00Z");
        ingresoDe(grupo, 2, "2026-11-01T10:00:00Z");
        ingresoDe(grupo, 3, "2026-11-03T10:00:00Z");
        ingresoDe(grupo, 4, "2026-11-02T10:00:00Z");
        // El 3 tiene el puntaje mas bajo posible y aun asi cobra antes que quienes no tienen historial.
        calificaciones.conPuntaje(u.get(2), "0.00").conPuntaje(u.get(0), "300.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        List<String> orden = ordenDeCobro(grupo);
        assertThat(orden.subList(0, 2)).containsExactlyElementsOf(enOrden("REPUTACION", u.get(0), u.get(2)));
        // P-19: entre los sin historial (cupos 2 y 4) manda la permutacion publicada, no la fecha de ingreso.
        List<String> sinHistorialEnElSorteo = dslFixtura
                .fetch(
                        """
                        SELECT p.usuario_id FROM grupos.sorteo_turnos st,
                               jsonb_array_elements_text(st.resultado) WITH ORDINALITY AS x(c, i)
                          JOIN grupos.cupo cu ON cu.id = x.c::uuid JOIN grupos.participante p ON p.id = cu.participante_id
                         WHERE st.grupo_id = ? AND cu.numero IN (2, 4) ORDER BY x.i
                        """,
                        grupo)
                .map(r -> r.get(0, UUID.class) + ":REPUTACION");
        assertThat(orden.subList(2, 4)).containsExactlyElementsOf(sinHistorialEnElSorteo);
        assertThat(contar(
                        "SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ? AND NOT tiene_historial AND puntaje IS NULL",
                        grupo))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("Dado el organizador con el peor puntaje · Cuando inicia el grupo · "
            + "Entonces cobra al final como cualquier integrante")
    void organizadorSinPosicionEspecial() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        assertThat(u.get(0)).isEqualTo(organizador);
        calificaciones
                .conPuntaje(u.get(0), "410.00")
                .conPuntaje(u.get(1), "590.00")
                .conPuntaje(u.get(2), "580.00")
                .conPuntaje(u.get(3), "570.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        assertThat(ordenDeCobro(grupo).get(3)).isEqualTo(organizador + ":REPUTACION");
    }

    @Test
    @DisplayName("Dado un grupo iniciado · Cuando se intenta modificar la foto de la calificacion · "
            + "Entonces la base lo rechaza y la foto conserva el puntaje usado")
    void fotoInmutable() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(1), "720.50");
        iniciarConRolReal(grupo, UUID.randomUUID());

        // R-GRP-21: la foto es append-only con el rol de produccion; ni UPDATE ni DELETE.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return dsl.execute(
                            "UPDATE grupos.calificacion_turno SET puntaje = 999.99 WHERE grupo_id = ?", grupo);
                }))
                .hasMessageContaining("calificacion_turno");
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return dsl.execute("DELETE FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo);
                }))
                .hasMessageContaining("calificacion_turno");
        var foto = dslFixtura.fetchOne(
                """
                SELECT ct.orden_asignado, ct.puntaje, ct.modelo_version, ct.factores::text AS factores
                  FROM grupos.calificacion_turno ct JOIN grupos.participante p ON p.id = ct.participante_id
                 WHERE ct.grupo_id = ? AND p.usuario_id = ?
                """,
                grupo,
                u.get(1));
        assertThat(foto.get("orden_asignado", Short.class)).isEqualTo((short) 1);
        assertThat(foto.get("puntaje", BigDecimal.class)).isEqualByComparingTo("720.50");
        assertThat(foto.get("modelo_version", String.class)).isEqualTo("v1");
        assertThat(foto.get("factores", String.class))
                .isEqualTo("[{\"codigo\": \"PUNTUALIDAD\", \"contribucion\": \"720.50\"}]");
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
    }

    @Test
    @DisplayName("Dado un grupo ya iniciado · Cuando se reintenta el inicio con la misma clave · "
            + "Entonces no se reordena ni se vuelve a consultar la calificacion")
    void reintentoNoReordena() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(3), "700.00").conPuntaje(u.get(2), "600.00");
        UUID clave = UUID.randomUUID();
        var primero = iniciarConRolReal(grupo, clave);
        List<String> antes = ordenDeCobro(grupo);
        // Aunque la calificacion cambie despues, el reintento devuelve lo mismo y no toca nada.
        calificaciones.conPuntaje(u.get(0), "999.00");

        var segundo = iniciarConRolReal(grupo, clave);

        assertThat(segundo).isEqualTo(primero);
        assertThat(ordenDeCobro(grupo)).isEqualTo(antes);
        assertThat(calificaciones.vecesPreguntado()).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
        assertThat(contar(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = 'grupos.turnos_asignados'",
                        grupo))
                .isEqualTo(1);
    }
}
