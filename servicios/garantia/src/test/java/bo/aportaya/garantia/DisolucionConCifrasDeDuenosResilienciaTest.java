package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos.CifrasDelGrupo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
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
 * CU-67 · F1.L2.M04 · disolver con las cifras de sus duenos. DOBLE declarado de {@link CifrasDeLosDuenos}: aportes,
 * entregas y nucleo-financiero todavia no exponen esas cifras, asi que esto prueba el CONTRATO que garantia espera en
 * sus tres niveles (regla 65) y no sustituye la integracion real.
 */
class DisolucionConCifrasDeDuenosResilienciaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private CU67DisolverConCifrasDeSusDuenos con(CifrasDeLosDuenos doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("duenos", doble);
        }
        return new CU67DisolverConCifrasDeSusDuenos(disolucionCU, fabrica.getBeanProvider(CifrasDeLosDuenos.class));
    }

    private int disolucionesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
    }

    @Test
    @DisplayName(
            "correcto · los duenos dan seis cupos, tres ya cobrados: se reparte la masa que dicen ellos, no el cuerpo")
    void correcto() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var participantes = new java.util.ArrayList<UUID>(List.of(escenario.participanteId()));
        for (int i = 1; i < 6; i++) {
            participantes.add(fixtura.otroParticipante(escenario.grupoId()));
        }
        var posiciones = new java.util.ArrayList<Posicion>();
        for (int i = 0; i < 6; i++) {
            posiciones.add(new Posicion(participantes.get(i), bob("2000.00"), i < 3 ? bob("4000.00") : bob("0.00")));
        }
        var cu =
                con(g -> Optional.of(new CifrasDelGrupo(bob("12000.00"), bob("12000.00"), bob("6000.00"), posiciones)));

        var salida = transaccion.execute(t -> cu.iniciar(
                escenario.grupoId(),
                "MORA_GENERALIZADA",
                "Tres cupos en mora sostenida",
                contextoDe(fixtura.usuario())));

        assertThat(salida.totalADevolver()).isEqualByComparingTo(bob("6000.00"));
        assertThat(salida.totalACobrar()).isEqualByComparingTo(bob("6000.00"));
        assertThat(disolucionesDe(escenario.grupoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · sin participantes que liquidar no se disuelve (AP-CU67-02) y no queda nada guardado")
    void limite() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var cu = con(g -> Optional.of(new CifrasDelGrupo(bob("0.00"), bob("0.00"), bob("0.00"), List.of())));

        assertThatThrownBy(() -> transaccion.execute(t -> cu.iniciar(
                        escenario.grupoId(), "MORA_GENERALIZADA", "Sin nadie", contextoDe(fixtura.usuario()))))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(disolucionesDe(escenario.grupoId())).isZero();
    }

    @Test
    @DisplayName(
            "invalido · algun dueno caido, sin respuesta o sin adaptador: 503 reintentable y no se guarda ninguna disolucion")
    void invalido() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        CifrasDeLosDuenos sinRespuesta = g -> Optional.empty();
        CifrasDeLosDuenos seCayo = g -> {
            throw new IllegalStateException("timeout");
        };

        for (var doble : java.util.Arrays.asList(sinRespuesta, seCayo, null)) {
            assertThatThrownBy(() -> con(doble)
                            .iniciar(
                                    escenario.grupoId(),
                                    "MORA_GENERALIZADA",
                                    "Sin duenos",
                                    contextoDe(fixtura.usuario())))
                    .isInstanceOf(ServicioNoDisponible.class);
        }
        assertThat(disolucionesDe(escenario.grupoId())).isZero();
    }
}
