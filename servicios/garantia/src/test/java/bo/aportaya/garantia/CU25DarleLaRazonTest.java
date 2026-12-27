package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Reglas 91.4 y 96.3 · el descargo contra la restriccion: quien entra en plazo gana, y darle la razon la levanta. */
class CU25DarleLaRazonTest extends BaseDeExpediente {

    private void presentar(Caso c) {
        transaccion.execute(t ->
                expedienteSinAvisoCU.presentarDescargo(new EntradaDescargo(c.expedienteId(), "Pague", "[]"), c.suyo()));
    }

    private String resolver(Caso c, boolean aceptado) {
        return transaccion
                .execute(t -> expedienteSinAvisoCU.resolverDescargo(
                        new EntradaResolucion(c.expedienteId(), aceptado, "Revisado"),
                        ComoElServicio.operador(c.gestor())))
                .estadoDelExpediente();
    }

    private int restriccionesVivas(Caso c) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ? AND retirado_en IS NULL",
                c.usuario());
    }

    private void quedoLevantada(UUID restriccion, String porQue) {
        var fila = dslFixtura.fetchOne(
                "SELECT retirado_en, retirado_por, motivo_retiro FROM garantia.lista_restriccion_interna WHERE id = ?",
                restriccion);
        assertThat(fila.get("retirado_en")).isNotNull();
        assertThat(fila.get("retirado_por")).isNotNull();
        assertThat(fila.get("motivo_retiro", String.class)).startsWith(porQue).contains("EXP-");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                           AND payload->>'usuarioId' = (SELECT usuario_id::text FROM garantia.lista_restriccion_interna
                                                         WHERE id = agregado_id)
                        """,
                        restriccion))
                .isEqualTo(1);
    }

    private void cerrarPorPago(Caso c) {
        transaccion.execute(
                t -> new Datos(dsl).conContexto(ComoElServicio.operador(c.gestor()), d -> new ExpedienteRepositorio()
                        .registrarTransicion(
                                d,
                                c.expedienteId(),
                                "NOTIFICADO",
                                "SUBSANADO",
                                "Pago",
                                null,
                                c.gestor().usuarioId(),
                                false,
                                ahora())));
    }

    @Test
    @DisplayName(
            "Dado un descargo presentado en plazo y todavia sin confirmar · Cuando a la vez se intenta restringir a la persona · Entonces la restriccion espera, ve el descargo y no se aplica")
    void descargoContraRestriccion() throws Exception {
        Caso c = sinAviso();
        registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        RELOJ.desplazar(Duration.ofDays(30)); // para CU-27 el plazo ya paso; el descargo entro antes
        var escrito = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);
        var descargo = CompletableFuture.runAsync(() -> transaccion.execute(t -> {
            expedienteSinAvisoCU.presentarDescargo(new EntradaDescargo(c.expedienteId(), "A tiempo", "[]"), c.suyo());
            escrito.countDown();
            esperar(confirmar);
            return null;
        }));
        esperar(escrito);
        var restriccion = CompletableFuture.runAsync(() -> restringir(c));
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (contar("SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") == 0) {
            assertThat(restriccion).as("no espero al descargo").isNotDone();
            assertThat(System.nanoTime()).isLessThan(hasta);
            Thread.onSpinWait();
        }
        confirmar.countDown();
        descargo.get(20, TimeUnit.SECONDS);

        assertThatThrownBy(() -> restriccion.get(20, TimeUnit.SECONDS))
                .hasCauseInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavia no esta firme");
        assertThat(restriccionesVivas(c)).isZero();
        // Y si alguien escribiera sin pasar por el caso de uso, la base tampoco la deja.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO garantia.lista_restriccion_interna
                            (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
                        VALUES (?, ?, 'Directo', 'LIMITADO', 300.00, now() + interval '1 year')
                        """,
                        c.usuario(),
                        c.expedienteId()))
                .contains("R-GAR-21");
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName(
            "Dada una persona restringida antes de que constara su aviso · Cuando se acepta su descargo · Entonces la restriccion se levanta en la misma operacion, con motivo y evento")
    void descargoAceptado() {
        Caso c = sinAviso();
        UUID restriccion = restriccionDeAntes(c);
        UUID otraDelMismo = restriccionDeAntes(c);
        presentar(c);

        assertThat(resolver(c, true)).isEqualTo("SUBSANADO");

        quedoLevantada(restriccion, "Se acepto el descargo");
        quedoLevantada(otraDelMismo, "Se acepto el descargo");
        assertThat(restriccionesVivas(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una persona restringida con el descargo rechazado · Cuando otra persona acepta su apelacion · Entonces la restriccion se levanta en la misma operacion, con motivo y evento")
    void apelacionAceptada() {
        Caso c = sinAviso();
        UUID restriccion = restriccionDeAntes(c);
        presentar(c);
        resolver(c, false);
        assertThat(restriccionesVivas(c)).as("rechazar no la levanta").isEqualTo(1);
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Falta algo"), c.suyo()));

        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), true, "Asiste razon"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));

        quedoLevantada(restriccion, "Se acepto la apelacion");
    }

    @Test
    @DisplayName(
            "Dado un expediente ya cerrado · Cuando la persona presenta un descargo o se le rechaza uno anterior · Entonces el expediente sigue cerrado y no vuelve a cobranza")
    void expedienteCerrado() {
        Caso sinDescargo = sinAviso();
        cerrarPorPago(sinDescargo);
        assertThatThrownBy(() -> presentar(sinDescargo)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU25-06"));

        Caso conDescargo = sinAviso();
        presentar(conDescargo);
        cerrarPorPago(conDescargo);
        assertThat(resolver(conDescargo, false)).isEqualTo("SUBSANADO");
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.historial_estado_incumplimiento WHERE registro_id = ? AND estado_nuevo = 'EN_GESTION_COBRANZA'",
                        conDescargo.expedienteId()))
                .isZero();
    }
}
