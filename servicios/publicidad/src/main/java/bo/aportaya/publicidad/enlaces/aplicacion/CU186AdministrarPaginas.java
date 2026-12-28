package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.CodigoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.DestinoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.VersionDePagina;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.VersionDePaginaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-186 · Armar una pagina de enlaces y publicarla.
 *
 * <p>Se edita un borrador; publicar saca una foto que ya no cambia. Vale la misma regla que para los enlaces cortos
 * (ADR-089): con todos los destinos en la lista permitida queda publicada; si alguno no esta, la aprueba OTRA persona y
 * mientras tanto se sigue viendo lo anterior.
 */
@Service
public class CU186AdministrarPaginas {

    private static final int CU = 186;

    private final TransaccionDeSocios transaccion;
    private final PaginaRepositorio paginas;
    private final VersionDePaginaRepositorio versiones;
    private final ConfiguracionDeEnlaces configuracion;
    private final Reloj reloj;

    public CU186AdministrarPaginas(
            TransaccionDeSocios transaccion,
            PaginaRepositorio paginas,
            VersionDePaginaRepositorio versiones,
            ConfiguracionDeEnlaces configuracion,
            Reloj reloj) {
        this.transaccion = transaccion;
        this.paginas = paginas;
        this.versiones = versiones;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    public PaginaDeEnlaces crear(String nombre, ContextoSesion ctx) {
        UUID id = UUID.randomUUID();
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            paginas.crear(dsl, id, CodigoDeEnlace.nuevo(), nombre.strip(), ctx.usuarioId(), ahora);
            return releer(dsl, id);
        });
    }

    public PaginaDeEnlaces guardar(UUID id, String nombre, List<Bloque> bloques, int version, ContextoSesion ctx) {
        List<Bloque> validos = validos(bloques);
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            bloqueada(dsl, id, version);
            paginas.guardarBorrador(dsl, id, nombre.strip(), validos, ahora);
            return releer(dsl, id);
        });
    }

    public PaginaDeEnlaces publicar(UUID id, int version, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            PaginaDeEnlaces pagina = bloqueada(dsl, id, version);
            pedir(dsl, pagina, pagina.borrador(), null, ctx, ahora);
            paginas.marcarCambio(dsl, id, ahora);
            return releer(dsl, id);
        });
    }

    /** Vuelve a pedir lo de una version anterior; el borrador queda igual a ella. */
    public PaginaDeEnlaces restaurar(UUID id, UUID versionId, int version, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            PaginaDeEnlaces pagina = bloqueada(dsl, id, version);
            VersionDePagina anterior = versiones.una(dsl, id, versionId).orElseThrow(PaginaNoEncontrada::new);
            pedir(dsl, pagina, anterior.bloques(), anterior.numero(), ctx, ahora);
            paginas.guardarBorrador(dsl, id, pagina.nombre(), anterior.bloques(), ahora);
            return releer(dsl, id);
        });
    }

    public PaginaDeEnlaces decidir(UUID id, UUID versionId, boolean aprueba, String motivo, ContextoSesion ctx) {
        String porQue = motivo == null || motivo.isBlank() ? null : motivo.strip();
        if (!aprueba && porQue == null) {
            throw new ErrorDeNegocio(CodigoError.de(CU, 5), "Contá por qué la rechazás.");
        }
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            paginas.bloqueada(dsl, id).orElseThrow(PaginaNoEncontrada::new);
            VersionDePagina pedida = versiones.una(dsl, id, versionId).orElseThrow(PaginaNoEncontrada::new);
            if (!VersionDePagina.PENDIENTE.equals(pedida.estado())) {
                throw yaDecidida();
            }
            // R-ENL-07, tambien en la base (ck_version_pagina_enlaces_cuatro_ojos).
            if (pedida.propuestaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(CU, 3), "Esta página la tiene que aprobar otra persona.");
            }
            if (aprueba) {
                versiones.reemplazar(dsl, id, VersionDePagina.PUBLICADA);
            }
            if (!versiones.decidir(dsl, versionId, aprueba, porQue, ctx.usuarioId(), ahora)) {
                throw yaDecidida();
            }
            if (aprueba) {
                paginas.publicar(dsl, id, versionId);
            }
            paginas.marcarCambio(dsl, id, ahora);
            return releer(dsl, id);
        });
    }

    private void pedir(
            DSLContext dsl,
            PaginaDeEnlaces pagina,
            List<Bloque> bloques,
            Integer restauradaDe,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        if (bloques.isEmpty()
                || pagina.publicada().map(v -> v.bloques().equals(bloques)).orElse(false)) {
            throw new ConflictoDeEstado(CodigoError.de(CU, 6), "No hay nada nuevo para publicar.");
        }
        // La lista permitida puede haber cambiado desde que se guardo: se vuelve a mirar al pedir.
        boolean permitida = validos(bloques).stream()
                .filter(Bloque::esEnlace)
                .allMatch(b -> configuracion.permitido(destino(b.destino())));
        UUID id = UUID.randomUUID();
        versiones.reemplazar(dsl, pagina.id(), VersionDePagina.PENDIENTE);
        if (permitida) {
            versiones.reemplazar(dsl, pagina.id(), VersionDePagina.PUBLICADA);
        }
        versiones.crear(dsl, id, pagina.id(), bloques, permitida, restauradaDe, ctx.usuarioId(), ahora);
        if (permitida) {
            paginas.publicar(dsl, pagina.id(), id);
        }
    }

    private static DestinoDeEnlace destino(String url) {
        try {
            return DestinoDeEnlace.de(url);
        } catch (DestinoDeEnlace.NoAdmitido imposible) {
            throw new IllegalStateException("un bloque validado tiene un destino invalido", imposible);
        }
    }

    private static List<Bloque> validos(List<Bloque> bloques) {
        try {
            return Bloque.validados(bloques);
        } catch (Bloque.NoAdmitido rechazado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(CU, 1),
                    "Revisá el bloque marcado: hay algo que no se puede publicar.",
                    Map.of("campo", "bloques", "razon", rechazado.razon(), "posicion", rechazado.posicion()));
        }
    }

    private PaginaDeEnlaces bloqueada(DSLContext dsl, UUID id, int version) {
        PaginaDeEnlaces pagina = paginas.bloqueada(dsl, id).orElseThrow(PaginaNoEncontrada::new);
        if (pagina.version() != version) {
            throw new ConflictoDeEstado(
                    CodigoError.de(CU, 2),
                    "Otra persona cambió esta página. Volvé a abrirla y revisá antes de guardar.");
        }
        return pagina;
    }

    private PaginaDeEnlaces releer(DSLContext dsl, UUID id) {
        return paginas.una(dsl, id).orElseThrow(PaginaNoEncontrada::new);
    }

    private static ErrorDeNegocio yaDecidida() {
        return new ConflictoDeEstado(CodigoError.de(CU, 4), "Esa versión ya se decidió o se cambió por otra.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }
}
