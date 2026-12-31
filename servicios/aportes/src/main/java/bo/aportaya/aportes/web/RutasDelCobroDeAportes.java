package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CerrarClave;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21OfrecerCuotaPorQr;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarMisCompromisos;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.SaldoParaLaCuota;
import bo.aportaya.aportes.web.generado.AportesApi;
import bo.aportaya.aportes.web.generado.modelo.CierreDeClaveDePago;
import bo.aportaya.aportes.web.generado.modelo.CompromisoPorMoneda;
import bo.aportaya.aportes.web.generado.modelo.MisCompromisos;
import bo.aportaya.aportes.web.generado.modelo.OrdenDeCobroDeCuota;
import bo.aportaya.aportes.web.generado.modelo.SalidaCobro;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-21, el cobro de la cuota (F1.L1.M11). Nada del cobro sale del cuerpo: el monto es el pendiente que lee el
 * servidor, el canal es el saldo de la billetera (P-06) y la referencia la fija el servidor. {@code cobrarAporte} se
 * retiro (D28, regla 98.1.3): su ruta, {@code cobroDeCuotaRetirado}, responde 410.
 */
abstract class RutasDelCobroDeAportes implements AportesApi {

    private final CU21CobrarAporte cu21;
    private final SesionDeLaPeticion sesion;
    private final HechosDeGrupos grupos;
    private final CU21PagarConSaldo conSaldo;

    /** Por proveedor y en el campo: las pruebas web que no pagan cuotas no tienen que mockearlo. Sin el bean, no se cobra. */
    @Autowired
    private ObjectProvider<SaldoParaLaCuota> saldos;

    @Autowired
    private ObjectProvider<ConsultarMisCompromisos> compromisos;

    @Autowired
    private ObjectProvider<CU21CerrarClave> cierres;

    @Autowired
    private ObjectProvider<CU21OfrecerCuotaPorQr> porQr;

    /** Si la persona de esta sesion puede pedir hoy el QR de una cuota: interruptor encendido y sesion plena. */
    protected boolean ofreceCuotaPorQr() {
        var emisor = porQr.getIfAvailable();
        return emisor != null && emisor.encendido() && !sesion.restringida();
    }

    protected RutasDelCobroDeAportes(
            CU21CobrarAporte cu21, SesionDeLaPeticion sesion, HechosDeGrupos grupos, CU21PagarConSaldo conSaldo) {
        this.cu21 = cu21;
        this.conSaldo = conSaldo;
        this.sesion = sesion;
        this.grupos = grupos;
    }

    /** Condicion 228. No recibe de quien: es siempre la persona de la sesion. */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<MisCompromisos> consultarMisCompromisos() {
        Traza.marcarCasoDeUso("CU-21", "mis-compromisos");
        var suyos = compromisos.getObject().ejecutar(sesion.actual());
        var salida = new MisCompromisos();
        salida.setObligacionesAbiertas(
                suyos.stream().mapToInt(c -> c.abiertas()).sum());
        salida.setPorMoneda(suyos.stream()
                .map(c -> {
                    var uno = new CompromisoPorMoneda();
                    uno.setMoneda(CompromisoPorMoneda.MonedaEnum.fromValue(c.moneda()));
                    uno.setDeudaVigente(MapeoDeAportes.importe(c.deudaVigente()));
                    uno.setPorAportar(MapeoDeAportes.importe(c.porAportar()));
                    return uno;
                })
                .toList());
        return ResponseEntity.ok(salida);
    }

    /** CU-134 (D-6): una cuenta suspendida, con su sesion restringida, sigue pagando lo que debe. */
    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermitidoEnRestriccion
    public ResponseEntity<SalidaCobro> pagarCuotaConSaldo(UUID idempotencyKey, UUID obligacionId, Object cuerpo) {
        Traza.marcarCasoDeUso("CU-21", obligacionId.toString());
        // El generador traduce el esquema sin campos a Object, y Object acepta cualquier JSON. La lista blanca
        // (regla 96.2.2) se aplica aca: solo un cuerpo ausente o {} pasa; lo demas es el mismo 400 AP-VAL-02
        // que da un campo no declarado en cualquier otro cuerpo estricto.
        sinCampos(cuerpo);
        var ctx = sesion.actual();
        // Primero la clave: repetir un pago propio no depende de que grupos ni nucleo esten de pie (condicion 182).
        var repetido = cu21.yaPagadoPor(idempotencyKey.toString(), obligacionId, ctx);
        if (repetido.isPresent()) {
            return respuesta(repetido.get());
        }
        var admisible = admisible(obligacionId);
        saldos.getObject().exigirQueAlcance(idempotencyKey.toString(), obligacionId, ctx);
        return respuesta(conSaldo.pagarConSaldo(
                idempotencyKey.toString(),
                obligacionId,
                Optional.empty(),
                admisible.periodoAbierto(),
                admisible.rotulo(),
                ctx));
    }

    /**
     * La cuota por QR externo. Solo sobre una cuota propia y solo con sesion plena: con la cuenta restringida no se emite.
     * Nada del cuerpo: el importe es el pendiente que lee el servidor.
     */
    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<OrdenDeCobroDeCuota> emitirOrdenDeCobroDeCuota(
            UUID idempotencyKey, UUID obligacionId, Object cuerpo) {
        Traza.marcarCasoDeUso("CU-21", obligacionId.toString());
        sinCampos(cuerpo);
        var emisor = porQr.getObject();
        emisor.exigirEncendido();
        var admisible = admisible(obligacionId);
        var ofrecida =
                emisor.ofrecer(idempotencyKey.toString(), obligacionId, admisible.periodoAbierto(), sesion.actual());
        var salida = new OrdenDeCobroDeCuota();
        salida.setOrdenCobroId(ofrecida.ordenCobroId());
        salida.setObligacionId(obligacionId);
        salida.setMonto(MapeoDeAportes.dinero(ofrecida.monto()));
        salida.setEstado(OrdenDeCobroDeCuota.EstadoEnum.fromValue(ofrecida.estado()));
        salida.setExpiraEn(ofrecida.expiraEn());
        salida.setReferencia(ofrecida.referencia());
        ofrecida.contenidoQr().ifPresent(salida::setContenidoQr);
        salida.setEsDePrueba(ofrecida.esDePrueba());
        return ResponseEntity.status(ofrecida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(salida);
    }

    private static void sinCampos(Object cuerpo) {
        if (cuerpo != null && !(cuerpo instanceof Map<?, ?> campos && campos.isEmpty())) {
            throw new ConstraintViolationException("El pago de la cuota no lleva campos.", Set.of());
        }
    }

    /** Condicion 194. Como pagar: tambien con la sesion restringida, y solo sobre una cuota propia. */
    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermitidoEnRestriccion
    public ResponseEntity<CierreDeClaveDePago> cerrarClaveDePagoDeCuota(UUID obligacionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-21", obligacionId.toString());
        admisible(obligacionId);
        var salida = new CierreDeClaveDePago();
        cierres.getObject()
                .cerrar(obligacionId, idempotencyKey.toString(), sesion.actual())
                .ifPresentOrElse(
                        hecho -> {
                            salida.setResultado(CierreDeClaveDePago.ResultadoEnum.HECHA);
                            salida.setPagoId(hecho.pagoId());
                            salida.setEstadoPago(hecho.estado());
                            salida.setMonto(MapeoDeAportes.dinero(hecho.monto()));
                        },
                        () -> salida.setResultado(CierreDeClaveDePago.ResultadoEnum.CERRADA));
        return ResponseEntity.ok(salida);
    }

    /** D28: la ruta del cobro por cuerpo se retiro; 410 sin leer nada ni tocar la obligacion (regla 91.3). */
    @Override
    @Deprecated
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<Void> cobroDeCuotaRetirado(UUID obligacionId) {
        throw new OperacionRetirada(
                CodigoError.de(21, 11),
                "Esta version de la app ya no puede pagar cuotas: actualizala para pagar con tu saldo.");
    }

    /**
     * La obligacion tiene que ser de quien paga (AP-CU21-06); devuelve si el periodo sigue abierto y, si grupos lo mando,
     * el rotulo del periodo para el aviso del cobro (B-58). Se pregunta a {@code grupos} FUERA de la transaccion del cobro
     * (invariante 6).
     */
    private HechosDeGrupos.Admisibilidad admisible(UUID obligacionId) {
        var ctx = sesion.actual();
        var contexto = cu21.contextoDe(obligacionId, ctx)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe."));
        var admisibilidad = grupos.admisibilidad(contexto.participanteId(), contexto.periodoId())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(21, 7), "No pudimos verificar esa obligacion: intentalo de nuevo."));
        if (!admisibilidad.esDelUsuario()) {
            throw new ErrorDeNegocio(CodigoError.de(21, 6), "Esa obligacion no es tuya.");
        }
        return admisibilidad;
    }

    private static ResponseEntity<SalidaCobro> respuesta(CU21CobrarAporte.SalidaCobro salida) {
        var respuesta = new SalidaCobro();
        respuesta.setPagoId(salida.pagoId());
        respuesta.setObligacionId(salida.obligacionId());
        respuesta.setEstadoObligacion(SalidaCobro.EstadoObligacionEnum.fromValue(salida.estadoObligacion()));
        respuesta.setPendiente(MapeoDeAportes.dinero(salida.pendiente()));
        respuesta.setEsNuevo(salida.esNuevo());
        respuesta.setEstadoPago(SalidaCobro.EstadoPagoEnum.fromValue(salida.estadoPago()));
        // 201 cuando el pago se registro ahora (con saldo, EN_PROCESO hasta el debito); 200 cuando el reintento
        // devolvio el que ya existia.
        return ResponseEntity.status(salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(respuesta);
    }
}
