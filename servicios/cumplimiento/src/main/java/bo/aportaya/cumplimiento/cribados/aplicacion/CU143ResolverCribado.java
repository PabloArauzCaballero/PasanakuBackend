package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio.Causa;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 · el oficial de cumplimiento confirma o descarta una coincidencia potencial, UNA vez (R-UIF-14).
 *
 * <p>La precondicion va en la escritura: el {@code UPDATE} solo cambia una fila en {@code COINCIDENCIA_POTENCIAL}, y
 * {@code ck_cribado_contraparte_resuelto} exige quien y cuando en la base. En la misma transaccion se publica
 * {@code cumplimiento.cribado_resuelto} por outbox con {@code {cribadoId, referenciaId, resultado}}: publicidad lo
 * consume para mover el expediente. El fundamento queda, en la MISMA transaccion, en {@code comun.bitacora_evento}
 * ({@link BitacoraDeCribados#resolucion}: quien, cuando, correlacion y fundamento) y NO viaja a publicidad: deber de
 * reserva, a la contraparte no se le dice el motivo.
 *
 * <p>Reintento (R0-H8, regla 96.3.3): si el cribado ya lo resolvio EL MISMO oficial con LA MISMA decision, es su propio
 * pedido repetido (timeout, doble clic): vuelve la ficha, sin segundo evento ni segunda entrada en la bitacora. Otra
 * decision u otro oficial → 409 AP-CU143-10.
 */
@Service
public class CU143ResolverCribado {

    static final CodigoError YA_RESUELTO = CodigoError.de(143, 10);
    static final CodigoError NADA_QUE_RESOLVER = CodigoError.de(143, 11);
    private static final Set<String> RESUELTOS = Set.of("CONFIRMADA", "DESCARTADA");
    private static final Set<String> DECISIONES = RESUELTOS;

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final BitacoraDeCribados bitacora;
    private final Outbox outbox;
    private final FrenoDeSalidas freno;
    private final CU03DeclararPep pep;
    private final Reloj reloj;

    public CU143ResolverCribado(
            Datos datos,
            CribadosRepositorio cribados,
            BitacoraDeCribados bitacora,
            Outbox outbox,
            FrenoDeSalidas freno,
            CU03DeclararPep pep,
            Reloj reloj) {
        this.datos = datos;
        this.cribados = cribados;
        this.bitacora = bitacora;
        this.outbox = outbox;
        this.freno = freno;
        this.pep = pep;
        this.reloj = reloj;
    }

    /** Un rechazo del contrato que sale como 409 (no 422): el estado del cribado ya no lo admite. */
    public static final class Conflicto extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        Conflicto(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }

    /** 409 si ya se resolvio o si nunca tuvo una coincidencia. */
    static void exigirPendiente(FichaDeCribado f) {
        if (RESUELTOS.contains(f.resultado())) {
            throw new Conflicto(YA_RESUELTO, "Esa coincidencia ya fue resuelta: se resuelve una sola vez.");
        }
        if (!"COINCIDENCIA_POTENCIAL".equals(f.resultado())) {
            throw new Conflicto(NADA_QUE_RESOLVER, "Ese cribado no tiene coincidencias que resolver.");
        }
    }

    /** @return vacio si el cribado no existe (404) */
    @Transactional
    public Optional<FichaDeCribado> ejecutar(
            UUID cribadoId, String decision, String fundamento, String evidencia, ContextoSesion ctx) {
        if (!DECISIONES.contains(decision)) {
            throw new IllegalArgumentException("decision fuera del contrato");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            Optional<FichaDeCribado> actual = cribados.porId(dsl, cribadoId);
            if (actual.isEmpty()) {
                return Optional.<FichaDeCribado>empty();
            }
            if (!cribados.resolver(dsl, cribadoId, decision, fundamento, ctx.usuarioId(), ahora)) {
                FichaDeCribado ahoraEsta = cribados.porId(dsl, cribadoId).orElseThrow();
                if (RESUELTOS.contains(ahoraEsta.resultado())) {
                    boolean mismoPedido = decision.equals(ahoraEsta.resultado())
                            && cribados.resueltoPor(dsl, cribadoId)
                                    .filter(ctx.usuarioId()::equals)
                                    .isPresent();
                    if (mismoPedido) {
                        return Optional.of(ahoraEsta);
                    }
                }
                exigirPendiente(ahoraEsta);
            }
            FichaDeCribado resuelto = cribados.porId(dsl, cribadoId).orElseThrow();
            bitacora.resolucion(dsl, cribadoId, decision, fundamento, evidencia, ctx, ahora);
            if ("PERSONA_JURIDICA".equals(resuelto.tipo())) {
                // Solo publicidad lo escucha, y solo por sus socios.
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "cumplimiento.cribado_resuelto",
                                "cribado_contraparte",
                                cribadoId,
                                Map.of(
                                        "cribadoId", cribadoId.toString(),
                                        "referenciaId", resuelto.referenciaId().toString(),
                                        "resultado", resuelto.resultado(),
                                        "resueltoPor", ctx.usuarioId().toString()),
                                BitacoraDeCribados.correlacion(ctx)));
            }
            if ("PERSONA_NATURAL".equals(resuelto.tipo()) && "CONFIRMADA".equals(decision)) {
                // Confirmada, no saca dinero aunque la coincidencia no fuera fuerte, y se abre la investigacion.
                freno.poner(
                        dsl,
                        resuelto.referenciaId(),
                        Causa.COINCIDENCIA,
                        cribadoId,
                        BitacoraDeCribados.correlacion(ctx));
                pep.alConfirmarseCoincidencia(resuelto.referenciaId(), cribadoId, "el cribado " + cribadoId, ctx);
            }
            return Optional.of(resuelto);
        });
    }
}
