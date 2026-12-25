package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.IndicadoresDeEntregas;
import bo.aportaya.entregas.infraestructura.IndicadoresDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · H4.S1.M5 — entregas pendientes y tiempo hasta el desembolso, reconstruidos con el historial. */
class CUIndicadoresDeEntregasTest extends BaseDeEntregas {

    private static final MinimosDeIndicadores MINIMOS =
            new MinimosDeIndicadores(java.util.Map.of("TIEMPO_TURNO_DESEMBOLSO", 5));

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private final IndicadoresDeEntregasRepositorio repositorio = new IndicadoresDeEntregasRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T leer(java.util.function.Function<org.jooq.DSLContext, T> consulta) {
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), consulta));
    }

    private static LocalDate diaLejano() {
        return LocalDate.of(2140, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 30_000));
    }

    private UUID entrega(LocalDate programada, String estado) {
        var e = fixtura.escenario(fixtura.usuario());
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.entrega_fondo
                    (id, grupo_id, periodo_id, turno_id, cupo_id, beneficiario_participante_id,
                     monto_bolsa_bruto, total_deducciones, monto_neto_a_entregar,
                     monto_efectivamente_entregado, moneda, estado, metodo_desembolso, fecha_programada, version)
                VALUES (?, ?, ?, ?, ?, ?, 6000.00, 0, 6000.00, 0, 'BOB', ?, 'BILLETERA_MOVIL', ?, 0)
                """,
                id,
                e.grupoId(),
                e.periodoId(),
                e.turnoId(),
                e.cupoId(),
                e.participanteId(),
                estado,
                programada);
        return id;
    }

    private void entregada(UUID entrega, LocalDate dia) {
        dslFixtura.execute(
                """
                INSERT INTO entregas.historial_estado_entrega
                    (id, entrega_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_PROCESO_DESEMBOLSO', 'ENTREGADA', 'Desembolso confirmado', CAST(? AS timestamptz))
                """,
                entrega,
                dia + " 12:00:00-04");
    }

    @Test
    @DisplayName(
            "cuadre: una entrega programada para D y entregada en D+3 tarda 3 días y deja de estar pendiente en D+3")
    void tiempoYPendiente() {
        LocalDate d = diaLejano();
        long enDAntes = leer(x -> repositorio.pendientes(x, d)).cuantas();
        long enD3Antes = leer(x -> repositorio.pendientes(x, d.plusDays(3))).cuantas();
        UUID e = entrega(d, "PROGRAMADA");
        entregada(e, d.plusDays(3));

        // Pendiente en D (debia salir y no habia salido) y ya no en D+3 (salio ese dia).
        assertThat(leer(x -> repositorio.pendientes(x, d)).cuantas() - enDAntes).isEqualTo(1);
        assertThat(leer(x -> repositorio.pendientes(x, d.plusDays(3))).cuantas() - enD3Antes)
                .isZero();
        var tiempo = leer(x -> repositorio.tiempoHastaDesembolso(x, d.plusDays(3), d.plusDays(3)));
        assertThat(tiempo.dias()).isEqualByComparingTo("3.00");
        assertThat(tiempo.casos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre: la que el banco devolvió en D+5 vuelve a estar pendiente ese día, y tarda hasta el pago que valió")
    void devueltaPorElBanco() {
        LocalDate d = diaLejano();
        long enD4 = leer(x -> repositorio.pendientes(x, d.plusDays(4))).cuantas();
        long enD5 = leer(x -> repositorio.pendientes(x, d.plusDays(5))).cuantas();
        long enD9 = leer(x -> repositorio.pendientes(x, d.plusDays(9))).cuantas();
        UUID e = entrega(d, "ENTREGADA");
        entregada(e, d.plusDays(3));
        dslFixtura.execute(
                """
                INSERT INTO entregas.historial_estado_entrega
                    (id, entrega_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'ENTREGADA', 'AUTORIZADA', 'El banco la devolvio', CAST(? AS timestamptz))
                """,
                e,
                d.plusDays(5) + " 12:00:00-04");
        entregada(e, d.plusDays(9));

        assertThat(leer(x -> repositorio.pendientes(x, d.plusDays(4))).cuantas())
                .isEqualTo(enD4);
        assertThat(leer(x -> repositorio.pendientes(x, d.plusDays(5))).cuantas())
                .isEqualTo(enD5 + 1);
        assertThat(leer(x -> repositorio.pendientes(x, d.plusDays(9))).cuantas())
                .isEqualTo(enD9);
        assertThat(leer(x -> repositorio.tiempoHastaDesembolso(x, d.plusDays(9), d.plusDays(9)))
                        .dias())
                .isEqualByComparingTo("9.00");
    }

    @Test
    @DisplayName("límite: cero pendientes se publica (cero real); el tiempo sin entregas en el período no tiene valor")
    void ceroRealYSinDatos() {
        var calculados = leer(
                x -> new IndicadoresDeEntregas(repositorio, MINIMOS).calcular(x, PeriodoDeTablero.de("1990-01-01")));

        assertThat(calculados.get(0).indicador().codigo()).isEqualTo("ENTREGAS_PENDIENTES");
        assertThat(calculados.get(0).indicador().valor()).isEqualByComparingTo("0");
        assertThat(calculados.get(1).indicador().valor()).isNull();
    }

    @Test
    @DisplayName("rechaza contar una entrega ANULADA como pendiente")
    void anuladaNoEsPendiente() {
        LocalDate d = diaLejano();
        long antes = leer(x -> repositorio.pendientes(x, d)).cuantas();

        entrega(d, "ANULADA");

        assertThat(leer(x -> repositorio.pendientes(x, d)).cuantas()).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "privacidad: dos entregas a la misma persona en grupos distintos cuentan una; sin titular conocido, ninguna")
    void personas() {
        LocalDate d = diaLejano();
        UUID una = entrega(d, "PROGRAMADA");
        UUID otra = entrega(d, "PROGRAMADA");
        UUID sinTitular = entrega(d, "PROGRAMADA");
        for (UUID e : List.of(una, otra, sinTitular)) {
            entregada(e, d);
        }
        assertThat(leer(x -> repositorio.personas(x, PeriodoDeTablero.dia(d), 5))
                        .total())
                .isEqualTo(3);

        dslFixtura.execute(
                """
                UPDATE entregas.turno_del_grupo SET titular_usuario_id =
                       (SELECT t.titular_usuario_id FROM entregas.turno_del_grupo t
                          JOIN entregas.entrega_fondo e ON e.turno_id = t.turno_id WHERE e.id = ?)
                 WHERE turno_id = (SELECT turno_id FROM entregas.entrega_fondo WHERE id = ?)
                """,
                una,
                otra);
        dslFixtura.execute(
                """
                UPDATE entregas.turno_del_grupo SET titular_usuario_id = NULL
                 WHERE turno_id = (SELECT turno_id FROM entregas.entrega_fondo WHERE id = ?)
                """,
                sinTitular);

        assertThat(leer(x -> repositorio.personas(x, PeriodoDeTablero.dia(d), 5))
                        .total())
                .isEqualTo(1);
    }
}
