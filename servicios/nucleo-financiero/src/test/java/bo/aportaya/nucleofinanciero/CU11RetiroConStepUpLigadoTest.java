package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Defecto de la app movil (dec11 lote8): mandaba en {@code factorMfa} el codigo de 6 digitos que escribe la persona, y
 * {@code nucleo-financiero} exige la EVIDENCIA firmada por identidad, ligada al retiro. Este recorrido es el que hace el
 * servidor en {@code FondeoDeLaBilletera.retirar}: {@code SegundoFactorStepUp.verificadoPara} (la real, no el doble local)
 * decide {@code mfaVerificado} y {@code CU11RetirarSaldo.solicitar} ejecuta o rechaza, con la base real.
 *
 * <p>El emisor es el doble declarado de identidad (regla 65), firmado con un JWKS propio; los claims son los del pacto
 * {@code contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json}, que identidad prueba del otro lado
 * (CU04StepUpLigadoTest). Tres niveles: correcto (la ligadura del mismo retiro pasa), limite (la misma evidencia
 * reutilizada) e invalido (otro monto, codigo crudo).
 */
class CU11RetiroConStepUpLigadoTest extends BaseDeBilletera {

    private EmisorDeEvidenciaDePrueba emisor;
    private SegundoFactorStepUp segundoFactor;
    private EscenarioDeRetiro e;

    @BeforeEach
    void armar() {
        emisor = new EmisorDeEvidenciaDePrueba();
        var decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        var consumo =
                new ConsumoDeEvidenciaMfa(new Datos(dsl), new EvidenciaMfaConsumidaRepositorio(), Reloj.delSistema());
        segundoFactor = new SegundoFactorStepUp(decodificador, consumo, true);
        e = EscenarioDeRetiro.con("1000.00");
    }

    @AfterEach
    void cerrar() {
        emisor.close();
        fixtura.limpiarBilleteras();
    }

    private LigaduraDeRetiro ligadura(String monto, String clave) {
        return new LigaduraDeRetiro(e.cuenta(), e.instrumento(), EscenarioDeRetiro.bob(monto), clave);
    }

    /** Lo mismo que hace el controlador: verifica la evidencia contra ESTE retiro y luego lo solicita. */
    private Object retirar(String evidencia, String monto, String clave) {
        boolean verificado =
                transaccion.execute(t -> segundoFactor.verificadoPara(e.usuario(), evidencia, ligadura(monto, clave)));
        var entrada = new EntradaRetiro(
                clave,
                e.cuenta(),
                EscenarioDeRetiro.bob(monto),
                EscenarioDeRetiro.bob("5.00"),
                e.instrumento(),
                verificado,
                evidencia != null && !evidencia.isBlank());
        return transaccion.execute(t -> retiroCU.solicitar(entrada, e.ctx()));
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", e.cuenta());
    }

    @Test
    @DisplayName(
            "Dada una evidencia de segundo factor firmada para este retiro (cuenta, destino, importe y clave) · Cuando se solicita ese mismo retiro · Entonces se crea una sola orden")
    void conLaLigaduraCorrecta() {
        String clave = "dec11-" + UUID.randomUUID();
        String evidencia = emisor.ligada(
                e.usuario(), UUID.randomUUID(), ligadura("100.00", clave).huella());

        assertThat(retirar(evidencia, "100.00", clave)).isNotNull();
        assertThat(ordenes()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una evidencia firmada para retirar 100.00 BOB · Cuando se usa para retirar 900.00 BOB · Entonces se rechaza y no se crea la orden")
    void conOtroMonto() {
        String clave = "dec11-" + UUID.randomUUID();
        String evidencia = emisor.ligada(
                e.usuario(), UUID.randomUUID(), ligadura("100.00", clave).huella());

        assertThatThrownBy(() -> retirar(evidencia, "900.00", clave)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un codigo de 6 digitos sin la evidencia firmada por identidad · Cuando se solicita el retiro con ese codigo · Entonces se rechaza y no se crea la orden")
    void conElCodigoCrudo() {
        String clave = "dec11-" + UUID.randomUUID();

        assertThatThrownBy(() -> retirar("123456", "100.00", clave)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName(
            "Dada una evidencia que ya autorizo un retiro · Cuando se reutiliza con otra clave de idempotencia · Entonces se rechaza y sigue habiendo una sola orden")
    void evidenciaReutilizada() {
        String clave = "dec11-" + UUID.randomUUID();
        String evidencia = emisor.ligada(
                e.usuario(), UUID.randomUUID(), ligadura("100.00", clave).huella());
        retirar(evidencia, "100.00", clave);

        assertThatThrownBy(() -> retirar(evidencia, "100.00", clave + "-2")).isInstanceOf(ErrorDeNegocio.class);
        assertThat(ordenes()).isEqualTo(1);
    }
}
