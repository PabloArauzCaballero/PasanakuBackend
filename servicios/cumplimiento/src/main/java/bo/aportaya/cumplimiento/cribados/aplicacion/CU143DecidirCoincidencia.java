package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.ParticipacionEnExpediente;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

/**
 * CU-143 paso 6a (E7) · la puerta de toda decision del oficial sobre una coincidencia: antes de escribir, los cuatro ojos.
 * Quien abrio, cargo o envio el expediente no la resuelve ni pide datos, aunque ademas sea oficial. Lo sabe publicidad; se le
 * pregunta FUERA de la transaccion y, si no contesta, no se decide.
 */
@Service
public class CU143DecidirCoincidencia {

    static final CodigoError INTERVINO = CodigoError.de(143, 18);
    static final CodigoError SIN_SABER = CodigoError.de(143, 8);

    private final CU143ConsultarCribado consultar;
    private final ParticipacionEnExpediente participacion;
    private final CU143ResolverCribado resolver;
    private final CU143PedirDatos pedirDatos;
    private final CU143LiberarCribado liberar;

    public CU143DecidirCoincidencia(
            CU143ConsultarCribado consultar,
            ParticipacionEnExpediente participacion,
            CU143ResolverCribado resolver,
            CU143PedirDatos pedirDatos,
            CU143LiberarCribado liberar) {
        this.consultar = consultar;
        this.participacion = participacion;
        this.resolver = resolver;
        this.pedirDatos = pedirDatos;
        this.liberar = liberar;
    }

    /** 403: intervino en el expediente o es parte del negocio. */
    public static final class Intervino extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public Intervino() {
            super(INTERVINO, "Cargaste este expediente o sos parte del negocio: la resuelve otra persona.");
        }

        Intervino(String mensaje) {
            super(INTERVINO, mensaje);
        }
    }

    /** 503: publicidad no dijo quien intervino. */
    public static final class NoSeSupoQuienIntervino extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoSeSupoQuienIntervino() {
            super(
                    SIN_SABER,
                    "No pudimos comprobar quien cargo el expediente. No cambio nada: proba de nuevo en unos minutos.");
        }
    }

    /** @return vacio si el cribado no existe (404) */
    public Optional<FichaDeCribado> resolver(
            UUID cribadoId, String decision, String fundamento, String evidencia, ContextoSesion ctx) {
        return siEsAjeno(cribadoId, ctx, () -> resolver.ejecutar(cribadoId, decision, fundamento, evidencia, ctx));
    }

    public Optional<FichaDeCribado> pedirDatos(
            UUID cribadoId, List<String> datos, String fundamento, ContextoSesion ctx) {
        return siEsAjeno(cribadoId, ctx, () -> pedirDatos.ejecutar(cribadoId, datos, fundamento, ctx));
    }

    public Optional<FichaDeCribado> liberar(UUID cribadoId, String fundamento, String evidencia, ContextoSesion ctx) {
        return siEsAjeno(cribadoId, ctx, () -> liberar.ejecutar(cribadoId, fundamento, evidencia, ctx));
    }

    private Optional<FichaDeCribado> siEsAjeno(
            UUID cribadoId, ContextoSesion ctx, Supplier<Optional<FichaDeCribado>> decidir) {
        Optional<FichaDeCribado> ficha = consultar.ejecutar(cribadoId, false, ctx);
        if (ficha.isEmpty()) {
            return ficha;
        }
        // A una persona no la carga ningun expediente de negocio: «ni propio ni con parte» lo impone la base
        // (R-UIF-26).
        if (!"PERSONA_JURIDICA".equals(ficha.get().tipo())) {
            return decidir.get();
        }
        return switch (participacion.de(ficha.get().referenciaId(), ctx.usuarioId())) {
            case INTERVINO -> throw new Intervino();
            case SIN_SABER -> throw new NoSeSupoQuienIntervino();
            case NO_INTERVINO -> decidir.get();
        };
    }
}
