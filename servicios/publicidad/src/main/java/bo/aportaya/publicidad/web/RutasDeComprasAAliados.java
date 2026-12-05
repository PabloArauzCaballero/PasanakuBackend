package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.web.generado.modelo.PrecioDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.SalidaCompra;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-139 · compra con retencion en la tienda de aliados (CORR-C H5), aparte de {@link PublicidadController} (al limite
 * de largo del barrido). Traduce y delega. El control a nivel de objeto vive en el caso de uso: quien compra cancela;
 * solo el representante del socio confirma la entrega. La identidad sale del token, nunca del cuerpo.
 *
 * <p>MKT Ola 1: hereda las rutas de resenas y sugerencias (lote L2) y, por debajo, las de la tienda (lote L1), cada
 * grupo en su archivo para que los lotes no compartan ninguno.
 */
abstract class RutasDeComprasAAliados extends RutasDeResenasYSugerencias {

    private SesionDeLaPeticion sesionDeCompras;
    private ObjectProvider<CU139ComprarAAliado> cu139;

    /**
     * Por setter: el constructor de {@link PublicidadController} no cambia. Por {@link ObjectProvider} para que los
     * cortes web que no ejercitan estas rutas no tengan que declarar su doble; {@code ArranqueTest} prueba que existe.
     */
    @Autowired
    void conCompras(SesionDeLaPeticion sesion, ObjectProvider<CU139ComprarAAliado> cu139) {
        this.sesionDeCompras = sesion;
        this.cu139 = cu139;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> comprarAAliado(
            UUID idempotencyKey, bo.aportaya.publicidad.web.generado.modelo.EntradaCompra cuerpo) {
        Traza.marcarCasoDeUso("CU-139", cuerpo.getPublicacionId().toString());
        var vista = cu139.getObject()
                .comprar(
                        new EntradaCompra(
                                cuerpo.getPublicacionId(),
                                cuerpo.getCuentaBilleteraId(),
                                new BigDecimal(cuerpo.getMontoEsperado().getMonto()),
                                cuerpo.getMontoEsperado().getMoneda().getValue()),
                        idempotencyKey.toString(),
                        sesionDeCompras.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(salida(vista));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> confirmarEntregaDeCompra(UUID compraId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-139", compraId.toString());
        return ResponseEntity.ok(salida(
                cu139.getObject().confirmarEntrega(compraId, idempotencyKey.toString(), sesionDeCompras.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> cancelarCompra(UUID compraId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-139", compraId.toString());
        return ResponseEntity.ok(
                salida(cu139.getObject().cancelar(compraId, idempotencyKey.toString(), sesionDeCompras.actual())));
    }

    static SalidaCompra salida(Vista v) {
        var monto = new PrecioDelCatalogo();
        monto.setMonto(v.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        monto.setMoneda(PrecioDelCatalogo.MonedaEnum.fromValue(v.moneda()));
        var s = new SalidaCompra();
        s.setCompraId(v.compraId());
        s.setPublicacionId(v.publicacionId());
        s.setEstado(SalidaCompra.EstadoEnum.fromValue(v.estado()));
        s.setMonto(monto);
        s.setVenceEn(v.venceEn().orElse(null));
        return s;
    }
}
