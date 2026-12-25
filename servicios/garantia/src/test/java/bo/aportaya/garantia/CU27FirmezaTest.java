package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S6.M1 · Con reloj controlado, contra Postgres real: no se sanciona (CU-27) ni se emite {@code usuario_restringido}
 * antes de que el expediente este FIRME; con el plazo vencido, si. Cubre descargo sin presentar, presentado sin
 * resolver, rechazado dentro y fuera del plazo de apelacion, apelacion abierta, aceptada y rechazada.
 */
class CU27FirmezaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, UUID expedienteId, ContextoSesion suyo, ContextoSesion gestor) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        RELOJ.desplazar(Duration.ZERO);
        return new Caso(usuario, expediente.expedienteId(), contextoDe(usuario), gestor);
    }

    private void restringir(Caso c) {
        transaccion.execute(t -> restriccionCU.restringir(
                new EntradaRestriccion(c.expedienteId(), "LIMITADO", "Cuota impaga firme", Optional.empty()),
                ComoElServicio.operador(c.gestor())));
    }

    private void noSePuedeRestringir(Caso c) {
        assertThatThrownBy(() -> restringir(c))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavia no esta firme");
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ?",
                        c.usuario()))
                .as("ninguna restriccion antes de FIRME")
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.usuario_restringido'
                        AND payload::jsonb->>'usuarioId' = ?
                        """,
                        c.usuario().toString()))
                .as("ni evento que otro servicio pueda leer como sancion")
                .isZero();
    }

    private void seRestringe(Caso c) {
        restringir(c);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ?",
                        c.usuario()))
                .isEqualTo(1);
    }

    private void presentarYRechazarDescargo(Caso c) {
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "Pague por otro medio", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), false, "El comprobante no coincide"),
                ComoElServicio.operador(c.gestor())));
    }

    @Test
    @DisplayName(
            "Dado un incumplimiento sin descargo · Cuando el reloj pasa del plazo de descargo vigente al plazo vencido · Entonces no se restringe antes de vencer y sí después")
    void sinDescargo() {
        Caso c = caso();

        noSePuedeRestringir(c);
        RELOJ.desplazar(PLAZO_DE_DESCARGO.minusHours(1));
        noSePuedeRestringir(c);

        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusHours(1));
        seRestringe(c);
    }

    @Test
    @DisplayName(
            "Dado un descargo presentado y sin resolver · Cuando pasa el plazo de descargo · Entonces no se restringe a nadie")
    void descargoSinResolver() {
        Caso c = caso();
        transaccion.execute(
                t -> expedienteCU.presentarDescargo(new EntradaDescargo(c.expedienteId(), "Ya pague", "[]"), c.suyo()));

        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusDays(30));

        noSePuedeRestringir(c);
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado · Cuando el reloj pasa del plazo de apelación vigente al plazo vencido · Entonces no se restringe antes de vencer y sí después")
    void descargoRechazado() {
        Caso c = caso();
        presentarYRechazarDescargo(c); // el descargo se resuelve con el reloj real (CU-25), el plazo corre desde ahi

        RELOJ.desplazar(PLAZO_DE_APELACION.minusHours(1));
        noSePuedeRestringir(c);

        RELOJ.desplazar(PLAZO_DE_APELACION.plusHours(1));
        seRestringe(c);
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado y apelado · Cuando pasan todos los plazos con la apelación abierta · Entonces no se restringe a nadie")
    void apelacionAbierta() {
        Caso c = caso();
        presentarYRechazarDescargo(c);
        RELOJ.desplazar(Duration.ofDays(2));

        var apelacion = transaccion.execute(
                t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "El banco demoro el abono"), c.suyo()));
        assertThat(apelacion.esNueva()).isTrue();

        RELOJ.desplazar(Duration.ofDays(60));
        noSePuedeRestringir(c);
    }

    @Test
    @DisplayName(
            "Dada una apelación aceptada por otra persona · Cuando se intenta restringir · Entonces el expediente queda subsanado y no se restringe nunca")
    void apelacionAceptada() {
        Caso c = caso();
        presentarYRechazarDescargo(c);
        RELOJ.desplazar(Duration.ofDays(2));
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Error"), c.suyo()));

        ContextoSesion otro = contextoDe(fixtura.usuario());
        var salida = transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), true, "Asiste razon"),
                ComoElServicio.operador(otro)));
        assertThat(salida.estadoDelExpediente()).isEqualTo("SUBSANADO");

        RELOJ.desplazar(Duration.ofDays(90));
        noSePuedeRestringir(c);
    }

    @Test
    @DisplayName(
            "Dada una apelación rechazada por otra persona · Cuando se restringe al deudor · Entonces la restricción se crea y la sanción queda firme con su fecha")
    void apelacionRechazada() {
        Caso c = caso();
        presentarYRechazarDescargo(c);
        RELOJ.desplazar(Duration.ofDays(2));
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Error"), c.suyo()));

        ContextoSesion otro = contextoDe(fixtura.usuario());
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), false, "No hay prueba nueva"),
                ComoElServicio.operador(otro)));

        seRestringe(c);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.sancion WHERE registro_id = ? AND estado = 'FIRME'
                        AND firme_en IS NOT NULL
                        """,
                        c.expedienteId()))
                .isEqualTo(1);
    }
}
