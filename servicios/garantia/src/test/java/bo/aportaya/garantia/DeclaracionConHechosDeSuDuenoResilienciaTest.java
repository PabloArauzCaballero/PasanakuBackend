package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararConLosHechosDeSuDueno;
import bo.aportaya.garantia.aplicacion.CU25DeclararConLosHechosDeSuDueno.Pedido;
import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion;
import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion.Hechos;
import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion.Lectura;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-25 · H1.S2.M2 · declarar con el saldo y los dias de mora de su DUENO. Contra PostgreSQL real; {@code aportes} es un
 * DOBLE declarado de {@link HechosDeLaObligacion} (el adaptador real y su pacto: {@code HechosDeLaObligacionPorHttpTest}
 * y {@code HechosDeLaObligacionPactoWebTest} de aportes; la integracion con los dos servicios vivos es TEST, regla 65).
 * Tres niveles: correcto (el expediente nace con el importe y los dias del dueno); limite (saldo cero y cero dias, la
 * segunda declaracion no abre otro expediente); invalido (el dueno no responde, tira, no existe, falta el adaptador, la
 * obligacion es de otro grupo o participante: no se abre nada).
 */
class DeclaracionConHechosDeSuDuenoResilienciaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private CU25DeclararConLosHechosDeSuDueno con(HechosDeLaObligacion doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("aportes", doble);
        }
        return new CU25DeclararConLosHechosDeSuDueno(expedienteCU, fabrica.getBeanProvider(HechosDeLaObligacion.class));
    }

    private static Hechos hechos(FixturaDeGarantia.Escenario e, String saldo, int dias) {
        return new Hechos(
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de(new BigDecimal(saldo), Moneda.BOB),
                dias);
    }

    private Pedido pedido(UUID usuario, FixturaDeGarantia.Escenario e, String codigo) {
        return new Pedido(
                codigo,
                usuario,
                e.participanteId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.obligacionId(),
                "APORTE_IMPAGO",
                "GRAVE",
                "REPORTE_DE_PARTICIPANTE",
                false,
                "LOG_SISTEMA",
                "Tres recordatorios acusados, sin pago",
                null,
                null);
    }

    private int expedientesDe(UUID obligacion) {
        return contar("SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacion);
    }

    private BigDecimal montoDe(UUID obligacion) {
        return dslFixtura
                .fetchOne(
                        "SELECT monto_involucrado FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        obligacion)
                .get(0, BigDecimal.class);
    }

    private int diasDe(UUID obligacion) {
        return contar(
                "SELECT dias_mora_al_detectar::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                obligacion);
    }

    @Test
    @DisplayName(
            "correcto · el expediente nace con el saldo y los dias de mora que dice aportes, no con los del pedido")
    void correcto() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var cu = con(o -> Lectura.hay(hechos(e, "350.00", 15)));

        var salida = transaccion.execute(t -> cu.declarar(pedido(usuario, e, "EXP-A1"), contextoDe(fixtura.usuario())));

        assertThat(salida.esNuevo()).isTrue();
        assertThat(montoDe(e.obligacionId())).isEqualByComparingTo("350.00");
        assertThat(diasDe(e.obligacionId())).isEqualTo(15);
    }

    @Test
    @DisplayName(
            "limite · saldo cero y cero dias de mora se declaran tal cual; la segunda declaracion no abre otro expediente")
    void limite() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var cu = con(o -> Lectura.hay(hechos(e, "0.00", 0)));

        var primera =
                transaccion.execute(t -> cu.declarar(pedido(usuario, e, "EXP-B1"), contextoDe(fixtura.usuario())));
        var segunda =
                transaccion.execute(t -> cu.declarar(pedido(usuario, e, "EXP-B2"), contextoDe(fixtura.usuario())));

        assertThat(primera.esNuevo()).isTrue();
        assertThat(segunda.esNuevo()).isFalse();
        assertThat(segunda.expedienteId()).isEqualTo(primera.expedienteId());
        assertThat(expedientesDe(e.obligacionId())).isEqualTo(1);
        assertThat(montoDe(e.obligacionId())).isEqualByComparingTo("0.00");
        assertThat(diasDe(e.obligacionId())).isZero();
    }

    @Test
    @DisplayName("invalido · aportes no contesta, tira, o no hay adaptador: 503 AP-CU25-20 y no se abre nada")
    void elDuenoNoResponde() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);

        for (CU25DeclararConLosHechosDeSuDueno cu : new CU25DeclararConLosHechosDeSuDueno[] {
            con(o -> Lectura.noSeSabe()),
            con(o -> {
                throw new IllegalStateException("aportes caido");
            }),
            con(null)
        }) {
            assertThatThrownBy(() -> transaccion.execute(
                            t -> cu.declarar(pedido(usuario, e, "EXP-C1"), contextoDe(fixtura.usuario()))))
                    .isInstanceOf(ServicioNoDisponible.class)
                    .hasMessageContaining("no se declara nada");
        }
        assertThat(expedientesDe(e.obligacionId())).isZero();
    }

    @Test
    @DisplayName("invalido · la obligacion no existe en aportes: 422 AP-CU25-22 y no se abre nada")
    void laObligacionNoExiste() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var cu = con(o -> Lectura.noExiste());

        assertThatThrownBy(() -> transaccion.execute(
                        t -> cu.declarar(pedido(usuario, e, "EXP-D1"), contextoDe(fixtura.usuario()))))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(expedientesDe(e.obligacionId())).isZero();
    }

    @Test
    @DisplayName(
            "invalido · la obligacion es de otro grupo, periodo, cupo o participante que el declarado: 422 y no se abre nada")
    void laObligacionNoEsLaDeclarada() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var deOtros = new Hechos[] {
            new Hechos(e.obligacionId(), UUID.randomUUID(), e.periodoId(), e.cupoId(), e.participanteId(), bob(), 5),
            new Hechos(e.obligacionId(), e.grupoId(), UUID.randomUUID(), e.cupoId(), e.participanteId(), bob(), 5),
            new Hechos(e.obligacionId(), e.grupoId(), e.periodoId(), UUID.randomUUID(), e.participanteId(), bob(), 5),
            new Hechos(e.obligacionId(), e.grupoId(), e.periodoId(), e.cupoId(), UUID.randomUUID(), bob(), 5)
        };

        for (Hechos h : deOtros) {
            var cu = con(o -> Lectura.hay(h));
            assertThatThrownBy(() -> transaccion.execute(
                            t -> cu.declarar(pedido(usuario, e, "EXP-E1"), contextoDe(fixtura.usuario()))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("no corresponde");
        }
        assertThat(expedientesDe(e.obligacionId())).isZero();
    }

    private static Dinero bob() {
        return Dinero.de("100.00", Moneda.BOB);
    }
}
