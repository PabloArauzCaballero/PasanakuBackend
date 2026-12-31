package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 · la orden de cobro por QR externo de una cuota: emision, idempotencia y acreditacion por el aviso firmado. */
class CU21CuotaPorQrTest extends BaseDeCuotaPorQr {

    @Test
    @DisplayName(
            "Dado una cuota propia pendiente de Bs 100 con el cobro por QR encendido · Cuando su dueño pide el QR · Entonces recibe una orden por Bs 100 sin comisión y con vencimiento, y la cuota sigue pendiente")
    void emite() {
        Http r = pedir(UUID.randomUUID());

        exigir(r, 201);
        assertThat(r.json().path("monto").path("monto").asText()).isEqualTo("100.00");
        assertThat(r.json().path("monto").path("moneda").asText()).isEqualTo("BOB");
        assertThat(r.texto("estado")).isEqualTo("GENERADA");
        assertThat(r.texto("contenidoQr")).contains(r.texto("referencia"));
        assertThat(r.json().path("esDePrueba").asBoolean()).isTrue();
        assertThat(contar(
                        """
SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ? AND monto_exacto = 100.00 AND monto_comision = 0 AND moneda = 'BOB' AND usuario_pagador_id = ? AND expira_en - emitida_en = interval '30 minutes'""",
                        obligacion,
                        persona))
                .isEqualTo(1);
        assertThat(pagos()).isZero();
        assertThat(estadoDeLaCuota()).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "Dado una cuota con su orden vigente · Cuando se pide otra vez con la misma clave o con otra · Entonces se devuelve la misma orden con el mismo QR")
    void dosPedidosUnaOrden() {
        UUID clave = UUID.randomUUID();
        Http primera = pedir(clave);
        Http repetida = pedir(clave);
        Http otraClave = pedir(UUID.randomUUID());

        exigir(repetida, 200);
        exigir(otraClave, 200);
        assertThat(repetida.texto("ordenCobroId")).isEqualTo(primera.texto("ordenCobroId"));
        assertThat(otraClave.texto("ordenCobroId")).isEqualTo(primera.texto("ordenCobroId"));
        assertThat(otraClave.texto("contenidoQr")).isEqualTo(primera.texto("contenidoQr"));
        assertThat(ordenes()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una cuota pendiente sin orden · Cuando llegan ocho pedidos a la vez con claves distintas · Entonces queda una sola orden")
    void aLaVez() throws Exception {
        var largada = new CyclicBarrier(8);
        List<String> ids = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            List<Future<Http>> todos = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                todos.add(hilos.submit(() -> {
                    largada.await();
                    return pedir(UUID.randomUUID());
                }));
            }
            for (var f : todos) {
                Http r = f.get();
                assertThat(r.estado()).as(r.json().toString()).isIn(200, 201);
                ids.add(r.texto("ordenCobroId"));
            }
        }
        assertThat(ids.stream().distinct()).hasSize(1);
        assertThat(ordenes()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una orden que ya venció · Cuando se vuelve a pedir · Entonces la misma clave la muestra EXPIRADA sin QR y otra clave emite una nueva")
    void vencida() {
        UUID clave = UUID.randomUUID();
        Http primera = pedir(clave);
        dslFixtura.execute(
                """
UPDATE aportes.orden_cobro SET emitida_en = now() - interval '2 hours', expira_en = now() - interval '1 hour' WHERE obligacion_id = ?""",
                obligacion);

        Http misma = pedir(clave);
        exigir(misma, 200);
        assertThat(misma.texto("estado")).isEqualTo("EXPIRADA");
        assertThat(misma.json().path("contenidoQr").isNull()).isTrue();

        Http nueva = pedir(UUID.randomUUID());
        exigir(nueva, 201);
        assertThat(nueva.texto("ordenCobroId")).isNotEqualTo(primera.texto("ordenCobroId"));
        assertThat(ordenes()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado una orden de cobro emitida por la cuota · Cuando la pasarela entrega dos veces el mismo aviso firmado · Entonces la cuota se acredita una sola vez")
    void avisoUnaVez() {
        UUID clave = UUID.randomUUID();
        String referencia = pedir(clave).texto("referencia");

        Http primero = avisar(referencia, "evt-1", "100.00");
        Http segundo = avisar(referencia, "evt-1", "100.00");

        exigir(primero, 200);
        assertThat(primero.texto("estado")).isEqualTo("PROCESADO");
        assertThat(segundo.texto("estado")).isEqualTo("DUPLICADO");
        assertThat(pagos()).isEqualTo(1);
        assertThat(estadoDeLaCuota()).isEqualTo("PAGADO");
        assertThat(contar(
                        """
SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ? AND payload->>'canal' = 'QR_INTEROPERABLE' AND payload->>'moneda' = 'BOB'""",
                        obligacion))
                .isEqualTo(1);
        Http despues = pedir(clave);
        assertThat(despues.texto("estado")).isEqualTo("PAGADA");
        assertThat(despues.json().path("contenidoQr").isNull()).isTrue();
        Http otra = pedir(UUID.randomUUID());
        exigir(otra, 422);
        assertThat(otra.texto("codigo")).isEqualTo("AP-CU21-01");
    }

    @Test
    @DisplayName(
            "Dado una orden de cobro de Bs 100 · Cuando llega un aviso firmado por Bs 99,99 · Entonces no se acredita, queda sin aplicar y la orden sigue abierta")
    void importeDistinto() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");

        Http r = avisar(referencia, "evt-2", "99.99");

        assertThat(r.texto("estado")).isEqualTo("SIN_APLICAR");
        assertThat(pagos()).isZero();
        assertThat(estadoDeLaCuota()).isEqualTo("PENDIENTE");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE estado = 'GENERADA'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado quien no tiene sesión, permiso o sesión plena, o manda campos · Cuando pide el QR de una cuota · Entonces se rechaza y no se emite ninguna orden")
    void quienNoPuede() {
        exigir(llamar(ordenDe(obligacion, UUID.randomUUID())), 401);
        exigir(
                llamar(ordenDe(obligacion, UUID.randomUUID())
                        .with(bo.aportaya.plataforma.pruebas.web.Sesiones.de(
                                persona, "PARTICIPANTE", "BILLETERA_VER"))),
                403);
        exigir(
                llamar(ordenDe(obligacion, UUID.randomUUID())
                        .with(bo.aportaya.plataforma.pruebas.web.Sesiones.restringida(
                                "PARTICIPANTE", "BILLETERA_OPERAR"))),
                403);
        exigir(
                llamar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/aportes/obligaciones/{id}/orden-de-cobro", obligacion)
                        .contentType("application/json")
                        .with(dueno())),
                400);
        exigir(
                llamar(ordenDe(obligacion, UUID.randomUUID())
                        .contentType("application/json")
                        .content("{\"monto\":\"1.00\"}")
                        .with(dueno())),
                400);
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName(
            "Dado una cuota ajena, inexistente o que no se puede verificar · Cuando se pide su QR · Entonces se rechaza y no se emite ninguna orden")
    void cuotaAjena() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(false, true)));
        Http ajena = pedir(UUID.randomUUID());
        exigir(ajena, 422);
        assertThat(ajena.texto("codigo")).isEqualTo("AP-CU21-06");

        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.empty());
        assertThat(pedir(UUID.randomUUID()).texto("codigo")).isEqualTo("AP-CU21-07");

        Http inexistente = llamar(ordenDe(UUID.randomUUID(), UUID.randomUUID()).with(dueno()));
        assertThat(inexistente.texto("codigo")).isEqualTo("AP-CU21-01");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName(
            "Dado el cobro por QR encendido · Cuando la app lee la cuota · Entonces se ofrece solo con sesion plena")
    void seOfreceConSesionPlena() {
        assertThat(seOfrece(dueno())).isTrue();
        assertThat(seOfrece(bo.aportaya.plataforma.pruebas.web.Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER")))
                .isFalse();
    }

    @Test
    @DisplayName(
            "Dado un período cerrado o un pendiente que cambió · Cuando se pide el QR · Entonces se rechaza, y con una clave nueva la orden sale por lo que falta")
    void estadosDeLaCuota() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, false)));
        assertThat(pedir(UUID.randomUUID()).texto("codigo")).isEqualTo("AP-CU21-04");
        assertThat(ordenes()).isZero();

        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        UUID clave = UUID.randomUUID();
        exigir(pedir(clave), 201);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 40.00, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                obligacion);
        assertThat(pedir(clave).texto("codigo")).isEqualTo("AP-CU21-02");
        Http nueva = pedir(UUID.randomUUID());
        exigir(nueva, 201);
        assertThat(nueva.json().path("monto").path("monto").asText()).isEqualTo("60.00");
    }
}
