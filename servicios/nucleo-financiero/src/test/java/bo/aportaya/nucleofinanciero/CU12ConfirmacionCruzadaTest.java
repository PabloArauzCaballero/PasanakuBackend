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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Los cuatro actos que mueven saldo contra las evidencias de los cuatro: solo pasa la propia. Todas son evidencias bien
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
                "/grupos/participantes/companero", 200, "{\"resultado\":\"UNA\",\"usuarioId\":\"" + recibe + "\"}");
        contenido = qr(null);
        destinos.put(Proposito.RETIRO, cuentaDeCobroLista());
        destinos.put(Proposito.PAGO_QR, destinoDe(contenido));
        destinos.put(Proposito.TRANSFERENCIA, DestinoDeConfirmacion.deTransferencia(suBilletera));
        // El cambio de cuenta de un negocio no mueve saldo; su codigo tampoco sirve para los que si.
        destinos.put(
                Proposito.CAMBIO_CUENTA, DestinoDeConfirmacion.deCuentaDelNegocio("Banco Sintetico", "1000000001"));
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
            case CAMBIO_CUENTA -> throw new IllegalArgumentException("no mueve saldo: lo prueba CU149");
        };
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
    @EnumSource(value = Proposito.class, mode = EnumSource.Mode.EXCLUDE, names = "CAMBIO_CUENTA")
    @DisplayName("rechaza · la evidencia de un acto no sirve para ningun otro; la propia si")
    void cruce(Proposito acto) {
        String rechazo =
                acto == Proposito.RETIRO ? "AP-CU11-07" : acto == Proposito.COMPRA ? "AP-CU13-13" : "AP-CU12-16";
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
    @EnumSource(value = Proposito.class, mode = EnumSource.Mode.EXCLUDE, names = "CAMBIO_CUENTA")
    @DisplayName(
            "reintento · con una confirmacion NUEVA se devuelve lo ya hecho: autoriza, no identifica, y no se gasta")
    void retomarConOtraConfirmacion(Proposito acto) {
        var primera = hacer(acto, evidencia(acto, acto, destinos.get(acto)));
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(201);
        String quedo = saldos(billetera);

        var otraVez = hacer(acto, evidencia(acto, acto, destinos.get(acto)));

        assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
        String id =
                acto == Proposito.RETIRO ? "ordenRetiroId" : acto == Proposito.COMPRA ? "retencionId" : "transaccionId";
        assertThat(otraVez.json().path(id).asText())
                .isNotBlank()
                .isEqualTo(primera.json().path(id).asText());
        assertThat(saldos(billetera)).isEqualTo(quedo).isNotEqualTo("1000.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?",
                        persona))
                .isEqualTo(1);
    }
}
