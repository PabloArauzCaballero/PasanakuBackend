package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdoDelGrupo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdoDelGrupo.AcuerdoResuelto;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdoDelGrupo.Resultado;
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
 * H3.S4.M5 · La disolucion aprobada por el grupo se EJECUTA, y nunca por silencio. Las cifras vienen de un DOBLE
 * declarado de {@link CifrasDeLosDuenos} (regla 65): pendiente de verificar contra aportes, entregas y el mayor.
 */
class DisolucionPorAcuerdoDelGrupoResilienciaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private DisolucionPorAcuerdoDelGrupo con(CifrasDeLosDuenos doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("duenos", doble);
        }
        return new DisolucionPorAcuerdoDelGrupo(
                new CU67DisolverConCifrasDeSusDuenos(disolucionCU, fabrica.getBeanProvider(CifrasDeLosDuenos.class)));
    }

    private int disolucionesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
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
            "correcto · acuerdo APROBADO de disolucion: se inicia la disolucion con causal ACUERDO, con la masa del dueno")
    void correcto() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var otro = fixtura.otroParticipante(escenario.grupoId());
        var servicio = con(cifras(escenario.participanteId(), otro));

        var resultado = transaccion.execute(
                t -> servicio.procesar(acuerdo(escenario.grupoId(), "DISOLUCION_ANTICIPADA", "APROBADO")));

        assertThat(resultado).isEqualTo(Resultado.INICIADA);
        assertThat(disolucionesDe(escenario.grupoId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ? AND causal = 'ACUERDO'",
                        escenario.grupoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite · el mismo acuerdo entregado dos veces disuelve una sola vez (YA_INICIADA)")
    void idempotente() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var otro = fixtura.otroParticipante(escenario.grupoId());
        var servicio = con(cifras(escenario.participanteId(), otro));
        var evento = acuerdo(escenario.grupoId(), "DISOLUCION_ANTICIPADA", "APROBADO");

        Resultado primera = transaccion.execute(t -> servicio.procesar(evento));
        Resultado segunda = transaccion.execute(t -> servicio.procesar(evento));
        assertThat(primera).isEqualTo(Resultado.INICIADA);
        assertThat(segunda).isEqualTo(Resultado.YA_INICIADA);

        assertThat(disolucionesDe(escenario.grupoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "invalido · expirado, rechazado, en votacion o de otro tipo no disuelven; sin cifras de los duenos falla cerrado")
    void invalido() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var otro = fixtura.otroParticipante(escenario.grupoId());
        var servicio = con(cifras(escenario.participanteId(), otro));

        for (String estado : List.of("EXPIRADO", "RECHAZADO", "ABIERTO")) {
            assertThat(servicio.procesar(acuerdo(escenario.grupoId(), "DISOLUCION_ANTICIPADA", estado)))
                    .isEqualTo(Resultado.IGNORADO);
        }
        assertThat(servicio.procesar(acuerdo(escenario.grupoId(), "ADMISION_REEMPLAZO", "APROBADO")))
                .isEqualTo(Resultado.IGNORADO);
        assertThat(disolucionesDe(escenario.grupoId())).isZero();

        var sinCifras = con(g -> Optional.empty());
        assertThatThrownBy(() -> transaccion.execute(
                        t -> sinCifras.procesar(acuerdo(escenario.grupoId(), "DISOLUCION_ANTICIPADA", "APROBADO"))))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(disolucionesDe(escenario.grupoId())).isZero();
    }
}
