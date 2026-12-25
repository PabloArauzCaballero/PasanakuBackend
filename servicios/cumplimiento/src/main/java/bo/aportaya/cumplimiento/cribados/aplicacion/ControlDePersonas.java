package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado.Conflicto;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl.Estado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.ControlDePersonasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R-UIF-25 · si se criba a las personas y con que efecto. Encenderlo exige tener de donde sacar las listas, los nombres y los
 * documentos. Al principio, con quien ya operaba solo CUENTA: Cumplimiento ve cuantos coinciden, y para que empiece a frenar
 * hacen falta dos personas. A quien se da de alta desde que se enciende se lo controla siempre.
 */
@Service
public class ControlDePersonas {

    /** El unico proceso que la base deja encender o apagar el control (R-UIF-25). */
    private static final UUID ARRANQUE = UUID.fromString("00000000-0000-0000-0000-000000000126");

    static final CodigoError NADA_QUE_DECIDIR = CodigoError.de(143, 15);
    static final CodigoError MISMA_PERSONA = CodigoError.de(143, 14);

    private final Datos datos;
    private final ControlDePersonasRepositorio control;
    private final BitacoraDeCribados bitacora;
    private final Reloj reloj;

    public ControlDePersonas(
            Datos datos, ControlDePersonasRepositorio control, BitacoraDeCribados bitacora, Reloj reloj) {
        this.datos = datos;
        this.control = control;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /** Lo que falta en este ambiente para poder encenderlo; vacio si no falta nada. */
    public static List<String> loQueFalta(FuenteDeListas listas, PersonasDeIdentidad identidad, DocumentosEnKyc kyc) {
        var faltan = new ArrayList<String>();
        if (!listas.configurada()) {
            faltan.add("la fuente de listas");
        }
        if (!identidad.configurada()) {
            faltan.add("identidad");
        }
        if (!kyc.configurado()) {
            faltan.add("kyc");
        } else if (!kyc.informaLaPrimeraAprobacion()) {
            faltan.add("la fecha de la primera aprobacion, que informa kyc");
        } else if (!kyc.puedeComparar()) {
            // Sin ella nadie se podria cribar y toda alta quedaria frenada.
            faltan.add("la clave de las huellas de documento en kyc");
        }
        return List.copyOf(faltan);
    }

    @Transactional
    public void alArrancar(boolean encendido, boolean exigido) {
        var arranque =
                ContextoSesion.deSistema(ARRANQUE, new Traza(UUID.randomUUID().toString()));
        datos.conContexto(arranque, dsl -> {
            control.registrar(dsl, encendido, exigido, ahora());
            return null;
        });
    }

    @Transactional(readOnly = true)
    public SituacionDelControl ver(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> new SituacionDelControl(control.estado(dsl), control.contar(dsl)));
    }

    @Transactional
    public void proponer(String fundamento, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            if (!control.contar(dsl).recorridoCompleto() || !control.proponer(dsl, ctx.usuarioId(), ahora())) {
                throw new Conflicto(
                        NADA_QUE_DECIDIR,
                        "No se puede proponer ahora: esta apagado, no termino de contar, ya se propuso o ya se aplica.");
            }
            bitacora.control(dsl, "PROPUESTO", fundamento, ctx, ahora());
            return null;
        });
    }

    @Transactional
    public void aprobar(String fundamento, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            if (!control.aprobar(dsl, ctx.usuarioId(), ahora())) {
                boolean suya = control.estado(dsl)
                        .flatMap(Estado::propuestoPor)
                        .filter(ctx.usuarioId()::equals)
                        .isPresent();
                throw suya
                        ? new Conflicto(MISMA_PERSONA, "Lo propusiste vos: tiene que aprobarlo otra persona.")
                        : new Conflicto(NADA_QUE_DECIDIR, "No hay ninguna propuesta esperando aprobacion.");
            }
            bitacora.control(dsl, "APROBADO", fundamento, ctx, ahora());
            return null;
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
