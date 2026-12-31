package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ResolverPartidasAAclarar;
import bo.aportaya.garantia.web.generado.GarantiaApi;
import bo.aportaya.garantia.web.generado.modelo.AprobarReemplazo200Response;
import bo.aportaya.garantia.web.generado.modelo.EntradaDevolucionFondo;
import bo.aportaya.garantia.web.generado.modelo.EntradaDisolucion;
import bo.aportaya.garantia.web.generado.modelo.FirmaDePartida;
import bo.aportaya.garantia.web.generado.modelo.PartidaFirmada;
import bo.aportaya.garantia.web.generado.modelo.PartidasAAclarar;
import bo.aportaya.garantia.web.generado.modelo.ReemplazoYDisolucion;
import bo.aportaya.garantia.web.generado.modelo.RepartoDeRecargos;
import bo.aportaya.garantia.web.generado.modelo.SalidaCancelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaCierreDisolucion;
import bo.aportaya.garantia.web.generado.modelo.SalidaDevolucionFondo;
import bo.aportaya.garantia.web.generado.modelo.SalidaDisolucion;
import bo.aportaya.garantia.web.generado.modelo.SalidaReemplazo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /garantia}: el fondo, el reemplazo y la disolucion. El respaldo empresarial se retiro
 * (F2.L2.M02): sus rutas responden 410.
 *
 * <p>La disolucion se inicia y se cierra en dos actos: entre uno y otro hay que
 * devolverle a cada quien lo suyo, y **ni un centavo se pierde ni se inventa** — el
 * cuadre de la masa lo comprueba el dominio antes de escribir nada.
 */
@RestController
public class GarantiaController implements GarantiaApi {

    private final CU66ReemplazarParticipante cu66;
    private final CU67DisolverGrupo cu67;
    private final CU67DisolverConCifrasDeSusDuenos cu67ConCifras;
    private final SesionDeLaPeticion sesion;
    private final AdministradorDelGrupo administrador;

    /** Por setter y perezoso: las pruebas web de este controlador no lo necesitan. */
    @org.springframework.beans.factory.annotation.Autowired
    void conFirmas(
            org.springframework.beans.factory.ObjectProvider<bo.aportaya.garantia.aplicacion.FirmasDelReparto> f) {
        this.firmas = f;
    }

    private org.springframework.beans.factory.ObjectProvider<bo.aportaya.garantia.aplicacion.FirmasDelReparto> firmas;

    @org.springframework.beans.factory.annotation.Autowired
    void conPartidas(org.springframework.beans.factory.ObjectProvider<ResolverPartidasAAclarar> p) {
        this.partidas = p;
    }

    private org.springframework.beans.factory.ObjectProvider<ResolverPartidasAAclarar> partidas;

    public GarantiaController(
            CU66ReemplazarParticipante cu66,
            CU67DisolverGrupo cu67,
            CU67DisolverConCifrasDeSusDuenos cu67ConCifras,
            SesionDeLaPeticion sesion,
            AdministradorDelGrupo administrador) {
        this.cu66 = cu66;
        this.cu67 = cu67;
        this.cu67ConCifras = cu67ConCifras;
        this.sesion = sesion;
        this.administrador = administrador;
    }

    /**
     * F1.L2.M03 (SEG-004): la devolucion decidia con {@code grupoCerrado} y {@code deudasVivas} del cuerpo. Se retira
     * de la API: la dispara el sistema al cerrarse el ciclo, con las precondiciones leidas de sus duenos (F3.L2.M06).
     * 410 sin efecto: el fondo no cambia.
     */
    @Deprecated
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaDevolucionFondo> devolverFondo(UUID grupoId, EntradaDevolucionFondo cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(29, 6),
                "El fondo ya no se devuelve a pedido: lo devuelve el sistema al cerrar el ciclo.");
    }

    @Override
    @Permiso("REPARTO_RECARGOS_PREPARAR")
    public ResponseEntity<RepartoDeRecargos> prepararRepartoDeRecargos(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-29", grupoId.toString());
        var monto = firmas.getObject().preparar(grupoId, sesion.actual());
        return ResponseEntity.ok(new RepartoDeRecargos(grupoId, monto.toPlainString()));
    }

    @Override
    @Permiso("REPARTO_RECARGOS_AUTORIZAR")
    public ResponseEntity<RepartoDeRecargos> autorizarRepartoDeRecargos(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-29", grupoId.toString());
        var salida = firmas.getObject().autorizar(grupoId, sesion.actual());
        // Se lanza aca, ya confirmada la transaccion: la cifra nueva queda anotada para prepararla otra vez.
        if (salida.enEsperaDeFirmas()) {
            throw new ErrorDeNegocio(CodigoError.de(29, 8), "El importe cambio: hay que prepararlo de nuevo.");
        }
        return ResponseEntity.ok(
                new RepartoDeRecargos(grupoId, salida.totalDevuelto().monto().toPlainString()));
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<AprobarReemplazo200Response> aprobarReemplazo(UUID reemplazoId) {
        Traza.marcarCasoDeUso("CU-66", reemplazoId.toString());
        administrador.exigirDelReemplazo(reemplazoId, sesion.actual());

        var respuesta = new AprobarReemplazo200Response();
        respuesta.setAprobado(cu66.aprobar(reemplazoId, sesion.actual()));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaReemplazo> ejecutarReemplazo(UUID reemplazoId) {
        Traza.marcarCasoDeUso("CU-66", reemplazoId.toString());
        administrador.exigirDelReemplazo(reemplazoId, sesion.actual());
        return ResponseEntity.ok(MapeoDeReemplazo.salida(cu66.ejecutar(reemplazoId, sesion.actual())));
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaDisolucion> iniciarDisolucion(UUID grupoId, EntradaDisolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        administrador.exigirDelGrupo(grupoId, 67, sesion.actual());

        // dec9 lote5 (H1.S1.M3, garantia 4.0.0): las cifras (aportado, recibido, masa, posiciones) las leen sus duenos
        // —aportes, entregas y el mayor—, no las manda el cliente. Si alguno no contesta: 503 sin calcular nada.
        var salida = cu67ConCifras.iniciar(grupoId, cuerpo.getCausal().getValue(), cuerpo.getMotivo(), sesion.actual());

        var respuesta = new SalidaDisolucion();
        respuesta.setDisolucionId(salida.disolucionId());
        respuesta.setEstado(salida.estado());
        respuesta.setMasaARepartir(MapeoDeGarantia.dinero(salida.masaARepartir()));
        respuesta.setTotalADevolver(MapeoDeGarantia.dinero(salida.totalADevolver()));
        respuesta.setTotalACobrar(MapeoDeGarantia.dinero(salida.totalACobrar()));
        respuesta.setLiquidaciones(salida.liquidaciones().stream()
                .map(MapeoDeGarantia::liquidacion)
                .toList());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaCierreDisolucion> cerrarDisolucion(UUID disolucionId) {
        Traza.marcarCasoDeUso("CU-67", disolucionId.toString());
        administrador.exigirDeLaDisolucion(disolucionId, sesion.actual());

        var salida = cu67.cerrar(disolucionId, sesion.actual());

        var respuesta = new SalidaCierreDisolucion();
        respuesta.setDisolucionId(salida.disolucionId());
        respuesta.setEstado(SalidaCierreDisolucion.EstadoEnum.fromValue(salida.estado()));
        respuesta.setCerradaEn(salida.cerradaEn());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaCancelacion> cancelarReemplazo(UUID reemplazoId) {
        Traza.marcarCasoDeUso("CU-66", reemplazoId.toString());
        administrador.exigirDelReemplazo(reemplazoId, sesion.actual());
        return ResponseEntity.ok(
                MapeoDeLoIniciado.cancelacion(reemplazoId, cu66.cancelar(reemplazoId, sesion.actual())));
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaCancelacion> cancelarDisolucion(UUID disolucionId) {
        Traza.marcarCasoDeUso("CU-67", disolucionId.toString());
        administrador.exigirDeLaDisolucion(disolucionId, sesion.actual());
        return ResponseEntity.ok(
                MapeoDeLoIniciado.cancelacion(disolucionId, cu67.cancelar(disolucionId, sesion.actual())));
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<ReemplazoYDisolucion> consultarReemplazoYDisolucion(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        administrador.exigirDelGrupo(grupoId, 67, sesion.actual());
        return ResponseEntity.ok(MapeoDeLoIniciado.salida(
                cu67.habilitada(), cu66.delGrupo(grupoId, sesion.actual()), cu67.delGrupo(grupoId, sesion.actual())));
    }

    @Override
    // Quien firma segundo ve el importe antes de firmar: por eso la alternativa. Va arriba, no al final de la linea.
    @Permiso("REPARTO_RECARGOS_PREPARAR")
    @PermisoAlternativo({"REPARTO_RECARGOS_AUTORIZAR"})
    public ResponseEntity<PartidasAAclarar> listarPartidasAAclarar() {
        Traza.marcarCasoDeUso("CU-29", "partidas");
        ResolverPartidasAAclarar caso = resolutor();
        return ResponseEntity.ok(MapeoDeGarantia.partidas(caso.pendientes(sesion.actual())));
    }

    @Override
    @Permiso("REPARTO_RECARGOS_PREPARAR")
    public ResponseEntity<PartidaFirmada> proponerDevolucionDePartida(UUID partidaId, FirmaDePartida cuerpo) {
        Traza.marcarCasoDeUso("CU-29", partidaId.toString());
        ResolverPartidasAAclarar caso = resolutor();
        var hecho = caso.proponer(partidaId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.ok(MapeoDeGarantia.firmada(partidaId, hecho));
    }

    @Override
    @Permiso("REPARTO_RECARGOS_AUTORIZAR")
    public ResponseEntity<PartidaFirmada> autorizarDevolucionDePartida(UUID partidaId, FirmaDePartida cuerpo) {
        Traza.marcarCasoDeUso("CU-29", partidaId.toString());
        ResolverPartidasAAclarar caso = resolutor();
        var hecho = caso.autorizar(partidaId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.ok(MapeoDeGarantia.firmada(partidaId, hecho));
    }

    private ResolverPartidasAAclarar resolutor() {
        var encendido = partidas == null ? null : partidas.getIfAvailable();
        if (encendido == null) {
            throw new ErrorDeNegocio(CodigoError.de(29, 8), "Las partidas a aclarar estan apagadas.");
        }
        return encendido;
    }
}
