package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §5 · tras recuperar la clave no se firma el segundo factor de lo que saca plata, hasta cumplir el plazo. */
class CU09EsperaTrasRecuperarClaveTest extends BaseDeClaveOlvidada {

    /** Todos los del contrato menos el del personal y la cuota (que sale marcada): uno nuevo entra solo en la prueba. */
    private static final java.util.List<String> LOS_QUE_SACAN_PLATA = java.util.Arrays.stream(
                    bo.aportaya.identidad.web.generado.modelo.EntradaDesafioDeStepUp.PropositoEnum.values())
            .map(Object::toString)
            .filter(p -> !p.matches("ADMIN|PAGO_CUOTA"))
            .toList();

    @Test
    @DisplayName(
            "rechaza · a 23:59:59 no abre ningun proposito de plata del contrato y dice desde cuando (CUENTA_EN_ESPERA); a las 24:00:00 si")
    void elPlazo() {
        Persona ana = persona();
        fixtura.factor(ana.id(), "TOTP", true, true);
        UUID pedido = pedirCodigo(ana.telefono(), CONOCIDO);
        OffsetDateTime habilitado =
                confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA).retirosDesde();

        for (Duration paso : new Duration[] {Duration.ZERO, Duration.ofHours(24).minusSeconds(1)}) {
            avanzar(paso);
            for (String proposito : LOS_QUE_SACAN_PLATA) {
                assertThatThrownBy(() -> abrir(ana, proposito)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU09-14");
                    assertThat(OffsetDateTime.parse(
                                    e.detalle().get("habilitadoDesde").toString()))
                            .isEqualTo(habilitado);
                });
            }
        }
        avanzar(Duration.ofSeconds(1));
        assertThat(abrir(ana, "RETIRO")).isNotNull();
        for (String proposito : LOS_QUE_SACAN_PLATA) {
            // Los pagos piden ademas el detalle de lo que se paga: lo que ya no puede salir es la espera.
            assertThat(rechazoAlAbrir(ana, proposito)).as(proposito).isNotEqualTo("AP-CU09-14");
        }
    }

    @Test
    @DisplayName(
            "Dada una persona para la que alguien pidió un código que nadie usó · Cuando quiere retirar · Entonces no hay ninguna espera")
    void pedirNoFrena() {
        Persona ana = persona();
        fixtura.factor(ana.id(), "TOTP", true, true);
        pedirCodigo(ana.telefono(), CONOCIDO);
        assertThat(abrir(ana, "RETIRO")).isNotNull();
    }

    private String rechazoAlAbrir(Persona quien, String proposito) {
        try {
            abrir(quien, proposito);
            return "";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    private Object abrir(Persona quien, String proposito) {
        return servicio.execute(t -> stepUp.abrir(proposito, como(quien.id())));
    }

    @Test
    @DisplayName("rechaza · dentro del plazo no enrola un autenticador nuevo (CUENTA_EN_ESPERA); despues si")
    void elAutenticadorTambienEspera() {
        Persona ana = persona();
        UUID pedido = pedirCodigo(ana.telefono(), CONOCIDO);
        confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA);
        var llaves = new bo.aportaya.identidad.infraestructura.LlavesDeFactor(
                "1:llave-sintetica-de-integracion-32-caracteres", "1");
        var factores = new bo.aportaya.identidad.infraestructura.FactorTotpRepositorio();
        var datos = new bo.aportaya.plataforma.datos.Datos(dsl);
        var enrolar = new bo.aportaya.identidad.aplicacion.EnrolarTotp(
                datos,
                factores,
                llaves,
                new bo.aportaya.identidad.infraestructura.VerificadorTotp(
                        datos, factores, llaves, reloj, transaccion.getTransactionManager()),
                new bo.aportaya.plataforma.mensajeria.Outbox("identidad"),
                reloj,
                PiezasDeOperador.respaldos());
        conEspera(enrolar);

        avanzar(Duration.ofHours(23));
        assertThatThrownBy(() -> servicio.execute(t -> enrolar.iniciar(como(ana.id()))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU09-14"));
        avanzar(Duration.ofHours(1));
        assertThat(servicio.execute(t -> enrolar.iniciar(como(ana.id()))).factorId())
                .isNotNull();
    }

    /** Lo que Spring hace al armar el bean. */
    private void conEspera(bo.aportaya.identidad.aplicacion.EnrolarTotp enrolar) {
        var espera = new bo.aportaya.identidad.aplicacion.EsperaTrasRecuperarClave(
                new bo.aportaya.identidad.infraestructura.AccesoRepositorio(), reloj, ESPERA);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(enrolar, "conEspera", espera);
    }

    @Test
    @DisplayName("rechaza · un desafio abierto antes de recuperar no firma nada despues (CUENTA_EN_ESPERA)")
    void elDesafioDeAntesNoSirve() {
        Persona ana = persona();
        fixtura.factor(ana.id(), "TOTP", true, true);
        UUID desafio =
                servicio.execute(t -> stepUp.abrir("RETIRO", como(ana.id()))).id();
        UUID pedido = pedirCodigo(ana.telefono(), CONOCIDO);
        confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA);
        assertThatThrownBy(() -> servicio.execute(t -> stepUp.verificar(desafio, "000000", como(ana.id()))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU09-14"));
    }
}
