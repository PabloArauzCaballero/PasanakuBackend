package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.inversiones.aplicacion.CU124SolicitarRescate;
import bo.aportaya.inversiones.aplicacion.VistaOrden;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El interruptor {@code aportaya.inversiones.ordenes.habilitadas}, apagado por omision: frena SOLO las inversiones nuevas.
 * Quien ya invirtio puede seguir rescatando y una orden que ya existe sigue su curso. PostgreSQL real; libro y aliado dobles.
 */
class CU121ApagadoTest extends BaseDeRescates {

    @Test
    @DisplayName("rechaza una inversion nueva con el interruptor apagado (AP-CU121-09): ni orden ni saldo apartado")
    void noHayInversionesNuevas() {
        conSaldo("5000.00");
        var apagado = ordenarCon(false);

        assertThatThrownBy(() -> apagado.ordenar(entrada(PRODUCTO_DPF, "1000.00", UUID.randomUUID()), ctx))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU121-09"));

        assertThat(contar("select count(*)::int from inversiones.orden_inversion where usuario_id = ?", usuario))
                .isZero();
        assertThat(libro.disponible(cuenta)).isEqualByComparingTo("5000.00");
    }

    @Test
    @DisplayName(
            "Dada una inversion hecha antes de apagar · Cuando se repite el pedido o se rescata · Entonces la orden responde igual y el capital vuelve")
    void loQueYaExisteSigue() {
        conSaldo("5000.00");
        var pedido = entrada(productoFondo, "1000.00", UUID.randomUUID());
        VistaOrden hecha = cu121.ordenar(pedido, ctx);
        var apagado = ordenarCon(false);

        assertThat(apagado.ordenar(pedido, ctx).ordenId()).isEqualTo(hecha.ordenId());

        aliado.rescateFondoInmediato(true).valorCuotaAplicado("100.000000");
        UUID posicion = dslFixtura
                .fetchOne("select id from inversiones.posicion_inversion where orden_inversion_id = ?", hecha.ordenId())
                .get(0, UUID.class);
        assertThat(cu124.solicitar(pedir(posicion, null), ctx).estado()).isEqualTo("LIQUIDADO");
        assertThat(libro.total(cuenta)).isEqualByComparingTo("5000.00");
    }

    @Test
    @DisplayName(
            "rechaza un rescate nuevo con su interruptor apagado (AP-CU124-08): no queda ningun pedido, la inversion sigue igual y uno ya hecho responde")
    void noHayRescatesNuevos() {
        conSaldo("5000.00");
        aliado.rescateFondoInmediato(true).valorCuotaAplicado("100.000000");
        UUID una = posicionDe(cu121.ordenar(entrada(productoFondo, "1000.00", UUID.randomUUID()), ctx));
        UUID otra = posicionDe(cu121.ordenar(entrada(productoFondo, "1000.00", UUID.randomUUID()), ctx));
        var hecho = pedir(una, null);
        UUID rescate = cu124.solicitar(hecho, ctx).rescateId();
        var apagado = rescatarCon(false);

        assertThatThrownBy(() -> apagado.solicitar(pedir(otra, null), ctx))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU124-08"));

        assertThat(contar(
                        "select count(*)::int from inversiones.rescate_inversion where posicion_inversion_id = ?",
                        otra))
                .isZero();
        assertThat(contar(
                        "select count(*)::int from inversiones.posicion_inversion where id = ? and estado = 'ABIERTA'",
                        otra))
                .isEqualTo(1);
        assertThat(apagado.solicitar(hecho, ctx).rescateId()).isEqualTo(rescate);
    }

    /** Con el interruptor de rescates nuevos en ese estado. */
    private CU124SolicitarRescate rescatarCon(boolean habilitados) {
        return new CU124SolicitarRescate(
                datos,
                tx,
                posiciones,
                catalogo,
                rescates,
                cu125,
                aliado,
                CALENDARIO,
                new Outbox("inversiones"),
                RELOJ,
                habilitados);
    }

    private UUID posicionDe(VistaOrden orden) {
        return dslFixtura
                .fetchOne("select id from inversiones.posicion_inversion where orden_inversion_id = ?", orden.ordenId())
                .get(0, UUID.class);
    }
}
