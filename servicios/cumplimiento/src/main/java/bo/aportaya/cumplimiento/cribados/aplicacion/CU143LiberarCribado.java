package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 paso 6a (E7) · el oficial levanta el freno de una coincidencia confirmada. El resultado no cambia: sigue
 * confirmada, con quien la libero, cuando y por que (R-UIF-14). Publica {@code cribado_liberado} para que publicidad deje
 * de frenar al negocio (R-PUB-35); el motivo no viaja. No la libera quien la confirmo. Repetirlo la misma persona no hace nada nuevo.
 */
@Service
public class CU143LiberarCribado {

    static final CodigoError NADA_QUE_LIBERAR = CodigoError.de(143, 16);

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final BitacoraDeCribados bitacora;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU143LiberarCribado(
            Datos datos, CribadosRepositorio cribados, BitacoraDeCribados bitacora, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.cribados = cribados;
        this.bitacora = bitacora;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return vacio si el cribado no existe (404) */
    @Transactional
    public Optional<FichaDeCribado> ejecutar(UUID cribadoId, String fundamento, String evidencia, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            Optional<FichaDeCribado> actual = cribados.porIdParaDecidir(dsl, cribadoId);
            if (actual.isEmpty()) {
                return actual;
            }
            if (cribados.resueltoPor(dsl, cribadoId)
                            .filter(ctx.usuarioId()::equals)
                            .isPresent()
                    && "CONFIRMADA".equals(actual.get().resultado())) {
                // Sin una segunda persona el negocio sigue frenado y a la vista: no hay excepcion.
                throw new CU143DecidirCoincidencia.Intervino(
                        "Vos confirmaste esta coincidencia: la libera otra persona de Cumplimiento.");
            }
            if (!cribados.liberar(dsl, cribadoId, fundamento, ctx.usuarioId(), ahora)) {
                if (cribados.liberadoPor(dsl, cribadoId)
                        .filter(ctx.usuarioId()::equals)
                        .isPresent()) {
                    return actual; // el reintento de la misma persona
                }
                throw new CU143ResolverCribado.Conflicto(
                        NADA_QUE_LIBERAR,
                        "Esa coincidencia no frena a ningun negocio: no esta confirmada o ya se libero.");
            }
            bitacora.liberacion(dsl, cribadoId, fundamento, evidencia, ctx, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.cribado_liberado",
                            "cribado_contraparte",
                            cribadoId,
                            Map.of(
                                    "cribadoId", cribadoId.toString(),
                                    "referenciaId", actual.get().referenciaId().toString(),
                                    "liberadoPor", ctx.usuarioId().toString()),
                            BitacoraDeCribados.correlacion(ctx)));
            return cribados.porId(dsl, cribadoId);
        });
    }
}
