package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.dominio.AreaDeTablero;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-241 · compartir comparte el armado, nunca el permiso. */
class CU241Test extends BaseDeTableros {

    private static final Set<AreaDeTablero> FINANCIERO = Set.of(AreaDeTablero.FINANCIERO);

    @Test
    @DisplayName(
            "Dado un tablero con indicadores financieros · Cuando quien lo armó lo comparte con el área financiera ·"
                    + " Entonces otra persona de esa área lo ve, no puede cambiarlo y queda en la bitácora")
    void criterio1() {
        var duena = financiera();
        var colega = financiera();
        UUID id = en(() -> cu240.crear(UUID.randomUUID(), armado("Caja", saldo), duena))
                .tablero()
                .id();
        var compartido = en(() -> cu241.compartir(id, 1, FINANCIERO, duena));

        assertThat(compartido.tablero().areas()).isEqualTo(FINANCIERO);
        var visto = en(() -> cu240.ver(id, colega));
        assertThat(visto.propio()).isFalse();
        assertThat(visto.sinPermiso()).isEmpty();
        assertThat(en(() -> cu240.listar(colega, 1, 50)).tableros())
                .extracting(v -> v.tablero().id())
                .contains(id);
        rechaza("AP-CU240-05", 403, () -> cu240.cambiar(id, 2, armado("Mío", mora), colega));
        rechaza("AP-CU240-05", 403, () -> cu241.compartir(id, 2, Set.of(), colega));
        rechaza("AP-CU240-05", 403, () -> {
            cu240.borrar(id, 2, colega);
            return null;
        });
        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, comercial()));
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT valor_nuevo -> 'areas' ->> 0 FROM comun.bitacora_evento
                         WHERE entidad = 'tablero' AND entidad_id = ? AND accion = 'CAMBIO_CONFIGURACION'
                        """,
                        id))
                .isEqualTo("FINANCIERO");
    }

    @Test
    @DisplayName("Dado un tablero con un indicador financiero · Cuando se intenta compartir con el área comercial ·"
            + " Entonces se rechaza con AP-CU241-01 y nadie más lo ve")
    void criterio2() {
        var directora = con(fixtura.usuario(), "TABLERO_FINANCIERO_VER", "TABLERO_COMERCIAL_VER");
        UUID mezcla = en(() -> cu240.crear(UUID.randomUUID(), armado("Todo", altas, saldo), directora))
                .tablero()
                .id();
        rechaza("AP-CU241-01", 422, () -> cu241.compartir(mezcla, 1, Set.of(AreaDeTablero.COMERCIAL), directora));
        rechaza("AP-CU240-01", 404, () -> cu240.ver(mezcla, comercial()));

        // Tampoco despues: a uno ya compartido no se le agrega lo que el area no ve.
        UUID ventas = en(() -> cu240.crear(UUID.randomUUID(), armado("Ventas", altas), directora))
                .tablero()
                .id();
        en(() -> cu241.compartir(ventas, 1, Set.of(AreaDeTablero.COMERCIAL), directora));
        rechaza("AP-CU241-01", 422, () -> cu240.cambiar(ventas, 2, armado("Ventas", altas, saldo), directora));
        assertThat(en(() -> cu240.ver(ventas, comercial())).tablero().armado()).isEqualTo(armado("Ventas", altas));
    }

    @Test
    @DisplayName(
            "Dado un tablero compartido cuya dueña dejó el área · Cuando la jefatura de esa área lo toma · Entonces pasa"
                    + " a ser suyo, el área lo sigue viendo y queda en la bitácora")
    void criterio4() {
        UUID persona = fixtura.usuario();
        var duena = con(persona, "TABLERO_FINANCIERO_VER");
        var jefa = financiera();
        UUID id = en(() -> cu240.crear(UUID.randomUUID(), armado("Caja", saldo), duena))
                .tablero()
                .id();
        rechaza("AP-CU240-01", 404, () -> cu241.tomar(id, 1, jefa));
        en(() -> cu241.compartir(id, 1, FINANCIERO, duena));
        rechaza("AP-CU240-01", 404, () -> cu241.tomar(id, 2, comercial()));
        rechaza("AP-CU240-03", 409, () -> cu241.tomar(id, 1, jefa));

        assertThat(en(() -> cu241.tomar(id, 2, jefa)).propio()).isTrue();
        assertThat(en(() -> cu241.tomar(id, 2, jefa)).tablero().version())
                .as("reintentarlo no cambia nada")
                .isEqualTo(3);
        assertThat(en(() -> cu240.cambiar(id, 3, armado("Caja nueva", mora), jefa))
                        .tablero()
                        .areas())
                .isEqualTo(FINANCIERO);
        rechaza("AP-CU240-05", 403, () -> cu240.cambiar(id, 4, armado("x", saldo), duena));
        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, con(persona, "TABLERO_COMERCIAL_VER")));
        assertThat(en(() -> cu240.ver(id, financiera())).propio()).isFalse();
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT count(*) FROM comun.bitacora_evento
                         WHERE entidad = 'tablero' AND entidad_id = ? AND valor_anterior ->> 'duenoId' = ?
                           AND valor_nuevo ->> 'duenoId' = ?
                        """,
                        id,
                        persona.toString(),
                        jefa.ctx().usuarioId().toString()))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName(
            "cuadre: borrar un tablero compartido deja quién fue y con qué áreas estaba; uno que nadie más veía, no")
    void borrarUnoCompartidoDejaRastro() {
        var duena = financiera();
        UUID compartido = en(() -> cu240.crear(UUID.randomUUID(), armado("Caja", saldo), duena))
                .tablero()
                .id();
        UUID suyo = en(() -> cu240.crear(UUID.randomUUID(), armado("Mío", saldo), duena))
                .tablero()
                .id();
        en(() -> cu241.compartir(compartido, 1, FINANCIERO, duena));

        rechaza("AP-CU240-03", 409, () -> borrar(compartido, 1, duena));
        assertThat(borrados(compartido, duena)).as("no se borró: no hay rastro").isZero();
        en(() -> borrar(compartido, 2, duena));
        en(() -> borrar(suyo, 1, duena));

        assertThat(borrados(compartido, duena)).isEqualTo(1L);
        assertThat(borrados(suyo, duena)).isZero();
    }

    private Object borrar(UUID id, int version, bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector quien) {
        cu240.borrar(id, version, quien);
        return null;
    }

    private static long borrados(UUID id, bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector quien) {
        return (long) dslFixtura.fetchValue(
                """
                SELECT count(*) FROM comun.bitacora_evento
                 WHERE entidad = 'tablero' AND entidad_id = ? AND actor_usuario_id = ?
                   AND valor_anterior = '{"areas":["FINANCIERO"]}'::jsonb AND valor_nuevo = '{"borrado":true}'::jsonb
                """,
                id,
                quien.ctx().usuarioId());
    }

    @Test
    @DisplayName(
            "Dada una persona que veía un tablero compartido · Cuando pierde el permiso de esa área · Entonces deja"
                    + " de verlo en el momento")
    void criterio3() {
        var duena = financiera();
        UUID persona = fixtura.usuario();
        UUID id = en(() -> cu240.crear(UUID.randomUUID(), armado("Caja", saldo), duena))
                .tablero()
                .id();
        en(() -> cu241.compartir(id, 1, FINANCIERO, duena));
        assertThat(en(() -> cu240.ver(id, con(persona, "TABLERO_FINANCIERO_VER"))))
                .isNotNull();

        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, con(persona, "TABLERO_COMERCIAL_VER")));

        en(() -> cu241.compartir(id, 2, Set.of(), duena));
        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, con(persona, "TABLERO_FINANCIERO_VER")));
    }

    @Test
    @DisplayName(
            "rechaza mostrar lo que ya no puede ver: a quien perdió un área, su propio tablero le marca la tarjeta y la"
                    + " copia la deja afuera")
    void perdioUnArea() {
        UUID persona = fixtura.usuario();
        var antes = con(persona, "TABLERO_FINANCIERO_VER", "TABLERO_COMERCIAL_VER");
        UUID id = en(() -> cu240.crear(UUID.randomUUID(), armado("Todo", altas, saldo), antes))
                .tablero()
                .id();

        var ahora = con(persona, "TABLERO_COMERCIAL_VER");
        assertThat(en(() -> cu240.ver(id, ahora)).sinPermiso()).containsExactly(saldo);
        var copia = en(() -> cu240.copiar(id, UUID.randomUUID(), ahora));
        assertThat(copia.tablero().armado()).isEqualTo(armado("Copia de Todo", altas));
        assertThat(copia.tablero().areas()).isEmpty();
        // Sin ninguno que pueda ver, no hay copia.
        rechaza("AP-CU240-02", 422, () -> cu240.copiar(id, UUID.randomUUID(), con(persona, "TABLERO_SISTEMAS_VER")));
    }
}
