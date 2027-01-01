package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.aplicacion.ListarRestriccionesDeCobranza;
import bo.aportaya.garantia.web.generado.CobranzaApi;
import bo.aportaya.garantia.web.generado.modelo.LevantarRestriccion200Response;
import bo.aportaya.garantia.web.generado.modelo.LevantarRestriccionRequest;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeRestriccionesDeCobranza;
import bo.aportaya.garantia.web.generado.modelo.RestriccionDeCobranza;
import bo.aportaya.garantia.web.generado.modelo.RestriccionVigente;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de {@code /cobranza}: ver las restricciones vigentes y levantar una.
 *
 * <p>Levantar es un acto con motivo escrito y no un borrado: la restriccion que hubo
 * sigue estando, y por eso se puede explicar por que se levanto.
 */
@RestController
public class CobranzaController implements CobranzaApi {

    private final CU27RestringirDeudor cu27;
    private final ConsultarRestriccion restricciones;
    private final SesionDeLaPeticion sesion;

    private final ListarRestriccionesDeCobranza listado;

    public CobranzaController(
            CU27RestringirDeudor cu27,
            ConsultarRestriccion restricciones,
            ListarRestriccionesDeCobranza listado,
            SesionDeLaPeticion sesion) {
        this.listado = listado;
        this.cu27 = cu27;
        this.restricciones = restricciones;
        this.sesion = sesion;
    }

    /**
     * Si alguien esta restringido, y cuanto le costaria salir.
     *
     * <p>Lo segundo importa tanto como lo primero: una restriccion sin salida es una
     * condena, y quien consulta necesita poder decirle a la persona que hacer.
     */
    // `montoQueLaLevanta` esta deprecado (1.5.0, R7-20) pero sigue en el contrato: se llena hasta su retiro.
    @Override
    @Permiso("PARTICIPANTE")
    @SuppressWarnings("deprecation")
    public ResponseEntity<RestriccionVigente> consultarRestriccion(UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-27", usuarioId.toString());

        // Cada persona consulta SOLO lo suyo: la app en «Mi estado» y `grupos` al postular o aceptar una invitacion,
        // con
        // el token de esa persona. Nadie pregunta por otro, con ningun permiso; exista o no, la negativa es la misma.
        if (!usuarioId.equals(sesion.actual().usuarioId())) {
            throw new org.springframework.security.access.AccessDeniedException("solo la restriccion propia");
        }

        var restriccion = restricciones.ejecutar(usuarioId, sesion.actual(), OrigenDeLaPeticion.ip());

        var respuesta = new RestriccionVigente();
        respuesta.setVigente(restriccion.vigente());
        respuesta.setNivel(restriccion.nivel());
        // R7-20: con mas de una moneda no hay monto unico; viaja null y se lee `porMoneda`.
        var monto = restriccion.montoQueLaLevanta();
        respuesta.setMontoQueLaLevanta(
                monto == null
                        ? null
                        : monto.setScale(2, java.math.RoundingMode.HALF_EVEN).toPlainString());
        respuesta.setMoneda(restriccion
                .moneda()
                .map(m -> RestriccionVigente.MonedaEnum.fromValue(m.name()))
                .orElse(null));
        respuesta.setPorMoneda(
                restriccion.porMoneda().stream().map(MapeoDeGarantia::dinero).toList());
        respuesta.setDeudaCastigada(restriccion.deudaCastigada().stream()
                .map(MapeoDeGarantia::dinero)
                .toList());
        respuesta.setDeudaSinConfirmar(restriccion.deudaSinConfirmar());
        respuesta.setPagarLaLevanta(restriccion.pagarLaLevanta());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("COBRANZA_GESTIONAR")
    public ResponseEntity<PaginaDeRestriccionesDeCobranza> listarRestriccionesDeCobranza(
            Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-27", "restricciones-de-cobranza");
        var resultado = listado.ejecutar(pagina, limite, sesion.actual(), OrigenDeLaPeticion.ip());
        var items = resultado.items().stream()
                .map(r -> new RestriccionDeCobranza(
                        r.restriccionId(),
                        r.usuarioId(),
                        r.codigoExpediente(),
                        RestriccionDeCobranza.NivelEnum.fromValue(r.nivel()),
                        r.motivo(),
                        r.incluidoEn(),
                        r.vigenteHasta(),
                        r.deudaViva().stream().map(MapeoDeGarantia::dinero).toList(),
                        r.deudaCastigada().stream().map(MapeoDeGarantia::dinero).toList(),
                        r.deudaSinConfirmar()))
                .toList();
        return ResponseEntity.ok(new PaginaDeRestriccionesDeCobranza(items, pagina, limite, resultado.total()));
    }

    /**
     * CU-27: la restriccion es de una persona, no de un grupo, y no la levanta un organizador. Pide
     * {@code COBRANZA_GESTIONAR}, el permiso que el catalogo declara para CU-26 y CU-27, y solo alcanza a las
     * restricciones de cobranza vigentes de otra persona; cualquier otro pedido responde {@code levantada: false}.
     */
    @Override
    @Permiso("COBRANZA_GESTIONAR")
    public ResponseEntity<LevantarRestriccion200Response> levantarRestriccion(
            UUID restriccionId, LevantarRestriccionRequest cuerpo) {
        Traza.marcarCasoDeUso("CU-27", restriccionId.toString());

        var respuesta = new LevantarRestriccion200Response();
        respuesta.setLevantada(cu27.levantar(restriccionId, cuerpo.getMotivo(), sesion.actual()));
        return ResponseEntity.ok(respuesta);
    }
}
