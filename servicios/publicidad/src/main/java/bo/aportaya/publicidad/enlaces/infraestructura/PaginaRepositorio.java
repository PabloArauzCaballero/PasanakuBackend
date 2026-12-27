package bo.aportaya.publicidad.enlaces.infraestructura;

import static bo.aportaya.publicidad.generado.Tables.PAGINA_ENLACES;
import static bo.aportaya.publicidad.generado.Tables.VERSION_PAGINA_ENLACES;

import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.VersionDePagina;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code pagina_enlaces} con su version publicada y la que espera. */
@Component
public class PaginaRepositorio {

    private final VersionDePaginaRepositorio versiones;

    public PaginaRepositorio(VersionDePaginaRepositorio versiones) {
        this.versiones = versiones;
    }

    public void crear(
            DSLContext dsl, UUID id, String codigo, String nombre, UUID autor, OffsetDateTime ahora) {
        dsl.insertInto(PAGINA_ENLACES)
                .set(PAGINA_ENLACES.ID, id)
                .set(PAGINA_ENLACES.CODIGO, codigo)
                .set(PAGINA_ENLACES.NOMBRE, nombre)
                .set(PAGINA_ENLACES.BORRADOR, BloquesEnJson.escribir(List.of()))
                .set(PAGINA_ENLACES.VERSION, 1)
                .set(PAGINA_ENLACES.CREADO_POR, autor)
                .set(PAGINA_ENLACES.CREADO_EN, ahora)
                .set(PAGINA_ENLACES.ACTUALIZADO_EN, ahora)
                .execute();
    }

    public Optional<PaginaDeEnlaces> una(DSLContext dsl, UUID id) {
        return dsl.selectFrom(PAGINA_ENLACES)
                .where(PAGINA_ENLACES.ID.eq(id))
                .fetchOptional()
                .map(f -> pagina(
                        f,
                        versiones.enEstado(dsl, id, VersionDePagina.PUBLICADA),
                        versiones.enEstado(dsl, id, VersionDePagina.PENDIENTE)));
    }

    /** La pagina con su fila bloqueada: todo cambio de ella o de sus versiones pasa por aca primero. */
    public Optional<PaginaDeEnlaces> bloqueada(DSLContext dsl, UUID id) {
        dsl.select(PAGINA_ENLACES.ID)
                .from(PAGINA_ENLACES)
                .where(PAGINA_ENLACES.ID.eq(id))
                .forUpdate()
                .fetch();
        // En otra sentencia, por lo mismo que en EnlaceRepositorio.
        return una(dsl, id);
    }

    public void guardarBorrador(
            DSLContext dsl, UUID id, String nombre, List<Bloque> bloques, OffsetDateTime ahora) {
        dsl.update(PAGINA_ENLACES)
                .set(PAGINA_ENLACES.NOMBRE, nombre)
                .set(PAGINA_ENLACES.BORRADOR, BloquesEnJson.escribir(bloques))
                .set(PAGINA_ENLACES.VERSION, PAGINA_ENLACES.VERSION.plus(1))
                .set(PAGINA_ENLACES.ACTUALIZADO_EN, ahora)
                .where(PAGINA_ENLACES.ID.eq(id))
                .execute();
    }

    public void publicar(DSLContext dsl, UUID id, UUID versionId) {
        dsl.update(PAGINA_ENLACES)
                .set(PAGINA_ENLACES.VERSION_PUBLICADA_ID, versionId)
                .where(PAGINA_ENLACES.ID.eq(id))
                .execute();
    }

    public void marcarCambio(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.update(PAGINA_ENLACES)
                .set(PAGINA_ENLACES.VERSION, PAGINA_ENLACES.VERSION.plus(1))
                .set(PAGINA_ENLACES.ACTUALIZADO_EN, ahora)
                .where(PAGINA_ENLACES.ID.eq(id))
                .execute();
    }

    /** Los bloques publicados de un codigo, o vacio: inexistente y sin publicar son lo mismo para el publico. */
    public Optional<List<Bloque>> publicados(DSLContext dsl, String codigo) {
        return dsl.select(VERSION_PAGINA_ENLACES.CONTENIDO)
                .from(PAGINA_ENLACES)
                .join(VERSION_PAGINA_ENLACES)
                .on(VERSION_PAGINA_ENLACES.ID.eq(PAGINA_ENLACES.VERSION_PUBLICADA_ID))
                .where(PAGINA_ENLACES.CODIGO.eq(codigo))
                .fetchOptional(VERSION_PAGINA_ENLACES.CONTENIDO)
                .map(BloquesEnJson::leer);
    }

    public List<Fila> lista(
            DSLContext dsl, boolean porAprobar, OffsetDateTime despuesDeFecha, UUID despuesDeId, int limite) {
        var pendiente = DSL.exists(DSL.selectOne()
                .from(VERSION_PAGINA_ENLACES)
                .where(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(PAGINA_ENLACES.ID))
                .and(VERSION_PAGINA_ENLACES.ESTADO.eq(VersionDePagina.PENDIENTE)));
        Condition donde = porAprobar ? pendiente : DSL.noCondition();
        if (despuesDeFecha != null) {
            donde = donde.and(
                    DSL.row(PAGINA_ENLACES.CREADO_EN, PAGINA_ENLACES.ID).lt(despuesDeFecha, despuesDeId));
        }
        var porDecidir = DSL.field(pendiente);
        return dsl.select(PAGINA_ENLACES.fields())
                .select(porDecidir)
                .from(PAGINA_ENLACES)
                .where(donde)
                .orderBy(PAGINA_ENLACES.CREADO_EN.desc(), PAGINA_ENLACES.ID.desc())
                .limit(limite)
                .fetch(f -> new Fila(pagina(f, Optional.empty(), Optional.empty()), f.get(porDecidir)));
    }

    /** Una fila del listado: sin traer las versiones, solo si hay una esperando. */
    public record Fila(PaginaDeEnlaces pagina, boolean porAprobar) {}

    private static PaginaDeEnlaces pagina(
            Record f, Optional<VersionDePagina> publicada, Optional<VersionDePagina> pendiente) {
        return new PaginaDeEnlaces(
                f.get(PAGINA_ENLACES.ID),
                f.get(PAGINA_ENLACES.CODIGO),
                f.get(PAGINA_ENLACES.NOMBRE),
                BloquesEnJson.leer(f.get(PAGINA_ENLACES.BORRADOR)),
                f.get(PAGINA_ENLACES.VERSION),
                f.get(PAGINA_ENLACES.VERSION_PUBLICADA_ID),
                f.get(PAGINA_ENLACES.CREADO_POR),
                f.get(PAGINA_ENLACES.CREADO_EN),
                f.get(PAGINA_ENLACES.ACTUALIZADO_EN),
                publicada,
                pendiente);
    }
}
