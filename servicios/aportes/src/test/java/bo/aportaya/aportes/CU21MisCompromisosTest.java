package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarMisCompromisos;
import bo.aportaya.aportes.dominio.Compromiso;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 228 · lo comprometido en todos los grupos de una vez, con {@code svc_aportes}. {@code grupos} es un doble declarado. */
class CU21MisCompromisosTest extends BaseDeObligacionesDelParticipante {

    private static final List<String> TODOS_LOS_ESTADOS = List.of(
            "ANULADO",
            "CONDONADO",
            "CUBIERTO_POR_GARANTIA",
            "EN_MORA",
            "EXONERADO",
            "PAGADO",
            "PAGADO_PARCIAL",
            "PENDIENTE",
            "PROGRAMADO",
            "REPROGRAMADO",
            "VENCIDO");

    private Optional<List<UUID>> participaciones;
    private ConsultarMisCompromisos compromisos;
    private ConsultarEstadoDelParticipante deAUno;

    @BeforeEach
    void armarLosDos() {
        var estados = new EstadoDelParticipanteRepositorio();
        compromisos =
                new ConsultarMisCompromisos(datosDelServicio, transaccionesDelServicio, () -> participaciones, estados);
        deAUno = new ConsultarEstadoDelParticipante(datosDelServicio, estados, pertenenciaDelServicio);
    }

    /** Un grupo mas de la misma persona. */
    private UUID enOtroGrupo(UUID persona, String monto) {
        var o = fixtura.obligacion(persona, monto, 10);
        grupos.duenoDe.put(o.participanteId(), persona);
        return o.participanteId();
    }

    @Test
    @DisplayName(
            "cuadre · da exactamente lo mismo que preguntar grupo por grupo, con cuotas en todos los estados y a medio pagar")
    void igualQueDeAUno() {
        Caso c = caso();
        for (int i = 0; i < TODOS_LOS_ESTADOS.size(); i++) {
            otra(c, TODOS_LOS_ESTADOS.get(i), i % 2 == 0 ? -5 : 5);
        }
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 120.50 WHERE participante_id = ? AND estado = 'PAGADO_PARCIAL'",
                c.primera().participanteId());
        UUID terminado = enOtroGrupo(c.usuario(), "250.00");
        dslFixtura.execute(
                "UPDATE grupos.grupo SET estado = 'FINALIZADO' WHERE id = (SELECT grupo_id FROM grupos.participante WHERE id = ?)",
                terminado);
        UUID sinCuotas = UUID.randomUUID();
        participaciones = Optional.of(List.of(c.primera().participanteId(), terminado, sinCuotas));

        BigDecimal deuda = BigDecimal.ZERO;
        BigDecimal porAportar = BigDecimal.ZERO;
        int abiertas = 0;
        for (UUID p : participaciones.get()) {
            var uno = deAUno.delUsuario(p, como(c.usuario())).orElseThrow();
            deuda = deuda.add(uno.deudaVigente());
            porAportar = porAportar.add(uno.porAportar());
            abiertas += uno.obligacionesAbiertas();
        }

        assertThat(compromisos.ejecutar(como(c.usuario())))
                .containsExactly(new Compromiso("BOB", deuda, porAportar, abiertas));
        // Y lo mismo a mano: mora 300 + vencido 300; 500 + 179,50 + 300 + 300 + 250.
        assertThat(deuda).isEqualByComparingTo("600.00");
        assertThat(porAportar).isEqualByComparingTo("1529.50");
        assertThat(abiertas).isEqualTo(7);
    }

    @Test
    @DisplayName("cuadre · dos monedas no se suman: una fila por cada una")
    void dosMonedas() {
        Caso c = caso();
        UUID enDolares = enOtroGrupo(c.usuario(), "40.00");
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET moneda = 'USD' WHERE participante_id = ?", enDolares);
        participaciones = Optional.of(List.of(c.primera().participanteId(), enDolares));

        assertThat(compromisos.ejecutar(como(c.usuario())))
                .extracting(Compromiso::moneda, x -> x.porAportar().toPlainString())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("BOB", "500.00"),
                        org.assertj.core.groups.Tuple.tuple("USD", "40.00"));
    }

    @Test
    @DisplayName("rls · solo lo de quien pregunta: lo de otra persona del mismo sistema no se suma")
    void soloLoPropio() {
        Caso ana = caso();
        Caso beto = caso();
        otra(beto, "EN_MORA", -5);
        participaciones = Optional.of(List.of(ana.primera().participanteId()));

        assertThat(compromisos.ejecutar(como(ana.usuario())))
                .containsExactly(new Compromiso("BOB", BigDecimal.ZERO, new BigDecimal("500.00"), 1));
    }

    @Test
    @DisplayName("rechaza · sin grupos es cero; si grupos no contesta no se sabe: 503, nunca cero")
    void ceroNoEsNoSaber() {
        UUID persona = fixtura.usuario();
        participaciones = Optional.of(List.of());
        assertThat(compromisos.ejecutar(como(persona))).isEmpty();

        participaciones = Optional.empty();
        assertThatThrownBy(() -> compromisos.ejecutar(como(persona)))
                .isInstanceOfSatisfying(
                        ServicioNoDisponible.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU21-07"));
    }
}
