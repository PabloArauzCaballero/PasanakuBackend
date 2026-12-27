package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.ComoSeLoElige;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.Cuantas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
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

    private final CuentasDelDestino cuentas;
    private final HechosDeOtrosServicios afuera;

    public ResolverDestino(CuentasDelDestino cuentas, HechosDeOtrosServicios afuera) {
        this.cuentas = cuentas;
        this.afuera = afuera;
    }

    /**
     * La cuenta a la que apunta el destino, o vacio si no apunta a ninguna. Con mas de una persona de ese nombre no se elige:
     * AP-CU12-20, siempre antes de mover nada.
     *
     * @param tipo {@code ALIAS}, {@code PARTICIPANTE} o {@code GRUPO}, tal como lo declara el contrato.
     */
    public Optional<Resuelto> resolver(String tipo, String valor, ContextoSesion ctx) {
        if ("GRUPO".equals(tipo)) {
            // Solo se resuelve para poder devolver una ya hecha: a un grupo no se le transfiere (AP-CU12-24).
            return Optional.of(identificador(valor)
                    .flatMap(grupoId -> cuentas.deGrupo(grupoId, ctx))
                    .map(cuenta -> new Resuelto(cuenta, Optional.empty(), Optional.empty()))
                    .orElseThrow(CU12TransferirSaldo::aUnGrupoNo));
        }
        boolean porParticipacion = "PARTICIPANTE".equals(tipo);
        if (porParticipacion && identificador(valor).isEmpty()) {
            return Optional.empty();
        }
        var companero = afuera.companero(porParticipacion ? ComoSeLoElige.PARTICIPANTE : ComoSeLoElige.ALIAS, valor);
        if (companero.cuantas() == Cuantas.VARIAS) {
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 20),
                    "Hay mas de una persona con ese nombre en tus grupos. No se mando nada: elegila de la lista del grupo.");
        }
        // {@code grupos} no cuenta a quien pregunta: si no hay nadie mas, se mira si el nombre es el suyo para
        // decirselo.
        var usuario = porParticipacion || companero.usuario().isPresent()
                ? companero.usuario()
                : afuera.usuarioDelAlias(valor).filter(ctx.usuarioId()::equals);
        if (usuario.filter(ctx.usuarioId()::equals).isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(12, 21), "Ese alias es tuyo: elegi a otra persona.");
        }
        return usuario.flatMap(u -> cuentas.deUsuario(u, ctx))
                .map(cuenta -> new Resuelto(cuenta, companero.nombreEnElGrupo(), companero.grupo()));
    }

    /** @param nombreEnElGrupo como figura la persona en el grupo que comparten; vacio si es un grupo o no se supo. */
    public record Resuelto(UUID cuenta, Optional<String> nombreEnElGrupo, Optional<String> grupo) {}

    private static Optional<UUID> identificador(String valor) {
        try {
            return Optional.of(UUID.fromString(valor));
        } catch (IllegalArgumentException noEsUnId) {
            return Optional.empty();
        }
    }
}
