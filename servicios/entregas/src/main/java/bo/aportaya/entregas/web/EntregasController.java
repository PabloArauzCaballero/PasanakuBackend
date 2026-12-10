package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.web.generado.EntregasApi;
import bo.aportaya.entregas.web.generado.modelo.EjecutarEntregaRequest;
import bo.aportaya.entregas.web.generado.modelo.EntradaAutorizacionEntrega;
import bo.aportaya.entregas.web.generado.modelo.EntradaFondeoDelPozo;
import bo.aportaya.entregas.web.generado.modelo.EntradaLiquidacion;
import bo.aportaya.entregas.web.generado.modelo.MiCobro;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeEntregas;
import bo.aportaya.entregas.web.generado.modelo.SalidaAutorizacion;
import bo.aportaya.entregas.web.generado.modelo.SalidaEjecucionEntrega;
import bo.aportaya.entregas.web.generado.modelo.SalidaFondeoDelPozo;
import bo.aportaya.entregas.web.generado.modelo.SalidaLiquidacion;
import bo.aportaya.entregas.web.generado.modelo.VistaDeEntrega;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /entregas}: lecturas, y las operaciones manuales retiradas (liquidar, autorizar, ejecutar,
 * fondear y refondear), que responden 410 desde que el sistema hace el recorrido completo ({@code EntregaAutomatica}).
 */
@RestController
public class EntregasController implements EntregasApi {

    private final ConsultarEntregas consultas;
    private final ConsultarMiCobro miCobro;
    private final SesionDeLaPeticion sesion;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<bo.aportaya.entregas.aplicacion.ConsultarRecibidoDelGrupo>
            recibidoDelGrupo;

    public EntregasController(ConsultarEntregas consultas, ConsultarMiCobro miCobro, SesionDeLaPeticion sesion) {
        this.miCobro = miCobro;
        this.consultas = consultas;
        this.sesion = sesion;
    }

    /** CU-67 (dec8): garantia pide lo recibido (entrega neta) por cada participante para disolver con las cifras de su dueno. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<bo.aportaya.entregas.web.generado.modelo.RecibidoDelGrupo> consultarRecibidoPorParticipante(
            UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        var salida = recibidoDelGrupo.getObject().de(grupoId, sesion.actual());
        var respuesta = new bo.aportaya.entregas.web.generado.modelo.RecibidoDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setPorMoneda(salida.stream()
                .map(m -> {
                    var b = new bo.aportaya.entregas.web.generado.modelo.RecibidoEnUnaMoneda();
                    b.setMoneda(bo.aportaya.entregas.web.generado.modelo.RecibidoEnUnaMoneda.MonedaEnum.fromValue(
                            m.moneda()));
                    b.setTotal(m.total().toPlainString());
                    b.setPorParticipante(m.porParticipante().stream()
                            .map(p -> {
                                var x = new bo.aportaya.entregas.web.generado.modelo.RecibidoDeUnParticipante();
                                x.setParticipanteId(p.participanteId());
                                x.setRecibido(p.recibido().toPlainString());
                                return x;
                            })
                            .toList());
                    return b;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    // EJEC10 · lecturas para decidir. Quien autoriza, quien emite y Auditoria: nadie mas (respuesta minima, 90.1.8).
    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    @PermisoAlternativo({"ENTREGA_EJECUTAR", "AUDITORIA_LEER"})
    public ResponseEntity<VistaDeEntrega> consultarEntrega(UUID entregaId) {
        Traza.marcarCasoDeUso("CU-22", entregaId.toString());
        var permisos = sesion.permisos();
        var v = consultas.ver(
                entregaId,
                permisos.contains("ENTREGA_AUTORIZAR"),
                permisos.contains("ENTREGA_EJECUTAR"),
                ip(),
                sesion.actual());
        return ResponseEntity.ok(MapeoDeEntregas.vista(v));
    }

    // B-34 · lo del beneficiario y nada mas: la persona sale del token y grupos confirma su participacion.
    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<MiCobro> consultarMiCobro(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-22", "mi-cobro");
        return ResponseEntity.ok(MapeoDeEntregas.miCobro(miCobro.ver(grupoId, ip(), sesion.actual())));
    }

    /** Desde donde se lee: va al rastro de lectura (regla 90.2.7), nunca al log. */
    private static String ip() {
        return ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }

    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    @PermisoAlternativo({"ENTREGA_EJECUTAR", "AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeEntregas> listarEntregas(
            String bandeja, List<String> estados, Integer limite, LocalDate despuesDeFecha, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-22", "bandeja");
        var pagina = consultas.listar(
                Optional.ofNullable(bandeja),
                estados,
                Optional.ofNullable(despuesDeFecha),
                Optional.ofNullable(despuesDeId),
                limite == null ? 25 : limite,
                ip(),
                sesion.actual());
        return ResponseEntity.ok(MapeoDeEntregas.pagina(pagina));
    }

    /**
     * F1.L2.M09 (DINERO-003): la liquidacion vieja confiaba en el bruto y el recaudado que mandaba el cliente,
     * descartaba la clave de idempotencia y admitia pagar en efectivo al organizador (RN-18, regla 91.5). La unica
     * fuente de una entrega es el fondeo del pozo, con importes afirmados por aportes. Responde 410 sin efecto.
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaLiquidacion> liquidarEntrega(UUID idempotencyKey, EntradaLiquidacion cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(22, 10),
                "La entrega ya no se liquida con importes del pedido: sale del fondeo del pozo.");
    }

    /**
     * H3.S2.M1 (supuesto a confirmar con Pablo): la autorizacion ya no es un acto humano. Con el pozo fondeado la
     * entrega la autoriza el sistema ({@code EntregaAutomatica}), con las mismas barreras de dinero. Responde 410 sin
     * efecto (contrato 4.2.0).
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    public ResponseEntity<SalidaAutorizacion> autorizarEntrega(
            UUID entregaId,
            // Repetido a proposito: Spring decide si el cuerpo es obligatorio mirando el metodo del CONTROLADOR; sin
            // esto un POST sin cuerpo (clientes 2.2.0) recibiria 415 en vez del 410 del retiro.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaAutorizacionEntrega cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(22, 23),
                "La entrega ya no se autoriza a mano: la autoriza el sistema cuando el pozo esta fondeado.");
    }

    /**
     * F1.L2.M08 (DINERO-001), primera parte: cerrar una entrega con un monto libre del pedido era un segundo camino
     * de cierre, paralelo al desembolso. Una entrega solo queda ENTREGADA cuando se acredita su desembolso. 410.
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaEjecucionEntrega> ejecutarEntrega(UUID entregaId, EjecutarEntregaRequest cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(22, 11),
                "La entrega ya no se cierra a mano: queda entregada al acreditarse el desembolso.");
    }

    /**
     * H2.S1.M8 (supuesto a confirmar con Pablo): fondear ya no es un acto de operador. Lo hace la saga
     * ({@code EntregaAutomatica}) cuando {@code aportes} avisa el recaudo; el importe lo afirma {@code aportes}, no el
     * cliente. Responde 410 sin efecto (contrato 4.3.0).
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaFondeoDelPozo> fondearPozo(
            UUID idempotencyKey,
            // Repetido a proposito (ver autorizarEntrega): sin esto un POST sin cuerpo recibiria 415 en vez del 410.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaFondeoDelPozo cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(22, 24),
                "El pozo ya no se fondea a mano: lo fondea el sistema cuando aportes avisa que el periodo esta recaudado.");
    }

    /**
     * H2.S1.M8: un aviso nuevo de {@code aportes} completa el fondeo con faltante ({@code fondearOCompletar}); ya no
     * hay un refondeo pedido por una persona. Responde 410 sin efecto (contrato 4.3.0).
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaFondeoDelPozo> refondearPozo(UUID entregaId, UUID idempotencyKey) {
        throw new OperacionRetirada(
                CodigoError.de(22, 25),
                "El pozo ya no se vuelve a medir a mano: un aviso nuevo de aportes completa el fondeo que tenia faltante.");
    }
}
