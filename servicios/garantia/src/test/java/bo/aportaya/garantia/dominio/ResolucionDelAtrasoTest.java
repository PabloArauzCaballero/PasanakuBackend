package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.dominio.Firmeza.Hechos;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · la resolucion del atraso para «Grupo perfecto»: funcion pura de los hechos del expediente, con la hora como
 * argumento. Correcto (en proceso, firme, a favor), limite (el instante exacto del plazo, el cierre por subsanacion) e
 * invalido (un estado de apelacion que no se conoce no se toma como a favor).
 */
class ResolucionDelAtrasoTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneOffset.UTC);
    private static final Duration APELACION = Duration.ofDays(5);

    private static ResolucionDelAtraso de(
            String estado, OffsetDateTime limite, String descargo, OffsetDateTime resuelto, String apelacion) {
        OffsetDateTime limiteDeApelacion = resuelto == null ? null : resuelto.plus(APELACION);
        return ResolucionDelAtraso.de(new Hechos(estado, limite, descargo, limiteDeApelacion, apelacion), AHORA);
    }

    @Test
    @DisplayName("correcto: plazo de descargo abierto, descargo sin resolver y apelacion en curso estan EN_PROCESO")
    void enProceso() {
        assertThat(de("NOTIFICADO", AHORA.plusDays(1), null, null, null)).isEqualTo(ResolucionDelAtraso.EN_PROCESO);
        assertThat(de("NOTIFICADO", AHORA.minusDays(9), "PRESENTADO", null, null))
                .isEqualTo(ResolucionDelAtraso.EN_PROCESO);
        assertThat(de("NOTIFICADO", AHORA.minusDays(9), "RECHAZADO", AHORA.minusDays(1), null))
                .isEqualTo(ResolucionDelAtraso.EN_PROCESO);
        assertThat(de("NOTIFICADO", AHORA.minusDays(9), "RECHAZADO", AHORA.minusDays(9), "PRESENTADA"))
                .isEqualTo(ResolucionDelAtraso.EN_PROCESO);
    }

    @Test
    @DisplayName("correcto: vencido el plazo sin descargo, o apelacion rechazada, queda FIRME")
    void firme() {
        assertThat(de("NOTIFICADO", AHORA.minusDays(1), null, null, null)).isEqualTo(ResolucionDelAtraso.FIRME);
        assertThat(de("NOTIFICADO", AHORA.minusDays(30), "RECHAZADO", AHORA.minusDays(20), "RECHAZADA"))
                .isEqualTo(ResolucionDelAtraso.FIRME);
    }

    @Test
    @DisplayName("correcto: anulado por error, descargo aceptado y apelacion aceptada son A_FAVOR_DE_LA_PERSONA")
    void aFavor() {
        assertThat(de("ANULADO_POR_ERROR", AHORA.minusDays(1), null, null, null))
                .isEqualTo(ResolucionDelAtraso.A_FAVOR_DE_LA_PERSONA);
        assertThat(de("NOTIFICADO", AHORA.minusDays(9), "ACEPTADO", AHORA.minusDays(1), null))
                .isEqualTo(ResolucionDelAtraso.A_FAVOR_DE_LA_PERSONA);
        assertThat(de("NOTIFICADO", AHORA.minusDays(30), "RECHAZADO", AHORA.minusDays(20), "ACEPTADA"))
                .isEqualTo(ResolucionDelAtraso.A_FAVOR_DE_LA_PERSONA);
    }

    @Test
    @DisplayName(
            "limite: subsanado, castigado o prescrito se cierran CON el atraso (no a favor); el instante exacto del "
                    + "plazo de descargo todavia es EN_PROCESO")
    void limites() {
        for (String estado : new String[] {"SUBSANADO", "CASTIGADO_INCOBRABLE", "PRESCRITO"}) {
            assertThat(de(estado, AHORA.minusDays(1), null, null, null))
                    .as(estado)
                    .isEqualTo(ResolucionDelAtraso.CERRADO_CON_ATRASO);
        }
        assertThat(de("NOTIFICADO", AHORA, null, null, null)).isEqualTo(ResolucionDelAtraso.EN_PROCESO);
    }

    @Test
    @DisplayName(
            "invalido: un estado de apelacion desconocido o DESISTIDA no es a favor de la persona; cuenta como si no hubiera apelado")
    void apelacionDesconocida() {
        assertThat(de("NOTIFICADO", AHORA.minusDays(1), null, null, "DESISTIDA"))
                .isEqualTo(ResolucionDelAtraso.FIRME);
        assertThat(de("NOTIFICADO", AHORA.minusDays(1), null, null, "RARA")).isEqualTo(ResolucionDelAtraso.FIRME);
    }
}
