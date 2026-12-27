package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Resultado;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La entrega saca el pozo de la billetera del grupo. Antes solo bajaba el mayor, y un reembolso posterior se pagaba con plata
 * que ya habia salido. El productor ({@code entregas}) es un doble de contrato. Datos sinteticos.
 */
class CU24EntregaEnBilleteraTest extends BaseDeEntregas {

    @Test
    @DisplayName("rechaza: cuota, entrega y reembolso: el reembolso no se paga con la plata que ya se entrego")
    void elReembolsoNoUsaPlataEntregada() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "500.00");
        procesar(cobro);
        entregar(entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00"));

        Throwable rechazo =
                catchThrowable(() -> transaccion.execute(t -> reembolsos.procesar(reembolso(cobro, "200.00"))));

        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("500.00");
        assertThat(rechazo).isNotNull();
        assertThat(codigo(rechazo)).isEqualTo("AP-CU12-01");
    }

    @Test
    @DisplayName(
            "cuadre: billetera y mayor bajan lo mismo, enlazados; el mismo evento, u otro por la misma entrega, no repite nada")
    void unaSolaVez() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        BigDecimal mayorAntes = saldoDelMayor(MAPEO.get("POZO_GRUPO.BOB"));
        var evento = entrega(id, a.grupo(), "300.00", "0.00");

        var primera = entregar(evento);
        var segunda = entregar(evento);
        var repetido = entrega(id, a.grupo(), "300.00", "0.00");
        var otroMensaje = entregar(repetido);

        assertThat(primera.resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(segunda.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(otroMensaje.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(marcas(repetido.eventoId()))
                .as("sin marca, el control de plata sin aplicar lo contaria para siempre")
                .isEqualTo(1);
        assertThat(asientosDe(id)).isEqualTo(1);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");
        assertThat(saldoDelMayor(MAPEO.get("POZO_GRUPO.BOB")).subtract(mayorAntes))
                .isEqualByComparingTo("-300.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE id = ? AND asiento_contable_id = ? AND tipo = 'ENTREGA_DE_FONDO' AND monto_total = 300",
                        primera.transaccionId().orElseThrow(),
                        primera.asientoId().orElseThrow()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: entrega que repone el fondo: el grupo baja la bolsa entera y el fondo sube su parte")
    void conReposicionDelFondo() {
        var a = conPozo("500.00");
        entregar(entrega(UUID.randomUUID(), a.grupo(), "450.00", "50.00"));

        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        UUID fondo = new DestinoRepositorio()
                .cuentaDelFondoDelGrupoEn(dsl, a.grupo(), "BOB")
                .orElseThrow();
        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName(
            "fuera de orden: si la cuota todavia no llego, no queda ni asiento ni movimiento; al llegar, el reintento entra")
    void sinPozoTodavia() {
        var a = aporte("1000.00");
        UUID id = UUID.randomUUID();
        var evento = entrega(id, a.grupo(), "500.00", "0.00");

        Throwable rechazo = catchThrowable(() -> entregar(evento));
        assertThat(codigo(rechazo)).isEqualTo("AP-CU12-01");
        assertThat(asientosDe(id)).isZero();
        assertThat(marcas(evento.eventoId())).isZero();

        procesar(cobrado(a, "500.00"));
        assertThat(entregar(evento).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre: entrega vieja, con asiento y sin movimiento: se completa una vez, enlazada a su asiento, sin asiento nuevo")
    void completaLasViejas() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID asiento = transaccion
                .execute(t -> soloAsiento.procesar(entrega(id, a.grupo(), "500.00", "0.00")))
                .asientoId()
                .orElseThrow();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).contains(asiento);

        assertThat(conRolReal(() -> entregas.completar(HechoConBilletera.ENTREGA, asiento))
                        .resultado())
                .isEqualTo(Resultado.APLICADA);
        assertThat(conRolReal(() -> entregas.completar(HechoConBilletera.ENTREGA, asiento))
                        .resultado())
                .isEqualTo(Resultado.YA_APLICADA);

        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).doesNotContain(asiento);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: una entrega cuyo asiento apunta al movimiento, y no a la entrega, no se toma por faltante")
    void conOtroEnlace() {
        var a = conPozo("500.00");
        var hecha = entregar(entrega(UUID.randomUUID(), a.grupo(), "100.00", "0.00"));
        UUID apuntaAlMovimiento = transaccion
                .execute(t ->
                        soloAsiento.procesar(entrega(hecha.transaccionId().orElseThrow(), a.grupo(), "100.00", "0.00")))
                .asientoId()
                .orElseThrow();
        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).doesNotContain(apuntaAlMovimiento);
    }

    @Test
    @DisplayName("cuadre: evento viejo sin grupo: se asienta igual y no se adivina la billetera")
    void sinGrupo() {
        UUID id = UUID.randomUUID();
        assertThat(entregar(entrega(id, null, "10.00", "0.00")).resultado()).isEqualTo(Resultado.SIN_GRUPO);
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: entrega y reembolso a la vez por el mismo pozo; gana uno solo y nunca queda en negativo")
    void entregaYReembolsoALaVez() {
        for (int i = 0; i < 20; i++) {
            var a = aporte("1000.00");
            var cobro = cobrado(a, "500.00");
            procesar(cobro);
            var evento = entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00");

            var uno = CompletableFuture.supplyAsync(() -> catchThrowable(() -> entregar(evento)));
            var otro = CompletableFuture.supplyAsync(() ->
                    catchThrowable(() -> transaccion.execute(t -> reembolsos.procesar(reembolso(cobro, "500.00")))));

            var fallos = java.util.stream.Stream.of(uno.join(), otro.join())
                    .filter(java.util.Objects::nonNull)
                    .toList();
            assertThat(fallos).singleElement().satisfies(f -> assertThat(codigo(f))
                    .isEqualTo("AP-CU12-01"));
            assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName("rechaza: la base no admite una segunda salida por la misma entrega, aunque la clave sea otra")
    void laBaseLoSostiene() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var hecha = entregar(entrega(id, a.grupo(), "100.00", "0.00"));
        Throwable rechazo = catchThrowable(() -> dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.transaccion_billetera
                    (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
                SELECT tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, 'otra-clave-' || id, hash_registro
                  FROM nucleo_financiero.transaccion_billetera WHERE id = ?
                """,
                hecha.transaccionId().orElseThrow()));
        assertThat(rechazo).hasStackTraceContaining("R-BIL-24");
    }

    @Test
    @DisplayName(
            "cuadre: una entrega guardada con la clave vieja no sale otra vez cuando su aviso se repite con otro mensaje")
    void conLaClaveVieja() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID vieja = movidaConLaClaveVieja(
                HechoConBilletera.ENTREGA,
                entrega(id, a.grupo(), "300.00", "0.00"),
                id,
                a.billeteraDelGrupo(),
                puente,
                "300.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");

        var repetida = entregar(entrega(id, a.grupo(), "300.00", "0.00"));

        assertThat(repetida.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(repetida.transaccionId()).contains(vieja);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");
        assertThat(movimientosDe(HechoConBilletera.ENTREGA, id)).isEqualTo(1);
        assertThat(asientosDe(id)).isEqualTo(1);
    }
}
