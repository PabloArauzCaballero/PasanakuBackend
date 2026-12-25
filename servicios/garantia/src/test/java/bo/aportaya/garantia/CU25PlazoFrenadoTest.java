package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-22 · el freno a la vez que una restriccion, a la vista de Cumplimiento y con la cuota vencida estando suspendida. */
class CU25PlazoFrenadoTest extends BaseDeCuentaBloqueada {

    @Test
    @DisplayName(
            "Dada una restriccion que se escribe a la vez que llega el bloqueo de la cuenta · Cuando el plazo corria durante el bloqueo · Entonces la restriccion se levanta con su motivo")
    void aLaVez() throws Exception {
        Caso c = conPlazoCorriendo();
        CountDownLatch escrita = new CountDownLatch(1);
        CountDownLatch confirmar = new CountDownLatch(1);
        OffsetDateTime alMes = ahora().plus(UN_MES);
        var restriccion = CompletableFuture.runAsync(() -> transaccionDelDueno.execute(t -> {
            dslFixtura.execute(RESTRINGIR, c.usuario(), c.expedienteId(), alMes.toString());
            escrita.countDown();
            return esperar(confirmar);
        }));
        esperar(escrita);
        var bloqueo =
                CompletableFuture.runAsync(() -> llega(c, Acceso.NINGUNO, Duration.ofDays(1), UN_MES.plusHours(1)));
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (contar("SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") == 0) {
            assertThat(bloqueo).as("no espero a la restriccion").isNotDone();
            assertThat(System.nanoTime()).isLessThan(hasta);
            Thread.onSpinWait();
        }
        confirmar.countDown();
        restriccion.get(20, TimeUnit.SECONDS);
        bloqueo.get(20, TimeUnit.SECONDS);

        assertThat(restriccionesVivas(c)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE registro_origen_id = ? AND retirado_por IS NULL AND motivo_retiro LIKE 'R-GAR-22: %'",
                        c.expedienteId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta bloqueada con el plazo frenado · Cuando Cumplimiento mira los expedientes sin aviso · Entonces lo ve con desde cuando y cuantas veces, no se avisa solo y pedirlo a mano explica que hay que esperar")
    void quedaALaVista() {
        Caso c = conPlazoCorriendo();
        cambia(c, Acceso.NINGUNO, Duration.ofHours(1));
        cambia(c, Acceso.COMPLETO, Duration.ofHours(2));
        cambia(c, Acceso.NINGUNO, Duration.ofHours(3));
        Duration despues = Duration.ofDays(4);

        var fila = lista(c, despues);
        assertThat(fila.frenadoDesde()).isPresent();
        assertThat(fila.frenadoPor()).contains("SIN_ACCESO");
        assertThat(fila.vecesFrenado()).isEqualTo(2);
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        avisos(Duration.ofHours(9)).correr(ctx);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload::jsonb->>'expedienteId' = ?",
                        c.expedienteId().toString()))
                .as("la apertura y la primera vuelta")
                .isEqualTo(2);
        assertThatThrownBy(() -> avisos(despues).aPedido(c.expedienteId(), ComoElServicio.operador(c.gestor())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU25-15"));

        cambia(c, Acceso.COMPLETO, Duration.ofDays(5));
        assertThat(lista(c, Duration.ofDays(9)).frenadoDesde()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dada una cuota que vencio con la cuenta suspendida · Cuando pasa la fecha limite o se rechaza su apelacion · Entonces queda retenida y a la vista de Cumplimiento, y corre entera cuando la cuenta vuelve")
    void vencioSuspendida() {
        // La cuota de estos casos vencio 30 dias antes de abrirse el expediente.
        Caso retenida = sinAviso();
        Caso suspendidaDespues = sinAviso();
        cambia(retenida, Acceso.RESTRINGIDO, Duration.ofDays(-40));
        cambia(suspendidaDespues, Acceso.RESTRINGIDO, Duration.ofDays(-20));
        for (Caso c : java.util.List.of(retenida, suspendidaDespues)) {
            registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        }
        assertThat(situacion(suspendidaDespues, UN_MES)).isEqualTo(Situacion.FIRME);
        assertThat(situacion(retenida, UN_MES)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        var fila = lista(retenida, Duration.ofDays(4));
        assertThat(fila.frenadoPor()).contains("SIN_PODER_PAGAR");
        assertThat(fila.frenadoDesde()).isPresent();

        // Puede defenderse, pero ni una apelacion rechazada la deja firme mientras siga suspendida.
        rechazarElDescargo(retenida);
        transaccion.execute(
                t -> apelacionCU.apelar(new EntradaApelacion(retenida.expedienteId(), "Falta algo"), retenida.suyo()));
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(retenida.expedienteId(), false, "Se mantiene"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        assertThat(situacion(retenida, UN_MES)).isNotEqualTo(Situacion.FIRME);
        String alMes = ahora().plus(UN_MES).toString();
        assertThat(rechazaLaBase(RESTRINGIR, retenida.usuario(), retenida.expedienteId(), alMes))
                .contains("R-GAR-22");

        cambia(retenida, Acceso.COMPLETO, Duration.ofDays(20));
        assertThat(situacion(retenida, UN_MES)).as("ya se le resolvio todo").isEqualTo(Situacion.FIRME);
        assertThat(rechazaLaBase(RESTRINGIR, retenida.usuario(), retenida.expedienteId(), alMes))
                .isEmpty();

        Caso sinResponder = sinAviso();
        cambia(sinResponder, Acceso.RESTRINGIDO, Duration.ofDays(-40));
        registrar(aviso(sinResponder, Tipo.DESCARGO_HABILITADO, ahora()));
        cambia(sinResponder, Acceso.COMPLETO, Duration.ofDays(20));
        assertThat(avisosPorVolver(sinResponder, "garantia.incumplimiento_declarado"))
                .isEqualTo(1);
        assertThat(situacion(sinResponder, UN_MES)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
    }
}
