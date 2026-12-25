package bo.aportaya.tarifas;

import static bo.aportaya.tarifas.generado.Tables.PARAMETRO_FINANCIERO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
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
 * CU-132 · L10: el rechazo con motivo contra la base real. Mismas tres capas que la aprobación: el caso de uso, la
 * precondición del {@code UPDATE} y los CHECK de la base. Datos sintéticos; ningún valor es real.
 */
class CU132RechazoTest extends BaseDeTarifas {

    private static final OffsetDateTime VIGENTE = OffsetDateTime.parse("2026-01-01T00:00:00Z");
    private static final String MOTIVO = "La referencia del acta no coincide con el valor propuesto.";

    private CU132RegistroDeParametros cu132;
    private String codigo;
    private final UUID propone = UUID.randomUUID();
    private final UUID revisa = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        cu132 = new CU132RegistroDeParametros(new Datos(dsl), new ParametroRepositorio(), Reloj.delSistema());
        codigo = "RECHAZO_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        dslFixtura
                .insertInto(PARAMETRO_FINANCIERO)
                .set(PARAMETRO_FINANCIERO.CODIGO, codigo)
                .set(PARAMETRO_FINANCIERO.DESCRIPCION, "Parámetro sintético de prueba")
                .set(PARAMETRO_FINANCIERO.UNIDAD, "DIAS")
                .set(PARAMETRO_FINANCIERO.POR_NIVEL, false)
                .execute();
    }

    private VersionDelParametro proponer(String valor) {
        var propuesta = new CU132RegistroDeParametros.Propuesta(
                Optional.empty(),
                new BigDecimal(valor),
                Optional.empty(),
                VIGENTE,
                "Acta sintética",
                "REF-PRUEBA",
                LocalDate.parse("2025-12-30"));
        return transaccion.execute(t -> cu132.proponer(codigo, propuesta, UUID.randomUUID(), contextoDe(propone)));
    }

    private VersionDelParametro rechazar(UUID version, String motivo, UUID persona) {
        return transaccion.execute(t -> cu132.rechazar(version, motivo, contextoDe(persona)));
    }

    private static void conCodigo(Throwable error, int numero) {
        assertThat(error).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) error).codigo()).isEqualTo(CodigoError.de(132, numero));
    }

    @Test
    @DisplayName(
            "Dada una versión de parámetro propuesta por una persona · Cuando otra persona la rechaza con un motivo"
                    + " · Entonces la versión queda RECHAZADA con quién la rechazó y por qué, y no rige")
    void otraPersonaRechazaConMotivo() {
        var v = proponer("5");

        var rechazada = rechazar(v.id(), "  " + MOTIVO + "  ", revisa);

        assertThat(rechazada.estado()).isEqualTo("RECHAZADA");
        assertThat(rechazada.rechazadoPor()).contains(revisa);
        assertThat(rechazada.motivoRechazo()).contains(MOTIVO);
        assertThat(rechazada.aprobadoPor()).isEmpty();
        var enCatalogo = transaccion.execute(t -> cu132.catalogo(contextoDe(revisa))).stream()
                .filter(e -> e.parametro().catalogo().codigo().equals(codigo))
                .findFirst()
                .orElseThrow();
        assertThat(enCatalogo.vigentes()).isEmpty();
        assertThat(enCatalogo.propuestas()).isEmpty();
        var historial = transaccion.execute(t -> cu132.historial(codigo, contextoDe(propone)));
        assertThat(historial).singleElement().satisfies(h -> assertThat(h.motivoRechazo())
                .contains(MOTIVO));
    }

    @Test
    @DisplayName("Dada una versión de parámetro propuesta por una persona · Cuando la misma persona intenta rechazarla"
            + " · Entonces falla con AP-CU132-03 y la versión sigue PROPUESTA")
    void quienProponeNoRechaza() {
        var v = proponer("5");

        assertThatThrownBy(() -> rechazar(v.id(), MOTIVO, propone)).satisfies(e -> conCodigo(e, 3));
        assertThat(contar(
                        "select count(*) from tarifas.version_parametro where id = ? and estado = 'PROPUESTA'", v.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una versión de parámetro propuesta · Cuando se la rechaza con un motivo de menos de 10 o más de"
            + " 500 caracteres útiles · Entonces falla con AP-CU132-07, y con 10 o con 500 caracteres se rechaza")
    void motivoEnSusBordes() {
        var v = proponer("5");
        assertThatThrownBy(() -> rechazar(v.id(), "123456789", revisa)).satisfies(e -> conCodigo(e, 7));
        assertThatThrownBy(() -> rechazar(v.id(), "          ", revisa)).satisfies(e -> conCodigo(e, 7));
        assertThatThrownBy(() -> rechazar(v.id(), "x".repeat(501), revisa)).satisfies(e -> conCodigo(e, 7));
        assertThat(rechazar(v.id(), "1234567890", revisa).estado()).isEqualTo("RECHAZADA");

        var otra = proponer("6");
        assertThat(rechazar(otra.id(), "x".repeat(500), revisa).motivoRechazo())
                .hasValueSatisfying(m -> assertThat(m).hasSize(500));
    }

    @Test
    @DisplayName("Reintento · el mismo rechazo de la misma persona devuelve la misma versión sin volver a escribir")
    void reintentoIdempotente() {
        var v = proponer("5");
        var primera = rechazar(v.id(), MOTIVO, revisa);
        var segunda = rechazar(v.id(), MOTIVO, revisa);

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(segunda.motivoRechazo()).isEqualTo(primera.motivoRechazo());
    }

    @Test
    @DisplayName("Dada una versión de parámetro ya aprobada o rechazada · Cuando alguien intenta rechazarla o aprobarla"
            + " · Entonces falla con AP-CU132-04 y conserva su resolución")
    void yaResuelta() {
        var aprobada = proponer("5");
        transaccion.execute(t -> cu132.aprobar(aprobada.id(), contextoDe(revisa)));
        assertThatThrownBy(() -> rechazar(aprobada.id(), MOTIVO, UUID.randomUUID()))
                .satisfies(e -> conCodigo(e, 4));

        var rechazada = proponer("6");
        rechazar(rechazada.id(), MOTIVO, revisa);
        assertThatThrownBy(() -> transaccion.execute(t -> cu132.aprobar(rechazada.id(), contextoDe(UUID.randomUUID()))))
                .satisfies(e -> conCodigo(e, 4));
        assertThatThrownBy(() -> rechazar(rechazada.id(), MOTIVO, UUID.randomUUID()))
                .satisfies(e -> conCodigo(e, 4));
    }

    @Test
    @DisplayName("Rechaza una versión inexistente con AP-CU132-01")
    void inexistente() {
        assertThatThrownBy(() -> rechazar(UUID.randomUUID(), MOTIVO, revisa)).satisfies(e -> conCodigo(e, 1));
    }

    @Test
    @DisplayName("Rechaza en la base una versión RECHAZADA sin motivo o rechazada por quien la propuso")
    void laBaseLoExige() {
        var v = proponer("5");
        assertThat(rechazaLaBase("update tarifas.version_parametro set estado = 'RECHAZADA', rechazado_por = '" + revisa
                        + "', rechazado_en = now() where id = '" + v.id() + "'"))
                .contains("ck_version_parametro_rechazada_completa");
        assertThat(rechazaLaBase("update tarifas.version_parametro set estado = 'RECHAZADA', rechazado_por = '"
                        + propone + "', rechazado_en = now(), motivo_rechazo = '" + MOTIVO + "' where id = '"
                        + v.id() + "'"))
                .contains("ck_version_parametro_rechazo_cuatro_ojos");
    }
}
