package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.dominio.ReintentoDeDesembolso;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-28 · el proveedor aclara que no ejecuto un pago del que no se sabia: ese intento queda {@code FALLIDO} y deja de contar como
 * pago posible (R-DES-10), tambien si la orden ya se acredito por otro intento o esta detenida.
 *
 * <p>Un aviso aclara un solo intento, el ultimo sin desenlace: no dice cual. Por eso el repetido no puede cerrar otro, y se marca por
 * su identificador en la misma transaccion. Sin identificador no se aclara nada que no este en curso.
 */
final class AclaracionDeIntento {

    static final String CONSUMIDOR = "entregas.aviso-de-no-ejecutada";

    private final DesembolsoRepositorio desembolsos;
    private final Consumidos consumidos = new Consumidos("entregas");

    AclaracionDeIntento(DesembolsoRepositorio desembolsos) {
        this.desembolsos = desembolsos;
    }

    static boolean noEjecutada(EntradaRespuesta entrada) {
        return !entrada.exitoso() && "FALLIDO".equals(ReintentoDeDesembolso.resultadoDelFallo(entrada.codigoError()));
    }

    /** Con valor, el aviso termina aca: es repetido, o la orden ya no esta en vuelo y solo se aclara el intento. */
    Optional<SalidaIntento> atender(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        if (!noEjecutada(entrada) || entrada.avisoId() == null) {
            return Optional.empty();
        }
        UUID marca = UUID.nameUUIDFromBytes((orden.id() + ":" + entrada.avisoId()).getBytes(StandardCharsets.UTF_8));
        boolean nuevo = consumidos.registrar(dsl, marca, CONSUMIDOR);
        if (nuevo && RetencionEnVuelo.VIVAS.contains(orden.estado())) {
            return Optional.empty();
        }
        boolean aclaro = nuevo && cerrar(dsl, orden, entrada, null, ahora);
        return Optional.of(
                new SalidaIntento(orden.id(), orden.estado(), desembolsos.intentosDe(dsl, orden.id()), null, aclaro));
    }

    /**
     * Cierra el intento o, si no habia ninguno abierto, lo registra igual: el proveedor contesto algo que no se le pidio, y perder
     * esa respuesta seria perder la unica noticia que hay de esa plata.
     */
    void cerrarOAnotar(
            DSLContext dsl,
            Orden orden,
            EntradaRespuesta entrada,
            int hechos,
            OffsetDateTime reintento,
            OffsetDateTime ahora) {
        if (!cerrar(dsl, orden, entrada, reintento, ahora)) {
            desembolsos.registrarIntento(
                    dsl,
                    orden.id(),
                    hechos + 1,
                    entrada.iniciado(),
                    ahora,
                    ReintentoDeDesembolso.resultadoDelFallo(entrada.codigoError()),
                    entrada.codigoError(),
                    entrada.mensajeProveedor(),
                    reintento);
        }
    }

    /** El intento en curso o, si no hay, el ultimo sin desenlace. Falso si no habia ninguno: nada que aclarar. */
    private boolean cerrar(
            DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime reintento, OffsetDateTime ahora) {
        String codigo = entrada.codigoError();
        String mensaje = entrada.mensajeProveedor();
        boolean aclara = noEjecutada(entrada) && entrada.avisoId() != null;
        return (aclara
                        ? desembolsos.cerrarIntentoAclarado(
                                dsl, orden.id(), ahora, "FALLIDO", codigo, mensaje, reintento)
                        : desembolsos.cerrarIntentoPendiente(
                                dsl,
                                orden.id(),
                                ahora,
                                ReintentoDeDesembolso.resultadoDelFallo(codigo),
                                codigo,
                                mensaje,
                                reintento))
                .isPresent();
    }
}
