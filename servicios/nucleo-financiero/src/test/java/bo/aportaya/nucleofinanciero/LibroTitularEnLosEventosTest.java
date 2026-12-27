package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RechazarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cada movimiento de dinero dice de QUIEN es la plata y en que moneda: sin eso, notificaciones no puede avisarle a nadie.
 * Se lee la carga real del outbox y se compara con lo que exigen los pactos {@code nucleo-financiero-notificaciones-*}.
 */
class LibroTitularEnLosEventosTest extends BaseDeContraAsiento {

    private static final String ESTANDAR = "ESTANDAR";
    private static final ObjectMapper JSON = new ObjectMapper();

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID billetera(UUID usuario, String saldo) {
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, BigDecimal.ZERO);
        if (!"0".equals(saldo)) {
            fixtura.acreditar(cuenta, new BigDecimal(saldo));
        }
        return cuenta;
    }

    /** La unica carga de ese tipo para ese agregado, con todo lo que el consumidor exige en su pacto. */
    private JsonNode carga(String tipo, UUID agregado, String pacto) throws Exception {
        var filas = dsl.fetch(
                "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "nucleo_financiero." + tipo,
                agregado);
        assertThat(filas).hasSize(1);
        JsonNode carga = JSON.readTree(filas.get(0).get(0, String.class));
        JsonNode contrato = JSON.readTree(Files.readString(
                raiz().resolve("contratos/pactos/nucleo-financiero-notificaciones-" + pacto + ".json")));
        contrato.path("consumidorExige")
                .forEach(campo -> assertThat(carga.path(campo.asText()).asText())
                        .as(tipo + "." + campo.asText())
                        .isNotBlank());
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> contrato.path("campos")
                .fieldNames());
        return carga;
    }

    private static Path raiz() {
        Path actual = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(actual.resolve("contratos/pactos"))) {
            actual = actual.getParent();
        }
        return actual;
    }

    @Test
    @DisplayName("la recarga acreditada dice de quien es")
    void recarga() throws Exception {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = billetera(usuario, "0");
        UUID orden = transaccion
                .execute(t -> recargaCU.solicitar(
                        new SolicitudDeRecarga(
                                "av-" + cuenta, cuenta, bob("100.00"), bob("0.00"), "QR", Optional.empty()),
                        contextoDe(usuario)))
                .ordenRecargaId();
        transaccion.execute(
                t -> recargaCU.acreditar(orden, ConfirmacionesDePrueba.para(dsl, orden), contextoDe(usuario)));

        var carga = carga("recarga_acreditada", orden, "recarga-acreditada");

        assertThat(carga.path("usuarioId").asText()).isEqualTo(usuario.toString());
        assertThat(carga.path("monto").asText()).isEqualTo("100.00");
    }

    @Test
    @DisplayName("la recarga rechazada dice de quien es y si la cerro el banco o la persona")
    void recargaRechazada() throws Exception {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = billetera(usuario, "0");
        var rechazos = new CU10RechazarRecarga(
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                new CuentaBilleteraRepositorio(),
                new Outbox("nucleo_financiero"));
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

        for (var quien : java.util.Map.of("BANCO", sistema, "TITULAR", contextoDe(usuario))
                .entrySet()) {
            UUID orden = transaccion
                    .execute(t -> recargaCU.solicitar(
                            new SolicitudDeRecarga(
                                    "re-" + quien.getKey() + cuenta,
                                    cuenta,
                                    bob("100.00"),
                                    bob("0.00"),
                                    "QR",
                                    Optional.empty()),
                            contextoDe(usuario)))
                    .ordenRecargaId();
            transaccion.executeWithoutResult(t -> rechazos.rechazar(orden, quien.getValue()));

            var carga = carga("recarga_rechazada", orden, "recarga-rechazada");
            assertThat(carga.path("usuarioId").asText()).isEqualTo(usuario.toString());
            assertThat(carga.path("cerradaPor").asText()).isEqualTo(quien.getKey());
        }
    }

    @Test
    @DisplayName("la transferencia dice quien recibe y en que moneda")
    void transferencia() throws Exception {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", ESTANDAR, "MES", new BigDecimal("100000.00"), null);
        UUID paga = fixtura.usuario();
        UUID recibe = fixtura.usuario();
        UUID origen = billetera(paga, "500.00");
        UUID destino = billetera(recibe, "0");
        UUID transaccionId = transaccion
                .execute(t -> transferenciaCU.ejecutar(
                        new EntradaTransferencia(
                                "av-" + origen, origen, destino, bob("50.00"), "x", Optional.empty(), Optional.empty()),
                        contextoDe(paga)))
                .transaccionId();

        var carga = carga("transferencia_ejecutada", transaccionId, "transferencia-ejecutada");

        assertThat(carga.path("destinoUsuarioId").asText()).isEqualTo(recibe.toString());
        assertThat(carga.path("moneda").asText()).isEqualTo("BOB");
    }

    @Test
    @DisplayName("el retiro pedido, el pagado y el rechazado dicen quien lo pidio, cuanto y en que moneda")
    void retiros() throws Exception {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", ESTANDAR, "MES", new BigDecimal("100000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = billetera(usuario, "1000.00");
        UUID instrumento = custodia.instrumentoDestino(usuario, true, true, null);
        UUID pagado = pedir(usuario, cuenta, instrumento, "uno");
        transaccion.execute(t -> retiroCU.instruirPago(pagado, contextoDe(usuario)));
        transaccion.execute(t -> retiroCU.confirmarPago(pagado, contextoDe(usuario)));
        UUID rechazado = pedir(usuario, cuenta, instrumento, "dos");
        transaccion.execute(t -> retiroCU.instruirPago(rechazado, contextoDe(usuario)));
        transaccion.execute(t -> retiroCU.rechazar(rechazado, "PROVEEDOR_RECHAZO", contextoDe(usuario)));

        for (var carga : java.util.List.of(
                carga("retiro_solicitado", pagado, "retiro-solicitado"),
                carga("retiro_pagado", pagado, "retiro-pagado"),
                carga("retiro_rechazado", rechazado, "retiro-rechazado"))) {
            assertThat(carga.path("usuarioId").asText()).isEqualTo(usuario.toString());
            assertThat(carga.path("monto").asText()).isEqualTo("400.00");
            assertThat(carga.path("moneda").asText()).isEqualTo("BOB");
            assertThat(carga.path("titularTipo").asText()).isEqualTo("PERSONA");
        }
    }

    private UUID pedir(UUID usuario, UUID cuenta, UUID instrumento, String clave) {
        return transaccion
                .execute(t -> retiroCU.solicitar(
                        new EntradaRetiro(
                                clave + cuenta,
                                cuenta,
                                bob("400.00"),
                                bob("0.00"),
                                instrumento,
                                true,
                                true,
                                java.util.Optional.empty(),
                                true),
                        contextoDe(usuario)))
                .ordenRetiroId();
    }
}
