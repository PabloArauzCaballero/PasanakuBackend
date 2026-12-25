package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * F1.L4.M17 · IDCU-SEG-059 — la evidencia step-up de un retiro vale para ESE retiro: con evidencia real firmada por el doble
 * de identidad, el mismo retiro pasa y otro monto, otro destino, otra cuenta, otra clave o la evidencia reutilizada se
 * rechazan. El vector fijo de la huella es el del pacto (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json) y es el mismo en
 * identidad.
 */
class SegundoFactorStepUpLigaduraTest extends BaseDeBilletera {

    private static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json";
    private static final UUID CUENTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID DESTINO = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private EmisorDeEvidenciaDePrueba emisor;
    private NimbusJwtDecoder decodificador;
    private ConsumoDeEvidenciaMfa consumo;
    private SegundoFactorStepUp exigente;

    @BeforeEach
    void armar() {
        emisor = new EmisorDeEvidenciaDePrueba();
        decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        consumo = new ConsumoDeEvidenciaMfa(new Datos(dsl), new EvidenciaMfaConsumidaRepositorio(), Reloj.delSistema());
        exigente = new SegundoFactorStepUp(decodificador, consumo, true);
    }

    @AfterEach
    void cerrar() {
        emisor.close();
        fixtura.limpiarBilleteras();
    }

    private static LigaduraDeRetiro retiro(String monto, UUID cuenta, UUID destino, String clave) {
        return new LigaduraDeRetiro(cuenta, destino, Dinero.de(monto, Moneda.BOB), clave);
    }

    private boolean verificar(SegundoFactorStepUp factor, UUID usuario, String evidencia, LigaduraDeRetiro retiro) {
        return transaccion.execute(t -> factor.verificadoPara(usuario, evidencia, retiro));
    }

    @Test
    @DisplayName("cada proposito de este servicio: la huella y el nombre de cada uno son los del pacto con identidad")
    void vectoresPorProposito() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var vectores = new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("vectoresPorProposito");
        int mios = 0;
        for (JsonNode v : vectores) {
            // Los dirigidos a aportes no los verifica este servicio: su mitad es LigaduraDePagoTest.
            if (v.path("audiencia").asText("").equals("aportaya-aportes")) {
                continue;
            }
            mios++;
            var ligadura = new LigaduraDeRetiro(
                    Proposito.valueOf(v.path("proposito").asText()),
                    CUENTA,
                    DESTINO,
                    Dinero.de("10.00", Moneda.BOB),
                    "clave-1");
            assertThat(ligadura.huella()).isEqualTo(v.path("huella").asText());
        }
        assertThat(mios).isEqualTo(Proposito.values().length);
    }

    @Test
    @DisplayName(
            "el vector del pacto: la huella de (cuenta, destino, 10.00 BOB, clave-1) sale de contratos/pactos y coincide con identidad")
    void vectorDelPacto() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        JsonNode vector = new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("vector");

        var ligadura = retiro(
                vector.path("monto").asText(),
                UUID.fromString(vector.path("cuentaBilleteraId").asText()),
                UUID.fromString(vector.path("instrumentoDestinoId").asText()),
                vector.path("claveIdempotencia").asText());

        assertThat(ligadura.huella()).isEqualTo(vector.path("huella").asText());
        assertThat(vector.path("huella").asText())
                .isEqualTo("a2f7d2c3edc6be1dd55097bef7d69685f11a1601288efdacf182b9d51a223f22");
    }

    @Test
    @DisplayName("mismo retiro: la evidencia ligada pasa")
    void mismoRetiro() {
        UUID usuario = fixtura.usuario();
        var r = retiro("10.00", CUENTA, DESTINO, "clave-1");
        assertThat(verificar(exigente, usuario, emisor.ligada(usuario, UUID.randomUUID(), r.huella()), r))
                .isTrue();
    }

    @Test
    @DisplayName(
            "evidencia obtenida para 10 BOB usada para 1000 BOB: rechazada, y no se consume (puede reintentar el retiro correcto)")
    void montoDistinto() {
        UUID usuario = fixtura.usuario();
        var firmado = retiro("10.00", CUENTA, DESTINO, "clave-1");
        UUID jti = UUID.randomUUID();
        String evidencia = emisor.ligada(usuario, jti, firmado.huella());

        assertThat(verificar(exigente, usuario, evidencia, retiro("1000.00", CUENTA, DESTINO, "clave-1")))
                .isFalse();

        assertThat(contar("SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE jti = ?", jti))
                .isZero();
        assertThat(verificar(exigente, usuario, evidencia, firmado)).isTrue();
    }

    @Test
    @DisplayName("otro destino, otra cuenta u otra clave de idempotencia: rechazada")
    void otroDestinoCuentaOClave() {
        UUID usuario = fixtura.usuario();
        var firmado = retiro("10.00", CUENTA, DESTINO, "clave-1");
        String evidencia = emisor.ligada(usuario, UUID.randomUUID(), firmado.huella());

        assertThat(verificar(exigente, usuario, evidencia, retiro("10.00", CUENTA, UUID.randomUUID(), "clave-1")))
                .isFalse();
        assertThat(verificar(exigente, usuario, evidencia, retiro("10.00", UUID.randomUUID(), DESTINO, "clave-1")))
                .isFalse();
        assertThat(verificar(exigente, usuario, evidencia, retiro("10.00", CUENTA, DESTINO, "clave-2")))
                .isFalse();
    }

    @Test
    @DisplayName("reutilizada: el mismo retiro dos veces con la misma evidencia, la segunda se rechaza")
    void reutilizada() {
        UUID usuario = fixtura.usuario();
        var r = retiro("10.00", CUENTA, DESTINO, "clave-1");
        String evidencia = emisor.ligada(usuario, UUID.randomUUID(), r.huella());

        assertThat(verificar(exigente, usuario, evidencia, r)).isTrue();
        assertThat(verificar(exigente, usuario, evidencia, r)).isFalse();
    }

    @Test
    @DisplayName(
            "sin el claim ligadura: rechazada si se exige (por omision); aceptada solo con la convivencia encendida")
    void sinLigadura() {
        UUID usuario = fixtura.usuario();
        var r = retiro("10.00", CUENTA, DESTINO, "clave-1");

        assertThat(verificar(exigente, usuario, emisor.correcto(usuario), r)).isFalse();
        var convivencia = new SegundoFactorStepUp(decodificador, consumo, false);
        assertThat(verificar(convivencia, usuario, emisor.correcto(usuario), r)).isTrue();
    }

    @Test
    @DisplayName("una evidencia ligada a un retiro no sirve donde no hay retiro que comparar (verificado sin ligadura)")
    void ligadaEnRutaSinRetiro() {
        UUID usuario = fixtura.usuario();
        var r = retiro("10.00", CUENTA, DESTINO, "clave-1");

        boolean pasa = transaccion.execute(
                t -> exigente.verificado(usuario, emisor.ligada(usuario, UUID.randomUUID(), r.huella())));

        assertThat(pasa).isFalse();
    }
}
