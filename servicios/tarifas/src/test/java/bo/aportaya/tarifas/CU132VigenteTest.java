package bo.aportaya.tarifas;

import static bo.aportaya.tarifas.generado.Tables.PARAMETRO_FINANCIERO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.aplicacion.CU132RegistroDeParametros;
import bo.aportaya.tarifas.dominio.VersionDelParametro;
import bo.aportaya.tarifas.infraestructura.ParametroRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S8.M2 · lo que {@code garantia} y {@code entregas} leen: las versiones APROBADAS y en vigor, contra la base real.
 * Tres niveles: correcto (aprobada y vigente), limite (solo propuesta, vigencia futura, la mas reciente gana) e
 * invalido (sin ninguna version: AP-CU132-06 nombrando el codigo; codigo fuera del catalogo). Datos sinteticos.
 */
class CU132VigenteTest extends BaseDeTarifas {

    private static final LocalDate FECHA = LocalDate.parse("2025-12-30");

    private CU132RegistroDeParametros cu132;
    private String codigo;
    private final UUID propone = UUID.randomUUID();
    private final UUID aprueba = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        cu132 = new CU132RegistroDeParametros(new Datos(dsl), new ParametroRepositorio(), Reloj.delSistema());
        codigo = "VIGENTE_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        dslFixtura
                .insertInto(PARAMETRO_FINANCIERO)
                .set(PARAMETRO_FINANCIERO.CODIGO, codigo)
                .set(PARAMETRO_FINANCIERO.DESCRIPCION, "Parámetro sintético de prueba")
                .set(PARAMETRO_FINANCIERO.UNIDAD, "DIAS")
                .set(PARAMETRO_FINANCIERO.POR_NIVEL, false)
                .execute();
    }

    private VersionDelParametro proponer(String valor, OffsetDateTime vigenteDesde) {
        var nueva = new CU132RegistroDeParametros.Propuesta(
                Optional.empty(),
                new BigDecimal(valor),
                Optional.empty(),
                vigenteDesde,
                "Acta sintética",
                "REF",
                FECHA);
        return transaccion.execute(t -> cu132.proponer(codigo, nueva, UUID.randomUUID(), contextoDe(propone)));
    }

    private void aprobar(VersionDelParametro v) {
        transaccion.execute(t -> cu132.aprobar(v.id(), contextoDe(aprueba)));
    }

    private java.util.List<VersionDelParametro> vigentes() {
        return transaccion.execute(t -> cu132.vigentesDe(codigo, contextoDe(UUID.randomUUID())));
    }

    @Test
    @DisplayName("Dada una versión de parámetro APROBADA y en vigor"
            + " · Cuando garantía o entregas consultan su valor vigente"
            + " · Entonces reciben el valor exacto de esa versión y ningún otro")
    void aprobadaYVigente() {
        aprobar(proponer("1.5", OffsetDateTime.parse("2026-01-01T00:00:00Z")));

        assertThat(vigentes()).singleElement().satisfies(v -> {
            assertThat(v.valor()).isEqualByComparingTo("1.5");
            assertThat(v.estado()).isEqualTo("APROBADA");
        });
    }

    @Test
    @DisplayName("Dado un parámetro con una propuesta sin aprobar y una versión aprobada con vigencia futura"
            + " · Cuando garantía o entregas consultan su valor vigente"
            + " · Entonces ninguna de las dos cuenta como vigente")
    void propuestaYFuturaNoCuentan() {
        proponer("9", OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        aprobar(proponer("7", OffsetDateTime.now().plusYears(1)));

        assertThatThrownBy(this::vigentes)
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining(codigo)
                .hasMessageContaining("no tiene una versión aprobada en vigor");
    }

    @Test
    @DisplayName("Dado un parámetro con dos versiones aprobadas ya en vigor"
            + " · Cuando garantía o entregas consultan su valor vigente"
            + " · Entonces rige la de vigencia más reciente y la anterior queda en el historial")
    void rigeLaMasReciente() {
        aprobar(proponer("3", OffsetDateTime.parse("2026-01-01T00:00:00Z")));
        aprobar(proponer("4", OffsetDateTime.parse("2026-02-01T00:00:00Z")));

        assertThat(vigentes()).singleElement().satisfies(v -> assertThat(v.valor())
                .isEqualByComparingTo("4"));
        java.util.List<VersionDelParametro> historial =
                transaccion.execute(t -> cu132.historial(codigo, contextoDe(aprueba)));
        assertThat(historial).hasSize(2);
    }

    @Test
    @DisplayName("Dado un parámetro sin versión aprobada en vigor"
            + " · Cuando garantía o entregas consultan su valor vigente"
            + " · Entonces se rechaza nombrando el código y nadie recibe un valor por defecto")
    void sinCargar() {
        assertThatThrownBy(this::vigentes).isInstanceOf(ErrorDeNegocio.class).hasMessageContaining(codigo);
    }

    @Test
    @DisplayName("Rechaza consultar un parámetro que no está en el catálogo cerrado")
    void fueraDelCatalogo() {
        assertThatThrownBy(() -> transaccion.execute(
                        t -> cu132.vigentesDe("NO_EXISTE_EN_EL_CATALOGO", contextoDe(UUID.randomUUID()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("catálogo");
    }
}
