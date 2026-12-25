package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Todos los actos que mueven o apartan saldo contra las evidencias de todos: solo pasa la propia. Todas son evidencias bien
 * firmadas y vigentes de la misma persona, por la misma billetera, el mismo importe y la misma clave.
 */
class CU12ConfirmacionCruzadaTest extends BaseDeNegocioPorQr {

    private static final String MONTO = "20.00";

    private final UUID clave = UUID.randomUUID();
    private final UUID publicacion = UUID.randomUUID();
    private final Map<Proposito, UUID> destinos = new EnumMap<>(Proposito.class);
    private String contenido;

    private final UUID compra = UUID.randomUUID();

    @BeforeEach
    void losCuatro() {
        UUID recibe = fixtura.usuario();
        UUID suBilletera = fixtura.billetera(recibe, "ESTANDAR", BigDecimal.ZERO);
        otros.contesta(
                "/grupos/participantes/resolver-alias", 200, "{\"existe\":true,\"usuarioId\":\"" + recibe + "\"}");
        contenido = qr(null);
        destinos.put(Proposito.RETIRO, cuentaDeCobroLista());
        destinos.put(Proposito.PAGO_QR, destinoDe(contenido));
        destinos.put(Proposito.TRANSFERENCIA, DestinoDeConfirmacion.deTransferencia(suBilletera));
        destinos.put(Proposito.COMPRA_EN_MERCADO, compra);
        destinos.put(Proposito.COMPRA, DestinoDeConfirmacion.deCompra(publicacion, java.util.Optional.of(negocio)));
    }

    private Http hacer(Proposito acto, String evidencia) {
        return switch (acto) {
            case RETIRO -> retirar(destinos.get(Proposito.RETIRO), MONTO, clave, evidencia);
            case PAGO_QR -> pagarCon(persona, billetera, contenido, MONTO, clave, evidencia);
            case TRANSFERENCIA ->
                enviar(
                        persona,
                        post("/billetera/transferencias"),
                        clave,
                        """
                        {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                         "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Prueba","evidenciaMfa":"%s"}"""
                                .formatted(billetera, MONTO, evidencia));
            case COMPRA_EN_MERCADO ->
                enviar(
                        persona,
                        post("/billetera/retenciones"),
                        clave,
                        """
                        {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"COMPRA_EN_MERCADO",
                         "referenciaTipo":"OFERTA_CUPO","referenciaId":"%s","expiraEn":"2030-01-01T00:00:00Z",
                         "confirmacionDeMercado":{"evidenciaMfa":"%s"}}"""
                                .formatted(billetera, MONTO, compra, evidencia));
            case COMPRA ->
                enviar(
                        persona,
                        post("/billetera/retenciones"),
                        clave,
                        """
                        {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"COMPRA_A_ALIADO",
                         "referenciaTipo":"COMPRA_A_ALIADO","referenciaId":"%s","expiraEn":"2030-01-01T00:00:00Z","socioComercialId":"%s",
                         "confirmacionDeCompra":{"publicacionId":"%s","claveDeCompra":"%s","evidenciaMfa":"%s"}}"""
                                .formatted(billetera, MONTO, compra, negocio, publicacion, clave, evidencia));
        };
    }

    private static boolean apartaSaldo(Proposito acto) {
        return acto == Proposito.COMPRA || acto == Proposito.COMPRA_EN_MERCADO;
    }

    private String evidencia(Proposito firmado, Proposito ligado, UUID destino) {
        return identidad.ligada(
                firmado.name(),
                persona,
                UUID.randomUUID(),
                new LigaduraDeRetiro(ligado, billetera, destino, EscenarioDeRetiro.bob(MONTO), clave.toString())
                        .huella());
    }

    @ParameterizedTest(name = "acto {0}")
    @EnumSource(Proposito.class)
    @DisplayName("rechaza · la evidencia de un acto no sirve para ninguno de los otros; la propia si")
    void cruce(Proposito acto) {
        String rechazo = acto == Proposito.RETIRO ? "AP-CU11-07" : apartaSaldo(acto) ? "AP-CU13-13" : "AP-CU12-16";
        for (Proposito otro : Proposito.values()) {
            if (otro == acto) {
                continue;
            }
            assertThat(hacer(acto, evidencia(otro, otro, destinos.get(otro))).codigo())
                    .as("evidencia de " + otro + " para " + acto)
                    .isEqualTo(rechazo);
            assertThat(hacer(acto, evidencia(otro, acto, destinos.get(acto))).codigo())
                    .as("proposito " + otro + " con la ligadura de " + acto)
                    .isEqualTo(rechazo);
            assertThat(hacer(acto, evidencia(acto, otro, destinos.get(acto))).codigo())
                    .as("proposito " + acto + " con la ligadura de " + otro)
                    .isEqualTo(rechazo);
        }
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        var propia = hacer(acto, evidencia(acto, acto, destinos.get(acto)));
        assertThat(propia.estado()).as(propia.crudo()).isEqualTo(201);
    }

    @ParameterizedTest(name = "acto {0}")
    @EnumSource(Proposito.class)
    @DisplayName(
            "reintento · con una confirmacion NUEVA se devuelve lo ya hecho: autoriza, no identifica, y no se gasta")
    void retomarConOtraConfirmacion(Proposito acto) {
        var primera = hacer(acto, evidencia(acto, acto, destinos.get(acto)));
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(201);
        String quedo = saldos(billetera);

        var otraVez = hacer(acto, evidencia(acto, acto, destinos.get(acto)));

        assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
        String id = acto == Proposito.RETIRO ? "ordenRetiroId" : apartaSaldo(acto) ? "retencionId" : "transaccionId";
        assertThat(otraVez.json().path(id).asText())
                .isNotBlank()
                .isEqualTo(primera.json().path(id).asText());
        assertThat(saldos(billetera)).isEqualTo(quedo).isNotEqualTo("1000.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?",
                        persona))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · comprar en el mercado sin confirmar (AP-CU13-12), sin decir la oferta o con otro motivo (AP-CU13-05)")
    void mercadoSinConfirmar() {
        String sinNada = "\"cuentaBilleteraId\":\"" + billetera
                + "\",\"monto\":{\"monto\":\"20.00\",\"moneda\":\"BOB\"},\"expiraEn\":\"2030-01-01T00:00:00Z\"";
        String confirmada = ",\"confirmacionDeMercado\":{\"evidenciaMfa\":\"x\"}";
        String oferta = ",\"motivo\":\"COMPRA_EN_MERCADO\",\"referenciaTipo\":\"OFERTA_CUPO\",\"referenciaId\":\""
                + compra + "\"";

        assertThat(retener("{" + sinNada + oferta + "}")).isEqualTo("AP-CU13-12");
        assertThat(retener("{" + sinNada + ",\"motivo\":\"COMPRA_EN_MERCADO\"" + confirmada + "}"))
                .isEqualTo("AP-CU13-05");
        assertThat(retener("{" + sinNada + ",\"motivo\":\"DISPUTA\"" + confirmada + "}"))
                .isEqualTo("AP-CU13-05");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    private String retener(String cuerpo) {
        return enviar(persona, post("/billetera/retenciones"), UUID.randomUUID(), cuerpo)
                .codigo();
    }
}
