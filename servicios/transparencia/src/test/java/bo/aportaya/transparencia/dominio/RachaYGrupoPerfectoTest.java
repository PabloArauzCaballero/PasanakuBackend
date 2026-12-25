package bo.aportaya.transparencia.dominio;

import static bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo.ATRASO_EN_PROCESO;
import static bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo.ATRASO_FIRME;
import static bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo.ATRASO_RECUPERADO;
import static bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo.PUNTUAL;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.transparencia.dominio.GrupoPerfecto.Veredicto;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · Racha recuperable por debido proceso y logro «Grupo perfecto» (idempotente por ciclo). Funciones puras
 * con datos sinteticos. Los tres niveles: correcto, limite (vacio, un solo participante, el atraso recuperado cuenta) e
 * invalido (atraso firme, expediente aun en proceso, ciclo abierto).
 */
class RachaYGrupoPerfectoTest {

    private static final UUID A = UUID.fromString("d1000000-0000-4000-8000-00000000000a");
    private static final UUID B = UUID.fromString("d1000000-0000-4000-8000-00000000000b");
    /** Dato sintetico del test: el minimo real es un parametro. */
    private static final int MINIMO = 2;

    private static final UUID GRUPO = UUID.fromString("d1000000-0000-4000-8000-0000000000ff");

    @Test
    @DisplayName("correcto · seis aportes puntuales seguidos: racha actual 6, mejor 6")
    void rachaLimpia() {
        var r = RachaDePuntualidad.de(List.of(PUNTUAL, PUNTUAL, PUNTUAL, PUNTUAL, PUNTUAL, PUNTUAL));
        assertThat(r).isEqualTo(new RachaDePuntualidad.Racha(6, 6, false));
    }

    @Test
    @DisplayName("correcto · un atraso FIRME corta la racha; la mejor se conserva")
    void atrasoFirmeCorta() {
        var r = RachaDePuntualidad.de(List.of(PUNTUAL, PUNTUAL, PUNTUAL, ATRASO_FIRME, PUNTUAL, PUNTUAL));
        assertThat(r.actual()).isEqualTo(2);
        assertThat(r.mejor()).isEqualTo(3);
    }

    @Test
    @DisplayName("correcto · recuperable por debido proceso: un atraso resuelto a favor cuenta y no corta")
    void atrasoRecuperadoCuenta() {
        var r = RachaDePuntualidad.de(List.of(PUNTUAL, PUNTUAL, ATRASO_RECUPERADO, PUNTUAL));
        assertThat(r.actual()).isEqualTo(4);
        assertThat(r.congelada()).isFalse();
    }

    @Test
    @DisplayName("limite · un atraso en proceso congela la racha: ni suma ni corta hasta que haya resolucion firme")
    void atrasoEnProcesoCongela() {
        var r = RachaDePuntualidad.de(List.of(PUNTUAL, PUNTUAL, ATRASO_EN_PROCESO, PUNTUAL));
        assertThat(r.actual()).isEqualTo(3);
        assertThat(r.congelada()).isTrue();
    }

    @Test
    @DisplayName("limite · sin periodos la racha es cero y el resultado es determinista")
    void sinPeriodos() {
        assertThat(RachaDePuntualidad.de(List.of())).isEqualTo(new RachaDePuntualidad.Racha(0, 0, false));
        var h = List.of(PUNTUAL, ATRASO_FIRME, PUNTUAL);
        assertThat(RachaDePuntualidad.de(h)).isEqualTo(RachaDePuntualidad.de(h));
    }

    private static Map<UUID, List<Periodo>> grupo(List<Periodo> a, List<Periodo> b) {
        return Map.of(A, a, B, b);
    }

    @Test
    @DisplayName(
            "correcto · todos puntuales en un ciclo cerrado: se otorga Grupo perfecto (tambien con un atraso recuperado)")
    void otorga() {
        assertThat(GrupoPerfecto.evaluar(true, grupo(List.of(PUNTUAL, PUNTUAL), List.of(PUNTUAL, PUNTUAL)), MINIMO))
                .isEqualTo(Veredicto.OTORGAR);
        assertThat(GrupoPerfecto.evaluar(
                        true, grupo(List.of(PUNTUAL, ATRASO_RECUPERADO), List.of(PUNTUAL, PUNTUAL)), MINIMO))
                .isEqualTo(Veredicto.OTORGAR);
    }

    @Test
    @DisplayName(
            "correcto · idempotente: la clave del logro es la misma para el mismo grupo y ciclo, distinta para otro ciclo")
    void claveDeterminista() {
        assertThat(GrupoPerfecto.claveDeIdempotencia(GRUPO, 3)).isEqualTo(GrupoPerfecto.claveDeIdempotencia(GRUPO, 3));
        assertThat(GrupoPerfecto.claveDeIdempotencia(GRUPO, 3))
                .isNotEqualTo(GrupoPerfecto.claveDeIdempotencia(GRUPO, 4));
        assertThat(GrupoPerfecto.claveDeIdempotencia(GRUPO, 3)).isEqualTo("GRUPO_PERFECTO:" + GRUPO + ":3");
    }

    @Test
    @DisplayName("limite · un grupo de una sola persona o con alguien sin periodos no es «perfecto»")
    void bordes() {
        assertThat(GrupoPerfecto.evaluar(true, Map.of(A, List.of(PUNTUAL)), MINIMO))
                .isEqualTo(Veredicto.NO_CORRESPONDE);
        assertThat(GrupoPerfecto.evaluar(true, grupo(List.of(PUNTUAL), List.of()), MINIMO))
                .isEqualTo(Veredicto.NO_CORRESPONDE);
        assertThat(GrupoPerfecto.evaluar(true, Map.of(), MINIMO)).isEqualTo(Veredicto.NO_CORRESPONDE);
    }

    @Test
    @DisplayName(
            "invalido · ciclo abierto o con un atraso firme no se otorga; con un expediente en proceso queda pendiente")
    void noCorresponde() {
        assertThat(GrupoPerfecto.evaluar(false, grupo(List.of(PUNTUAL), List.of(PUNTUAL)), MINIMO))
                .isEqualTo(Veredicto.NO_CORRESPONDE);
        assertThat(GrupoPerfecto.evaluar(true, grupo(List.of(PUNTUAL), List.of(ATRASO_FIRME)), MINIMO))
                .isEqualTo(Veredicto.NO_CORRESPONDE);
        assertThat(GrupoPerfecto.evaluar(true, grupo(List.of(PUNTUAL), List.of(ATRASO_EN_PROCESO)), MINIMO))
                .isEqualTo(Veredicto.PENDIENTE_DE_EXPEDIENTES);
    }
}
