package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaDecisionDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EntradaDescargoDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EntradaLiberacionDeEntrega;
import bo.aportaya.identidad.web.generado.modelo.EntradaMedidaDeCuenta;
import bo.aportaya.identidad.web.generado.modelo.EntradaNotificacionDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EntradaResolucionDeApelacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaRevisionDeHechos;
import bo.aportaya.identidad.web.generado.modelo.ExpedienteDeMedida;
import bo.aportaya.identidad.web.generado.modelo.HechosParaLaPersona;
import bo.aportaya.identidad.web.generado.modelo.MedidaVigente;
import bo.aportaya.identidad.web.generado.modelo.MedidasSinAviso;
import bo.aportaya.identidad.web.generado.modelo.MiMedidaDeCuenta;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-134 · el expediente de una medida: lo del personal, y lo que alcanza la titular con su sesion restringida (D-6). */
abstract class RutasDeLaMedida extends RutasDeParticipantes {

    private final CU134ConsultarParticipante consulta;
    private final CU134GestionarMedida medidas;
    private final CU134LiberarEntrega liberacion;
    private final CU134ExplicarMedida textos;
    private final CU134ResolverApelacion apelaciones;
    private final SesionDeLaPeticion sesion;
    private CU134AvisarMedida avisos;

    protected RutasDeLaMedida(
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion) {
        super(consulta, sesion, peticion);
        this.consulta = consulta;
        this.medidas = medidas;
        this.liberacion = liberacion;
        this.textos = textos;
        this.apelaciones = apelaciones;
        this.sesion = sesion;
    }

    @Autowired
    void conAvisosDeMedida(CU134AvisarMedida avisos) {
        this.avisos = avisos;
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_PROPONER")
    public ResponseEntity<ExpedienteDeMedida> proponerMedidaDeCuenta(
            UUID idempotencyKey, UUID usuarioId, EntradaMedidaDeCuenta e) {
        ContextoSesion ctx = sesion.actual();
        var vista = medidas.proponer(
                usuarioId,
                new CU134GestionarMedida.Propuesta(
                        e.getCausal().getValue(),
                        e.getMedida().getValue(),
                        Boolean.TRUE.equals(e.getCautelar()),
                        e.getMotivo(),
                        TraductorDeMedida.evidencias(e.getEvidencias()),
                        Optional.ofNullable(e.getVigenteHasta()),
                        TraductorDeMedida.hechos(e.getHechosParaLaPersona())),
                idempotencyKey.toString(),
                ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(TraductorDeMedida.expediente(vista));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"PARTICIPANTES_LEER"})
    @PermitidoEnRestriccion
    public ResponseEntity<ExpedienteDeMedida> consultarExpedienteDeMedida(UUID expedienteId) {
        ContextoSesion ctx = sesion.actual();
        return medidas.consultar(expedienteId, ctx, OrigenDeLaPeticion.ip())
                .map(v -> ResponseEntity.ok(TraductorDeMedida.expediente(v)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<MiMedidaDeCuenta> consultarMiMedidaDeCuenta() {
        var salida = consulta.laMia(sesion.actual())
                .map(m -> new MiMedidaDeCuenta()
                        .hayMedida(true)
                        .expedienteId(m.expediente().id())
                        .causal(m.expediente().causal())
                        .motivo(m.expediente().motivo())
                        .textos(TraductorDeMedida.textos(m.textos()))
                        .estado(m.expediente().estado())
                        .descargoHasta(m.expediente().fechaLimiteDescargo())
                        .apelarHasta(m.expediente().fechaLimiteApelacion())
                        .vigenteHasta(m.expediente().vigenteHasta())
                        .descargoPresentado(m.descargoPresentado()))
                .orElseGet(() -> new MiMedidaDeCuenta().hayMedida(false));
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "no-store")
                .body(salida);
    }

    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<ExpedienteDeMedida> registrarNotificacionDeMedida(
            UUID idempotencyKey, UUID expedienteId, EntradaNotificacionDeMedida e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(
                avisos.registrar(expedienteId, TraductorDeMedida.aviso(e), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_LEER")
    public ResponseEntity<MedidasSinAviso> listarMedidasSinAviso(UUID despuesDe, Integer limite) {
        var fila = avisos.sinAviso(despuesDe, limite, sesion.actual());
        return ResponseEntity.ok(TraductorDeMedida.sinAviso(fila, limite));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<ExpedienteDeMedida> presentarDescargoDeMedida(
            UUID idempotencyKey, UUID expedienteId, EntradaDescargoDeMedida e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(medidas.descargo(
                expedienteId, e.getArgumento(), TraductorDeMedida.evidencias(e.getEvidencias()), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_DECIDIR")
    public ResponseEntity<ExpedienteDeMedida> decidirMedidaDeCuenta(
            UUID idempotencyKey, UUID expedienteId, EntradaDecisionDeMedida e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(medidas.decidir(
                expedienteId,
                e.getResultado().getValue(),
                e.getFundamento(),
                Optional.ofNullable(e.getRazonesParaLaPersona()),
                e.getEvidenciaMfa(),
                sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_DECIDIR")
    public ResponseEntity<ExpedienteDeMedida> liberarEntregaRetenidaPorMedida(
            UUID idempotencyKey, UUID expedienteId, EntradaLiberacionDeEntrega e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(
                liberacion.ejecutar(expedienteId, e.getFundamento(), e.getEvidenciaMfa(), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<ExpedienteDeMedida> apelarMedidaDeCuenta(
            UUID idempotencyKey, UUID expedienteId, EntradaDescargoDeMedida e) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(TraductorDeMedida.expediente(medidas.apelar(expedienteId, e.getArgumento(), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_APELACION_RESOLVER")
    public ResponseEntity<ExpedienteDeMedida> resolverApelacionDeMedida(
            UUID idempotencyKey, UUID expedienteId, EntradaResolucionDeApelacion e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(apelaciones.resolver(
                expedienteId, e.getResultado().getValue(), e.getResolucion(), e.getEvidenciaMfa(), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_VIGENTE_LEER")
    public ResponseEntity<MedidaVigente> consultarMedidaVigente(UUID usuarioId) {
        Optional<UUID> expediente = consulta.medidaQueRetiene(usuarioId, sesion.actual());
        return ResponseEntity.ok(new MedidaVigente()
                .usuarioId(usuarioId)
                .retenerEntrega(expediente.isPresent())
                .expedienteId(expediente.orElse(null)));
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_PROPONER")
    public ResponseEntity<ExpedienteDeMedida> escribirHechosDeMedida(
            UUID idempotencyKey, UUID expedienteId, HechosParaLaPersona e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(
                textos.escribir(expedienteId, TraductorDeMedida.hechos(e).orElseThrow(), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTES_MEDIDA_DECIDIR")
    public ResponseEntity<ExpedienteDeMedida> revisarHechosDeMedida(
            UUID idempotencyKey, UUID expedienteId, EntradaRevisionDeHechos e) {
        return ResponseEntity.ok(TraductorDeMedida.expediente(
                textos.revisar(expedienteId, e.getAprobado(), e.getObservacion(), sesion.actual())));
    }
}
