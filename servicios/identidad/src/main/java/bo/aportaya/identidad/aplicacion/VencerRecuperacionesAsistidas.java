package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio;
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
    private final RetencionPorRecuperacionRepositorio retencion;
    private final RastroDeRecuperacionAsistida rastro;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final Duration vigencia;
    private final Duration conservacion;

    public VencerRecuperacionesAsistidas(
            Datos datos,
            TransactionTemplate transaccion,
            CierreDeRecuperacionesRepositorio pedidos,
            RetencionPorRecuperacionRepositorio retencion,
            RastroDeRecuperacionAsistida rastro,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigencia,
            // A confirmar con Cumplimiento: cuanto se conservan las fotos de un pedido que termino.
            @Value("${aportaya.acceso.recuperacion.conservacion-de-fotos:P90D}") Duration conservacion) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.pedidos = pedidos;
        this.retencion = retencion;
        this.rastro = rastro;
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
            retencion.cerrarTerminadas(dsl, ahora());
            escalar(dsl, ctx);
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

    /** Un caso en vivo no se resuelve solo, ni a favor ni en contra: pasado el plazo se avisa, cada dia, a quien supervisa. */
    private void escalar(DSLContext dsl, ContextoSesion ctx) {
        var atrasados = pedidos.escalar(dsl, ahora().minus(vigencia), ahora());
        if (atrasados.isEmpty()) {
            return;
        }
        var supervisores = pedidos.supervisores(dsl, ahora());
        for (var caso : atrasados) {
            LOG.error(
                    "recuperacion asistida {}: en revision en vivo fuera de plazo, avisado a {} personas",
                    caso.pedidoId(),
                    supervisores.size());
            if (!supervisores.isEmpty()) {
                rastro.avisarSinResolver(
                        dsl, caso.usuarioId(), supervisores, caso.desde().plus(vigencia), ctx);
            }
        }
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
