package bo.aportaya.auditoria;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.table;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.CatalogosOperativosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * L12 · Builds the catalog use case as the service does (a fresh instance = a fresh process: nothing in memory), seeds
 * the REAL generated seed and creates one synthetic catalog per test so tests never share mutable rows.
 */
final class FixturaDeCatalogosOperativos {

    static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private FixturaDeCatalogosOperativos() {}

    /** A new use case over new repositories, as after a service restart. */
    static GestionarCatalogosOperativos casoDeUso(DSLContext dsl) {
        return new GestionarCatalogosOperativos(
                new CatalogosOperativosRepositorio(MAPPER),
                new BitacoraRepositorio(),
                new Datos(dsl),
                Reloj.delSistema(),
                MAPPER);
    }

    static ConsultarBitacora bitacora(DSLContext dsl) {
        return new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), MAPPER);
    }

    /** Runs {@code sql/60_semillas/35-catalogos-operativos.sql} as generated (idempotent: ON CONFLICT DO NOTHING). */
    static void sembrar(DSLContext dslFixtura) {
        dslFixtura.execute("SET search_path TO auditoria, comun, public");
        dslFixtura.execute(semilla());
    }

    static String semilla() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("sql/60_semillas"))) {
            p = p.getParent();
        }
        if (p == null) throw new IllegalStateException("No se encontro sql/60_semillas");
        try {
            return Files.readString(p.resolve("sql/60_semillas/35-catalogos-operativos.sql"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A synthetic catalog (code {@code PRUEBA_<random>}) with two active elements: {@code a-1} and {@code a-2}. */
    static String catalogoDePrueba(DSLContext dslFixtura) {
        String codigo = "PRUEBA_" + SufijoUnico.nuevo().toUpperCase();
        UUID id = UUID.randomUUID();
        OffsetDateTime fecha = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        dslFixtura
                .insertInto(table(name("auditoria", "catalogo_operativo")))
                .set(field(name("id")), id)
                .set(field(name("codigo")), codigo)
                .set(field(name("nombre")), "Catalogo sintetico")
                .set(field(name("dueno")), "Pruebas")
                .set(field(name("version")), "t")
                .set(field(name("estado")), "VIGENTE")
                .set(field(name("descripcion")), "Dato sintetico de prueba")
                .set(field(name("tabla_fisica")), "-")
                .set(field(name("base_normativa")), "-")
                .set(field(name("origen")), "INTERNO")
                .set(field(name("procedencia")), "Sintetico (prueba)")
                .set(field(name("vigente_desde")), fecha)
                .execute();
        for (int i = 1; i <= 2; i++) {
            dslFixtura
                    .insertInto(table(name("auditoria", "elemento_catalogo_operativo")))
                    .set(field(name("catalogo_operativo_id")), id)
                    .set(field(name("clave")), "a-" + i)
                    .set(field(name("codigo")), "ELEM_" + i)
                    .set(field(name("nombre")), "Elemento " + i)
                    .set(field(name("descripcion")), "Sintetico")
                    .set(field(name("activo")), true)
                    .set(field(name("orden")), i)
                    .set(field(name("vigente_desde")), fecha)
                    .set(field(name("actualizado_en")), fecha)
                    .execute();
        }
        return codigo;
    }
}
