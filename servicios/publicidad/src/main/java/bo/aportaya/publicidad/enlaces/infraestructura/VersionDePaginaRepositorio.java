package bo.aportaya.publicidad.enlaces.infraestructura;

import static bo.aportaya.publicidad.generado.Tables.VERSION_PAGINA_ENLACES;

import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.VersionDePagina;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code version_pagina_enlaces}: se agrega y cambia de estado; nunca se edita ni se borra. */
@Component
public class VersionDePaginaRepositorio {

    /** Escribe una version nueva con el numero siguiente. Quien llama ya tiene bloqueada la pagina. */
    public void crear(
            DSLContext dsl,
            UUID id,
            UUID paginaId,
            List<Bloque> bloques,
            boolean permitida,
            Integer restauradaDe,
            UUID autor,
            OffsetDateTime ahora) {
        Integer ultimo = dsl.select(DSL.max(VERSION_PAGINA_ENLACES.NUMERO))
                .from(VERSION_PAGINA_ENLACES)
                .where(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(paginaId))
                .fetchOne(0, Integer.class);
        dsl.insertInto(VERSION_PAGINA_ENLACES)
                .set(VERSION_PAGINA_ENLACES.ID, id)
                .set(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID, paginaId)
                .set(VERSION_PAGINA_ENLACES.NUMERO, ultimo == null ? 1 : ultimo + 1)
                .set(VERSION_PAGINA_ENLACES.CONTENIDO, BloquesEnJson.escribir(bloques))
                .set(
                        VERSION_PAGINA_ENLACES.ESTADO,
                        permitida ? VersionDePagina.PUBLICADA : VersionDePagina.PENDIENTE)
                .set(
                        VERSION_PAGINA_ENLACES.VIA,
                        permitida ? VersionDePagina.LISTA_PERMITIDA : VersionDePagina.OTRA_PERSONA)
                .set(VERSION_PAGINA_ENLACES.RESTAURADA_DE, restauradaDe)
                .set(VERSION_PAGINA_ENLACES.PROPUESTA_POR, autor)
                .set(VERSION_PAGINA_ENLACES.PROPUESTA_EN, ahora)
                .execute();
    }

    /** Marca REEMPLAZADA la que este en ese estado (la publicada o la pendiente), si hay. */
    public void reemplazar(DSLContext dsl, UUID paginaId, String estado) {
        dsl.update(VERSION_PAGINA_ENLACES)
                .set(VERSION_PAGINA_ENLACES.ESTADO, VersionDePagina.REEMPLAZADA)
                .where(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(paginaId))
                .and(VERSION_PAGINA_ENLACES.ESTADO.eq(estado))
                .execute();
    }

    public boolean decidir(
            DSLContext dsl, UUID id, boolean aprueba, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.update(VERSION_PAGINA_ENLACES)
                        .set(
                                VERSION_PAGINA_ENLACES.ESTADO,
                                aprueba ? VersionDePagina.PUBLICADA : VersionDePagina.RECHAZADA)
                        .set(VERSION_PAGINA_ENLACES.RESUELTA_POR, quien)
                        .set(VERSION_PAGINA_ENLACES.RESUELTA_EN, ahora)
                        .set(VERSION_PAGINA_ENLACES.MOTIVO_DECISION, motivo)
                        .where(VERSION_PAGINA_ENLACES.ID.eq(id))
                        .and(VERSION_PAGINA_ENLACES.ESTADO.eq(VersionDePagina.PENDIENTE))
                        .execute()
                == 1;
    }

    public Optional<VersionDePagina> una(DSLContext dsl, UUID paginaId, UUID id) {
        return dsl.selectFrom(VERSION_PAGINA_ENLACES)
                .where(VERSION_PAGINA_ENLACES.ID.eq(id))
                .and(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(paginaId))
                .fetchOptional(VersionDePaginaRepositorio::version);
    }

    public Optional<VersionDePagina> enEstado(DSLContext dsl, UUID paginaId, String estado) {
        return dsl.selectFrom(VERSION_PAGINA_ENLACES)
                .where(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(paginaId))
                .and(VERSION_PAGINA_ENLACES.ESTADO.eq(estado))
                .fetchOptional(VersionDePaginaRepositorio::version);
    }

    public List<VersionDePagina> lista(DSLContext dsl, UUID paginaId, Integer despuesDeNumero, int limite) {
        return dsl.selectFrom(VERSION_PAGINA_ENLACES)
                .where(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID.eq(paginaId))
                .and(
                        despuesDeNumero == null
                                ? DSL.noCondition()
                                : VERSION_PAGINA_ENLACES.NUMERO.lt(despuesDeNumero))
                .orderBy(VERSION_PAGINA_ENLACES.NUMERO.desc())
                .limit(limite)
                .fetch(VersionDePaginaRepositorio::version);
    }

    private static VersionDePagina version(Record f) {
        return new VersionDePagina(
                f.get(VERSION_PAGINA_ENLACES.ID),
                f.get(VERSION_PAGINA_ENLACES.PAGINA_ENLACES_ID),
                f.get(VERSION_PAGINA_ENLACES.NUMERO),
                f.get(VERSION_PAGINA_ENLACES.ESTADO),
                f.get(VERSION_PAGINA_ENLACES.VIA),
                f.get(VERSION_PAGINA_ENLACES.RESTAURADA_DE),
                BloquesEnJson.leer(f.get(VERSION_PAGINA_ENLACES.CONTENIDO)),
                f.get(VERSION_PAGINA_ENLACES.PROPUESTA_POR),
                f.get(VERSION_PAGINA_ENLACES.PROPUESTA_EN),
                f.get(VERSION_PAGINA_ENLACES.RESUELTA_POR),
                f.get(VERSION_PAGINA_ENLACES.RESUELTA_EN),
                f.get(VERSION_PAGINA_ENLACES.MOTIVO_DECISION));
    }
}
