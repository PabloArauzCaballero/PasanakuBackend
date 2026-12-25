package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4b · el trabajo periodico: cierra lo abandonado y da de baja las fotos que ya cumplieron su plazo.
 *
 * <p>Una foto queda anotada como dada de baja DESPUES de que el almacen lo confirmo, pedido por pedido. Con el almacen caido
 * no se anota nada y la proxima vuelta lo intenta otra vez; marcar dos veces la misma foto no cambia nada.
 */
@Service
public class VencerRecuperacionesAsistidas {

    private static final Logger LOG = LoggerFactory.getLogger(VencerRecuperacionesAsistidas.class);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CierreDeRecuperacionesRepositorio pedidos;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final Duration vigencia;
    private final Duration conservacion;

    public VencerRecuperacionesAsistidas(
            Datos datos,
            TransactionTemplate transaccion,
            CierreDeRecuperacionesRepositorio pedidos,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigencia,
            // A confirmar con Cumplimiento: cuanto se conservan las fotos de un pedido que termino.
            @Value("${aportaya.acceso.recuperacion.conservacion-de-fotos:P90D}") Duration conservacion) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.pedidos = pedidos;
        this.almacen = almacen;
        this.reloj = reloj;
        this.vigencia = vigencia;
        this.conservacion = conservacion;
    }

    /** @return de cuantos pedidos se dieron de baja las fotos */
    public int ejecutar(Traza traza) {
        ContextoSesion ctx = ContextoSesion.deSistema(CU09PedirClaveOlvidada.PROCESO, traza);
        var terminados = enTransaccion(ctx, dsl -> {
            pedidos.vencer(dsl, ahora().minus(vigencia));
            return pedidos.fotosParaDarDeBaja(dsl, ahora().minus(conservacion));
        });
        int listos = 0;
        for (var fotos : terminados) {
            if (confirmadas(fotos)) {
                enTransaccion(ctx, dsl -> {
                    pedidos.anotarFotosDeBaja(dsl, fotos.pedidoId(), ahora());
                    return null;
                });
                listos++;
            }
        }
        return listos;
    }

    private boolean confirmadas(CierreDeRecuperacionesRepositorio.Fotos fotos) {
        try {
            fotos.claves()
                    .forEach(clave -> almacen.marcarDeBaja(ClaveObjeto.de(clave), "recuperacion asistida terminada"));
            return true;
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "recuperacion asistida {}: sus fotos vencidas no se pudieron dar de baja, se reintenta ({})",
                    fotos.pedidoId(),
                    fallo.getClass().getSimpleName());
            return false;
        }
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(estado -> datos.conContexto(ctx, acto));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
