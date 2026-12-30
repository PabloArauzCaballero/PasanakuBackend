package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Real database, synthetic prices, the clone is rolled back. */
class CU34ClonarPreciosTest {
    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;

    @BeforeAll
    static void preparar() {
        DataSource fuente = ComoElServicio.conRol("svc_tarifas");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    @Test
    void laVersionNuevaConservaPreciosYReglasConIdentificadoresNuevos() {
        transaccion.execute(estado -> {
            estado.setRollbackOnly();
            var f = new FixturaDeTarifas(dslFixtura);
            String sufijo = UUID.randomUUID().toString().substring(0, 8);
            UUID anterior = f.tarifarioVigente("CLON-" + sufijo);
            UUID hecho = f.hechoGenerador("HECHO-" + sufijo);
            UUID redondeo = f.politicaDeRedondeo("RED-" + sufijo, "0.01", "BANCARIO");
            UUID concepto = f.conceptoPorcentual(
                    anterior, hecho, redondeo, null, "PRECIO-1", "0.0030", "1.25", "50.00", false, false);
            dslFixtura.execute(
                    """
                    INSERT INTO tarifas.regla_tarifa (concepto_tarifa_id, orden, condicion,
                        monto_base_desde, monto_base_hasta, valor_porcentual, vigente_desde)
                    VALUES (?, 1, '{}'::jsonb, 100.00, 1000.00, 0.0040, now())
                    """,
                    concepto);
            f.activar(anterior);
            var repo = new CambioTarifarioRepositorio();
            UUID nuevo = repo.clonar(
                    dsl,
                    repo.ver(dsl, anterior).orElseThrow(),
                    "Version clonada",
                    30,
                    OffsetDateTime.now().plusDays(30));
            assertThat(precios(nuevo)).isEqualTo(precios(anterior));
            assertThat(reglas(nuevo)).isEqualTo(reglas(anterior));
            UUID copiado = dsl.fetchOne("SELECT id FROM tarifas.concepto_tarifa WHERE tarifario_id = ?", nuevo)
                    .get(0, UUID.class);
            assertThat(copiado).isNotEqualTo(concepto);
            assertThat(repo.ver(dsl, anterior).orElseThrow().estado()).isEqualTo("VIGENTE");
            assertThat(repo.ver(dsl, nuevo).orElseThrow().estado()).isEqualTo("BORRADOR");
            return null;
        });
    }

    @Test
    void unPrecioViejoConElIvaAparteSeCopiaConElIvaAdentro() {
        var f = new FixturaDeTarifas(dslFixtura);
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        UUID anterior = f.tarifarioBorrador("VIEJO-" + sufijo);
        UUID concepto = f.conceptoPorcentual(
                anterior,
                f.hechoGenerador("HECHO-" + sufijo),
                f.politicaDeRedondeo("RED-" + sufijo, "0.01", "BANCARIO"),
                null,
                "PRECIO-1",
                "0.0030",
                null,
                null,
                true,
                true,
                "ORGANIZADOR");
        // Una fila de antes de la regla: se quita, se escribe y se repone como la deja la base existente (NOT VALID).
        dslFixtura.execute("ALTER TABLE tarifas.concepto_tarifa DROP CONSTRAINT ck_concepto_precio_iva_incluido");
        dslFixtura.execute("UPDATE tarifas.concepto_tarifa SET precio_incluye_impuesto = false WHERE id = ?", concepto);
        dslFixtura.execute(
                """
                ALTER TABLE tarifas.concepto_tarifa ADD CONSTRAINT ck_concepto_precio_iva_incluido
                    CHECK (precio_incluye_impuesto OR NOT gravado_iva) NOT VALID
                """);
        f.activar(anterior);
        transaccion.execute(estado -> {
            estado.setRollbackOnly();
            var repo = new CambioTarifarioRepositorio();
            UUID nuevo = repo.clonar(
                    dsl,
                    repo.ver(dsl, anterior).orElseThrow(),
                    "Version clonada",
                    30,
                    OffsetDateTime.now().plusDays(30));
            assertThat(dsl.fetchValue(
                            "SELECT precio_incluye_impuesto FROM tarifas.concepto_tarifa WHERE tarifario_id = ?",
                            nuevo))
                    .isEqualTo(true);
            return null;
        });
    }

    private Object precios(UUID id) {
        return dsl.fetchValue(
                """
                SELECT jsonb_agg(to_jsonb(c) - 'id' - 'tarifario_id' ORDER BY codigo)::text
                FROM tarifas.concepto_tarifa c WHERE tarifario_id = ?
                """,
                id);
    }

    private Object reglas(UUID id) {
        return dsl.fetchValue(
                """
                SELECT jsonb_agg(to_jsonb(r) - 'id' - 'concepto_tarifa_id' ORDER BY r.orden)::text
                FROM tarifas.regla_tarifa r JOIN tarifas.concepto_tarifa c ON c.id = r.concepto_tarifa_id
                WHERE c.tarifario_id = ?
                """,
                id);
    }
}
