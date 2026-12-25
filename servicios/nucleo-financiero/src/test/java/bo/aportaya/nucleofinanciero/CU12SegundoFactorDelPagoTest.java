package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-12 · pagar por QR pide siempre segundo factor, cobre una persona o un negocio. Por HTTP, rol real y validador real. */
class CU12SegundoFactorDelPagoTest extends BaseDeNegocioPorQr {

    private UUID quienCobra;
    private UUID suBilletera;

    @BeforeEach
    void otraPersona() {
        quienCobra = fixtura.usuario();
        suBilletera = fixtura.billetera(quienCobra, "ESTANDAR", BigDecimal.ZERO);
    }

    private String qrDe(String cobra) {
        if ("NEGOCIO".equals(cobra)) {
            return qr(null);
        }
        var r = enviar(
                quienCobra,
                "/billetera/qr",
                null,
                "{\"cuentaBilleteraId\":\"" + suBilletera + "\",\"modalidad\":\"ESTATICO\"}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    private int consumidas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?", persona);
    }

    private String ligada(UUID desde, UUID destino, String monto, UUID clave) {
        return new LigaduraDeRetiro(Proposito.PAGO_QR, desde, destino, EscenarioDeRetiro.bob(monto), clave.toString())
                .huella();
    }

    @ParameterizedTest(name = "cobra {0}")
    @ValueSource(strings = {"PERSONA", "NEGOCIO"})
    @DisplayName(
            "Dado un QR de una persona o de un negocio · Cuando quien paga lo confirma con su segundo factor · Entonces se paga una vez y la evidencia queda gastada · Y repetir la misma clave devuelve el mismo pago sin pedir otra")
    void confirmado(String cobra) {
        String contenido = qrDe(cobra);
        UUID clave = UUID.randomUUID();
        var leido = leer(contenido);
        UUID destino =
                UUID.fromString(leido.json().path("destinoDeConfirmacion").asText());
        assertThat(destino).isEqualTo(destinoDe(contenido));

        var pagado = pagarCon(
                persona,
                billetera,
                contenido,
                "30.00",
                clave,
                identidad.ligada("PAGO_QR", persona, UUID.randomUUID(), ligada(billetera, destino, "30.00", clave)));

        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(pagado.json().path("pagadoEn").asText()).isNotBlank();
        assertThat(consumidas()).isEqualTo(1);
        var avisado = dslFixtura.fetchOne(
                """
                SELECT payload->>'monto' AS monto, payload->>'moneda' AS moneda, payload->>'socioComercialId' AS negocio
                  FROM nucleo_financiero.evento_dominio
                 WHERE payload->>'transaccionId' = ? AND tipo = 'nucleo_financiero.qr_pagado'
                """,
                pagado.json().path("transaccionId").asText());
        assertThat(avisado.intoList())
                .containsExactly("30.00", "BOB", "NEGOCIO".equals(cobra) ? negocio.toString() : "");
        for (String evidencia : new String[] {null, "cualquier-cosa"}) {
            var otraVez = pagarCon(persona, billetera, contenido, "30.00", clave, evidencia);
            assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
            assertThat(otraVez.json().path("transaccionId"))
                    .isEqualTo(pagado.json().path("transaccionId"));
            assertThat(otraVez.json().path("pagadoEn")).isEqualTo(pagado.json().path("pagadoEn"));
        }
        assertThat(pagarCon(persona, billetera, contenido, "31.00", clave, null).codigo())
                .as("la clave ya identifica otro importe")
                .isEqualTo("AP-CU12-06");
        assertThat(saldos(billetera)).isEqualTo("970.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @ParameterizedTest(name = "cobra {0}")
    @ValueSource(strings = {"PERSONA", "NEGOCIO"})
    @DisplayName(
            "rechaza · sin evidencia AP-CU12-15; vencida, usada, sin ligar o de otra cosa AP-CU12-16: no mueve saldo")
    void sinConfirmar(String cobra) {
        String contenido = qrDe(cobra);
        UUID destino = destinoDe(contenido);
        UUID clave = UUID.randomUUID();
        for (String ausente : new String[] {null, "", "   "}) {
            assertThat(pagarCon(persona, billetera, contenido, "30.00", clave, ausente)
                            .codigo())
                    .isEqualTo("AP-CU12-15");
        }
        UUID usada = UUID.randomUUID();
        UUID claveDelOtro = UUID.randomUUID();
        assertThat(pagarCon(
                                persona,
                                billetera,
                                contenido,
                                "5.00",
                                claveDelOtro,
                                identidad.ligada(
                                        "PAGO_QR", persona, usada, ligada(billetera, destino, "5.00", claveDelOtro)))
                        .estado())
                .isEqualTo(201);

        String correcta = ligada(billetera, destino, "30.00", clave);
        var malas = new LinkedHashMap<String, String>();
        malas.put("vencida", identidad.ligadaVencida("PAGO_QR", persona, correcta));
        malas.put("ya usada", identidad.ligada("PAGO_QR", persona, usada, correcta));
        malas.put("sin ligar", identidad.correcto(persona));
        malas.put("de otra persona", identidad.ligada("PAGO_QR", quienCobra, UUID.randomUUID(), correcta));
        malas.put("firmada por otro", identidad.firmadaConOtraClave(persona));
        malas.put("inventada", "no-es-un-token");
        malas.put("de otro QR", deEsto(ligada(billetera, destinoDe(qrDe(cobra)), "30.00", clave)));
        malas.put("de otro destino", deEsto(ligada(billetera, cuentaDeCobroLista(), "30.00", clave)));
        malas.put("de otro importe", deEsto(ligada(billetera, destino, "3.00", clave)));
        malas.put("de otra billetera", deEsto(ligada(suBilletera, destino, "30.00", clave)));
        malas.put("de otra clave", deEsto(ligada(billetera, destino, "30.00", UUID.randomUUID())));
        malas.forEach((cual, evidencia) -> assertThat(pagarCon(persona, billetera, contenido, "30.00", clave, evidencia)
                        .codigo())
                .as(cual)
                .isEqualTo("AP-CU12-16"));

        assertThat(saldos(billetera)).isEqualTo("995.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    private String deEsto(String huella) {
        return identidad.ligada("PAGO_QR", persona, UUID.randomUUID(), huella);
    }

    @Test
    @DisplayName("rechaza · la confirmacion de un pago por QR no sirve para retirar")
    void noSirveParaRetirar() {
        String contenido = qr(null);
        UUID clave = UUID.randomUUID();
        UUID cuentaPropia = cuentaDeCobroLista();
        String delPago = confirmacion(persona, billetera, contenido, "30.00", clave);

        assertThat(retirar(cuentaPropia, "30.00", clave, delPago).codigo()).isEqualTo("AP-CU11-07");
        assertThat(retirar(destinoDe(contenido), "30.00", clave, delPago).codigo())
                .isEqualTo("AP-CU11-04");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @ParameterizedTest(name = "cobra {0}")
    @ValueSource(strings = {"PERSONA", "NEGOCIO"})
    @DisplayName("compensa · un pago que no se pudo hacer no gasta la evidencia: con saldo, la misma sirve")
    void noSeGastaSiNoSePaga(String cobra) {
        String contenido = qrDe(cobra);
        UUID clave = UUID.randomUUID();
        String evidencia = confirmacion(persona, billetera, contenido, "1000.50", clave);

        assertThat(pagarCon(persona, billetera, contenido, "1000.50", clave, evidencia)
                        .codigo())
                .isEqualTo("AP-CU12-01");
        assertThat(consumidas()).isZero();
        fixtura.acreditar(billetera, new BigDecimal("0.50"));

        assertThat(pagarCon(persona, billetera, contenido, "1000.50", clave, evidencia)
                        .estado())
                .isEqualTo(201);
        assertThat(consumidas()).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");
    }

    @ParameterizedTest(name = "cobra {0}")
    @ValueSource(strings = {"PERSONA", "NEGOCIO"})
    @DisplayName(
            "concurrencia · ocho envios a la vez con la misma clave y la misma evidencia: un pago y ocho comprobantes")
    void aLaVez(String cobra) throws Exception {
        String contenido = qrDe(cobra);
        UUID clave = UUID.randomUUID();
        String evidencia = confirmacion(persona, billetera, contenido, "12.00", clave);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> pagarCon(persona, billetera, contenido, "12.00", clave, evidencia));
        }
        var transacciones = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
                transacciones.add(f.get().json().path("transaccionId").asText());
            }
        }
        assertThat(transacciones).hasSize(8).containsOnly(transacciones.get(0));
        assertThat(saldos(billetera)).isEqualTo("988.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }
}
