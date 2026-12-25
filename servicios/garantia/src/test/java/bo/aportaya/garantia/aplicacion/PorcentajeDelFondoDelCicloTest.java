package bo.aportaya.garantia.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.BeneficioPorNivel.NivelSinPorcentaje;
import bo.aportaya.garantia.dominio.puertos.NivelDelParticipante;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M2 · «Subir de nivel cambia el porcentaje del fondo en el ciclo siguiente». Contra un DOBLE de
 * {@code transparencia} ({@link NivelDelParticipante} como lambda, regla 65; la tabla es SINTETICA, no los valores del
 * piloto): correcto (el nivel sube y cambia el siguiente ciclo), limite (el instante exacto del cambio, porcentaje cero,
 * la tabla cambia sin reiniciar) e invalido (servicio sin respuesta, nivel sin porcentaje).
 * Queda pendiente contra {@code transparencia} real y conectado al aporte al fondo (H3.S3.M1).
 */
class PorcentajeDelFondoDelCicloTest {

    private static final UUID PERSONA = UUID.fromString("c1000000-0000-4000-8000-000000000001");
    private static final OffsetDateTime CICLO_1 = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime CICLO_2 = CICLO_1.plusMonths(1);
    private static final OffsetDateTime CAMBIO_DE_NIVEL = CICLO_1.plusDays(15);
    private static final Map<String, BigDecimal> TABLA = Map.of(
            "NIVEL-INICIAL",
            new BigDecimal("2.00"),
            "NIVEL-ALTO",
            new BigDecimal("1.50"),
            "NIVEL-TOP",
            BigDecimal.ZERO);

    /** El nivel sube en CAMBIO_DE_NIVEL (inclusive): antes era inicial, desde ahi es alto. */
    private static final NivelDelParticipante SUBE_A_MITAD_DE_CICLO =
            (usuario, instante) -> Optional.of(instante.isBefore(CAMBIO_DE_NIVEL) ? "NIVEL-INICIAL" : "NIVEL-ALTO");

    @Test
    @DisplayName("correcto · subir de nivel a mitad del ciclo no cambia ese ciclo, cambia el siguiente")
    void subirDeNivelCambiaElCicloSiguiente() {
        var porcentaje = new PorcentajeDelFondoDelCiclo(SUBE_A_MITAD_DE_CICLO, () -> TABLA);

        assertThat(porcentaje.para(PERSONA, CICLO_1)).isEqualByComparingTo("2.00");
        assertThat(porcentaje.para(PERSONA, CICLO_2)).isEqualByComparingTo("1.50");
    }

    @Test
    @DisplayName("correcto · la misma persona en el mismo ciclo da siempre el mismo porcentaje")
    void determinista() {
        var porcentaje = new PorcentajeDelFondoDelCiclo(SUBE_A_MITAD_DE_CICLO, () -> TABLA);

        assertThat(porcentaje.para(PERSONA, CICLO_2)).isEqualByComparingTo(porcentaje.para(PERSONA, CICLO_2));
    }

    @Test
    @DisplayName("limite · un ciclo que arranca en el instante exacto del cambio ya cobra el porcentaje nuevo")
    void instanteExactoDelCambio() {
        var porcentaje = new PorcentajeDelFondoDelCiclo(SUBE_A_MITAD_DE_CICLO, () -> TABLA);

        assertThat(porcentaje.para(PERSONA, CAMBIO_DE_NIVEL.minusNanos(1000))).isEqualByComparingTo("2.00");
        assertThat(porcentaje.para(PERSONA, CAMBIO_DE_NIVEL)).isEqualByComparingTo("1.50");
    }

    @Test
    @DisplayName("limite · un nivel con porcentaje cero es un valor valido, no un faltante")
    void porcentajeCero() {
        var porcentaje = new PorcentajeDelFondoDelCiclo((u, i) -> Optional.of("NIVEL-TOP"), () -> TABLA);

        assertThat(porcentaje.para(PERSONA, CICLO_1)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName(
            "limite · si el registro de parametros cambia, el siguiente calculo ya usa el valor nuevo (sin reiniciar)")
    void laTablaSeLeeEnElMomento() {
        var vigente = new AtomicReference<>(TABLA);
        var porcentaje = new PorcentajeDelFondoDelCiclo((u, i) -> Optional.of("NIVEL-ALTO"), vigente::get);

        assertThat(porcentaje.para(PERSONA, CICLO_2)).isEqualByComparingTo("1.50");
        vigente.set(Map.of("NIVEL-ALTO", new BigDecimal("1.25")));
        assertThat(porcentaje.para(PERSONA, CICLO_2)).isEqualByComparingTo("1.25");
    }

    @Test
    @DisplayName("invalido · transparencia no contesta: se rechaza, no se supone un nivel")
    void sinRespuestaDelServicio() {
        var porcentaje = new PorcentajeDelFondoDelCiclo((u, i) -> Optional.empty(), () -> TABLA);

        assertThatThrownBy(() -> porcentaje.para(PERSONA, CICLO_1))
                .isInstanceOf(PorcentajeDelFondoDelCiclo.NivelDesconocido.class)
                .hasMessageContaining("No se pudo saber el nivel");
    }

    @Test
    @DisplayName("invalido · un nivel sin porcentaje cargado se rechaza nombrando el nivel y los que si tienen valor")
    void nivelSinPorcentaje() {
        var porcentaje = new PorcentajeDelFondoDelCiclo((u, i) -> Optional.of("NIVEL-NUEVO"), () -> TABLA);

        assertThatThrownBy(() -> porcentaje.para(PERSONA, CICLO_1))
                .isInstanceOf(NivelSinPorcentaje.class)
                .hasMessageContaining("NIVEL-NUEVO")
                .hasMessageContaining("NIVEL-ALTO, NIVEL-INICIAL, NIVEL-TOP");
    }

    @Test
    @DisplayName("invalido · una tabla vacia no inventa un porcentaje")
    void tablaVacia() {
        var porcentaje = new PorcentajeDelFondoDelCiclo((u, i) -> Optional.of("NIVEL-INICIAL"), Map::of);

        assertThatThrownBy(() -> porcentaje.para(PERSONA, CICLO_1)).isInstanceOf(NivelSinPorcentaje.class);
    }
}
