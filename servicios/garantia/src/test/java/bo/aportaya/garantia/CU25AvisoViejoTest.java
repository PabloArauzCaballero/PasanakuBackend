package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 · Condicion 124: garantia puede leer un aviso de mora de hace dias. Pregunta cuanto se debe hoy antes de acusar a
 * nadie. PostgreSQL real con el rol del servicio; aportes es un doble de su puerto (regla 65).
 */
class CU25AvisoViejoTest extends BaseDeGarantia {

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Aportes confirma lo mismo que dice el aviso. */
    static ObligacionesEnMora seDebe(CuotaEnMora c) {
        return debiendo(c, c.montoPendiente());
    }

    private static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo) {
        return debiendo(
                c,
                saldo,
                bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy().minusDays(1));
    }

    private static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo, java.time.LocalDate finDeGracia) {
        return id -> ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                id,
                c.grupoId(),
                c.periodoId(),
                c.cupoId(),
                c.participanteId(),
                saldo,
                c.diasMora(),
                finDeGracia,
                false));
    }

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1,
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
    }

    private Resultado procesar(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        var apertura = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            p -> Optional.of(c.usuario()),
                            aportes,
                            apertura,
                            bo.aportaya.plataforma.dominio.Reloj.delSistema())
                    .procesar(cuota);
        });
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    private int avisos(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?",
                usuario.toString());
    }

    @Test
    @DisplayName("rechaza abrir un expediente por una cuota que ya se pagó: el aviso era viejo, y nadie queda acusado")
    void yaSePago() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.cero(Moneda.BOB)))).isEqualTo(Resultado.YA_NO_SE_DEBE);
        assertThat(procesar(cuota, c, id -> ObligacionesEnMora.Resultado.noExiste()))
                .isEqualTo(Resultado.YA_NO_SE_DEBE);

        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza abrir mientras la gracia corre, tambien su ultimo dia: se reintenta y se abre al dia siguiente")
    void laGraciaNoTermino() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var hoy = bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy();

        for (var fin : new java.time.LocalDate[] {hoy, hoy.plusDays(1)}) {
            assertThatThrownBy(() -> procesar(cuota, c, debiendo(cuota, cuota.montoPendiente(), fin)))
                    .isInstanceOf(ExpedientePorCuotaEnMora.GraciaEnCurso.class);
        }
        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();

        assertThat(procesar(cuota, c, debiendo(cuota, cuota.montoPendiente(), hoy.minusDays(1))))
                .isEqualTo(Resultado.ABIERTO);
    }

    @Test
    @DisplayName("reintento: si aportes no contesta no se abre nada; cuando contesta, se abre por lo que falta hoy")
    void aportesNoContesta() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThatThrownBy(() -> procesar(cuota, c, id -> ObligacionesEnMora.Resultado.sinRespuesta()))
                .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(expedientes(cuota.obligacionId())).isZero();

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.de("120.00", Moneda.BOB))))
                .isEqualTo(Resultado.ABIERTO);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT monto_involucrado::text FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                cuota.obligacionId())
                        .get(0, String.class))
                .isEqualTo("120.00");
    }

    @Test
    @DisplayName("rechaza anotar los días del aviso: con uno de hace cinco días, el expediente dice los de hoy")
    void losDiasDeMoraSonLosDeHoy() {
        var c = caso();
        var hoy = cuota(c, UUID.randomUUID());
        var vieja = new CuotaEnMora(
                hoy.eventoId(),
                hoy.correlationId(),
                hoy.obligacionId(),
                hoy.grupoId(),
                hoy.periodoId(),
                hoy.cupoId(),
                hoy.participanteId(),
                hoy.montoPendiente(),
                1,
                hoy.avisadaEn().minusDays(5));

        assertThat(procesar(vieja, c, seDebe(vieja))).isEqualTo(Resultado.ABIERTO);

        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT dias_mora_al_detectar || '/' || dias_mora_actuales FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                vieja.obligacionId())
                        .get(0, String.class))
                .isEqualTo("6/6");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evidencia_incumplimiento e
                          JOIN garantia.registro_incumplimiento r ON r.id = e.registro_id
                         WHERE r.obligacion_id = ? AND e.descripcion LIKE '%Pasaron 6 días %'""",
                        vieja.obligacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "compensa: si el pago entra entre la pregunta y la apertura, el expediente queda anulado y no es reincidencia")
    void pagadaEnElMedio() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        ObligacionesEnMora pagaEnElMedio = id -> debiendo(
                        cuota, respuestas.getAndIncrement() == 0 ? cuota.montoPendiente() : Dinero.cero(Moneda.BOB))
                .de(id);

        assertThat(procesar(cuota, c, pagaEnElMedio)).isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
        assertThat(avisos(c.usuario())).as("nunca se le dijo que debía").isZero();
        assertThat(contarPrevios(c.usuario())).as("no cuenta como antecedente").isZero();

        assertThat(procesar(cuota, c, pagaEnElMedio)).isEqualTo(Resultado.DUPLICADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: si aportes se cae después de abrir, la revisión queda pendiente y el reintento la termina")
    void seCaeDespuesDeAbrir() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        var fallo = org.assertj.core.api.Assertions.catchThrowable(() -> enDosTransacciones(
                cuota,
                c,
                id -> respuestas.getAndIncrement() == 0
                        ? seDebe(cuota).de(id)
                        : ObligacionesEnMora.Resultado.sinRespuesta()));
        assertThat(fallo).isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario()))
                .as("sin confirmar la deuda no se le avisa")
                .isZero();

        assertThat(enDosTransacciones(cuota, c, debiendo(cuota, Dinero.cero(Moneda.BOB))))
                .isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "evento duplicado: releer el aviso de quien pagó tarde no le anula el expediente ni vuelve a preguntar")
    void releerNoAnula() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        assertThat(procesar(cuota, c, seDebe(cuota))).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota, c, id -> {
                    throw new AssertionError("no se vuelve a preguntar");
                }))
                .isEqualTo(Resultado.DUPLICADO);
        assertThat(anulados(cuota)).isZero();
    }

    @Test
    @DisplayName("compensa: si a la cuota se le corre la fecha mientras se abre, el expediente queda anulado")
    void reprogramadaEnElMedio() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var hoy = bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy();
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();

        assertThat(procesar(cuota, c, id -> debiendo(
                                cuota,
                                cuota.montoPendiente(),
                                respuestas.getAndIncrement() == 0 ? hoy.minusDays(1) : hoy.plusDays(10))
                        .de(id)))
                .isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: si aportes vuelve y la deuda sigue, el aviso a la persona sale una sola vez")
    void seConfirmaEnElReintento() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        org.assertj.core.api.Assertions.catchThrowable(() -> enDosTransacciones(
                cuota,
                c,
                id -> respuestas.getAndIncrement() == 0
                        ? seDebe(cuota).de(id)
                        : ObligacionesEnMora.Resultado.sinRespuesta()));

        assertThat(enDosTransacciones(cuota, c, seDebe(cuota))).isEqualTo(Resultado.ABIERTO);
        assertThat(enDosTransacciones(cuota, c, seDebe(cuota))).isEqualTo(Resultado.DUPLICADO);

        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    private int anulados(CuotaEnMora cuota) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.historial_estado_incumplimiento h
                  JOIN garantia.registro_incumplimiento r ON r.id = h.registro_id
                 WHERE r.obligacion_id = ? AND h.estado_nuevo = 'ANULADO_POR_ERROR'""",
                cuota.obligacionId());
    }

    private int contarPrevios(UUID usuario) {
        return new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio()
                .expedientesPreviosDe(dslFixtura, usuario);
    }

    /** Como en el servicio: cada paso confirma lo suyo, y un fallo de aportes no deshace lo ya abierto. */
    private Resultado enDosTransacciones(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        var real = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        var apertura = org.mockito.Mockito.mock(
                AperturaAutomaticaDelExpediente.class,
                llamada -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    try {
                        return llamada.getMethod().invoke(real, llamada.getArguments());
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
        return new ExpedientePorCuotaEnMora(
                        p -> Optional.of(c.usuario()),
                        aportes,
                        apertura,
                        bo.aportaya.plataforma.dominio.Reloj.delSistema())
                .procesar(cuota);
    }
}
