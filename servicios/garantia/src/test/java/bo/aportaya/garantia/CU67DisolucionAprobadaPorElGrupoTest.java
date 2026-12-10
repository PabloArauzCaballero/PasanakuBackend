package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.DisolucionAprobadaPorElGrupo;
import bo.aportaya.garantia.aplicacion.DisolucionAprobadaPorElGrupo.AcuerdoResuelto;
import bo.aportaya.garantia.aplicacion.DisolucionAprobadaPorElGrupo.Resultado;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos.CifrasDelGrupo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * H3.S4.M5 · la disolucion que el grupo aprueba por votacion se ejecuta sola, con las cifras de sus duenos (DOBLE
 * declarado de {@link CifrasDeLosDuenos}, regla 65: el mayor, aportes y entregas todavia no exponen esas cifras). Base
 * real. Nunca se ejecuta sin APROBADO ni para otro tipo de acuerdo.
 */
class CU67DisolucionAprobadaPorElGrupoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private DisolucionAprobadaPorElGrupo con(CifrasDeLosDuenos doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("duenos", doble);
        }
        return new DisolucionAprobadaPorElGrupo(
                new CU67DisolverConCifrasDeSusDuenos(disolucionCU, fabrica.getBeanProvider(CifrasDeLosDuenos.class)));
    }

    private Resultado procesar(DisolucionAprobadaPorElGrupo cu, UUID grupo, String estado, String tipo) {
        return transaccion.execute(t -> cu.procesar(acuerdo(grupo, estado, tipo)));
    }

    private int disolucionesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
    }

    private static AcuerdoResuelto acuerdo(UUID grupo, String estado, String tipo) {
        return new AcuerdoResuelto(UUID.randomUUID(), UUID.randomUUID(), grupo, estado, tipo);
    }

    private CifrasDeLosDuenos cifras(UUID p1, UUID p2) {
        return g -> Optional.of(new CifrasDelGrupo(
                bob("2000.00"),
                bob("1000.00"),
                bob("1000.00"),
                List.of(
                        new Posicion(p1, bob("1000.00"), bob("1000.00")),
                        new Posicion(p2, bob("1000.00"), bob("0.00")))));
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución APROBADO por el grupo y los dueños de las cifras respondiendo · Cuando garantia recibe el acuerdo resuelto · Entonces nace la disolución con causal ACUERDO y la masa que dicen los dueños")
    void aprobadaSeEjecuta() {
        var e = fixtura.escenario(fixtura.usuario());
        var otro = fixtura.otroParticipante(e.grupoId());

        Resultado r = procesar(con(cifras(e.participanteId(), otro)), e.grupoId(), "APROBADO", "DISOLUCION");

        assertThat(r).isEqualTo(Resultado.INICIADA);
        assertThat(disolucionesDe(e.grupoId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ? AND causal = 'ACUERDO'",
                        e.grupoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución ya ejecutado, o uno EXPIRADO, RECHAZADO o de otro tipo · Cuando garantia recibe el acuerdo resuelto · Entonces no se ejecuta nada nuevo: sin quórum nunca se disuelve")
    void repetidoYNoAprobados() {
        var e = fixtura.escenario(fixtura.usuario());
        var otro = fixtura.otroParticipante(e.grupoId());
        var cu = con(cifras(e.participanteId(), otro));

        assertThat(procesar(cu, e.grupoId(), "EXPIRADO", "DISOLUCION")).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(procesar(cu, e.grupoId(), "RECHAZADO", "DISOLUCION")).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(procesar(cu, e.grupoId(), "APROBADO", "TRASPASO_CUPO")).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(procesar(cu, e.grupoId(), "APROBADO", "")).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(disolucionesDe(e.grupoId())).isZero();

        Resultado primera = procesar(cu, e.grupoId(), "APROBADO", "DISOLUCION");
        Resultado segunda = procesar(cu, e.grupoId(), "APROBADO", "DISOLUCION");
        assertThat(primera).isEqualTo(Resultado.INICIADA);
        assertThat(segunda).isEqualTo(Resultado.YA_INICIADA);
        assertThat(disolucionesDe(e.grupoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución APROBADO y los dueños de las cifras sin responder · Cuando garantia recibe el acuerdo resuelto · Entonces responde 503 reintentable y no se guarda nada")
    void duenosCaidos() {
        var e = fixtura.escenario(fixtura.usuario());
        var evento = acuerdo(e.grupoId(), "APROBADO", "DISOLUCION");

        assertThatThrownBy(() ->
                        transaccion.execute(t -> con(g -> Optional.empty()).procesar(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> transaccion.execute(t -> con(g -> {
                            throw new IllegalStateException("500 / timeout");
                        })
                        .procesar(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> transaccion.execute(t -> con(null).procesar(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(disolucionesDe(e.grupoId())).isZero();
    }
}
