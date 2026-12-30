package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudesDeReverso;
import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRechazoDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EstadoDeSolicitudDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeReversosPendientes;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeSolicitudesDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaSolicitudReverso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

/**
 * CU-14 · reverso con cuatro ojos reales (P-13), aparte de {@link BilleteraController} (que ya esta al
 * limite de largo del barrido, 300 lineas).
 *
 * <p>Dos peticiones, dos tokens. La primera guarda a quien pide; la segunda la firma otra persona y
 * {@link CuatroOjos} compara las dos identidades, ambas tomadas de token. El contrato no declara ningun
 * autorizador: un cuerpo que lo traiga se rechaza como campo no declarado.
 */
abstract class RutasDeReversosDeLaBilletera extends RutasDeConsumoDeLimitesDeLaBilletera implements BilleteraApi {

    private SesionDeLaPeticion sesionDelReverso;
    private CuatroOjos cuatroOjos;
    private CU14ReversarTransaccion cu14;
    private InteresEnLaBilletera interes;
    private CU14RechazarReverso rechazo;
    private ObjectProvider<ReversosPendientes> pendientes;
    private ObjectProvider<SolicitudesDeReverso> solicitudes;

    /** Por setter: el constructor de {@link BilleteraController} no cambia y Spring lo inyecta antes de atender. */
    @Autowired
    void conReversos(
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos,
            CU14ReversarTransaccion cu14,
            InteresEnLaBilletera interes,
            CU14RechazarReverso rechazo,
            ObjectProvider<ReversosPendientes> pendientes,
            ObjectProvider<SolicitudesDeReverso> solicitudes) {
        this.sesionDelReverso = sesion;
        this.cuatroOjos = cuatroOjos;
        this.cu14 = cu14;
        this.interes = interes;
        this.rechazo = rechazo;
        this.pendientes = pendientes;
        this.solicitudes = solicitudes;
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<PaginaDeReversosPendientes> listarReversosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-14", "pendientes");
        return ResponseEntity.ok(MapeoDeReversosPendientes.pagina(pendientes
                .getObject()
                .listar(
                        Optional.ofNullable(despuesDe),
                        Optional.ofNullable(despuesDeId),
                        limite,
                        sesionDelReverso.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<PaginaDeSolicitudesDeReverso> listarSolicitudesDeReverso(
            EstadoDeSolicitudDeReverso estado, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-14", "solicitudes");
        return ResponseEntity.ok(MapeoDeSolicitudesDeReverso.pagina(solicitudes
                .getObject()
                .listar(
                        Optional.ofNullable(estado).map(EstadoDeSolicitudDeReverso::getValue),
                        Optional.ofNullable(antesDe),
                        Optional.ofNullable(antesDeId),
                        limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDelReverso.actual())));
    }

    /** Pedir no es autorizar: cada acto tiene su permiso y ningun rol sembrado lleva los dos. */
    @Override
    @Permiso("REVERSO_SOLICITAR")
    public ResponseEntity<SalidaSolicitudReverso> solicitarReverso(UUID idempotencyKey, EntradaReverso cuerpo) {
        Traza.marcarCasoDeUso("CU-14", cuerpo.getTransaccionOriginalId().toString());
        // El solicitante es el actor del token; exige sesion para que la firma sea de una persona.
        cuatroOjos.actor();
        var ctx = sesionDelReverso.actual();
        // R-BIL-46: a publicidad y a grupos se les pregunta antes de abrir la transaccion.
        var ajenos = interes.antesDePedir(cuerpo.getTransaccionOriginalId(), ctx);
        var salida = cu14.solicitar(
                new CU14ReversarTransaccion.EntradaReverso(
                        idempotencyKey.toString(),
                        cuerpo.getTransaccionOriginalId(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getMotivo()),
                ajenos,
                ctx);
        var respuesta = new SalidaSolicitudReverso();
        respuesta.setSolicitudId(salida.solicitudId());
        respuesta.setEstado(SalidaSolicitudReverso.EstadoEnum.fromValue(salida.estado()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<SalidaReverso> autorizarReverso(UUID solicitudId) {
        Traza.marcarCasoDeUso("CU-14", solicitudId.toString());
        var ctx = sesionDelReverso.actual();
        var solicitud = cu14.verSolicitud(solicitudId, ctx);
        UUID solicitante = solicitud.solicitadaPor();
        // AP-CU14-02: otra persona, con su propio token (R-SEG-04, R-BIL-27).
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(solicitante, null), CodigoError.de(14, 2));
        var ajenos = interes.antesDeAutorizar(solicitudId, solicitud.transaccionOriginalId(), solicitante, ctx);
        var salida = cu14.autorizar(solicitudId, ajenos, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeBilletera.reverso(salida));
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    @PermisoAlternativo("REVERSO_SOLICITAR")
    public ResponseEntity<SalidaSolicitudReverso> rechazarReverso(UUID solicitudId, EntradaRechazoDeReverso cuerpo) {
        Traza.marcarCasoDeUso("CU-14", solicitudId.toString());
        cuatroOjos.actor();
        var ctx = sesionDelReverso.actual();
        var solicitud = cu14.verSolicitud(solicitudId, ctx);
        // Quien la pidio puede retirarla siempre; otra persona, solo con REVERSO_AUTORIZAR y sin parte.
        boolean propia = solicitud.solicitadaPor().equals(ctx.usuarioId());
        if (!propia
                && !"REVERSO_AUTORIZAR".equals(ctx.rol())
                && !sesionDelReverso.permisos().contains("REVERSO_AUTORIZAR")) {
            throw new AccessDeniedException("falta REVERSO_AUTORIZAR");
        }
        var ajenos = propia
                ? Ajenos.NINGUNO
                : interes.ajenosAlReverso(solicitud.transaccionOriginalId(), Set.of(ctx.usuarioId()), ctx);
        rechazo.rechazar(solicitudId, cuerpo.getMotivo(), ajenos, ctx);
        var respuesta = new SalidaSolicitudReverso();
        respuesta.setSolicitudId(solicitudId);
        respuesta.setEstado(SalidaSolicitudReverso.EstadoEnum.RECHAZADA);
        return ResponseEntity.ok(respuesta);
    }
}
