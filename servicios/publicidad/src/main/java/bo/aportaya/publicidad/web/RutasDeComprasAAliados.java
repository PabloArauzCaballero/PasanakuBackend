package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU162ResponderReclamo;
import bo.aportaya.publicidad.aplicacion.ConsultarComprasTrabadas;
import bo.aportaya.publicidad.socios.web.MapeoDeSucursales;
import bo.aportaya.publicidad.web.generado.modelo.CodigoDeEntrega;
import bo.aportaya.publicidad.web.generado.modelo.CompraTrabada;
import bo.aportaya.publicidad.web.generado.modelo.EntradaConfirmacionDeEntrega;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRespuestaDeReclamo;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeComprasTrabadas;
import bo.aportaya.publicidad.web.generado.modelo.PrecioDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.ReclamoDeCompra;
import bo.aportaya.publicidad.web.generado.modelo.SalidaCompra;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
    private ObjectProvider<ConsultarComprasTrabadas> trabadas;
    private ObjectProvider<CU162ResponderReclamo> respuestas;

    /**
     * Por setter: el constructor de {@link PublicidadController} no cambia. Por {@link ObjectProvider} para que los
     * cortes web que no ejercitan estas rutas no tengan que declarar su doble; {@code ArranqueTest} prueba que existe.
     */
    @Autowired
    void conCompras(SesionDeLaPeticion sesion, ObjectProvider<CU139ComprarAAliado> cu139) {
        this.sesionDeCompras = sesion;
        this.cu139 = cu139;
    }

    @Autowired
    void conRespuestaDeReclamos(ObjectProvider<CU162ResponderReclamo> respuestas) {
        this.respuestas = respuestas;
    }

    @Autowired
    void conComprasTrabadas(ObjectProvider<ConsultarComprasTrabadas> trabadas) {
        this.trabadas = trabadas;
    }

    @Override
    @Permiso("BILLETERA_VER_TERCEROS")
    public ResponseEntity<PaginaDeComprasTrabadas> listarComprasTrabadas(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-139", "trabadas");
        var pagina = trabadas.getObject().listar(limite, cursor, sesionDeCompras.actual());
        var salida = new PaginaDeComprasTrabadas();
        salida.setItems(
                pagina.items().stream().map(RutasDeComprasAAliados::trabada).toList());
        salida.setProximoCursor(pagina.proximoCursor().orElse(null));
        return ResponseEntity.ok(salida);
    }

    private static CompraTrabada trabada(bo.aportaya.publicidad.dominio.CompraTrabada t) {
        var s = new CompraTrabada();
        s.setCompraId(t.compraId());
        s.setSocioId(t.socioId());
        s.setNegocio(t.negocio());
        s.setPaso(CompraTrabada.PasoEnum.fromValue(t.paso()));
        s.setDesde(t.desde());
        s.setIntentos(t.intentos());
        s.setUltimoError(t.ultimoError().orElse(null));
        s.setSeReintentaSola(t.seReintentaSola());
        s.setProximoIntentoEn(t.proximoIntentoEn().orElse(null));
        return s;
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
                                cuerpo.getMontoEsperado().getMoneda().getValue(),
                                Optional.ofNullable(cuerpo.getSucursalId()),
                                Optional.ofNullable(cuerpo.getEvidenciaMfa())),
                        idempotencyKey.toString(),
                        sesionDeCompras.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(salida(vista));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> confirmarEntregaDeCompra(
            UUID compraId, UUID idempotencyKey, EntradaConfirmacionDeEntrega cuerpo) {
        Traza.marcarCasoDeUso("CU-167", compraId.toString());
        String codigo = cuerpo == null ? null : cuerpo.getCodigo();
        return ResponseEntity.ok(salida(cu139.getObject()
                .confirmarEntrega(compraId, codigo, idempotencyKey.toString(), sesionDeCompras.actual())));
    }

    /**
     * CU-167 · el codigo de un solo uso. Con Idempotency-Key se rechaza: el filtro de la plataforma guardaria la respuesta,
     * y con ella el codigo en claro (regla 90.2.9). El filtro solo guarda un 2xx, asi que el 400 no deja nada.
     */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<CodigoDeEntrega> emitirCodigoDeEntrega(UUID compraId) {
        Traza.marcarCasoDeUso("CU-167", compraId.toString());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes pedido
                && pedido.getRequest().getHeader("Idempotency-Key") != null) {
            throw new ConstraintViolationException("Idempotency-Key no se admite aca", Set.of());
        }
        var e = cu139.getObject().emitirCodigo(compraId, sesionDeCompras.actual());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(new CodigoDeEntrega(e.compraId(), e.codigo(), e.contenidoQr(), e.venceEn(), e.intentos()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> cancelarCompra(UUID compraId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-139", compraId.toString());
        return ResponseEntity.ok(
                salida(cu139.getObject().cancelar(compraId, idempotencyKey.toString(), sesionDeCompras.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ReclamoDeCompra> responderReclamoDeEntrega(
            UUID compraId, UUID idempotencyKey, EntradaRespuestaDeReclamo cuerpo) {
        Traza.marcarCasoDeUso("CU-162", compraId.toString());
        var reclamo = respuestas.getObject().responder(compraId, cuerpo.getMotivo(), sesionDeCompras.actual());
        return ResponseEntity.ok(MapeoDelReclamoDeCompra.reclamo(reclamo));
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
        s.setSucursal(v.sucursal().map(MapeoDeSucursales::sucursal).orElse(null));
        return s;
    }
}
