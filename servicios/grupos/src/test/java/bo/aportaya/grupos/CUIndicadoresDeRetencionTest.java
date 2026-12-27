package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.IndicadoresDeRetencion;
import bo.aportaya.grupos.infraestructura.IndicadoresComercialesRepositorio;
import bo.aportaya.grupos.infraestructura.PersonasDeGruposRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · RETENCION_60D v2: recien se publica cuando pasaron los 60 dias. Fechas lejanas propias de cada prueba. */
class CUIndicadoresDeRetencionTest extends BaseDeCU60 {

    private static LocalDate dia() {
        return LocalDate.of(2300, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 30_000));
    }

    private Calculado calcular(LocalDate periodo, LocalDate hoy) {
        Reloj reloj = Reloj.fijo(hoy.atTime(12, 0).atZone(Reloj.ZONA).toInstant());
        var calculador = new IndicadoresDeRetencion(
                new IndicadoresComercialesRepositorio(), new PersonasDeGruposRepositorio(), reloj);
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var lista = transaccion.execute(t ->
                new Datos(dsl).conContexto(ctx, x -> calculador.calcular(x, PeriodoDeTablero.de(periodo.toString()))));
        assertThat(lista).hasSize(1);
        return lista.get(0);
    }

    /** Un grupo de tres que termina en {@code d} y uno de sus participantes entra a otro a los 10 dias. */
    private void tresYUnoVuelve(LocalDate d) {
        UUID terminado = fixtura.grupoConformado(3);
        var participantes = fixtura.participantesConCupo(terminado, 3);
        dslFixtura.execute(
                """
                INSERT INTO grupos.historial_estado_grupo
                    (id, grupo_id, estado_anterior, estado_nuevo, motivo, ejecutado_por, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_CURSO', 'FINALIZADO', 'prueba de tablero', ?, CAST(? AS timestamptz))
                """,
                terminado,
                organizador,
                d + " 10:00:00-04");
        UUID vuelve = (UUID) dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participantes.get(0))
                .get(0);
        UUID nuevo = fixtura.participantesConCupo(fixtura.grupoConformado(3), 1).get(0);
        dslFixtura.execute(
                "UPDATE grupos.participante SET usuario_id = ?, fecha_ingreso = CAST(? AS timestamptz) WHERE id = ?",
                vuelve,
                d.plusDays(10) + " 11:00:00-04",
                nuevo);
    }

    @Test
    @DisplayName("límite: el día 60 todavía no hay valor (SIN_HISTORIA, sin retirar lo ya guardado)")
    void antesDeLos60Dias() {
        LocalDate d = dia();
        tresYUnoVuelve(d);

        var c = calcular(d, d.plusDays(60));

        assertThat(c.indicador().valor()).isNull();
        assertThat(c.indicador().motivo()).isEqualTo(Motivo.SIN_HISTORIA);
        assertThat(c.reconstruible()).isFalse();
    }

    @Test
    @DisplayName("cuadre: el día 61 se publica 1 de 3, igual que la consulta directa")
    void pasadosLos60Dias() {
        LocalDate d = dia();
        tresYUnoVuelve(d);

        var c = calcular(d, d.plusDays(61));

        var directo = dslFixtura.fetchOne(
                """
                SELECT round(100.0 * count(*) FILTER (WHERE EXISTS (
                           SELECT 1 FROM grupos.participante p2
                            WHERE p2.usuario_id = p.usuario_id AND p2.grupo_id <> p.grupo_id
                              AND p2.fecha_ingreso >= h.fecha_hora
                              AND p2.fecha_ingreso < h.fecha_hora + interval '60 days')) / count(*), 2)
                  FROM grupos.historial_estado_grupo h
                  JOIN grupos.participante p ON p.grupo_id = h.grupo_id
                 WHERE h.estado_nuevo = 'FINALIZADO' AND (h.fecha_hora AT TIME ZONE 'America/La_Paz')::date = ?
                """,
                d);
        assertThat(c.indicador().valor()).isEqualByComparingTo(directo.get(0, java.math.BigDecimal.class));
        assertThat(c.indicador().valor()).isEqualByComparingTo("33.33");
        assertThat(c.indicador().muestra()).isEqualTo(3);
    }
}
