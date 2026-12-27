package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El dinero de punta a punta: entra firmado, pasa a otra persona, vuelve por contra-asiento, y todo se pide dos veces. */
class RecorridoDelDineroE2ETest extends BaseDeRecorrido {

    private Persona ana;
    private Persona beto;

    @BeforeEach
    void dosPersonasSinSaldo() {
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        ana = persona();
        beto = persona();
        otros.contesta(
                "/grupos/participantes/companero",
                200,
                "{\"resultado\":\"UNA\",\"usuarioId\":\"" + beto.usuario() + "\"}");
        listoParaAtender();
    }

    private Http pedirRecarga(UUID clave, String monto) {
        return postear(
                ana.usuario(),
                "BILLETERA_OPERAR",
                "/billetera/recargas",
                clave,
                "{\"cuentaBilleteraId\":\"%s\",\"monto\":{\"monto\":\"%s\",\"moneda\":\"BOB\"},\"medio\":\"QR\"}"
                        .formatted(ana.billetera(), monto));
    }

    /** Tesoreria hace la consulta; quien dice si se pago es el recibo firmado del proveedor. */
    private Http acreditar(UUID orden) {
        return postear(
                fixtura.usuario(),
                "RECARGA_ACREDITAR",
                "/billetera/recargas/" + orden + "/acreditacion",
                UUID.randomUUID(),
                "");
    }

    private Http transferir(UUID clave, String monto, String evidencia) {
        return postear(
                ana.usuario(),
                "BILLETERA_OPERAR",
                "/billetera/transferencias",
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"beto.prueba"},
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Almuerzo","evidenciaMfa":"%s"}"""
                        .formatted(ana.billetera(), monto, evidencia));
    }

    private Http pedirReverso(UUID operador, UUID clave, UUID transaccion) {
        return postear(
                operador,
                "REVERSO_AUTORIZAR",
                "/billetera/reversos",
                clave,
                "{\"transaccionOriginalId\":\"%s\",\"tipo\":\"ERROR_OPERATIVO\",\"motivo\":\"%s\"}"
                        .formatted(transaccion, "La persona envio la plata a quien no era."));
    }

    private Http autorizarReverso(UUID operador, UUID solicitud) {
        return postear(
                operador,
                "REVERSO_AUTORIZAR",
                "/billetera/reversos/" + solicitud + "/autorizacion",
                UUID.randomUUID(),
                "");
    }

    private static UUID id(Http r, int estado, String campo) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(estado);
        return UUID.fromString(r.json().path(campo).asText());
    }

    /** Lo que ve cada persona es lo que suma su libro, y entre las dos es lo que el mayor dice que se les debe. */
    private void saldos(String deAna, String deBeto, BigDecimal mayorAntes) {
        assertThat(List.of(saldos(ana.billetera()), saldos(beto.billetera())))
                .as("disponible/retenido sumado del libro")
                .containsExactly(deAna + "/0.00", deBeto + "/0.00");
        assertThat(List.of(saldoQueVe(ana), saldoQueVe(beto)))
                .as("disponible/retenido por HTTP")
                .containsExactly(deAna + "/0.00", deBeto + "/0.00");
        assertThat(saldoDeUsuariosEnElMayor().subtract(mayorAntes))
                .as("lo que el mayor debe a los usuarios")
                .isEqualByComparingTo(new BigDecimal(deAna).add(new BigDecimal(deBeto)));
    }

    @Test
    @DisplayName(
            "Dadas dos personas sin saldo · Cuando una carga, le transfiere a la otra y se reversa, y cada paso se repite · Entonces cada operación cuenta una sola vez en el saldo, en el libro y en Kafka")
    void cargaTransferenciaYReverso() throws Exception {
        BigDecimal mayorAntes = saldoDeUsuariosEnElMayor();

        // La carga: pedirla no acredita, y sin el recibo de que se pago tampoco.
        UUID claveDeRecarga = UUID.randomUUID();
        UUID orden = id(pedirRecarga(claveDeRecarga, "500.10"), 201, "ordenRecargaId");
        assertThat(id(pedirRecarga(claveDeRecarga, "500.10"), 201, "ordenRecargaId"))
                .isEqualTo(orden);
        assertThat(acreditar(orden).codigo()).isEqualTo("AP-CU10-05");
        saldos("0.00", "0.00", mayorAntes);

        proveedor.resolver(orden, "CONFIRMADO");
        UUID recarga = id(acreditar(orden), 200, "transaccionId");
        assertThat(id(acreditar(orden), 200, "transaccionId")).isEqualTo(recarga);
        saldos("500.10", "0.00", mayorAntes);
        assertThat(asientoDe(recarga))
                .containsExactly("ACTIVO debe=500.10 haber=0.00 BOB", "PASIVO debe=0.00 haber=500.10 BOB");

        // La transferencia, dos veces con la misma clave.
        UUID claveDeEnvio = UUID.randomUUID();
        String confirmada = segundoFactor(ana, beto, "120.35", claveDeEnvio);
        UUID envio = id(transferir(claveDeEnvio, "120.35", confirmada), 201, "transaccionId");
        assertThat(id(transferir(claveDeEnvio, "120.35", confirmada), 201, "transaccionId"))
                .isEqualTo(envio);
        saldos("379.75", "120.35", mayorAntes);
        assertThat(asientoDe(envio))
                .containsExactly("PASIVO debe=120.35 haber=0.00 BOB", "PASIVO debe=0.00 haber=120.35 BOB");

        // La reversa: la pide una persona, la firma otra, y firmarla de nuevo no devuelve dos veces.
        UUID pide = fixtura.usuario();
        UUID firma = fixtura.usuario();
        UUID claveDeReverso = UUID.randomUUID();
        UUID solicitud = id(pedirReverso(pide, claveDeReverso, envio), 201, "solicitudId");
        assertThat(id(pedirReverso(pide, claveDeReverso, envio), 201, "solicitudId"))
                .isEqualTo(solicitud);
        assertThat(autorizarReverso(pide, solicitud).codigo()).isEqualTo("AP-CU14-02");
        saldos("379.75", "120.35", mayorAntes);
        UUID reverso = id(autorizarReverso(firma, solicitud), 201, "transaccionReversoId");
        autorizarReverso(firma, solicitud);
        saldos("500.10", "0.00", mayorAntes);
        assertThat(contar(
                        """
                        SELECT count(*)::int
                          FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.asiento_contable contra ON contra.asiento_reversa_id = t.asiento_contable_id
                          JOIN nucleo_financiero.movimiento_contable ida ON ida.asiento_id = t.asiento_contable_id
                          JOIN nucleo_financiero.movimiento_contable vuelta ON vuelta.asiento_id = contra.id
                               AND vuelta.cuenta_id = ida.cuenta_id AND vuelta.debe = ida.haber AND vuelta.haber = ida.debe
                         WHERE t.id = ?
                        """,
                        envio))
                .as("un solo contra-asiento, con las dos lineas del original dadas vuelta; el original sigue estando")
                .isEqualTo(2);
        assertThat(asientoDe(envio)).hasSize(2);

        assertThat(transacciones(ana)).as("carga, envio y reverso").isEqualTo(3);
        assertThat(transacciones(beto)).as("envio y reverso").isEqualTo(2);

        var publicados = publicados();
        assertThat(veces(publicados, "recarga_acreditada", recarga)).isEqualTo(1);
        assertThat(veces(publicados, "transferencia_ejecutada", envio)).isEqualTo(1);
        assertThat(veces(publicados, "transaccion_reversada", reverso)).isEqualTo(1);
        for (UUID transaccion : List.of(recarga, envio, reverso)) {
            assertThat(veces(publicados, "transaccion_aplicada", transaccion)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "Dada una carga pagada · Cuando el recibo llega firmado con otro secreto · Entonces no se acredita ni se avisa · Y con la firma del proveedor se acredita una vez")
    void reciboConOtraFirma() throws Exception {
        BigDecimal mayorAntes = saldoDeUsuariosEnElMayor();
        UUID orden = id(pedirRecarga(UUID.randomUUID(), "80.00"), 201, "ordenRecargaId");
        proveedor.resolver(orden, "CONFIRMADO");

        proveedor.detener();
        proveedor.arrancar("otro-secreto-sintetico-que-el-servicio-no-conoce");
        assertThat(acreditar(orden).codigo()).isEqualTo("AP-CU10-05");
        saldos("0.00", "0.00", mayorAntes);
        assertThat(veces(publicados(), "recarga_acreditada", orden)).isZero();

        proveedor.detener();
        proveedor.arrancar();
        id(acreditar(orden), 200, "transaccionId");
        saldos("80.00", "0.00", mayorAntes);
        assertThat(veces(publicados(), "recarga_acreditada", orden)).isEqualTo(1);
    }
}
