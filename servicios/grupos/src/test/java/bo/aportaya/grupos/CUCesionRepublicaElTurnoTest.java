package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.AplicarCesionDeDerecho;
import bo.aportaya.grupos.aplicacion.AplicarCesionDeDerecho.Cesion;
import bo.aportaya.grupos.aplicacion.AplicarCesionDeDerecho.Resultado;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.infraestructura.TraspasoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R11H9-03 (REV-11, Media) · P-17.2 en la cesión de derecho: el comprador hereda el turno del cupo y {@code grupos}
 * lo republica en {@code grupos.turnos_asignados} con versión mayor, como CU-64. Antes la cesión registraba la fila en
 * {@code traspaso_cupo} (que suma a la versión) sin republicar: {@code entregas} se quedaba con el vendedor y el
 * traspaso siguiente saltaba una versión. Mismo doble de contrato de {@code entregas.derecho_cedido} que
 * {@link CUCesionDeDerechoTest}. Datos sintéticos.
 */
class CUCesionRepublicaElTurnoTest extends BaseDeCU64 {

    private static AplicarCesionDeDerecho aplicar;

    @BeforeAll
    static void armarConsumo() {
        aplicar = new AplicarCesionDeDerecho(
                new Datos(dsl), new TraspasoRepositorio(), new Outbox("grupos"), Reloj.delSistema());
    }

    /** Un grupo con tres participantes ACTIVOS, cada uno con su cupo y su turno. */
    private record Mundo(UUID grupo, List<UUID> participantes, List<UUID> cupos) {}

    private Mundo mundo() {
        UUID grupo = fixtura.grupoConformado(3);
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        List<UUID> periodos = fixtura.periodos(grupo, 3, new BigDecimal("1500.00"));
        List<UUID> cupos = cuposDe(grupo);
        fixtura.turnos(grupo, periodos, cupos);
        return new Mundo(grupo, participantes, cupos);
    }

    private Cesion cesion(Mundo m, int cupo, UUID origen, UUID destino) {
        return new Cesion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                m.grupo(),
                m.cupos().get(cupo),
                origen,
                destino);
    }

    private AplicarCesionDeDerecho.Salida procesar(Cesion c) {
        return transaccion.execute(t -> aplicar.procesar(c));
    }

    /** Las republicaciones de {@code turnos_asignados} del cupo, en orden de versión: {@code version:titular}. */
    private List<String> publicadosDelCupo(UUID grupo, UUID cupo) {
        return dsl.fetch(
                        """
                        SELECT (t ->> 'version') || ':' || (t ->> 'titularParticipanteId')
                          FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'turnos') t
                         WHERE e.agregado_id = ? AND e.tipo = 'grupos.turnos_asignados' AND (t ->> 'cupoId')::uuid = ?
                         ORDER BY (t ->> 'version')::int
                        """,
                        grupo,
                        cupo)
                .map(r -> r.get(0, String.class));
    }

    @Test
    @DisplayName("R11H9-03 · Dado un grupo con turnos · Cuando se aplica una cesión · Entonces turnos_asignados "
            + "republica el turno del cupo con el comprador y versión 2 (P-17.2), en la misma transacción")
    void laCesionRepublicaElTurno() {
        var m = mundo();
        UUID vendedor = m.participantes().get(0);
        UUID comprador = m.participantes().get(1);

        procesar(cesion(m, 0, vendedor, comprador));

        assertThat(publicadosDelCupo(m.grupo(), m.cupos().get(0))).containsExactly("2:" + comprador);
    }

    @Test
    @DisplayName("R11H9-03 límite · una cesión y después un traspaso del mismo cupo: versiones 2 y 3, sin hueco")
    void cesionYTraspasoSinHueco() {
        var m = mundo();
        UUID vendedor = m.participantes().get(0);
        UUID comprador = m.participantes().get(1);
        UUID tercero = fixtura.participanteSuelto(m.grupo());
        procesar(cesion(m, 0, vendedor, comprador));

        transaccion.execute(t -> traspasar.ejecutar(
                new CU64TraspasarCupo.EntradaTraspaso(
                        m.cupos().get(0),
                        tercero,
                        "RETIRO",
                        true,
                        "COMPLETO",
                        kycMinimoDe(m.grupo()),
                        100,
                        0,
                        true,
                        true,
                        Optional.empty()),
                contexto()));

        assertThat(publicadosDelCupo(m.grupo(), m.cupos().get(0))).containsExactly("2:" + comprador, "3:" + tercero);
    }

    @Test
    @DisplayName("R11H9-03 límite · grupo sin turnos (antes de /inicio): cambia el titular y no se publica nada")
    void sinTurnosNoPublica() {
        UUID grupo = fixtura.grupoConformado(3);
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        var m = new Mundo(grupo, participantes, cuposDe(grupo));

        var salida = procesar(cesion(m, 0, participantes.get(0), participantes.get(1)));

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(publicadosDelCupo(grupo, m.cupos().get(0))).isEmpty();
    }

    @Test
    @DisplayName("R11H9-03 inválido · el mismo evento dos veces y una cesión rechazada no republican")
    void duplicadoYRechazoNoPublican() {
        var m = mundo();
        UUID vendedor = m.participantes().get(0);
        UUID comprador = m.participantes().get(1);
        var c = cesion(m, 0, vendedor, comprador);
        procesar(c);
        assertThat(procesar(c).resultado()).isEqualTo(Resultado.DUPLICADO);
        // Cupo 2 (de P2) «vendido» por P3, que no es su titular, a P1: se rechaza sin escribir.
        assertThatThrownBy(() -> procesar(cesion(m, 1, m.participantes().get(2), vendedor)))
                .isInstanceOf(ErrorDeNegocio.class);

        assertThat(publicadosDelCupo(m.grupo(), m.cupos().get(0))).containsExactly("2:" + comprador);
        assertThat(publicadosDelCupo(m.grupo(), m.cupos().get(1))).isEmpty();
    }
}
