package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * De {@code {tipo, valor}} a una cuenta de billetera.
 *
 * <p>El contrato de CU-12 recibe el destino como lo escribe una persona —un alias o un
 * grupo— y el caso de uso trabaja con la cuenta. Traducir uno en otro es un paso
 * aparte **y anterior**: el alias se resuelve preguntandole a {@code grupos}, que es
 * una llamada de red, y una llamada de red no entra en la transaccion que mueve la
 * plata (invariante 6).
 *
 * <p>Por eso esto no vive dentro de CU-12: la transaccion del dinero empieza cuando el
 * destino ya es un identificador.
 */
@Service
public class ResolverDestino {

    private static final Logger BITACORA = LoggerFactory.getLogger(ResolverDestino.class);

    private final CuentasDelDestino cuentas;
    private final HechosDeOtrosServicios afuera;

    public ResolverDestino(CuentasDelDestino cuentas, HechosDeOtrosServicios afuera) {
        this.cuentas = cuentas;
        this.afuera = afuera;
    }

    /**
     * La cuenta a la que apunta el destino, o vacio si no apunta a ninguna.
     *
     * @param tipo {@code ALIAS} o {@code GRUPO}, tal como lo declara el contrato.
     */
    public Optional<UUID> cuenta(String tipo, String valor, ContextoSesion ctx) {
        if ("GRUPO".equals(tipo)) {
            // Solo se resuelve para poder devolver una ya hecha: a un grupo no se le transfiere (AP-CU12-24).
            return Optional.of(identificador(valor)
                    .flatMap(grupoId -> cuentas.deGrupo(grupoId, ctx))
                    .orElseThrow(CU12TransferirSaldo::aUnGrupoNo));
        }
        return duenio(valor).flatMap(usuario -> {
            if (usuario.equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(12, 21), "Ese alias es tuyo: elegi a otra persona.");
            }
            return cuentas.deUsuario(usuario, ctx);
        });
    }

    /** Sin respuesta no se sabe a quien iria: no se transfiere, y se dice eso y no que el destino no existe. */
    private Optional<UUID> duenio(String alias) {
        try {
            return afuera.usuarioDelAlias(alias);
        } catch (RuntimeException noSePudoSaber) {
            BITACORA.warn(
                    "CU-12 alias sin resolver: {}", noSePudoSaber.getClass().getSimpleName());
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 19),
                    "No pudimos comprobar a quien le mandas en este momento. Volve a intentar en un momento: no se movio nada"
                            + " de tu saldo.");
        }
    }

    private static Optional<UUID> identificador(String valor) {
        try {
            return Optional.of(UUID.fromString(valor));
        } catch (IllegalArgumentException noEsUnId) {
            return Optional.empty();
        }
    }
}
