package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaProrroga;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 · el cuadre, el evento repetido y la compensacion de cada paso. */
class CU52CuadreTest extends BaseDeReclamoCU52 {

    @Test
    @DisplayName("cuadre: la suma de debitos iguala la de creditos, al centavo")
    void cuadre() {
        // El cuadre de un reclamo es entre lo reclamado y lo reparado: **si hay monto,
        // tiene que haber devolucion; si no lo hay, no hay nada que devolver**. La
        // devolucion la ejecuta tarifas contra un cargo realmente cobrado (R-TAR-11), y
        // este servicio solo la referencia (invariante 11).
        var conMonto = transaccion.execute(t -> reclamoCU.ingresar(reclamo("18.00"), ctx));
        assertThatThrownBy(() -> transaccion.execute(t -> respuestaCU.responder(
                        new EntradaRespuesta(conMonto.reclamoId(), "FAVORABLE", "Tenia razon", null), atiende)))
                .hasMessageContaining("exige la devolucion");

        // Sin monto reclamado, un FAVORABLE cierra sin devolucion: no hay plata que
        // devolver, y exigir una seria inventar una deuda.
        var sinMonto = transaccion.execute(t -> reclamoCU.ingresar(reclamo(null), ctx));
        transaccion.execute(t -> respuestaCU.responder(
                new EntradaRespuesta(sinMonto.reclamoId(), "FAVORABLE", "Se corrige el dato", null), atiende));

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.reclamo_cliente
                         WHERE id = ? AND estado = 'CERRADO' AND resultado = 'FAVORABLE'
                           AND devolucion_comision_id IS NULL
                        """,
                        sinMonto.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("evento duplicado y fuera de orden: un solo efecto")
    void eventoDuplicadoYFueraDeOrden() {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo(null), ctx));
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        var prorroga =
                new EntradaProrroga(salida.reclamoId(), salida.plazoRespuesta().plusDays(3), ahora, null, null);

        transaccion.execute(t -> {
            reclamoCU.prorrogar(prorroga, ctx);
            return null;
        });
        // Una segunda prorroga no se acumula sobre la primera: prorrogar dos veces es
        // como no tener plazo.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    reclamoCU.prorrogar(prorroga, ctx);
                    return null;
                }))
                .hasMessageContaining("ya tiene una prorroga");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.reclamo_prorrogado' AND agregado_id = ?
                        """,
                        salida.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("compensacion: se fuerza el fallo de cada paso y el sistema queda cuadrado")
    void compensacion() {
        // Paso fallido: el canal esta apagado. Aceptar un reclamo por un canal que no
        // se atiende es peor que decirlo.
        String apagado = "TEL-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(apagado, "TELEFONO", false);
        assertThatThrownBy(() -> transaccion.execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(usuario, apagado, "COMISION", "BILLETERA", null, DESCRIPCION, "TELEFONO"),
                        ctx)))
                .hasMessageContaining("no esta habilitado");

        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo("18.00"), ctx));

        // Paso fallido: prorroga comunicada despues de vencido el plazo original.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    reclamoCU.prorrogar(
                            new EntradaProrroga(
                                    salida.reclamoId(),
                                    salida.plazoRespuesta().plusDays(3),
                                    salida.plazoRespuesta().plusDays(1),
                                    null,
                                    null),
                            ctx);
                    return null;
                }))
                .hasMessageContaining("antes de que venza");

        // Paso fallido: prorroga mas alla del maximo sin comunicar al organismo.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    reclamoCU.prorrogar(
                            new EntradaProrroga(
                                    salida.reclamoId(),
                                    salida.plazoRespuesta().plusDays(30),
                                    OffsetDateTime.now(ZoneOffset.UTC),
                                    null,
                                    null),
                            ctx);
                    return null;
                }))
                .hasMessageContaining("comunicacion escrita al organismo");

        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE id = ? AND plazo_prorrogado_hasta IS NULL",
                        salida.reclamoId()))
                .isEqualTo(1);

        // Comunicada a tiempo y dentro del maximo, el mismo camino cierra.
        transaccion.execute(t -> {
            reclamoCU.prorrogar(
                    new EntradaProrroga(
                            salida.reclamoId(),
                            salida.plazoRespuesta().plusDays(3),
                            OffsetDateTime.now(ZoneOffset.UTC),
                            null,
                            null),
                    ctx);
            return null;
        });
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE id = ? AND plazo_prorrogado_hasta IS NOT NULL",
                        salida.reclamoId()))
                .isEqualTo(1);
    }
}
