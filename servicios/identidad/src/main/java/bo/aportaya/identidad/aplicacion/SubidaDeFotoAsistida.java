package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4b · guardar una foto del pedido. Primero el archivo y despues la fila; lo que no quedo en la fila, o dejo de estar,
 * se da de baja. La subida se cuenta en la base antes de tocar el almacen.
 */
@Component
public class SubidaDeFotoAsistida {

    private static final Logger LOG = LoggerFactory.getLogger(SubidaDeFotoAsistida.class);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final AlmacenDeArchivos almacen;
    private final int subidasPorPedido;

    public SubidaDeFotoAsistida(
            Datos datos,
            TransactionTemplate transaccion,
            RecuperacionAsistidaRepositorio pedidos,
            AlmacenDeArchivos almacen,
            @Value("${aportaya.acceso.recuperacion.fotos-por-pedido:12}") int subidasPorPedido) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.pedidos = pedidos;
        this.almacen = almacen;
        this.subidasPorPedido = subidasPorPedido;
    }

    /** @param credencial comprueba, dentro de la transaccion, que quien sube es quien hizo el pedido */
    void subir(UUID id, String cara, ContenidoEntrante foto, ContextoSesion ctx, Consumer<DSLContext> credencial) {
        enTransaccion(ctx, dsl -> {
            credencial.accept(dsl);
            if (!pedidos.reservarSubida(dsl, id, subidasPorPedido)) {
                throw CU09RecuperarConAyuda.pedidoInvalido();
            }
            return null;
        });
        String nueva = almacen.guardar(
                        foto,
                        AmbitoArchivo.IDENTIDAD,
                        DestinoDeObjeto.deExpediente(id, "recuperacion-" + cara.toLowerCase(Locale.ROOT)))
                .clave()
                .toString();
        String sobra = nueva;
        try {
            sobra = enTransaccion(ctx, dsl -> {
                        Optional<String> pisada = pedidos.claveDe(dsl, id, cara);
                        if (!pedidos.anotarFoto(dsl, id, cara, nueva)) {
                            throw CU09RecuperarConAyuda.pedidoInvalido();
                        }
                        return pisada;
                    })
                    .orElse(null);
        } finally {
            darDeBaja(sobra);
        }
    }

    /** Que falle no le quita a la persona la foto que si quedo. */
    private void darDeBaja(String clave) {
        if (clave == null) {
            return;
        }
        try {
            almacen.marcarDeBaja(ClaveObjeto.de(clave), "foto que no quedo en el pedido");
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "recuperacion asistida: una foto que no quedo en el pedido no se pudo dar de baja ({})",
                    fallo.getClass().getSimpleName());
        }
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(estado -> datos.conContexto(ctx, acto));
    }
}
