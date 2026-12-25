package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19 R19-02 · P-16 «la cuota impaga pasa a EN_MORA y sigue el debido proceso»: {@code garantia} abre solo el
 * expediente de CU-25 cuando {@code aportes} publica {@code aportes.cuota_en_mora}. Postgres real con el rol de
 * produccion {@code svc_garantia}; datos sinteticos.
 *
 * <p><b>Contra un doble</b> (regla 65): el titular del participante lo afirma {@code grupos}, que todavia no expone la
 * operacion. {@link TitularDelParticipante} es aca una lambda: correcto (resuelve), limite (duplicados, otro id, expediente
 * manual previo, concurrencia) e invalido (no resuelve). Lo que falta contra el colaborador real esta en el REPORTE.
 */
class CU25ExpedienteAutomaticoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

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

    /** Como lo corre el consumidor, con el rol real, el titular que diga el doble y aportes confirmando la deuda. */
    private Resultado procesar(CuotaEnMora cuota, TitularDelParticipante titular) {
        var apertura = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            titular,
                            CU25AvisoViejoTest.seDebe(cuota),
                            apertura,
                            bo.aportaya.plataforma.dominio.Reloj.delSistema())
                    .procesar(cuota);
        });
    }

    private static TitularDelParticipante resuelve(UUID usuario) {
        return participanteId -> Optional.of(usuario);
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    private int avisos(UUID usuario) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?
                """,
                usuario.toString());
    }

    @Test
    @DisplayName(
            "Dada una cuota en mora publicada por aportes · Cuando garantia la procesa · Entonces abre un expediente "
                    + "NOTIFICADO con origen AUTOMATICO_VENCIMIENTO, plazo de descargo y evidencia, marcado automatico y sin "
                    + "ninguna sancion")
    void abreElExpedienteSinSancionar() {
        var c = caso();
        assertThat(procesar(cuota(c, UUID.randomUUID()), resuelve(c.usuario()))).isEqualTo(Resultado.ABIERTO);

        var r = dslFixtura.fetchOne(
                """
                SELECT id, origen_deteccion, estado, usuario_id, reportado_por IS NULL AS sin_actor, dias_mora_al_detectar,
                       monto_involucrado::text AS monto,
                       notificado_en, fecha_limite_subsanacion AS plazo
                  FROM garantia.registro_incumplimiento WHERE obligacion_id = ?
                """,
                c.escenario().obligacionId());
        UUID expediente = r.get("id", UUID.class);
        assertThat(r.get("origen_deteccion", String.class)).isEqualTo("AUTOMATICO_VENCIMIENTO");
        assertThat(r.get("estado", String.class)).isEqualTo("NOTIFICADO");
        assertThat(r.get("usuario_id", UUID.class)).isEqualTo(c.usuario());
        assertThat(r.get("sin_actor", Boolean.class)).isTrue();
        assertThat(r.get("dias_mora_al_detectar", Short.class)).isEqualTo((short) 1);
        assertThat(r.get("monto", String.class)).isEqualTo("500.00");
        assertThat(r.get("plazo", java.time.OffsetDateTime.class))
                .isEqualTo(bo.aportaya.garantia.dominio.PlazoDelExpediente.limite(
                        r.get("notificado_en", java.time.OffsetDateTime.class), 5, SIN_FERIADOS));
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento WHERE registro_id = ? AND estado_nuevo = 'NOTIFICADO' AND es_automatico AND ejecutado_por IS NULL
                        """,
                        expediente))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evidencia_incumplimiento WHERE registro_id = ? AND es_inmutable",
                        expediente))
                .isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
        // Regla 91.4: el expediente es el comienzo del debido proceso, no la sancion.
        assertThat(contar("SELECT count(*)::int FROM garantia.sancion WHERE usuario_id = ?", c.usuario()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ?",
                        c.usuario()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.cobertura_incumplimiento WHERE registro_id = ?",
                        expediente))
                .isZero();
    }

    @Test
    @DisplayName(
            "evento duplicado: la misma cuota en mora con el mismo id de evento no abre otro expediente ni otro aviso")
    void mismoEventoDosVeces() {
        var c = caso();
        var e = cuota(c, UUID.randomUUID());
        assertThat(procesar(e, resuelve(c.usuario()))).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(e, resuelve(c.usuario()))).isEqualTo(Resultado.DUPLICADO);
        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el mismo hecho republicado con otro id de evento · Cuando garantia lo procesa · Entonces no abre otro "
                    + "expediente ni avisa de nuevo")
    void mismoHechoConOtroId() {
        var c = caso();
        assertThat(procesar(cuota(c, UUID.randomUUID()), resuelve(c.usuario()))).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota(c, UUID.randomUUID()), resuelve(c.usuario()))).isEqualTo(Resultado.YA_EXISTIA);
        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un expediente ya declarado a mano por esa obligacion · Cuando llega la cuota en mora · Entonces no se "
                    + "abre otro y queda el declarado a mano")
    void expedienteManualPrevio() {
        var c = caso();
        var e = c.escenario();
        ContextoSesion gestor = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        c.usuario(),
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "REPORTE_DE_ORGANIZADOR",
                        Dinero.de("500.00", Moneda.BOB),
                        3,
                        false,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                ComoElServicio.operador(gestor)));

        assertThat(procesar(cuota(c, UUID.randomUUID()), resuelve(c.usuario()))).isEqualTo(Resultado.YA_EXISTIA);
        assertThat(expedientes(e.obligacionId())).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT origen_deteccion FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                e.obligacionId())
                        .get(0, String.class))
                .isEqualTo("REPORTE_DE_ORGANIZADOR");
    }

    @Test
    @DisplayName(
            "rechaza: sin titular resuelto no escribe nada ni marca el evento, y el reintento con el titular abre el "
                    + "expediente una sola vez")
    void sinTitularSeReintenta() {
        var c = caso();
        var e = cuota(c, UUID.randomUUID());
        assertThatThrownBy(() -> procesar(e, participanteId -> Optional.empty()))
                .isInstanceOf(ExpedientePorCuotaEnMora.TitularNoResuelto.class)
                .hasMessageNotContaining(c.usuario().toString());
        assertThat(expedientes(c.escenario().obligacionId())).isZero();
        assertThat(contar("SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?", e.eventoId()))
                .isZero();

        assertThat(procesar(e, resuelve(c.usuario()))).isEqualTo(Resultado.ABIERTO);
        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: dos avisos de la misma cuota con distinto id a la vez dejan un solo expediente, y el que "
                    + "perdio lo encuentra al reintentar")
    void dosAvisosALaVez() throws Exception {
        var c = caso();
        var a = cuota(c, UUID.randomUUID());
        var b = cuota(c, UUID.randomUUID());
        var hilos = Executors.newFixedThreadPool(2);
        List<Object> resultados = new ArrayList<>();
        try {
            List<Callable<Object>> tareas = List.of(() -> intentar(a, c), () -> intentar(b, c));
            for (var f : hilos.invokeAll(tareas, 60, TimeUnit.SECONDS)) {
                resultados.add(f.get());
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(resultados).contains(Resultado.ABIERTO);
        // El que perdio la carrera (por la unicidad o porque ya lo vio) no abre otro al reintentar.
        assertThat(procesar(a, resuelve(c.usuario()))).isIn(Resultado.DUPLICADO, Resultado.YA_EXISTIA);
        assertThat(procesar(b, resuelve(c.usuario()))).isIn(Resultado.DUPLICADO, Resultado.YA_EXISTIA);
        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    private Object intentar(CuotaEnMora e, Caso c) {
        try {
            return procesar(e, resuelve(c.usuario()));
        } catch (RuntimeException perdio) {
            return perdio.getClass().getSimpleName();
        }
    }
}
