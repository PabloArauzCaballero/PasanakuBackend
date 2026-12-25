package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU100EmitirAvisoDePagoSimulado;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela;
import bo.aportaya.aportes.web.generado.QrApi;
import bo.aportaya.aportes.web.generado.modelo.EntradaAvisoSimulado;
import bo.aportaya.aportes.web.generado.modelo.EntradaAvisosSimuladosDelGrupo;
import bo.aportaya.aportes.web.generado.modelo.PagoSimulado;
import bo.aportaya.aportes.web.generado.modelo.PagosSimuladosDelGrupo;
import bo.aportaya.aportes.web.generado.modelo.ResultadoDeAvisoSimulado;
import bo.aportaya.aportes.web.generado.modelo.SalidaAvisoSimulado;
import bo.aportaya.aportes.web.generado.modelo.SalidaAvisosSimuladosDelGrupo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Los botones de la pasarela SIMULADA (CU-100). Solo existe en {@code local}/{@code test} con la pasarela simulada: en
 * cualquier otro entorno el bean no se crea y TODAS sus rutas responden 404 (fail-closed). Implementa la interfaz
 * generada {@link QrApi} entera: una segunda clase que la implementara duplicaria los mapeos.
 *
 * <ul>
 *   <li>{@code emitirAvisoDePagoSimulado}: por referencia, {@code ADMIN_PLATAFORMA}.
 *   <li>{@code consultarMiPagoSimulado} / {@code simularAvisoDeMiPago} (EJEC-18, app): el pago propio; lo ajeno, 404.
 *   <li>{@code listarPagosSimuladosDelGrupo} / {@code emitirAvisosSimuladosDelGrupo} (EJEC-18, backoffice):
 *       {@code ADMIN_PLATAFORMA}.
 * </ul>
 *
 * La logica, la pertenencia y la bitacora viven en {@link CU100EmitirAvisoDePagoSimulado} y
 * {@link CU100SimularPagosDePasarela}.
 */
@RestController
@Profile({"local", "test"})
@ConditionalOnProperty(name = "aportaya.aportes.pasarela.modo", havingValue = "simulada", matchIfMissing = true)
public class PasarelaSimuladaController implements QrApi {

    private final CU100EmitirAvisoDePagoSimulado avisos;
    private final CU100SimularPagosDePasarela simulacion;
    private final SesionDeLaPeticion sesion;

    public PasarelaSimuladaController(
            CU100EmitirAvisoDePagoSimulado avisos, CU100SimularPagosDePasarela simulacion, SesionDeLaPeticion sesion) {
        this.avisos = avisos;
        this.simulacion = simulacion;
        this.sesion = sesion;
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<SalidaAvisoSimulado> emitirAvisoDePagoSimulado(EntradaAvisoSimulado cuerpo) {
        Traza.marcarCasoDeUso("CU-100", cuerpo.getReferenciaProveedor());
        return ResponseEntity.ok(salida(avisos.emitir(cuerpo.getReferenciaProveedor(), sesion.actual())));
    }

    @Override
    @Permiso("BILLETERA_VER")
    @PermitidoEnRestriccion(interruptor = "aportaya.cuenta-suspendida.pagar-por-qr")
    public ResponseEntity<PagoSimulado> consultarMiPagoSimulado(UUID pagoId) {
        Traza.marcarCasoDeUso("CU-100", pagoId.toString());
        return simulacion
                .consultarMio(pagoId, sesion.actual())
                .map(p -> ResponseEntity.ok(pago(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermitidoEnRestriccion(interruptor = "aportaya.cuenta-suspendida.pagar-por-qr")
    public ResponseEntity<SalidaAvisoSimulado> simularAvisoDeMiPago(UUID pagoId) {
        Traza.marcarCasoDeUso("CU-100", pagoId.toString());
        return simulacion
                .avisarMio(pagoId, sesion.actual())
                .map(r -> ResponseEntity.ok(salida(r)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<PagosSimuladosDelGrupo> listarPagosSimuladosDelGrupo(UUID grupoId, UUID periodoId) {
        Traza.marcarCasoDeUso("CU-100", grupoId.toString());
        var items = simulacion.delGrupo(grupoId, Optional.ofNullable(periodoId), sesion.actual()).stream()
                .map(PasarelaSimuladaController::pago)
                .toList();
        return ResponseEntity.ok(new PagosSimuladosDelGrupo(items));
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<SalidaAvisosSimuladosDelGrupo> emitirAvisosSimuladosDelGrupo(
            UUID grupoId, EntradaAvisosSimuladosDelGrupo cuerpo) {
        Traza.marcarCasoDeUso("CU-100", grupoId.toString());
        var resultados =
                simulacion.avisarLote(grupoId, cuerpo.getPeriodoId(), alcance(cuerpo), sesion.actual()).stream()
                        .map(r -> {
                            var fila = new ResultadoDeAvisoSimulado(
                                    r.pagoId(),
                                    ResultadoDeAvisoSimulado.EstadoEnum.fromValue(
                                            r.estado().name()));
                            fila.setMotivo(r.motivo());
                            return fila;
                        })
                        .toList();
        return ResponseEntity.ok(new SalidaAvisosSimuladosDelGrupo(resultados));
    }

    /**
     * AP-CU100-13: el alcance se dice, no se deduce. TODOS sin ids; SELECCION con al menos uno. Una lista vacia nunca
     * significa «todos» (el generador la inicializa vacia aunque no venga).
     */
    private static Optional<Set<UUID>> alcance(EntradaAvisosSimuladosDelGrupo cuerpo) {
        Set<UUID> ids = cuerpo.getPagoIds() == null ? Set.of() : cuerpo.getPagoIds();
        boolean todos = cuerpo.getAlcance() == EntradaAvisosSimuladosDelGrupo.AlcanceEnum.TODOS;
        if (todos == !ids.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 13),
                    todos
                            ? "Con alcance TODOS no se mandan pagoIds."
                            : "Con alcance SELECCION elija al menos un pago.");
        }
        return todos ? Optional.empty() : Optional.of(ids);
    }

    private static SalidaAvisoSimulado salida(Resultado resultado) {
        var respuesta = new SalidaAvisoSimulado(
                SalidaAvisoSimulado.EstadoEnum.fromValue(resultado.estado().name()), resultado.webhookId());
        respuesta.setPagoId(resultado.pagoId());
        respuesta.setMotivo(resultado.motivo());
        return respuesta;
    }

    private static PagoSimulado pago(CU100SimularPagosDePasarela.PagoSimulado p) {
        return new PagoSimulado(
                p.pagoId(),
                p.obligacionId(),
                p.periodoId(),
                MapeoDeAportes.dinero(p.monto()),
                PagoSimulado.EstadoAvisoEnum.fromValue(p.estadoAviso().name()));
    }
}
