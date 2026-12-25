package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.ParametroDelCatalogo;
import bo.aportaya.tarifas.dominio.PropuestaDeParametro;
import bo.aportaya.tarifas.dominio.VersionDelParametro;
import bo.aportaya.tarifas.infraestructura.ParametroRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-132 · Registrar y aprobar parámetros financieros (F3.S8.M2b).
 *
 * <p>Una persona propone, otra distinta aprueba; las dos salen de su token (R-TAR-14, DECISIONES tanda 7). Lo
 * aprobado no se edita (R-TAR-16). Ningún valor sale de este código: llegan con su procedencia y los decide quien
 * tiene autoridad (F3.S8.M3).
 */
@Service
public class CU132RegistroDeParametros {

    private static final CodigoError INEXISTENTE = CodigoError.de(132, 1);
    private static final CodigoError INCOHERENTE = CodigoError.de(132, 2);
    private static final CodigoError MISMA_PERSONA = CodigoError.de(132, 3);
    private static final CodigoError YA_RESUELTA = CodigoError.de(132, 4);
    private static final CodigoError REINTENTO_DISTINTO = CodigoError.de(132, 5);
    private static final CodigoError SIN_CARGAR = CodigoError.de(132, 6);
    private static final CodigoError MOTIVO_INVALIDO = CodigoError.de(132, 7);
    private static final int MOTIVO_MINIMO = 10;
    private static final int MOTIVO_MAXIMO = 500;

    private final Datos datos;
    private final ParametroRepositorio parametros;
    private final Reloj reloj;

    public CU132RegistroDeParametros(Datos datos, ParametroRepositorio parametros, Reloj reloj) {
        this.datos = datos;
        this.parametros = parametros;
        this.reloj = reloj;
    }

    public record Propuesta(
            Optional<String> nivel,
            BigDecimal valor,
            Optional<String> moneda,
            OffsetDateTime vigenteDesde,
            String fuente,
            String referencia,
            LocalDate fecha) {}

    /** Un parámetro del catálogo con su versión vigente (una por nivel) y lo que espera aprobación. */
    public record EnCatalogo(
            ParametroDelCatalogo parametro, List<VersionDelParametro> vigentes, List<VersionDelParametro> propuestas) {}

    @Transactional(readOnly = true)
    public List<EnCatalogo> catalogo(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            List<VersionDelParametro> vivas = parametros.vivas(dsl);
            return parametros.catalogo(dsl).stream()
                    .map(p -> {
                        var delParametro = vivas.stream()
                                .filter(v -> v.parametroId().equals(p.id()))
                                .toList();
                        // Vigente = la aprobada más reciente ya en vigor, una por nivel (vivas viene ordenada).
                        var vigentes = delParametro.stream()
                                .filter(v -> "APROBADA".equals(v.estado()))
                                .filter(v -> !v.vigenteDesde().isAfter(ahora))
                                .collect(java.util.stream.Collectors.toMap(
                                        v -> v.nivel().orElse(""), v -> v, (a, b) -> a, java.util.LinkedHashMap::new))
                                .values()
                                .stream()
                                .toList();
                        var propuestas = delParametro.stream()
                                .filter(v -> "PROPUESTA".equals(v.estado()))
                                .toList();
                        return new EnCatalogo(p, vigentes, propuestas);
                    })
                    .toList();
        });
    }

    /**
     * Lo que leen {@code garantia} y {@code entregas} (F3.S8.M2): las versiones APROBADAS y en vigor de un parametro,
     * una por nivel. Sin ninguna NO responde vacio: falla con el codigo que falta, para que quien lo usa falle cerrado
     * y nombre lo que hay que cargar (AP-CU132-06).
     */
    @Transactional(readOnly = true)
    public List<VersionDelParametro> vigentesDe(String codigo, ContextoSesion ctx) {
        return catalogo(ctx).stream()
                .filter(e -> e.parametro().catalogo().codigo().equals(codigo))
                .findFirst()
                .map(e -> {
                    if (e.vigentes().isEmpty()) {
                        throw new ErrorDeNegocio(
                                SIN_CARGAR, "El parámetro " + codigo + " no tiene una versión aprobada en vigor.");
                    }
                    return e.vigentes();
                })
                .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Ese parámetro no está en el catálogo."));
    }

    /** Historial inmutable del parametro: incluye propuestas, aprobadas y rechazadas. */
    @Transactional(readOnly = true)
    public List<VersionDelParametro> historial(String codigo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            parametros
                    .porCodigo(dsl, codigo)
                    .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Ese parámetro no está en el catálogo."));
            return parametros.historial(dsl, codigo);
        });
    }

    @Transactional
    public VersionDelParametro proponer(String codigo, Propuesta propuesta, UUID clave, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            ParametroDelCatalogo parametro = parametros
                    .porCodigo(dsl, codigo)
                    .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Ese parámetro no está en el catálogo."));
            PropuestaDeParametro.incoherencia(
                            parametro.catalogo(), propuesta.nivel(), propuesta.valor(), propuesta.moneda())
                    .ifPresent(motivo -> {
                        throw new ErrorDeNegocio(INCOHERENTE, motivo);
                    });
            var nueva = new ParametroRepositorio.Nueva(
                    parametro.id(),
                    propuesta.nivel(),
                    propuesta.valor(),
                    propuesta.moneda(),
                    propuesta.vigenteDesde(),
                    propuesta.fuente(),
                    propuesta.referencia(),
                    propuesta.fecha(),
                    ctx.usuarioId(),
                    ahora,
                    clave);
            Optional<UUID> id;
            try {
                id = parametros.proponer(dsl, nueva);
            } catch (org.jooq.exception.DataAccessException e) {
                // D34 (R-GRP-22): la cota legal del recargo (3 % mensual; tope no mayor que la cuota) vive en la base y
                // se
                // contesta aca con su motivo, no como un 500. Cualquier otro error de la base sigue su camino.
                if (String.valueOf(e.getMessage()).contains("R-GRP-22")) {
                    throw new ErrorDeNegocio(
                            INCOHERENTE,
                            "Ese valor pasa la cota legal del recargo por mora (3 % mensual; el tope no puede superar la cuota).");
                }
                throw e;
            }
            if (id.isPresent()) {
                return parametros.version(dsl, id.get()).orElseThrow();
            }
            // Sin id: la clave ya estaba. Es la misma propuesta (reintento) o una distinta con la clave reutilizada.
            VersionDelParametro previa = parametros.porClave(dsl, clave).orElseThrow();
            if (!esLaMisma(previa, nueva)) {
                throw new ErrorDeNegocio(
                        REINTENTO_DISTINTO, "Esa clave de idempotencia ya se usó para otra propuesta.");
            }
            return previa;
        });
    }

    /** Quien propuso la versión, para que la capa web lo compare con quien aprueba ({@code CuatroOjos}). */
    @Transactional(readOnly = true)
    public UUID propuestaPor(UUID versionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> parametros
                .version(dsl, versionId)
                .map(VersionDelParametro::propuestoPor)
                .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Esa versión no existe.")));
    }

    /**
     * Segundo acto: otra persona aprueba. Quien aprueba es {@code ctx.usuarioId()}, del token. La capa web ya lo
     * comparó con {@code CuatroOjos}; acá se vuelve a exigir porque el caso de uso no confía en quien lo llama, y la
     * base lo exige una tercera vez ({@code ck_version_parametro_cuatro_ojos}, R-TAR-14).
     */
    @Transactional
    public VersionDelParametro aprobar(UUID versionId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            VersionDelParametro version = parametros
                    .version(dsl, versionId)
                    .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Esa versión no existe."));
            if (!"PROPUESTA".equals(version.estado())) {
                // Reintento de la misma aprobación: misma respuesta, sin aprobar dos veces.
                if ("APROBADA".equals(version.estado())
                        && version.aprobadoPor().map(ctx.usuarioId()::equals).orElse(false)) {
                    return version;
                }
                throw new ErrorDeNegocio(YA_RESUELTA, "Esa versión ya fue resuelta.");
            }
            if (ctx.esSistema() || version.propuestoPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(MISMA_PERSONA, "Quien aprueba un parámetro no puede ser quien lo propuso.");
            }
            ParametroDelCatalogo parametro =
                    parametros.porCodigo(dsl, version.codigo()).orElseThrow();
            if (!PropuestaDeParametro.aprobable(parametro.catalogo())) {
                throw new ErrorDeNegocio(INCOHERENTE, "El parámetro todavía no tiene unidad decidida: no se aprueba.");
            }
            if (!parametros.aprobar(dsl, versionId, ctx.usuarioId(), ahora)) {
                throw new ErrorDeNegocio(YA_RESUELTA, "Otra aprobación resolvió esa versión primero.");
            }
            return parametros.version(dsl, versionId).orElseThrow();
        });
    }

    /**
     * El otro desenlace del segundo acto: otra persona rechaza con motivo (L10). Las mismas tres capas que aprobar:
     * la web compara con {@code CuatroOjos}, acá se vuelve a exigir, y la base lo exige otra vez
     * ({@code ck_version_parametro_rechazo_cuatro_ojos}). Repetir el mismo rechazo devuelve la misma versión.
     */
    @Transactional
    public VersionDelParametro rechazar(UUID versionId, String motivo, ContextoSesion ctx) {
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO || limpio.length() > MOTIVO_MAXIMO) {
            throw new ErrorDeNegocio(
                    MOTIVO_INVALIDO, "El motivo del rechazo tiene que explicar en 10 a 500 caracteres qué corregir.");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            VersionDelParametro version = parametros
                    .version(dsl, versionId)
                    .orElseThrow(() -> new ErrorDeNegocio(INEXISTENTE, "Esa versión no existe."));
            if (!"PROPUESTA".equals(version.estado())) {
                if ("RECHAZADA".equals(version.estado())
                        && version.rechazadoPor().map(ctx.usuarioId()::equals).orElse(false)) {
                    return version;
                }
                throw new ErrorDeNegocio(YA_RESUELTA, "Esa versión ya fue resuelta.");
            }
            if (ctx.esSistema() || version.propuestoPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(MISMA_PERSONA, "Quien rechaza un parámetro no puede ser quien lo propuso.");
            }
            if (!parametros.rechazar(dsl, versionId, ctx.usuarioId(), limpio, ahora)) {
                throw new ErrorDeNegocio(YA_RESUELTA, "Otra persona resolvió esa versión primero.");
            }
            return parametros.version(dsl, versionId).orElseThrow();
        });
    }

    private static boolean esLaMisma(VersionDelParametro v, ParametroRepositorio.Nueva n) {
        return v.parametroId().equals(n.parametroId())
                && v.nivel().equals(n.nivel())
                && v.valor().compareTo(n.valor()) == 0
                && v.moneda().equals(n.moneda())
                && v.vigenteDesde().isEqual(n.vigenteDesde())
                && v.procedenciaFuente().equals(n.fuente())
                && v.procedenciaReferencia().equals(n.referencia())
                && v.procedenciaFecha().equals(n.fecha())
                && Objects.equals(v.propuestoPor(), n.propuestoPor());
    }
}
