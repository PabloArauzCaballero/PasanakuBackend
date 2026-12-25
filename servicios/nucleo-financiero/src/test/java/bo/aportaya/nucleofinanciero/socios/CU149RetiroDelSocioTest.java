package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.infraestructura.DesembolsosProveedorLocal;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S6.M3 y M5 (CU-149) contra PostgreSQL real: el ADMIN retira el saldo liberado del socio a la cuenta verificada del
 * negocio, sin comision, reusando SolicitudDeRetiro de CU-11. publicidad (representacion y razon social) y el segundo
 * factor son DOBLES (regla 65); el proveedor es {@code ProveedorDeRetiroLocal}, el doble que ya usa CU-11 (rechaza
 * 666.66). Las salidas «ASIENTO», «IDEMPOTENCIA», «CONCURRENCIA», «REVERSA» y «CUADRE» son evidencia de la regla 91.6.
 */
class CU149RetiroDelSocioTest extends BaseDeRetiroDeSocio {

    @Test
    @DisplayName("cuadre: retiro sin comision → AUTORIZADA; instruido y confirmado → PAGADA con asiento cuadrado")
    void retiroPagado() {
        UUID destino = cuentaLista();
        var r = retirar("300.00", UUID.randomUUID().toString());

        assertThat(r.salida().estado()).isEqualTo("AUTORIZADA");
        assertThat(r.salida().costoRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(r.salida().montoNeto().monto()).isEqualByComparingTo("300.00");
        assertThat(r.destinoEnmascarado()).startsWith("****");
        var enCurso = billetera();
        assertThat(enCurso.saldo().disponible().monto()).isEqualByComparingTo("700.00");
        assertThat(enCurso.saldo().enRetiro().monto()).isEqualByComparingTo("300.00");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT instrumento_destino_id FROM nucleo_financiero.orden_retiro WHERE id = ?",
                                r.salida().ordenRetiroId())
                        .get(0, UUID.class))
                .isEqualTo(destino);

        UUID orden = r.salida().ordenRetiroId();
        transaccion.execute(t -> EnCaminoAlBanco.dejar(dsl, orden));
        var pago = transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema));

        assertThat(estadoDe(orden)).isEqualTo("PAGADA");
        assertThat(titularEnElEvento("retiro_solicitado", orden)).isEqualTo("NEGOCIO");
        assertThat(titularEnElEvento("retiro_pagado", orden)).isEqualTo("NEGOCIO");
        assertThat(estadoRetencion(r.salida().retencionId())).isEqualTo("EJECUTADA");
        var despues = billetera();
        assertThat(despues.saldo().disponible().monto()).isEqualByComparingTo("700.00");
        assertThat(despues.saldo().enRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("700.00");
        System.out.println("ASIENTO | retiro del socio PAGADO 300.00 costo 0.00"
                + AsientoDelLibro.de(dslFixtura, pago.transaccionId()));
        System.out.println("CUADRE | socio: 1000.00 vendido - 300.00 retirado = libro "
                + saldoDelLibro(cuentaDelSocio).toPlainString() + " = billetera disponible "
                + despues.saldo().disponible().monto().toPlainString());
    }

    @Test
    @DisplayName(
            "Dado un socio con 100.00 BOB disponibles y la cuenta verificada fuera del enfriamiento · Cuando el ADMIN"
                    + " retira 100.00 dos veces con la misma clave y su segundo factor · Entonces hay una sola orden con"
                    + " costo 0.00 y el disponible queda en 0.00")
    void retiraDosVecesConLaMismaClave() {
        socio = UUID.randomUUID();
        UUID persona = usuario();
        ventaLiberada(persona, billetera(persona, "500.00"), socio, "100.00");
        cuentaDelSocio = dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = ?", socio)
                .get(0, UUID.class);
        cuentaLista();
        String clave = UUID.randomUUID().toString();

        var primera = retirar("100.00", clave);
        var segunda = retirar("100.00", clave);

        assertThat(segunda.salida().ordenRetiroId()).isEqualTo(primera.salida().ordenRetiroId());
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isEqualTo(1);
        assertThat(primera.salida().costoRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve la misma orden y una sola retencion; otra suma con la clave → 422")
    void idempotente() {
        cuentaLista();
        String clave = UUID.randomUUID().toString();
        var primera = retirar("100.00", clave);
        var segunda = retirar("100.00", clave);

        assertThat(segunda.salida().ordenRetiroId()).isEqualTo(primera.salida().ordenRetiroId());
        assertThat(primera.solicitadoEn())
                .as("B4: el instante de la orden, no el de la respuesta")
                .isNotNull();
        assertThat(segunda.solicitadoEn()).isEqualTo(primera.solicitadoEn());
        int ordenes = contar(
                "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", cuentaDelSocio);
        int retenciones = contar(
                """
                SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?
                AND referencia_tipo = 'ORDEN_RETIRO'
                """,
                cuentaDelSocio);
        assertThat(ordenes).isEqualTo(1);
        assertThat(retenciones).isEqualTo(1);
        assertThatThrownBy(() -> retirar("150.00", clave))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-13"));
        System.out.println("IDEMPOTENCIA | solicitarRetiroDeSocio x2 misma clave -> orden "
                + primera.salida().ordenRetiroId() + " = " + segunda.salida().ordenRetiroId() + " | ordenes="
                + ordenes + " retenciones=" + retenciones + " | disponible="
                + billetera().saldo().disponible().monto().toPlainString());
    }

    @Test
    @DisplayName(
            "concurrencia: dos retiros simultaneos por el total → uno pasa y el otro AP-CU11-01, sin saldo negativo")
    void dosRetirosPorElTotal() throws Exception {
        cuentaLista();
        var largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        List<Future<Object>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        return retirar("1000.00", UUID.randomUUID().toString());
                    } catch (RuntimeException e) {
                        return codigo(e);
                    }
                }));
            }
            largada.countDown();
            List<Object> vistos = new ArrayList<>();
            for (var f : resultados) {
                vistos.add(f.get(60, TimeUnit.SECONDS));
            }
            long ok = vistos.stream()
                    .filter(CU149RetirarSaldoDelSocio.Solicitado.class::isInstance)
                    .count();
            assertThat(ok).isEqualTo(1);
            assertThat(vistos).anySatisfy(v -> assertThat(String.valueOf(v)).matches("AP-CU1[13]-01"));
            assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("0.00");
            System.out.println("CONCURRENCIA | dos retiros simultaneos de 1000.00 sobre 1000.00 -> aprobados=" + ok
                    + " | el otro="
                    + vistos.stream().filter(String.class::isInstance).toList()
                    + " | disponible="
                    + billetera().saldo().disponible().monto().toPlainString());
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName("compensa: el proveedor rechaza → orden RECHAZADA, retencion LIBERADA y el saldo vuelve entero")
    void proveedorRechaza() {
        cuentaLista();
        var r = retirar("666.66", UUID.randomUUID().toString());
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("333.34");

        var banco = new DesembolsosProveedorLocal();
        var despacho = DespachoDeSocios.despacho(retiroCU, banco, frenos());
        despacho.despachar(r.salida().ordenRetiroId(), sistema);
        banco.terminar(r.salida().ordenRetiroId(), false);
        despacho.resolver(r.salida().ordenRetiroId(), sistema);

        assertThat(estadoDe(r.salida().ordenRetiroId())).isEqualTo("RECHAZADA");
        assertThat(titularEnElEvento("retiro_rechazado", r.salida().ordenRetiroId()))
                .isEqualTo("NEGOCIO");
        assertThat(estadoRetencion(r.salida().retencionId())).isEqualTo("LIBERADA");
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("1000.00");
        int asientosDeRetiro = contar(
                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?",
                r.salida().ordenRetiroId());
        assertThat(asientosDeRetiro).isZero();
        System.out.println("REVERSA | proveedor rechaza 666.66 -> orden RECHAZADA, retencion LIBERADA, asientos del"
                + " retiro=" + asientosDeRetiro + " (nada que contra-asentar), disponible vuelve a "
                + billetera().saldo().disponible().monto().toPlainString());
    }

    /** Quien administra recibe el aviso, pero la plata es del negocio y el evento tiene que decirlo. */
    private static String titularEnElEvento(String tipo, UUID orden) {
        return dslFixtura
                .fetchOne(
                        "SELECT payload->>'titularTipo' FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        "nucleo_financiero." + tipo,
                        orden)
                .get(0, String.class);
    }
}
