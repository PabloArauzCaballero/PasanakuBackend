package bo.aportaya.tarifas;

import static bo.aportaya.tarifas.generado.Tables.PARAMETRO_FINANCIERO;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.aplicacion.CU132RegistroDeParametros;
import bo.aportaya.tarifas.aplicacion.CongelarParametrosDelGrupo;
import bo.aportaya.tarifas.aplicacion.CongelarParametrosDelGrupo.GrupoIniciado;
import bo.aportaya.tarifas.aplicacion.CongelarParametrosDelGrupo.Resultado;
import bo.aportaya.tarifas.infraestructura.ParametroCongeladoRepositorio;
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
 * R-TAR-17 · al consumir {@code grupos.grupo_iniciado} el grupo congela las versiones vigentes de los parametros
 * (Postgres real). El productor es un doble de CONTRATO: el evento se arma con lo que consume el borde (grupoId).
 * Datos sinteticos; ningun valor es real.
 */
class CU132CongelamientoTest extends BaseDeTarifas {

    private final UUID propone = UUID.randomUUID();
    private final UUID aprueba = UUID.randomUUID();
    private CU132RegistroDeParametros cu132;
    private CongelarParametrosDelGrupo congelar;
    private String codigo;

    @BeforeEach
    void preparar() {
        cu132 = new CU132RegistroDeParametros(new Datos(dsl), new ParametroRepositorio(), Reloj.delSistema());
        congelar =
                new CongelarParametrosDelGrupo(new Datos(dsl), new ParametroCongeladoRepositorio(), Reloj.delSistema());
        codigo = "CONG_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        dslFixtura
                .insertInto(PARAMETRO_FINANCIERO)
                .set(PARAMETRO_FINANCIERO.CODIGO, codigo)
                .set(PARAMETRO_FINANCIERO.DESCRIPCION, "Parametro sintetico de prueba")
                .set(PARAMETRO_FINANCIERO.UNIDAD, "DIAS")
                .set(PARAMETRO_FINANCIERO.POR_NIVEL, false)
                .execute();
    }

    private UUID versionAprobada(String valor, String vigenteDesde) {
        var nueva = new CU132RegistroDeParametros.Propuesta(
                Optional.empty(),
                new BigDecimal(valor),
                Optional.empty(),
                OffsetDateTime.parse(vigenteDesde),
                "Acta sintetica",
                "REF-PRUEBA",
                LocalDate.parse("2025-12-30"));
        var v = transaccion.execute(t -> cu132.proponer(codigo, nueva, UUID.randomUUID(), contextoDe(propone)));
        transaccion.execute(t -> cu132.aprobar(v.id(), contextoDe(aprueba)));
        return v.id();
    }

    private Resultado iniciar(UUID evento, UUID grupo) {
        return transaccion.execute(t -> congelar.procesar(new GrupoIniciado(evento, UUID.randomUUID(), grupo)));
    }

    private int congeladosDe(UUID grupo) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.parametro_congelado_grupo c
                  JOIN tarifas.parametro_financiero p ON p.id = c.parametro_id
                 WHERE c.grupo_id = ? AND p.codigo = ?
                """,
                grupo,
                codigo);
    }

    private BigDecimal valorCongelado(UUID grupo) {
        return transaccion.execute(t -> congelar.deGrupo(grupo, UUID.randomUUID())).stream()
                .filter(c -> c.codigo().equals(codigo))
                .map(c -> c.valor())
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName(
            "Dado un grupo que inicia con parámetros aprobados vigentes · Cuando se consume grupos.grupo_iniciado · Entonces se congela la versión vigente de cada parámetro y la consulta por grupo la devuelve")
    void congelaLaVigente() {
        versionAprobada("5", "2026-01-01T00:00:00Z");
        UUID grupo = escenario.grupo();

        assertThat(iniciar(UUID.randomUUID(), grupo)).isEqualTo(Resultado.CONGELADO);

        assertThat(congeladosDe(grupo)).isEqualTo(1);
        assertThat(valorCongelado(grupo)).isEqualByComparingTo("5");
    }

    @Test
    @DisplayName("evento duplicado: el mismo grupo_iniciado dos veces congela una vez (DUPLICADO, sin filas nuevas)")
    void mismoEventoDosVeces() {
        versionAprobada("5", "2026-01-01T00:00:00Z");
        UUID grupo = escenario.grupo();
        UUID evento = UUID.randomUUID();

        assertThat(iniciar(evento, grupo)).isEqualTo(Resultado.CONGELADO);
        int antes = contar("SELECT count(*)::int FROM tarifas.parametro_congelado_grupo WHERE grupo_id = ?", grupo);
        assertThat(iniciar(evento, grupo)).isEqualTo(Resultado.DUPLICADO);

        assertThat(contar("SELECT count(*)::int FROM tarifas.parametro_congelado_grupo WHERE grupo_id = ?", grupo))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un grupo que ya congeló sus parámetros al iniciar · Cuando se aprueba una versión nueva y llega otro grupo_iniciado del mismo grupo · Entonces el grupo conserva lo que congeló")
    void versionNuevaNoCambiaAlGrupo() {
        versionAprobada("5", "2026-01-01T00:00:00Z");
        UUID grupo = escenario.grupo();
        iniciar(UUID.randomUUID(), grupo);

        versionAprobada("9", "2026-02-01T00:00:00Z");

        assertThat(iniciar(UUID.randomUUID(), grupo)).isEqualTo(Resultado.YA_CONGELADO);
        assertThat(valorCongelado(grupo)).isEqualByComparingTo("5");
        assertThat(congeladosDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("fuera de orden: un grupo que inicia despues toma la version nueva; el anterior conserva la suya")
    void otroGrupoTomaLaNueva() {
        versionAprobada("5", "2026-01-01T00:00:00Z");
        UUID viejo = escenario.grupo();
        iniciar(UUID.randomUUID(), viejo);
        versionAprobada("9", "2026-02-01T00:00:00Z");
        UUID nuevo = escenario.grupo();

        iniciar(UUID.randomUUID(), nuevo);

        assertThat(valorCongelado(nuevo)).isEqualByComparingTo("9");
        assertThat(valorCongelado(viejo)).isEqualByComparingTo("5");
    }

    @Test
    @DisplayName("rechaza congelar una version propuesta (sin aprobar) o con vigencia futura")
    void noCongelaLoQueNoRige() {
        var propuesta = new CU132RegistroDeParametros.Propuesta(
                Optional.empty(),
                new BigDecimal("7"),
                Optional.empty(),
                OffsetDateTime.parse("2026-01-01T00:00:00Z"),
                "Acta sintetica",
                "REF-PRUEBA",
                LocalDate.parse("2025-12-30"));
        transaccion.execute(t -> cu132.proponer(codigo, propuesta, UUID.randomUUID(), contextoDe(propone)));
        versionAprobada("8", "2999-01-01T00:00:00Z");
        UUID grupo = escenario.grupo();

        iniciar(UUID.randomUUID(), grupo);

        assertThat(congeladosDe(grupo)).isZero();
    }
}
