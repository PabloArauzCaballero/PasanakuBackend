package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 · la segunda persona: con la coincidencia ya descartada, otra de Cumplimiento devuelve las salidas de dinero
 * (R-UIF-22). La base vuelve a comprobar las dos condiciones.
 */
@Service
public class LiberarSalidas {

    static final CodigoError SIN_DESCARTAR = CodigoError.de(143, 13);
    static final CodigoError MISMA_PERSONA = CodigoError.de(143, 14);

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final FrenosRepositorio frenos;
    private final FrenoDeSalidas freno;
    private final BitacoraDeCribados bitacora;
    private final Reloj reloj;

    public LiberarSalidas(
            Datos datos,
            CribadosRepositorio cribados,
            FrenosRepositorio frenos,
            FrenoDeSalidas freno,
            BitacoraDeCribados bitacora,
            Reloj reloj) {
        this.datos = datos;
        this.cribados = cribados;
        this.frenos = frenos;
        this.freno = freno;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /** @return vacio si ese cribado no existe o no puso ningun freno (404). Repetirlo la misma persona no cambia nada. */
    @Transactional
    public Optional<FichaDeCribado> ejecutar(UUID cribadoId, String fundamento, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var ficha = cribados.porId(dsl, cribadoId);
            var puesto = frenos.de(dsl, cribadoId);
            if (ficha.isEmpty() || puesto.isEmpty() || cribados.esSobre(dsl, cribadoId, ctx.usuarioId())) {
                return Optional.<FichaDeCribado>empty();
            }
            if (!"DESCARTADA".equals(ficha.get().resultado())) {
                throw new CU143ResolverCribado.Conflicto(
                        SIN_DESCARTAR,
                        "Primero hay que descartar la coincidencia: hasta entonces no se liberan las salidas.");
            }
            if (cribados.resueltoPor(dsl, cribadoId)
                    .filter(ctx.usuarioId()::equals)
                    .isPresent()) {
                throw new CU143ResolverCribado.Conflicto(
                        MISMA_PERSONA, "Descartaste vos esta coincidencia: tiene que liberarla otra persona.");
            }
            UUID correlacion = BitacoraDeCribados.correlacion(ctx);
            if (freno.liberar(dsl, puesto.get().usuarioId(), cribadoId, Optional.of(ctx.usuarioId()), correlacion)) {
                bitacora.liberacion(
                        dsl, cribadoId, fundamento, ctx, reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            return ficha;
        });
    }
}
