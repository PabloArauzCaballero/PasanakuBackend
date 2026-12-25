package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A quien ya pago no se le abre un expediente, aunque el aviso de mora llegue dias tarde. Contra PostgreSQL real y con el rol
 * del servicio; {@code aportes} es un doble de su puerto, que en cada prueba contesta distinto en cada pregunta (regla 65).
 */
class CU25ExpedienteDeQuienYaPagoTest extends BaseDeGarantia {

    private static final DataSource SERVICIO = ComoElServicio.conRol("svc_garantia");
    private static final TransactionTemplate COMO_SERVICIO =
            new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));
    private static final Datos DATOS =
            new Datos(DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES));

    private interface Respuesta extends Function<CuotaEnMora, ObligacionesEnMora.Resultado> {}

    /** Lo que contesta aportes, una respuesta por pregunta. Preguntar de mas hace fallar la prueba. */
    private static ObligacionesEnMora contesta(CuotaEnMora c, Respuesta... respuestas) {
        var cola = new ArrayDeque<>(List.of(respuestas));
        return id -> cola.pop().apply(c);
    }

    private static ObligacionesEnMora.Resultado debe(CuotaEnMora c) {
        return deuda(c, "500.00", 3);
    }

    private static ObligacionesEnMora.Resultado pagada(CuotaEnMora c) {
        return deuda(c, "0.00", 3);
    }

    private static ObligacionesEnMora.Resultado caido(CuotaEnMora c) {
        return ObligacionesEnMora.Resultado.sinRespuesta();
    }

    private record Caso(UUID usuario, CuotaEnMora aviso) {}

    private static Caso caso() {
        return caso(fixtura.usuario());
    }

    private static Caso caso(UUID usuario) {
        var e = fixtura.escenario(usuario);
        return new Caso(
                usuario,
                new CuotaEnMora(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        e.obligacionId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.participanteId(),
                        Dinero.de("800.00", Moneda.BOB),
                        1));
    }

    private static Resultado procesar(Caso c, ObligacionesEnMora aportes) {
        var apertura = aperturaDelExpediente(DATOS);
        return new ExpedientePorCuotaEnMora(p -> Optional.of(c.usuario()), aportes, enTransaccion(apertura))
                .procesar(c.aviso());
    }

    /** Cada paso en su transaccion, como con {@code @Transactional}: las preguntas a aportes quedan afuera. */
    private static bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente enTransaccion(
            bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente real) {
        var fabrica = new org.springframework.aop.framework.ProxyFactory(real);
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice((org.aopalliance.intercept.MethodInterceptor) llamada -> COMO_SERVICIO.execute(t -> {
            try {
                return llamada.proceed();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }));
        return (bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente) fabrica.getProxy();
    }

    private static List<String> historia(Caso c) {
        return dslFixtura
                .fetch(
                        """
                        SELECT h.estado_nuevo FROM garantia.registro_incumplimiento r
                          JOIN garantia.historial_estado_incumplimiento h ON h.registro_id = r.id
                         WHERE r.obligacion_id = ? ORDER BY h.fecha_hora, h.estado_nuevo DESC
                        """,
                        c.aviso().obligacionId())
                .getValues("estado_nuevo", String.class);
    }

    private static int avisos(Caso c, String tipo) {
        return dslFixtura.fetchCount(dslFixtura
                .selectFrom("garantia.evento_dominio")
                .where(
                        "tipo = ? AND payload->>'obligacionId' = ?",
                        tipo,
                        c.aviso().obligacionId().toString()));
    }

    private static int previos(UUID usuario) {
        return new ExpedienteRepositorio().expedientesPreviosDe(dslFixtura, usuario);
    }

    @Test
    @DisplayName(
            "rechaza abrir si la cuota ya se pago antes de procesar el aviso: ningun expediente y queda dicho por que")
    void pagadaAntes() {
        var c = caso();
        assertThat(procesar(c, contesta(c.aviso(), CU25ExpedienteDeQuienYaPagoTest::pagada)))
                .isEqualTo(Resultado.SIN_DEUDA);
        assertThat(historia(c)).isEmpty();
        assertThat(avisos(c, "garantia.expediente_no_abierto")).isEqualTo(1);
        // Repetido: ni vuelve a preguntar ni deja otra constancia.
        assertThat(procesar(c, contesta(c.aviso()))).isEqualTo(Resultado.DUPLICADO);
        assertThat(avisos(c, "garantia.expediente_no_abierto")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza abrir con saldo pero sin dias de mora (cuota reprogramada): no se supone mora")
    void sinDiasDeMora() {
        var c = caso();
        assertThat(procesar(c, contesta(c.aviso(), x -> deuda(x, "500.00", 0)))).isEqualTo(Resultado.SIN_DEUDA);
        assertThat(historia(c)).isEmpty();
    }

    @Test
    @DisplayName("cuadre: con deuda de verdad abre con el saldo y los dias de HOY, no con los del aviso")
    void conDeuda() {
        var c = caso();
        assertThat(procesar(
                        c,
                        contesta(
                                c.aviso(),
                                CU25ExpedienteDeQuienYaPagoTest::debe,
                                CU25ExpedienteDeQuienYaPagoTest::debe)))
                .isEqualTo(Resultado.ABIERTO);
        assertThat(historia(c)).containsExactly("NOTIFICADO");
        var r = dslFixtura.fetchSingle(
                "SELECT monto_involucrado::text, dias_mora_al_detectar::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                c.aviso().obligacionId());
        assertThat(r.get(0)).isEqualTo("500.00");
        assertThat(r.get(1)).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "compensa: si el pago entra entre la pregunta y la apertura, el expediente se anula solo y no cuenta como"
                    + " reincidencia")
    void pagadaEnElMedio() {
        var c = caso();
        assertThat(procesar(
                        c,
                        contesta(
                                c.aviso(),
                                CU25ExpedienteDeQuienYaPagoTest::debe,
                                CU25ExpedienteDeQuienYaPagoTest::pagada)))
                .isEqualTo(Resultado.ANULADO);
        assertThat(historia(c)).containsExactly("NOTIFICADO", "ANULADO_POR_ERROR");
        assertThat(avisos(c, "garantia.incumplimiento_anulado")).isEqualTo(1);
        assertThat(previos(c.usuario())).isZero();
        // Otro incumplimiento, este si real: es el primero de la persona, no una reincidencia.
        var otro = caso(c.usuario());
        procesar(
                otro,
                contesta(otro.aviso(), CU25ExpedienteDeQuienYaPagoTest::debe, CU25ExpedienteDeQuienYaPagoTest::debe));
        assertThat(previos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza suponer mora si aportes no contesta: no abre ni marca el aviso, y el reintento decide con la respuesta")
    void duenoCaidoAntes() {
        var c = caso();
        assertThatThrownBy(() -> procesar(c, contesta(c.aviso(), CU25ExpedienteDeQuienYaPagoTest::caido)))
                .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(historia(c)).isEmpty();
        assertThat(procesar(c, contesta(c.aviso(), CU25ExpedienteDeQuienYaPagoTest::pagada)))
                .isEqualTo(Resultado.SIN_DEUDA);
        assertThat(historia(c)).isEmpty();
    }

    @Test
    @DisplayName("reintento: si aportes se cae DESPUES de abrir, la revision queda pendiente y el reintento la termina")
    void duenoCaidoDespues() {
        var c = caso();
        assertThatThrownBy(() -> procesar(
                        c,
                        contesta(
                                c.aviso(),
                                CU25ExpedienteDeQuienYaPagoTest::debe,
                                CU25ExpedienteDeQuienYaPagoTest::caido)))
                .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(historia(c)).containsExactly("NOTIFICADO");
        assertThat(procesar(c, contesta(c.aviso(), CU25ExpedienteDeQuienYaPagoTest::pagada)))
                .isEqualTo(Resultado.ANULADO);
        assertThat(historia(c)).containsExactly("NOTIFICADO", "ANULADO_POR_ERROR");
    }

    @Test
    @DisplayName(
            "evento duplicado: releer un aviso viejo de quien pago TARDE no le anula el expediente ni pregunta de nuevo")
    void avisoViejoReleido() {
        var c = caso();
        procesar(c, contesta(c.aviso(), CU25ExpedienteDeQuienYaPagoTest::debe, CU25ExpedienteDeQuienYaPagoTest::debe));
        assertThat(procesar(c, contesta(c.aviso()))).isEqualTo(Resultado.DUPLICADO);
        assertThat(historia(c)).containsExactly("NOTIFICADO");

        // Un aviso consumido antes de que existiera la revision (sin la marca de «por revisar») tampoco se toca.
        var viejo = caso();
        dslFixtura.execute(
                "INSERT INTO garantia.evento_consumido (id_evento, consumidor) VALUES (?, 'garantia.cuotas-en-mora')",
                viejo.aviso().eventoId());
        assertThat(procesar(viejo, contesta(viejo.aviso()))).isEqualTo(Resultado.DUPLICADO);
    }

    @Test
    @DisplayName("rechaza un aviso que no coincide con la cuota de aportes (otra persona, o no existe): no abre nada")
    void cuotaQueNoCoincide() {
        var c = caso();
        var ajena = caso();
        for (Respuesta respuesta :
                List.<Respuesta>of(x -> debe(ajena.aviso()), x -> ObligacionesEnMora.Resultado.noExiste())) {
            assertThatThrownBy(() -> procesar(c, contesta(c.aviso(), respuesta)))
                    .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        }
        assertThat(historia(c)).isEmpty();
    }
}
