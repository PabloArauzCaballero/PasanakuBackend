package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.DevolucionDelBanco.Entrada;
import bo.aportaya.entregas.aplicacion.DevolucionDelBanco.Resultado;
import bo.aportaya.entregas.aplicacion.DevolucionDelBanco.Salida;
import bo.aportaya.entregas.dominio.MotivoDeDevolucion;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio.Hecho;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Una devolucion que {@link DevolucionDelBanco} no puede aplicar: no se mueve plata, y queda una incidencia CRITICA por referencia y
 * por hecho para que una persona la concilie.
 */
final class PorConciliar {

    private static final Logger BITACORA = LoggerFactory.getLogger(PorConciliar.class);

    /** El ancho de {@code orden_desembolso.devolucion_ref}. */
    private static final int REFERENCIA_MAXIMA = 80;

    private final DevolucionRepositorio devoluciones;
    private final RetencionDeOrdenRepositorio retenciones;
    private final int slaHoras;

    PorConciliar(DevolucionRepositorio devoluciones, RetencionDeOrdenRepositorio retenciones, int slaHoras) {
        this.devoluciones = devoluciones;
        this.retenciones = retenciones;
        this.slaHoras = slaHoras;
    }

    static boolean noEntra(String referencia) {
        return referencia.length() > REFERENCIA_MAXIMA;
    }

    /** El caso lleva el principio de la referencia y una huella: dos distintas no se confunden. No cuenta como devolucion. */
    Salida sinReferenciaValida(DSLContext dsl, Orden orden, Entrada entrada, OffsetDateTime ahora) {
        String resumen = entrada.referencia().substring(0, 40) + "…"
                + UUID.nameUUIDFromBytes(entrada.referencia().getBytes(StandardCharsets.UTF_8));
        return deteniendo(
                dsl,
                orden,
                new Entrada(orden.id(), resumen, entrada.codigoDelBanco(), entrada.monto()),
                Hecho.DEVOLUCION_SIN_REFERENCIA_VALIDA,
                "devolvio plata con una referencia que no se puede guardar entera",
                ahora);
    }

    Salida conReferenciaDeOtra(DSLContext dsl, Orden orden, Entrada entrada, OffsetDateTime ahora) {
        return deteniendo(
                dsl, orden, entrada, Hecho.DEVOLUCION, "devolvio plata con la referencia de otra orden", ahora);
    }

    /** Una orden en vuelo no sigue mientras no se sepa que volvio. */
    private Salida deteniendo(
            DSLContext dsl, Orden orden, Entrada entrada, Hecho hecho, String que, OffsetDateTime ahora) {
        boolean detenida = retenciones.retener(dsl, orden.id(), RetencionEnVuelo.VIVAS, null);
        anotar(dsl, orden, entrada, hecho, que, ahora);
        return new Salida(Resultado.PARA_CONCILIAR, detenida ? "RETENIDA" : orden.estado());
    }

    Salida anotar(DSLContext dsl, Orden orden, Entrada entrada, Hecho hecho, String que, OffsetDateTime ahora) {
        if (!devoluciones.yaAnotada(dsl, orden.id(), entrada.referencia(), hecho)) {
            var incidencia = retenciones.abrirIncidencia(
                    dsl,
                    orden.entregaId(),
                    orden.id(),
                    entrada.referencia(),
                    hecho == Hecho.DEVOLUCION_DE_OTRO_IMPORTE
                            ? RetencionDeOrdenRepositorio.TIPO_MONTO
                            : RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                    "CRITICA",
                    "El banco " + que + ", sobre la orden de desembolso " + orden.id()
                            + ". No se movio nada: conciliar con el proveedor.",
                    slaHoras,
                    ahora);
            devoluciones.decirQueFue(dsl, incidencia, hecho, MotivoDeDevolucion.de(entrada.codigoDelBanco()));
            BITACORA.warn("CU-28 · devolucion para conciliar: orden={}, estado={}", orden.id(), orden.estado());
        }
        return new Salida(Resultado.PARA_CONCILIAR, orden.estado());
    }
}
