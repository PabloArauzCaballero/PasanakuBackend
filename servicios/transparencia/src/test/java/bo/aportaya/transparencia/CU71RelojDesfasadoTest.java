package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion.EntradaEvento;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje.EntradaPuntaje;
import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.dominio.PuntajeDeReputacion;
import bo.aportaya.transparencia.infraestructura.ModeloRepositorio;
import bo.aportaya.transparencia.infraestructura.ReputacionRepositorio;
import bo.aportaya.transparencia.infraestructura.SnapshotRepositorio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-71 · H6.S1.M8: el recalculo no falla si el puntaje vigente lo escribio otra replica con el reloj adelantado.
 *
 * <p>Dos replicas con relojes desfasados (o un salto de NTP hacia atras) dejan un puntaje vigente cuyo
 * {@code vigente_desde} esta en el futuro respecto del reloj de quien recalcula. Cerrarlo con ese reloj construye un
 * {@code tstzrange} invertido en {@code ex_puntaje_vigente} y la base rechaza el recalculo («range lower bound…»).
 * Mismo criterio que R6-12 en cumplimiento: el instante del cambio es {@code max(reloj, vigente_desde)}, y el puntaje
 * nuevo arranca donde termina el cerrado, asi la sucesion de vigencias no tiene huecos ni solapes.
 */
class CU71RelojDesfasadoTest extends BaseDeTransparencia {

    private static final IndicadoresDeReputacion INDICADORES = new IndicadoresDeReputacion(
            new BigDecimal("0.90"), new BigDecimal("0.05"), new BigDecimal("6000.00"), 2, 0, 0, 14);

    private record Caso(UUID usuario, ContextoSesion ctx) {}

    private Caso conHistorial() {
        UUID usuario = fixtura.usuario();
        UUID grupo = fixtura.grupo();
        UUID participante = fixtura.participante(grupo, usuario);
        var ctx = contextoDe(usuario);
        String[] tipos = {"APORTE_ANTICIPADO", "APORTE_PUNTUAL", "DEUDA_CASTIGADA"};
        String[] referencias = {"OBLIGACION_APORTE", "OBLIGACION_APORTE", "REGISTRO_INCUMPLIMIENTO"};
        for (int i = 0; i < 3; i++) {
            int indice = i;
            transaccion.execute(t -> eventoCU.registrar(
                    new EntradaEvento(
                            usuario,
                            grupo,
                            participante,
                            tipos[indice],
                            referencias[indice],
                            UUID.randomUUID(),
                            "Hecho " + indice,
                            true,
                            OffsetDateTime.now(ZoneOffset.UTC)),
                    ComoElServicio.operador(ctx)));
        }
        return new Caso(usuario, ctx);
    }

    private static List<PuntajeDeReputacion.Medicion> mediciones() {
        return List.of(
                new PuntajeDeReputacion.Medicion(
                        "PUNTUALIDAD_DE_APORTE", new BigDecimal("18"), new BigDecimal("0.9000")),
                new PuntajeDeReputacion.Medicion("MORA_ACUMULADA", new BigDecimal("3"), new BigDecimal("0.1000")));
    }

    /** Una replica de CU-71 con su propio reloj: lo unico que cambia entre replicas. */
    private static CU71RecalcularPuntaje replicaCon(Reloj reloj) {
        return new CU71RecalcularPuntaje(
                new Datos(dsl),
                new ReputacionRepositorio(),
                new ModeloRepositorio(),
                new SnapshotRepositorio(),
                new Outbox("transparencia"),
                reloj,
                PERIODO_DE_RECALCULO,
                ESCALA_DE_CONFIANZA);
    }

    /** Reloj de la JVM corrido {@code desfase}: una replica adelantada (o atrasada) respecto de las demas. */
    private static Reloj corrido(Duration desfase) {
        Reloj sistema = Reloj.delSistema();
        return () -> sistema.ahora().plus(desfase);
    }

    private CU71RecalcularPuntaje.SalidaPuntaje recalcularCon(CU71RecalcularPuntaje replica, Caso c) {
        return transaccion.execute(t -> replica.recalcular(
                new EntradaPuntaje(c.usuario(), mediciones(), List.of(), INDICADORES),
                ComoElServicio.operador(c.ctx())));
    }

    private OffsetDateTime instante(String columna, UUID puntajeId) {
        String consulta =
                switch (columna) {
                    case "vigente_desde" -> "SELECT vigente_desde FROM transparencia.puntaje_reputacion WHERE id = ?";
                    case "vigente_hasta" -> "SELECT vigente_hasta FROM transparencia.puntaje_reputacion WHERE id = ?";
                    default -> throw new IllegalArgumentException(columna);
                };
        return dslFixtura.fetchOne(consulta, puntajeId).get(0, OffsetDateTime.class);
    }

    /** Puntajes del usuario cuyo vigente_desde no coincide con el vigente_hasta del anterior (hueco o solape). */
    private int cortesEnLaSucesion(UUID usuario) {
        return contar(
                """
                SELECT count(*)::int FROM (
                  SELECT vigente_desde,
                         lag(vigente_hasta) OVER (ORDER BY vigente_desde, vigente_hasta NULLS LAST) AS hasta_anterior,
                         row_number()       OVER (ORDER BY vigente_desde, vigente_hasta NULLS LAST) AS n
                    FROM transparencia.puntaje_reputacion WHERE usuario_id = ?) s
                 WHERE n > 1 AND hasta_anterior IS DISTINCT FROM vigente_desde
                """,
                usuario);
    }

    @Test
    @DisplayName(
            "concurrencia: H6.S1.M8 · reproduce E9 · la replica con el reloj 2 s atrasado recalcula sobre el puntaje de la adelantada")
    void recalculaSobreUnPuntajeEscritoPorUnaReplicaAdelantada() {
        Caso c = conHistorial();
        var adelantada = replicaCon(corrido(Duration.ofSeconds(2)));
        var primero = recalcularCon(adelantada, c);

        // Antes del arreglo: «range lower bound must be less than or equal to range upper bound».
        var segundo = recalcularCon(puntajeCU, c);

        OffsetDateTime cierre = instante("vigente_hasta", primero.puntajeId());
        assertThat(cierre).isEqualTo(instante("vigente_desde", primero.puntajeId()));
        assertThat(instante("vigente_desde", segundo.puntajeId())).isEqualTo(cierre);
        assertThat(segundo.puntajeAnterior()).isEqualByComparingTo(primero.puntaje());
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        c.usuario()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: H6.S1.M8 · correcto · relojes alineados: el anterior se cierra con el reloj y el nuevo arranca ahi")
    void relojesAlineados() {
        Caso c = conHistorial();
        Instant t = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var primero = recalcularCon(replicaCon(Reloj.fijo(t)), c);
        var segundo = recalcularCon(replicaCon(Reloj.fijo(t.plusSeconds(1))), c);

        OffsetDateTime esperado = t.plusSeconds(1).atOffset(ZoneOffset.UTC);
        assertThat(instante("vigente_hasta", primero.puntajeId())).isEqualTo(esperado);
        assertThat(instante("vigente_desde", segundo.puntajeId())).isEqualTo(esperado);
        assertThat(cortesEnLaSucesion(c.usuario())).isZero();
    }

    @Test
    @DisplayName("concurrencia: H6.S1.M8 · limite · desfase 0: el mismo instante cierra y abre, sin rango invertido")
    void desfaseCero() {
        Caso c = conHistorial();
        Instant t = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var primero = recalcularCon(replicaCon(Reloj.fijo(t)), c);
        var segundo = recalcularCon(replicaCon(Reloj.fijo(t)), c);

        OffsetDateTime esperado = t.atOffset(ZoneOffset.UTC);
        assertThat(instante("vigente_hasta", primero.puntajeId())).isEqualTo(esperado);
        assertThat(instante("vigente_desde", segundo.puntajeId())).isEqualTo(esperado);
        assertThat(cortesEnLaSucesion(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: H6.S1.M8 · limite · desfase 1 ms: el cierre no queda antes del inicio, toma el vigente_desde")
    void desfaseDeUnMilisegundo() {
        Caso c = conHistorial();
        Instant t = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var primero = recalcularCon(replicaCon(Reloj.fijo(t.plusMillis(1))), c);
        var segundo = recalcularCon(replicaCon(Reloj.fijo(t)), c);

        OffsetDateTime esperado = t.plusMillis(1).atOffset(ZoneOffset.UTC);
        assertThat(instante("vigente_hasta", primero.puntajeId())).isEqualTo(esperado);
        assertThat(instante("vigente_desde", segundo.puntajeId())).isEqualTo(esperado);
        assertThat(cortesEnLaSucesion(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: H6.S1.M8 · sucesion · tras dos recalculos con relojes desfasados no hay huecos ni solapes")
    void dosRecalculosSinHuecosNiSolapes() {
        Caso c = conHistorial();
        recalcularCon(replicaCon(corrido(Duration.ofSeconds(2))), c);
        recalcularCon(puntajeCU, c);
        recalcularCon(replicaCon(corrido(Duration.ofSeconds(-1))), c);

        // La sucesion queda a la vista en la salida de la prueba (evidencia de H6.S1.M8): sin el usuario, sin importes.
        System.out.println(dslFixtura
                .fetch(
                        """
                        SELECT row_number() OVER (ORDER BY vigente_desde, vigente_hasta NULLS LAST) AS n,
                               vigente_desde, vigente_hasta,
                               vigente_desde = lag(vigente_hasta) OVER (ORDER BY vigente_desde, vigente_hasta NULLS LAST)
                                 AS empalma_con_anterior
                          FROM transparencia.puntaje_reputacion WHERE usuario_id = ?
                         ORDER BY n
                        """,
                        c.usuario())
                .format());

        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", c.usuario()))
                .isEqualTo(3);
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        c.usuario()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta < vigente_desde",
                        c.usuario()))
                .isZero();
        assertThat(cortesEnLaSucesion(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza por R-REP-03: H6.S1.M8 · invalido · con el reloj desfasado, un puntaje sin sus componentes sigue rechazado")
    void rREP03SigueRechazando() {
        Caso c = conHistorial();
        var primero = recalcularCon(replicaCon(corrido(Duration.ofSeconds(2))), c);

        // El cierre del repositorio (el mismo que usa CU-71) con el reloj atrasado, y un puntaje nuevo sin
        // componentes que arranca donde termina el cerrado: lo unico que debe frenarlo es R-REP-03, no el rango.
        String rechazo;
        try {
            transaccionDelDueno.execute(estado -> {
                new ReputacionRepositorio().cerrarVigencia(dslFixtura, c.usuario(), OffsetDateTime.now(ZoneOffset.UTC));
                OffsetDateTime cierre = instante("vigente_hasta", primero.puntajeId());
                dslFixtura.execute(
                        """
                        INSERT INTO transparencia.puntaje_reputacion
                            (usuario_id, modelo_id, puntaje, nivel_confianza, indice_puntualidad,
                             tasa_incumplimiento, grupos_completados, grupos_abandonados,
                             incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                             modelo_version, vigente_desde, calculado_en, proximo_recalculo_en)
                        SELECT usuario_id, modelo_id, puntaje + 100, nivel_confianza, indice_puntualidad,
                               tasa_incumplimiento, grupos_completados, grupos_abandonados,
                               incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                               modelo_version, ?::timestamptz, ?::timestamptz, ?::timestamptz + interval '30 days'
                          FROM transparencia.puntaje_reputacion WHERE id = ?
                        """,
                        cierre,
                        cierre,
                        cierre,
                        primero.puntajeId());
                dslFixtura.execute("SET CONSTRAINTS ALL IMMEDIATE");
                estado.setRollbackOnly();
                return null;
            });
            rechazo = "";
        } catch (RuntimeException e) {
            rechazo = raizDe(e);
        }
        assertThat(rechazo).contains("R-REP-03").doesNotContain("range lower bound");
        // Y el cerrado sigue sin poder reabrirse ni moverse: del vigente solo se cierra la vigencia, una vez.
        var segundo = recalcularCon(puntajeCU, c);
        assertThat(rechazaLaBase(
                        "UPDATE transparencia.puntaje_reputacion SET vigente_hasta = vigente_desde WHERE id = ?",
                        primero.puntajeId()))
                .contains("R-REP-02");
        assertThatCode(() -> instante("vigente_desde", segundo.puntajeId())).doesNotThrowAnyException();
    }
}
