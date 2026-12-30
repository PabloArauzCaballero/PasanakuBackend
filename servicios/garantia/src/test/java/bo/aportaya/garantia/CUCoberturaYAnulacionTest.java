package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * Cobertura y anulacion del mismo expediente, contra PostgreSQL real con el rol {@code svc_garantia}: el fondo paga solo
 * por expedientes abiertos, en cualquier orden de llegada. Datos SINTETICOS.
 */
class CUCoberturaYAnulacionTest extends BaseDeCoberturaYAnulacion {

    @Test
    @DisplayName("un expediente anulado no se cubre: fondo, cobertura y deuda quedan como estaban")
    void anuladoNoSeCubre() {
        var p = proponer(caso("1000.00"));
        confirmar(p);

        assertThat(cubrir(cuota(p.caso(), "500.00", 1))).isEqualTo(Resultado.EXPEDIENTE_TERMINADO);

        sinDinero(p.caso());
    }

    @Test
    @DisplayName("un expediente terminado por descargo aceptado no se cubre")
    void terminadoNoSeCubre() {
        var c = caso("1000.00");
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(c.registro(), "Pague por otro medio", "[]"), contextoDe(c.usuario())));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(c.registro(), true, "El comprobante coincide"), operador()));

        assertThat(cubrir(cuota(c, "500.00", 1))).isEqualTo(Resultado.EXPEDIENTE_TERMINADO);

        sinDinero(c);
    }

    @Test
    @DisplayName("si la anulacion llega primero, la cobertura espera su candado y despues no cubre")
    void primeroAnular() throws Exception {
        var p = proponer(caso("1000.00"));

        var cobertura = mientras(
                () -> anulacion.confirmar(p.caso().registro(), p.propuesta(), p.evidencia(), p.quienConfirma()),
                () -> servicio().cubrir(cuota(p.caso(), "500.00", 1)));

        assertThat(cobertura.get(20, TimeUnit.SECONDS)).isEqualTo(Resultado.EXPEDIENTE_TERMINADO);
        assertThat(anulado(p.caso())).isTrue();
        sinDinero(p.caso());
    }

    @Test
    @DisplayName("si la cobertura llega primero, la anulacion espera su candado y se rechaza por dinero ya movido")
    void primeroCubrir() throws Exception {
        var p = proponer(caso("1000.00"));

        var anular = mientras(
                () -> servicio().cubrir(cuota(p.caso(), "500.00", 1)),
                () -> anulacion.confirmar(p.caso().registro(), p.propuesta(), p.evidencia(), p.quienConfirma()));

        assertThatThrownBy(() -> anular.get(20, TimeUnit.SECONDS))
                .cause()
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU25-23"));
        assertThat(anulado(p.caso())).isFalse();
        assertThat(saldo(p.caso())).isEqualByComparingTo("500.00");
        assertThat(movimientos(p.caso())).isEqualTo(1);
    }

    @RepeatedTest(10)
    @DisplayName("anular y cubrir a la vez: o queda anulado sin dinero movido, o queda cubierto sin anular")
    void aLaVez() throws Exception {
        var p = proponer(caso("1000.00"));
        var salida = new CountDownLatch(1);
        var anular = CompletableFuture.supplyAsync(
                () -> {
                    esperar(salida);
                    return confirmar(p);
                },
                hilos);
        var cobertura = CompletableFuture.supplyAsync(
                () -> {
                    esperar(salida);
                    return cubrir(cuota(p.caso(), "500.00", 1));
                },
                hilos);
        salida.countDown();

        Resultado resultado = cobertura.get(20, TimeUnit.SECONDS);
        var falla = anular.handle((estado, error) -> error).get(20, TimeUnit.SECONDS);

        if (anulado(p.caso())) {
            assertThat(falla).isNull();
            assertThat(resultado).isEqualTo(Resultado.EXPEDIENTE_TERMINADO);
            sinDinero(p.caso());
        } else {
            assertThat(falla).hasCauseInstanceOf(ErrorDeNegocio.class);
            assertThat(resultado).isEqualTo(Resultado.CUBIERTA);
            assertThat(movimientos(p.caso())).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("la cuota que quedo sin saldo y cambio de expediente se cubre a nombre del expediente abierto")
    void reemplazoTrasSinSaldo() {
        var c = caso("100.00");
        assertThat(cubrir(cuota(c, "500.00", 1))).isEqualTo(Resultado.SIN_SALDO);
        anularPorErrorNuestro(c);
        UUID nuevo = declararOtraVez(c);
        dslFixtura.execute("UPDATE garantia.fondo_garantia SET saldo_disponible = 900.00 WHERE id = ?", c.fondo());
        var q = cuota(c, "500.00", 1);

        assertThat(cubrir(new CuotaImpaga(
                        q.grupoId(),
                        nuevo,
                        q.obligacionId(),
                        q.periodoId(),
                        q.participanteId(),
                        q.usuarioId(),
                        q.monto(),
                        q.finDeGracia(),
                        q.correlationId())))
                .isEqualTo(Resultado.CUBIERTA);

        assertThat(contar("SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE registro_id = ?", c.registro()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE registro_id = ? AND estado = 'APLICADA'",
                        nuevo))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", nuevo))
                .isEqualTo(1);
    }
}
