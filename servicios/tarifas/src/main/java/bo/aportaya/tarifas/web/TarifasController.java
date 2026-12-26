package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.web.generado.TarifasApi;
import bo.aportaya.tarifas.web.generado.modelo.CostoDeProveedor;
import bo.aportaya.tarifas.web.generado.modelo.EntradaLiquidacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaPublicacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaRechazoVersionParametro;
import bo.aportaya.tarifas.web.generado.modelo.EntradaSegmento;
import bo.aportaya.tarifas.web.generado.modelo.EntradaVersionParametro;
import bo.aportaya.tarifas.web.generado.modelo.PaginaDeTarifarios;
import bo.aportaya.tarifas.web.generado.modelo.ParametroFinanciero;
import bo.aportaya.tarifas.web.generado.modelo.PonerTarifarioVigente200Response;
import bo.aportaya.tarifas.web.generado.modelo.ResolverPrecioRequest;
import bo.aportaya.tarifas.web.generado.modelo.SalidaLiquidacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaPublicacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaSegmento;
import bo.aportaya.tarifas.web.generado.modelo.SalidaSegmentoAplicado;
import bo.aportaya.tarifas.web.generado.modelo.TarifarioVigente;
import bo.aportaya.tarifas.web.generado.modelo.VersionDeParametro;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /tarifas}: publicar el tarifario, resolver el segmento y cerrar
 * la liquidacion del periodo.
 *
 * <p>Publicar y poner vigente son dos operaciones porque entre una y otra corre el
 * preaviso (R-TAR-05): un tarifario nuevo no rige el dia que se aprueba, rige cuando
 * vencio el aviso a quien lo va a pagar.
 */
@RestController
public class TarifasController implements TarifasApi {

    private final ConsultarTarifarioVigente vigentes;
    private final ConsultarTarifarios historial;
    private final CU34PublicarTarifario cu34;
    private final CU35CerrarLiquidacion cu35;
    private final CU36ResolverPrecio cu36;
    private final ConsultarCostosDeProveedor costos;
    private final SesionDeLaPeticion sesion;
    private final ParametrosWeb parametros;

    public TarifasController(
            ConsultarTarifarioVigente vigentes,
            ConsultarTarifarios historial,
            CU34PublicarTarifario cu34,
            CU35CerrarLiquidacion cu35,
            CU36ResolverPrecio cu36,
            ConsultarCostosDeProveedor costos,
            SesionDeLaPeticion sesion,
            ParametrosWeb parametros) {
        this.vigentes = vigentes;
        this.historial = historial;
        this.cu34 = cu34;
        this.cu35 = cu35;
        this.cu36 = cu36;
        this.costos = costos;
        this.sesion = sesion;
        this.parametros = parametros;
    }

    /**
     * Cual es el tarifario vigente de un codigo.
     *
     * <p>Sin tarifario vigente no se abre un grupo (R-CON-07). Que no haya ninguno es
     * una respuesta valida, no un error: por eso viaja como {@code vigente: false} y no
     * como un 404 que cada cliente tendria que interpretar.
     */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<TarifarioVigente> consultarTarifarioVigente(String codigo) {
        Traza.marcarCasoDeUso("CU-34", codigo);

        var encontrado = vigentes.ejecutar(codigo, sesion.actual());

        var respuesta = new TarifarioVigente();
        respuesta.setVigente(encontrado.isPresent());
        encontrado.ifPresent(respuesta::setTarifarioId);
        return ResponseEntity.ok(respuesta);
    }

    // Plataforma lo publica (TARIFARIO_PUBLICAR) y Auditoria lo lee: ninguno de los dos cambia un precio desde aca.
    @Override
    @Permiso("TARIFARIO_PUBLICAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeTarifarios> listarTarifarios(
            String codigo, List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-34", "historial");
        var pagina = historial.listar(
                Optional.ofNullable(codigo),
                estados,
                Optional.ofNullable(antesDe),
                Optional.ofNullable(antesDeId),
                limite,
                sesion.actual());
        var salida = new PaginaDeTarifarios();
        salida.setItems(pagina.items().stream().map(MapeoDeTarifarios::aLista).toList());
        salida.setProximoAntesDe(pagina.proximoAntesDe().orElse(null));
        salida.setProximoAntesDeId(pagina.proximoAntesDeId().orElse(null));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TARIFARIO_PUBLICAR")
    public ResponseEntity<SalidaPublicacion> publicarTarifario(EntradaPublicacion cuerpo, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-34", cuerpo.getNombre());
        // F1.L5.M28 · 2.0.0: quien aprueba la publicacion es quien firma con su sesion; el cuerpo ya no trae aprobador.
        var ctx = sesion.actual();
        UUID aprobadoPor = ctx.usuarioId();

        var salida = cu34.publicar(
                new CU34PublicarTarifario.EntradaPublicacion(
                        cuerpo.getTarifarioBaseId(),
                        cuerpo.getNombre(),
                        cuerpo.getTipoCambio().getValue(),
                        cuerpo.getDiasPreaviso(),
                        aprobadoPor,
                        cuerpo.getActaComite(),
                        cuerpo.getUrlPublicacion().toString(),
                        cuerpo.getHashDocumento(),
                        cuerpo.getCanalAviso(),
                        Boolean.TRUE.equals(cuerpo.getPermiteRescisionSinCosto()),
                        // El escenario y el resultado de la simulacion de impacto no
                        // viajan en el contrato. Van vacios y queda declarado: es un
                        // hueco de contrato, no una simulacion que dio cero.
                        "{}",
                        "{}",
                        cuerpo.getDeltaIngresoEstimado() == null
                                ? BigDecimal.ZERO
                                : new BigDecimal(cuerpo.getDeltaIngresoEstimado()),
                        cuerpo.getUsuariosImpactados() == null ? 0 : cuerpo.getUsuariosImpactados(),
                        // Opcional (contrato 1.1.0): si contradice la moneda del tarifario base, 400 AP-VAL-01.
                        cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue()),
                idempotencyKey,
                sesion.actual());

        var respuesta = new SalidaPublicacion();
        respuesta.setTarifarioNuevoId(salida.tarifarioNuevoId());
        respuesta.setCambioId(salida.cambioId());
        respuesta.setVersion(salida.version());
        respuesta.setEstado(SalidaPublicacion.EstadoEnum.fromValue(salida.estado()));
        respuesta.setEntraEnVigencia(salida.entraEnVigencia());
        respuesta.setRequierePreaviso(salida.requierePreaviso());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("TARIFARIO_PUBLICAR")
    public ResponseEntity<PonerTarifarioVigente200Response> ponerTarifarioVigente(UUID tarifarioId) {
        Traza.marcarCasoDeUso("CU-34", tarifarioId.toString());

        var salida = cu34.ponerVigente(tarifarioId, sesion.actual());

        var respuesta = new PonerTarifarioVigente200Response();
        respuesta.setTarifarioId(salida.tarifarioId());
        respuesta.setEstado(PonerTarifarioVigente200Response.EstadoEnum.fromValue(salida.estado()));
        respuesta.setDesde(salida.desde());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("CATALOGO_EDITAR")
    public ResponseEntity<SalidaSegmento> crearSegmento(EntradaSegmento cuerpo) {
        Traza.marcarCasoDeUso("CU-36", cuerpo.getCodigo());

        var salida = cu36.crear(
                new CU36ResolverPrecio.EntradaSegmento(
                        cuerpo.getCodigo(), cuerpo.getDescripcion(), cuerpo.getCriterio(), cuerpo.getPrioridad()),
                sesion.actual());

        var respuesta = new SalidaSegmento();
        respuesta.setSegmentoId(salida.segmentoId());
        respuesta.setCodigo(salida.codigo());
        respuesta.setPrioridad(salida.prioridad());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<SalidaSegmentoAplicado> resolverPrecio(ResolverPrecioRequest cuerpo) {
        Traza.marcarCasoDeUso("CU-36", String.valueOf(cuerpo.getHechos().size()));

        var eleccion = cu36.resolver(cuerpo.getHechos(), sesion.actual());

        var respuesta = new SalidaSegmentoAplicado();
        respuesta.setCodigo(eleccion.codigo());
        respuesta.setMotivo(eleccion.motivo());
        respuesta.setEvaluable(eleccion.evaluable());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("LIQUIDACION_COMISIONES_CERRAR")
    public ResponseEntity<SalidaLiquidacion> cerrarLiquidacion(String periodo, EntradaLiquidacion cuerpo) {
        Traza.marcarCasoDeUso("CU-35", periodo);

        var salida = cu35.cerrar(
                new CU35CerrarLiquidacion.EntradaLiquidacion(
                        periodo,
                        cuerpo.getDiasSinCerrar(),
                        cuerpo.getExcepcionesAbiertas(),
                        new BigDecimal(cuerpo.getSaldoDeLaCuentaDeIngresos()),
                        // Opcional (contrato 1.1.0); desde 1.2.0 (P-27) elige la liquidacion de esa moneda. Fuera de
                        // las
                        // monedas del mes, 400 AP-VAL-01; ausente en un mes con varias, 422 AP-CU35-06.
                        cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue()),
                sesion.actual());

        var respuesta = new SalidaLiquidacion();
        respuesta.setLiquidacionId(salida.liquidacionId());
        respuesta.setPeriodo(salida.periodo());
        respuesta.setTotalCobrado(MapeoDeTarifas.importe(salida.totalCobrado()));
        respuesta.setIngresoNeto(MapeoDeTarifas.importe(salida.ingresoNeto()));
        // Requerida y nullable: la de esta liquidacion; null solo en un mes sin movimientos o anterior a 1.1.0.
        respuesta.setMoneda(salida.moneda() == null ? null : SalidaLiquidacion.MonedaEnum.fromValue(salida.moneda()));
        respuesta.setCuadraContraMayor(salida.cuadraContraMayor());
        respuesta.setYaExistia(salida.yaExistia());

        var estado = salida.yaExistia() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /** Sistemas › Proveedores: el costo real de cada proveedor en un periodo, por moneda. */
    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<List<CostoDeProveedor>> listarCostosDeProveedor(String periodo) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "tarifas/costos-de-proveedor");
        return ResponseEntity.ok(costos.delPeriodo(periodo, sesion.actual()).stream()
                .map(c -> new CostoDeProveedor(
                        c.proveedorId(), c.periodo(), c.moneda(), c.costoTotal().toPlainString(), c.operaciones()))
                .toList());
    }

    // CU-132: el registro de parámetros financieros. Proponer y aprobar con el mismo permiso; la segunda firma
    // tiene que ser de otra persona (ParametrosWeb + CuatroOjos), no de otro permiso.
    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    public ResponseEntity<List<ParametroFinanciero>> listarParametrosFinancieros() {
        return ResponseEntity.ok(parametros.catalogo());
    }

    // F3.S8.M2: lectura entre servicios, solo con identidad de SERVICIO (regla 98.6): ninguna persona la abre.
    @Override
    @Permiso("SERVICIO_GARANTIA")
    @PermisoAlternativo({"SERVICIO_ENTREGAS"})
    public ResponseEntity<List<VersionDeParametro>> consultarParametroVigente(String codigo) {
        return ResponseEntity.ok(parametros.vigentes(codigo));
    }

    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    public ResponseEntity<List<VersionDeParametro>> listarVersionesDeParametro(String codigo) {
        return ResponseEntity.ok(parametros.historial(codigo));
    }

    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    public ResponseEntity<VersionDeParametro> proponerVersionDeParametro(
            String codigo, UUID idempotencyKey, EntradaVersionParametro cuerpo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parametros.proponer(codigo, idempotencyKey, cuerpo));
    }

    // La aprobación es idempotente por estado: repetirla con el mismo token devuelve la misma versión aprobada.
    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    public ResponseEntity<VersionDeParametro> aprobarVersionDeParametro(UUID versionId, UUID idempotencyKey) {
        return ResponseEntity.ok(parametros.aprobar(versionId));
    }

    // L10: el rechazo con motivo, con el mismo permiso y la misma regla de otra persona que la aprobacion.
    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    public ResponseEntity<VersionDeParametro> rechazarVersionDeParametro(
            UUID versionId, UUID idempotencyKey, EntradaRechazoVersionParametro cuerpo) {
        return ResponseEntity.ok(parametros.rechazar(versionId, cuerpo));
    }
}
