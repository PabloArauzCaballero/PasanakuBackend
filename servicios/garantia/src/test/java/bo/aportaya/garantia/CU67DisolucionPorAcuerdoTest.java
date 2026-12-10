package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo.AcuerdoResuelto;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo.Resultado;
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
 * H3.S4.M5 · La disolucion aprobada por el grupo se ejecuta. Contra el DOBLE declarado de {@link CifrasDeLosDuenos}
 * (aportes, entregas y nucleo-financiero todavia no exponen las cifras): correcto, limite e invalido (regla 65). Que el
 * evento real de {@code grupos} traiga el tipo se prueba en {@code ResolucionDeAcuerdoTest}.
 */
class CU67DisolucionPorAcuerdoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private DisolucionPorAcuerdo con(CifrasDeLosDuenos doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("duenos", doble);
        }
        return new DisolucionPorAcuerdo(
                new CU67DisolverConCifrasDeSusDuenos(disolucionCU, fabrica.getBeanProvider(CifrasDeLosDuenos.class)));
    }

    private int disolucionesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
    }

    /** En produccion CU-67 corre con su proxy transaccional; armado a mano, la prueba abre la transaccion. */
    private Resultado ejecutar(DisolucionPorAcuerdo cu, AcuerdoResuelto evento) {
        return transaccion.execute(t -> cu.ejecutar(evento));
    }

    private static AcuerdoResuelto acuerdo(UUID grupo, String tipo, String estado) {
        return new AcuerdoResuelto(UUID.randomUUID(), UUID.randomUUID(), grupo, tipo, estado);
    }

    private CifrasDeLosDuenos cifras(UUID p1, UUID p2) {
        return g -> Optional.of(new CifrasDelGrupo(
                bob("4000.00"),
                bob("2000.00"),
                bob("2000.00"),
                List.of(
                        new Posicion(p1, bob("2000.00"), bob("2000.00")),
                        new Posicion(p2, bob("2000.00"), bob("0.00")))));
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución APROBADO por el grupo y los dueños de las cifras respondiendo · Cuando garantia recibe el acuerdo resuelto · Entonces nace la disolución con causal ACUERDO y la masa que dicen los dueños")
    void correcto() {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID otro = fixtura.otroParticipante(escenario.grupoId());
        var cu = con(cifras(escenario.participanteId(), otro));
        var evento = acuerdo(escenario.grupoId(), "DISOLUCION", "APROBADO");

        assertThat(ejecutar(cu, evento)).isEqualTo(Resultado.DISOLUCION_CALCULADA);
        assertThat(ejecutar(cu, evento)).isEqualTo(Resultado.YA_INICIADA);

        assertThat(disolucionesDe(escenario.grupoId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ? AND causal = 'ACUERDO'",
                        escenario.grupoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución ya ejecutado, o uno EXPIRADO, RECHAZADO o de otro tipo · Cuando garantia recibe el acuerdo resuelto · Entonces no se ejecuta nada nuevo: sin quórum nunca se disuelve")
    void limite() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var cu = con(cifras(escenario.participanteId(), escenario.participanteId()));

        assertThat(ejecutar(cu, acuerdo(escenario.grupoId(), "TRASPASO_CUPO", "APROBADO")))
                .isEqualTo(Resultado.NO_APLICA);
        assertThat(ejecutar(cu, acuerdo(escenario.grupoId(), "DISOLUCION", "EXPIRADO")))
                .isEqualTo(Resultado.NO_APLICA);
        assertThat(ejecutar(cu, acuerdo(escenario.grupoId(), "DISOLUCION", "RECHAZADO")))
                .isEqualTo(Resultado.NO_APLICA);
        assertThat(ejecutar(cu, acuerdo(escenario.grupoId(), null, "APROBADO"))).isEqualTo(Resultado.NO_APLICA);
        assertThat(disolucionesDe(escenario.grupoId())).isZero();
    }

    @Test
    @DisplayName(
            "Dado un acuerdo de disolución APROBADO y los dueños de las cifras sin responder · Cuando garantia recibe el acuerdo resuelto · Entonces responde 503 reintentable y no se guarda nada")
    void invalido() {
        var escenario = fixtura.escenario(fixtura.usuario());
        CifrasDeLosDuenos seCayo = g -> {
            throw new IllegalStateException("timeout");
        };

        assertThatThrownBy(() -> ejecutar(con(seCayo), acuerdo(escenario.grupoId(), "DISOLUCION", "APROBADO")))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> ejecutar(con(null), acuerdo(escenario.grupoId(), "DISOLUCION", "APROBADO")))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(disolucionesDe(escenario.grupoId())).isZero();
    }
}
