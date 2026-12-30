package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.SalidaPublicacion;
import bo.aportaya.tarifas.dominio.Propuesta;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import bo.aportaya.tarifas.infraestructura.PropuestaDeTarifarioRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-34 · proponer un tarifario, y publicarlo o devolverlo (R-TAR-31). Quien propone no decide, y nada propuesto rige: la
 * version del tarifario recien nace al publicar.
 */
@Service
public class CU34ProponerTarifario {

    private static final Set<String> ESTADOS = Set.of("PROPUESTA", "PUBLICADA", "DEVUELTA");

    private final Datos datos;
    private final PropuestaDeTarifarioRepositorio propuestas;
    private final CambioTarifarioRepositorio tarifarios;
    private final CU34PublicarTarifario publicacion;
    private final Reloj reloj;

    public CU34ProponerTarifario(
            Datos datos,
            PropuestaDeTarifarioRepositorio propuestas,
            CambioTarifarioRepositorio tarifarios,
            CU34PublicarTarifario publicacion,
            Reloj reloj) {
        this.datos = datos;
        this.propuestas = propuestas;
        this.tarifarios = tarifarios;
        this.publicacion = publicacion;
        this.reloj = reloj;
    }

    /** Con la misma {@code clave}, un reintento devuelve la propuesta ya registrada. */
    @Transactional
    public Propuesta proponer(EntradaPublicacion entrada, UUID clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (clave != null) {
                dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "propuesta-clave:" + clave);
                var previa = propuestas.porClave(dsl, clave);
                if (previa.isPresent()) {
                    return previa.get();
                }
            }
            var base = new ReglasDePublicacion(tarifarios).validar(dsl, entrada);
            UUID id = propuestas.insertar(
                    dsl,
                    new Propuesta(
                            UUID.randomUUID(),
                            base.id(),
                            base.codigo(),
                            entrada.nombre(),
                            entrada.tipoCambio(),
                            entrada.diasPreaviso(),
                            entrada.actaComite(),
                            entrada.urlPublicacion(),
                            entrada.hashDocumento(),
                            entrada.canalAviso(),
                            entrada.permiteRescisionSinCosto(),
                            entrada.deltaIngresoEstimado() == null ? BigDecimal.ZERO : entrada.deltaIngresoEstimado(),
                            base.monedaBase(),
                            entrada.usuariosImpactados(),
                            "PROPUESTA",
                            ctx.usuarioId(),
                            ahora(),
                            null,
                            null,
                            null,
                            null),
                    clave);
            return propuestas.ver(dsl, id).orElseThrow();
        });
    }

    /** La publica otra persona. Repetido por la misma, devuelve lo ya publicado. */
    @Transactional
    public SalidaPublicacion publicar(UUID propuestaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var p = propuestas.tomar(dsl, propuestaId).orElseThrow(CU34ProponerTarifario::noPendiente);
            if ("PUBLICADA".equals(p.estado()) && ctx.usuarioId().equals(p.resueltaPor())) {
                var t = tarifarios.ver(dsl, p.tarifarioId()).orElseThrow();
                var cambio = tarifarios.cambioDe(dsl, t.id()).orElseThrow();
                return new SalidaPublicacion(
                        t.id(), cambio.id(), t.version(), t.estado(), t.vigenteDesde(), cambio.requierePreaviso());
            }
            exigirPendienteYDeOtro(p, ctx);
            var salida = publicacion.publicar(comoEntrada(p, ctx.usuarioId()), ctx);
            resolver(propuestas.resolver(
                    dsl, p.id(), "PUBLICADA", ctx.usuarioId(), ahora(), null, salida.tarifarioNuevoId()));
            return salida;
        });
    }

    @Transactional
    public Propuesta devolver(UUID propuestaId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var p = propuestas.tomar(dsl, propuestaId).orElseThrow(CU34ProponerTarifario::noPendiente);
            exigirPendienteYDeOtro(p, ctx);
            resolver(propuestas.resolver(dsl, p.id(), "DEVUELTA", ctx.usuarioId(), ahora(), motivo.strip(), null));
            return propuestas.ver(dsl, p.id()).orElseThrow();
        });
    }

    @Transactional(readOnly = true)
    public Pagina listar(
            String estado, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int limite, ContextoSesion ctx) {
        if ((estado != null && !ESTADOS.contains(estado)) || antesDe.isPresent() != antesDeId.isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 5), "Filtro de listado invalido: estado desconocido o cursor a medias.");
        }
        List<Propuesta> items = datos.conContexto(
                ctx, dsl -> propuestas.listar(dsl, estado, antesDe.orElse(null), antesDeId.orElse(null), limite));
        Optional<Propuesta> ultima =
                items.size() == limite ? Optional.of(items.get(items.size() - 1)) : Optional.empty();
        return new Pagina(items, ultima.map(Propuesta::propuestaEn), ultima.map(Propuesta::id));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ErrorDeNegocio noPendiente() {
        return new ErrorDeNegocio(CodigoError.de(34, 10), "Esa propuesta no existe o ya se resolvio.");
    }

    // AP-CU34-11 · R-TAR-31: la base lo vuelve a exigir.
    private static void exigirPendienteYDeOtro(Propuesta p, ContextoSesion ctx) {
        if (!"PROPUESTA".equals(p.estado())) {
            throw noPendiente();
        }
        if (p.propuestaPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 11),
                    "Quien propuso un tarifario no lo publica ni lo devuelve: lo hace otra persona.");
        }
    }

    private static void resolver(boolean quedo) {
        if (!quedo) {
            throw noPendiente();
        }
    }

    private static EntradaPublicacion comoEntrada(Propuesta p, UUID aprobador) {
        return new EntradaPublicacion(
                p.tarifarioBaseId(),
                p.nombre(),
                p.tipoCambio(),
                p.diasPreaviso(),
                aprobador,
                p.actaComite(),
                p.urlPublicacion(),
                p.hashDocumento(),
                p.canalAviso(),
                p.permiteRescisionSinCosto(),
                // El escenario y el resultado de la simulacion de impacto no viajan en el contrato: van vacios.
                "{}",
                "{}",
                p.deltaIngresoEstimado(),
                p.usuariosImpactados(),
                p.moneda());
    }

    public record Pagina(
            List<Propuesta> items, Optional<OffsetDateTime> proximoAntesDe, Optional<UUID> proximoAntesDeId) {}
}
