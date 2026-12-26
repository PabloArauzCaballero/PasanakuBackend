package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.CarreraEnLaBase;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Condicion 194 · que paso con lo que no contesto, por HTTP y con el rol real de la base. */
class CU11CerrarClaveTest extends BaseDeTransferenciaConfirmada {

    private final UUID clave = UUID.randomUUID();
    private UUID cobro;

    @BeforeEach
    void cuentaDeCobro() {
        cobro = cuentaDeCobroLista();
    }

    private Http cerrar(UUID quien, UUID cuenta, UUID cual, String operacion) {
        return enviar(
                quien,
                post("/billetera/{cuentaId}/claves/cierre", cuenta),
                cual,
                "{\"operacion\":\"" + operacion + "\"}");
    }

    private Http cerrar(String operacion) {
        return cerrar(persona, billetera, clave, operacion);
    }

    private Http retirar(UUID cual) {
        return retirar(cobro, "100.00", cual, evidencia(cobro, "100.00", cual));
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", billetera);
    }

    private static String resultado(Http r) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        return r.json().path("resultado").asText();
    }

    private static void noVaMas(Http r) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("AP-CU00-05");
    }

    @Test
    @DisplayName("reintento · un retiro hecho dice cual es, cuanto y como esta; rechazado, tambien: la plata volvio")
    void hecho() {
        var hecho = retirar(clave);
        String orden = hecho.json().path("ordenRetiroId").asText();
        for (String estado : new String[] {"AUTORIZADA", "RECHAZADA"}) {
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.orden_retiro SET estado = ? WHERE id = ?",
                    estado,
                    UUID.fromString(orden));
            var r = cerrar("RETIRO");
            assertThat(resultado(r)).isEqualTo("HECHA");
            assertThat(r.json().path("operacionId").asText()).isEqualTo(orden);
            assertThat(r.json().path("estado").asText()).isEqualTo(estado);
            assertThat(r.json().at("/monto/monto").asText()).isEqualTo("100.00");
            assertThat(r.json().at("/monto/moneda").asText()).isEqualTo("BOB");
        }
        assertThat(retirar(clave).json().path("ordenRetiroId").asText())
                .as("preguntar no cambio lo hecho")
                .isEqualTo(orden);
    }

    @Test
    @DisplayName(
            "reintento · no se hizo: se cierra, repetir contesta igual, y el pedido que llega tarde no mueve nada ni gasta el codigo")
    void tarde() {
        assertThat(resultado(cerrar("RETIRO"))).isEqualTo("CERRADA");
        assertThat(resultado(cerrar("RETIRO"))).isEqualTo("CERRADA");

        noVaMas(retirar(clave));
        noVaMas(retirar(clave));
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?",
                        persona))
                .isZero();
        assertThat(retirar(UUID.randomUUID()).estado()).as("con otra clave, si").isEqualTo(201);
    }

    @Test
    @DisplayName(
            "reintento · la transferencia y el pago por QR, igual; cerrar la de un retiro no cierra la de una transferencia")
    void transferencia() {
        UUID hecha = UUID.randomUUID();
        var enviada = transferir("40.00", hecha, evidencia(destino(), "40.00", hecha, UUID.randomUUID()));
        assertThat(enviada.estado()).as(enviada.crudo()).isEqualTo(201);
        for (String operacion : new String[] {"TRANSFERENCIA", "PAGO_QR"}) {
            var r = cerrar(persona, billetera, hecha, operacion);
            assertThat(resultado(r)).isEqualTo("HECHA");
            assertThat(r.json().at("/monto/monto").asText()).isEqualTo("40.00");
        }

        assertThat(resultado(cerrar("RETIRO"))).isEqualTo("CERRADA");
        assertThat(resultado(cerrar("PAGO_QR"))).isEqualTo("CERRADA");
        noVaMas(transferir("40.00", clave, evidencia(destino(), "40.00", clave, UUID.randomUUID())));
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(contar(
                        "SELECT count(DISTINCT alcance)::int FROM nucleo_financiero.clave_cerrada WHERE clave_idempotencia = ?",
                        clave.toString()))
                .as("el retiro, y el pago a una persona o a un negocio")
                .isEqualTo(3);
    }

    @Test
    @DisplayName("concurrencia · si se esta procesando ahora no espera ni cierra: 409 para preguntar de nuevo")
    void enCurso() throws Exception {
        try (Connection otra = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            try (var s = otra.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))")) {
                s.setString(1, "orden_retiro|36:" + billetera + "|36:" + clave);
                s.execute();
            }
            var r = cerrar("RETIRO");
            assertThat(r.estado()).as(r.crudo()).isEqualTo(409);
            assertThat(r.codigo()).isEqualTo("AP-CU00-02");
            otra.rollback();
        }
        assertThat(retirar(clave).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("rls · la clave de otra persona contesta como una que no existe y no toca la suya; su billetera, 404")
    void ajena() {
        String orden = retirar(clave).json().path("ordenRetiroId").asText();
        UUID otra = fixtura.usuario();
        UUID suya = fixtura.billetera(otra, "SIMPLIFICADA", BigDecimal.ZERO);

        var r = cerrar(otra, suya, clave, "RETIRO");
        assertThat(resultado(r)).isEqualTo("CERRADA");
        assertThat(r.crudo()).doesNotContain(orden);
        assertThat(enviar(
                                otra,
                                post("/billetera/{cuentaId}/claves/cierre", billetera),
                                clave,
                                "{\"operacion\":\"RETIRO\"}")
                        .estado())
                .isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(resultado(cerrar("RETIRO"))).isEqualTo("HECHA");
    }

    @Test
    @DisplayName(
            "concurrencia · cerrar y retirar a la vez, veinte veces: o se hizo y lo dice, o se cerro y no hay retiro")
    void aLaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 20; i++) {
                UUID cual = UUID.randomUUID();
                String mfa = evidencia(cobro, "20.00", cual);
                var largada = new CyclicBarrier(2);
                var retiro = hilos.submit(() -> {
                    largada.await();
                    return enviar(
                            persona,
                            post("/billetera/retiros"),
                            cual,
                            """
                            {"cuentaBilleteraId":"%s","monto":{"monto":"20.00","moneda":"BOB"},"instrumentoDestinoId":"%s","evidenciaMfa":"%s","esOtro":true}"""
                                    .formatted(billetera, cobro, mfa));
                });
                var cierre = hilos.submit(() -> {
                    largada.await();
                    Http r = cerrar(persona, billetera, cual, "RETIRO");
                    while (r.estado() == 409) {
                        r = cerrar(persona, billetera, cual, "RETIRO");
                    }
                    return resultado(r);
                });
                var pedido = retiro.get();
                boolean hecho = "HECHA".equals(cierre.get());
                assertThat(pedido.estado()).as(pedido.crudo()).isEqualTo(hecho ? 201 : 409);
                assertThat(contar(
                                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE clave_idempotencia = ?",
                                cual.toString()))
                        .isEqualTo(hecho ? 1 : 0);
            }
        }
    }

    @Test
    @DisplayName(
            "rechaza · la base sola no deja usar una clave cerrada, cerrar la de algo hecho, ni editar o borrar la marca")
    void enLaBase() {
        resultado(cerrar("RETIRO"));
        UUID hecha = UUID.randomUUID();
        String orden = retirar(hecha).json().path("ordenRetiroId").asText();

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.clave_cerrada SET clave_idempotencia = 'x' WHERE clave_idempotencia = ?",
                        clave.toString()))
                .hasMessageContaining("append");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "DELETE FROM nucleo_financiero.clave_cerrada WHERE clave_idempotencia = ?", clave.toString()))
                .hasMessageContaining("append");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.clave_cerrada (recurso, alcance, clave_idempotencia, cerrada_por, cerrada_en)
                        VALUES ('orden_retiro', ?, ?, ?, now())
                        """,
                        billetera.toString(),
                        hecha.toString(),
                        persona))
                .hasMessageContaining("R-BIL-58");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.orden_retiro
                        SELECT (jsonb_populate_record(o, jsonb_build_object('id', gen_random_uuid(), 'clave_idempotencia', ?::text,
                                'retencion_id', NULL, 'transaccion_id', NULL, 'referencia_proveedor', NULL))).*
                          FROM nucleo_financiero.orden_retiro o WHERE o.id = ?
                        """,
                        clave.toString(),
                        UUID.fromString(orden)))
                .hasMessageContaining("R-BIL-58");
    }

    private static final String MARCA =
            """
            INSERT INTO nucleo_financiero.clave_cerrada (recurso, alcance, clave_idempotencia, cerrada_por, cerrada_en)
            VALUES ('orden_retiro', '%s', '%s', '%s', now())""";
    private static final String COPIA =
            """
            INSERT INTO nucleo_financiero.orden_retiro
            SELECT (jsonb_populate_record(o, jsonb_build_object('id', gen_random_uuid(), 'clave_idempotencia', '%s',
                    'retencion_id', NULL, 'transaccion_id', NULL, 'referencia_proveedor', NULL))).*
              FROM nucleo_financiero.orden_retiro o WHERE o.id = '%s'""";

    @Test
    @DisplayName(
            "concurrencia · por un camino que no tome el candado del servicio, la base sola decide: el segundo espera y no entra")
    void laBaseDecideSola() throws Exception {
        String orden = retirar(UUID.randomUUID()).json().path("ordenRetiroId").asText();
        for (boolean primeroCierra : new boolean[] {true, false}) {
            UUID cual = UUID.randomUUID();
            String marca = MARCA.formatted(billetera, cual, persona);
            String copia = COPIA.formatted(cual, orden);
            assertThat(CarreraEnLaBase.elSegundoEspera(primeroCierra ? marca : copia, primeroCierra ? copia : marca))
                    .contains("R-BIL-58");
        }
    }
}
