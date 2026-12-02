package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.web.generado.EntregasApi;
import bo.aportaya.entregas.web.generado.modelo.EjecutarEntregaRequest;
import bo.aportaya.entregas.web.generado.modelo.EntradaAutorizacionEntrega;
import bo.aportaya.entregas.web.generado.modelo.EntradaFondeoDelPozo;
import bo.aportaya.entregas.web.generado.modelo.EntradaLiquidacion;
import bo.aportaya.entregas.web.generado.modelo.EntradaOferta;
import bo.aportaya.entregas.web.generado.modelo.EntradaPuja;
import bo.aportaya.entregas.web.generado.modelo.EntradaSubasta;
import bo.aportaya.entregas.web.generado.modelo.MiCobro;
import bo.aportaya.entregas.web.generado.modelo.OfertaParaPago;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeEntregas;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeOfertas;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeSubastas;
import bo.aportaya.entregas.web.generado.modelo.SalidaAutorizacion;
import bo.aportaya.entregas.web.generado.modelo.SalidaCancelacionDeOferta;
import bo.aportaya.entregas.web.generado.modelo.SalidaCompra;
import bo.aportaya.entregas.web.generado.modelo.SalidaEjecucionEntrega;
import bo.aportaya.entregas.web.generado.modelo.SalidaFondeoDelPozo;
import bo.aportaya.entregas.web.generado.modelo.SalidaLiquidacion;
import bo.aportaya.entregas.web.generado.modelo.SalidaOferta;
import bo.aportaya.entregas.web.generado.modelo.SalidaPuja;
import bo.aportaya.entregas.web.generado.modelo.VistaDeEntrega;
import bo.aportaya.entregas.web.generado.modelo.VistaDeSubasta;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /entregas}: liquidar, autorizar y ejecutar.
 *
 * <p>Los tres pasos son tres operaciones y no una a proposito: **quien autoriza no
 * ejecuta** (R-SEG-04), y eso solo se puede sostener si son actos separados, cada uno
 * con su sesion y su permiso.
 */
@RestController
public class EntregasController implements EntregasApi {

    private final CU22LiquidarEntrega cu22;
    private final CU22EntregarPozoCompleto pozo;
    private final ConsultarEntregas consultas;
    private final ConsultarMiCobro miCobro;
    private final SesionDeLaPeticion sesion;

    public EntregasController(
            CU22LiquidarEntrega cu22,
            CU22EntregarPozoCompleto pozo,
            ConsultarEntregas consultas,
            ConsultarMiCobro miCobro,
            SesionDeLaPeticion sesion) {
        this.miCobro = miCobro;
        this.cu22 = cu22;
        this.pozo = pozo;
        this.consultas = consultas;
        this.sesion = sesion;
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

    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    public ResponseEntity<SalidaAutorizacion> autorizarEntrega(
            UUID entregaId,
            // Repetido aca a proposito: Spring decide si el cuerpo es obligatorio mirando el metodo del CONTROLADOR,
            // no la interfaz generada. Sin esto, un POST sin cuerpo ni Content-Type (clientes 2.2.0) recibe 415 y el
            // cambio dejaria de ser compatible.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaAutorizacionEntrega cuerpo) {
        Traza.marcarCasoDeUso("CU-22", entregaId.toString());

        // B-20: la evidencia step-up la valida y la consume el caso de uso, en su transaccion (ExigenciaDeStepUp).
        var salida = cu22.autorizar(entregaId, cuerpo == null ? null : cuerpo.getEvidenciaMfa(), sesion.actual());

        var respuesta = new SalidaAutorizacion();
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setEstado(SalidaAutorizacion.EstadoEnum.fromValue(salida.estado()));
        respuesta.setAutorizadaPor(salida.autorizadaPor());
        return ResponseEntity.ok(respuesta);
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

    /** Recibir mesa es recibir el pozo completo: el importe lo afirma aportes, no el cliente. */
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaFondeoDelPozo> fondearPozo(UUID idempotencyKey, EntradaFondeoDelPozo cuerpo) {
        Traza.marcarCasoDeUso("CU-22", cuerpo.getTurnoId().toString());

        var salida = pozo.fondear(
                new CU22EntregarPozoCompleto.Entrada(
                        cuerpo.getGrupoId(),
                        cuerpo.getPeriodoId(),
                        cuerpo.getTurnoId(),
                        cuerpo.getCupoId(),
                        cuerpo.getBeneficiarioId(),
                        cuerpo.getMetodoDesembolso().getValue(),
                        cuerpo.getFechaProgramada(),
                        ClaveIdempotencia.deHecho("fondeo", idempotencyKey).valor()),
                sesion.actual());

        var c = salida.cifras();
        var respuesta = new SalidaFondeoDelPozo();
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setFondeoId(salida.fondeoId());
        respuesta.setEstado(SalidaFondeoDelPozo.EstadoEnum.fromValue(salida.estadoDelFondeo()));
        respuesta.setPozo(MapeoDeEntregas.dinero(c.pozo()));
        respuesta.setConfirmado(MapeoDeEntregas.dinero(c.confirmado()));
        respuesta.setCubiertoMutual(MapeoDeEntregas.dinero(c.cubiertoMutual()));
        respuesta.setCubiertoEmpresa(MapeoDeEntregas.dinero(c.cubiertoEmpresa()));
        respuesta.setPendiente(MapeoDeEntregas.dinero(c.pendiente()));
        respuesta.setEsNuevo(salida.esNuevo());
        return ResponseEntity.status(salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(respuesta);
    }

    /** R4-17 · el refondeo es una escritura explicita, con su permiso; la lectura del fondeo es consultarEntrega. */
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaFondeoDelPozo> refondearPozo(UUID entregaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-22", entregaId.toString());
        var salida = pozo.refondear(entregaId, idempotencyKey.toString(), sesion.actual());
        var c = salida.cifras();
        var respuesta = new SalidaFondeoDelPozo();
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setFondeoId(salida.fondeoId());
        respuesta.setEstado(SalidaFondeoDelPozo.EstadoEnum.fromValue(salida.estadoDelFondeo()));
        respuesta.setPozo(MapeoDeEntregas.dinero(c.pozo()));
        respuesta.setConfirmado(MapeoDeEntregas.dinero(c.confirmado()));
        respuesta.setCubiertoMutual(MapeoDeEntregas.dinero(c.cubiertoMutual()));
        respuesta.setCubiertoEmpresa(MapeoDeEntregas.dinero(c.cubiertoEmpresa()));
        respuesta.setPendiente(MapeoDeEntregas.dinero(c.pendiente()));
        respuesta.setEsNuevo(false);
        return ResponseEntity.ok(respuesta);
    }

    // --- Cesion de turno retirada (D-L2-1, DECISIONES tanda 7: «subasta y cesion de turno: se elimina») ---
    // El orden lo fijan el nivel de puntualidad y el sorteo; un turno no se vende ni se subasta. Las operaciones siguen
    // publicadas solo hasta que la app y nucleo-financiero las suelten (regla 98.1.3): responden 410 sin
    // efecto. El permiso se sigue exigiendo para no contarle a un anonimo que existieron.

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaOferta> publicarOferta(UUID idempotencyKey, EntradaOferta cuerpo) {
        throw mercadoRetirado();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeOfertas> listarOfertas(Integer limite, Integer pagina) {
        throw mercadoRetirado();
    }

    /**
     * El hecho que `nucleo-financiero` pide antes de pagarle al vendedor (pacto `nucleo-financiero-entregas.json`). Sin
     * mercado ya no hay oferta que pagar: responde lo que el pacto define para una oferta inexistente, y nucleo no
     * paga (falla cerrado). Se retira cuando nucleo retire su consumidor.
     */
    @Override
    @Permiso("SERVICIO_ENTREGAS")
    public ResponseEntity<OfertaParaPago> consultarOfertaParaPago(UUID ofertaId) {
        throw new ErrorDeNegocio(CodigoError.de(130, 5), "Esa oferta no esta disponible.");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCancelacionDeOferta> cancelarOferta(UUID ofertaId) {
        throw mercadoRetirado();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCompra> comprarOferta(UUID ofertaId, UUID idempotencyKey) {
        throw mercadoRetirado();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<VistaDeSubasta> abrirSubastaDeCupo(UUID idempotencyKey, EntradaSubasta cuerpo) {
        throw subastaRetirada();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeSubastas> listarSubastasDeCupo(UUID cupoId, Integer limite, Integer pagina) {
        throw subastaRetirada();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<VistaDeSubasta> consultarSubastaDeCupo(UUID subastaId) {
        throw subastaRetirada();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaPuja> pujarEnSubasta(UUID subastaId, UUID idempotencyKey, EntradaPuja cuerpo) {
        throw subastaRetirada();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<VistaDeSubasta> cancelarSubastaDeCupo(UUID subastaId) {
        throw subastaRetirada();
    }

    private static OperacionRetirada mercadoRetirado() {
        return new OperacionRetirada(
                CodigoError.de(130, 10),
                "La venta de turnos ya no existe: el orden lo fijan la puntualidad y el sorteo.");
    }

    private static OperacionRetirada subastaRetirada() {
        return new OperacionRetirada(
                CodigoError.de(136, 9),
                "La subasta de cupos ya no existe: el orden lo fijan la puntualidad y el sorteo.");
    }
}
