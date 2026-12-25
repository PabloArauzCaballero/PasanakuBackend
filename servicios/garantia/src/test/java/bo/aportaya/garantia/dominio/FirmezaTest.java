package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.dominio.Firmeza.Hechos;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S6.M1 · «FIRME» se deduce de los hechos y de un reloj que entra por argumento (sin reloj interno).
 * Los tres niveles: correcto (los caminos felices del proceso), limite (el instante exacto del plazo) e invalido
 * (hechos que no encajan: expediente cerrado, apelacion desistida).
 */
class FirmezaTest {

    private static final OffsetDateTime T0 = OffsetDateTime.of(2026, 12, 1, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime LIMITE_DESCARGO = T0.plusDays(5);
    private static final Duration APELACION = Duration.ofDays(5);

    private static Hechos sinDescargo(String estado) {
        return new Hechos(estado, LIMITE_DESCARGO, null, null, null);
    }

    private static Hechos conDescargo(String estadoDescargo, OffsetDateTime resueltoEn, String apelacion) {
        return new Hechos(
                "NOTIFICADO",
                LIMITE_DESCARGO,
                estadoDescargo,
                resueltoEn == null ? null : resueltoEn.plus(APELACION),
                apelacion);
    }

    @Test
    @DisplayName("correcto · antes de vencer el plazo de descargo no esta firme; vencido y sin descargo, si")
    void sinDescargo() {
        assertThat(Firmeza.de(sinDescargo("NOTIFICADO"), T0.plusDays(1))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(Firmeza.de(sinDescargo("NOTIFICADO"), T0.plusDays(6))).isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName("correcto · descargo presentado sin resolver nunca queda firme, aunque pase el plazo")
    void descargoSinResolver() {
        var h = conDescargo("PRESENTADO", null, null);
        assertThat(Firmeza.de(h, T0.plusDays(30))).isEqualTo(Situacion.DESCARGO_SIN_RESOLVER);
        assertThat(Firmeza.de(conDescargo("EN_ANALISIS", null, null), T0.plusDays(30)))
                .isEqualTo(Situacion.DESCARGO_SIN_RESOLVER);
    }

    @Test
    @DisplayName("correcto · descargo aceptado cierra; rechazado deja plazo de apelacion y despues queda firme")
    void descargoResuelto() {
        assertThat(Firmeza.de(conDescargo("ACEPTADO", T0.plusDays(2), null), T0.plusDays(30)))
                .isEqualTo(Situacion.TERMINADO);
        var rechazado = conDescargo("RECHAZADO", T0.plusDays(2), null);
        assertThat(Firmeza.de(rechazado, T0.plusDays(3))).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
        assertThat(Firmeza.de(rechazado, T0.plusDays(8))).isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName("correcto · la apelacion abierta frena, la aceptada cierra, la rechazada deja firme")
    void apelacion() {
        var resuelto = T0.plusDays(2);
        var tarde = T0.plusDays(60);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "PRESENTADA"), tarde))
                .isEqualTo(Situacion.EN_APELACION);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "EN_REVISION"), tarde))
                .isEqualTo(Situacion.EN_APELACION);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "ACEPTADA"), tarde))
                .isEqualTo(Situacion.TERMINADO);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "RECHAZADA"), resuelto))
                .isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName("limite · en el instante exacto del plazo todavia no esta firme; un microsegundo despues, si")
    void limites() {
        assertThat(Firmeza.de(sinDescargo("NOTIFICADO"), LIMITE_DESCARGO)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(Firmeza.de(sinDescargo("NOTIFICADO"), LIMITE_DESCARGO.plusNanos(1000)))
                .isEqualTo(Situacion.FIRME);

        var resuelto = T0.plusDays(2);
        var rechazado = conDescargo("RECHAZADO", resuelto, null);
        assertThat(Firmeza.de(rechazado, resuelto.plus(APELACION))).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
        assertThat(Firmeza.de(rechazado, resuelto.plus(APELACION).plusNanos(1000)))
                .isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName(
            "invalido · un expediente cerrado no se sanciona nunca; una apelacion desistida cuenta como no apelada")
    void invalidos() {
        for (String cerrado : new String[] {"SUBSANADO", "ANULADO_POR_ERROR", "CASTIGADO_INCOBRABLE"}) {
            assertThat(Firmeza.de(sinDescargo(cerrado), T0.plusDays(60))).isEqualTo(Situacion.TERMINADO);
        }
        var resuelto = T0.plusDays(2);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "DESISTIDA"), resuelto.plusDays(1)))
                .isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
        assertThat(Firmeza.de(conDescargo("RECHAZADO", resuelto, "DESISTIDA"), resuelto.plusDays(9)))
                .isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName("invalido · sin constancia del aviso el plazo no corre: nunca queda firme (R-GAR-21)")
    void sinConstancia() {
        var unAnioDespues = T0.plusYears(1);
        assertThat(Firmeza.de(new Hechos("NOTIFICADO", null, null, null, null), unAnioDespues))
                .isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(Firmeza.de(new Hechos("NOTIFICADO", LIMITE_DESCARGO, "RECHAZADO", null, null), unAnioDespues))
                .isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
    }

    @Test
    @DisplayName("determinista · los mismos hechos y la misma hora dan siempre la misma situacion")
    void determinista() {
        var h = conDescargo("RECHAZADO", T0.plusDays(2), null);
        assertThat(Firmeza.de(h, T0.plusDays(4))).isEqualTo(Firmeza.de(h, T0.plusDays(4)));
    }
}
