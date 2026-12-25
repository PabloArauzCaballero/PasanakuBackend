package bo.aportaya.nucleofinanciero.aplicacion;

import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.exigirServicio;

import bo.aportaya.nucleofinanciero.dominio.RetencionDeCompra;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionDeCompraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-139 (condicion 181) · {@code publicidad} pregunta si el saldo de una compra quedo apartado cuando se perdio la respuesta. Vacio
 * dice que ahora no hay: un pedido en vuelo todavia puede apartarlo.
 */
@Service
public class ConsultarRetencionDeCompra {

    private static final String SERVICIO_PUBLICIDAD = "SERVICIO_PUBLICIDAD";

    private final Datos datos;
    private final RetencionDeCompraRepositorio retenciones;

    public ConsultarRetencionDeCompra(Datos datos, RetencionDeCompraRepositorio retenciones) {
        this.datos = datos;
        this.retenciones = retenciones;
    }

    @Transactional(readOnly = true)
    public Optional<RetencionDeCompra> de(UUID compraId, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        return datos.conContexto(
                ContextoSesion.deSistema(llamador.usuarioId(), llamador.traza()), dsl -> retenciones.de(dsl, compraId));
    }
}
