package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.AdmisibilidadDePago;
import bo.aportaya.grupos.web.generado.modelo.EntradaGrupo;
import bo.aportaya.grupos.web.generado.modelo.EntradaPostulacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaRetiro;
import bo.aportaya.grupos.web.generado.modelo.EntradaTraspaso;
import bo.aportaya.grupos.web.generado.modelo.SalidaGrupo;
import bo.aportaya.grupos.web.generado.modelo.SalidaPlazoHabil;
import bo.aportaya.grupos.web.generado.modelo.SalidaPostulacion;
import bo.aportaya.grupos.web.generado.modelo.SalidaRetiro;
import bo.aportaya.grupos.web.generado.modelo.SalidaTraspaso;
import bo.aportaya.grupos.web.generado.modelo.SalidaVencimientoLocal;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /grupos}.
 *
 * <p><b>Aca se junta media plataforma.</b> Un pasanaku se decide con hechos de otros
 * seis servicios —si el organizador esta habilitado, si hay tarifario, si la licencia
 * cubre, si quien pide esta al dia, cuanta reputacion tiene, si esta restringido— y
 * ninguno vive en este esquema. Todos se preguntan por contrato (invariante 11) y
 * **antes** de abrir la transaccion (invariante 6).
 *
 * <p>Lo que este servicio le contesta a los demas vive en {@link RutasAOtrosServicios}.
 */
@RestController
public class GruposController extends RutasAOtrosServicios {

    private final CU20CrearGrupo cu20;
    private final CU59CalcularPlazo cu59;
    private final CU64TraspasarCupo cu64;
    private final CU65Retirarse cu65;
    private final CU68Postular cu68;
    private final Consultas consultas;
    private final HechosDeOtrosServicios afuera;
    private final SesionDeLaPeticion sesion;
    private final String codigoTarifario;
    private final String servicioDeLicencia;
    private final java.math.BigDecimal afinidadNeutra;
    private final boolean soloPorInvitacion;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public GruposController(
            CU20CrearGrupo cu20,
            CU59CalcularPlazo cu59,
            CU64TraspasarCupo cu64,
            CU65Retirarse cu65,
            CU68Postular cu68,
            bo.aportaya.grupos.aplicacion.CU68AceptarIngreso cu68Decision,
            CU69Invitar cu69,
            InvitacionesWeb invitaciones,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            SesionDeLaPeticion sesion,
            @Value("${aportaya.tarifas.codigo-tarifario}") String codigoTarifario,
            @Value("${aportaya.grupo.servicio-de-licencia}") String servicioDeLicencia,
            @Value("${aportaya.grupo.afinidad-neutra}") java.math.BigDecimal afinidadNeutra,
            RespuestasAOtrosServicios respuestas,
            AdmisionDelGrupo admision,
            bo.aportaya.grupos.aplicacion.CanjearInvitacion canjes,
            bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo enlace,
            @Value("${aportaya.grupos.ingreso.solo-por-invitacion:true}") boolean soloPorInvitacion) {
        super(
                admision,
                sesion,
                cu68Decision,
                invitaciones,
                cu69,
                canjes,
                consultas,
                afuera,
                afinidadNeutra,
                enlace,
                respuestas);
        this.cu20 = cu20;
        this.cu59 = cu59;
        this.cu64 = cu64;
        this.cu65 = cu65;
        this.cu68 = cu68;
        this.soloPorInvitacion = soloPorInvitacion;
        this.consultas = consultas;
        this.afuera = afuera;
        this.sesion = sesion;
        this.codigoTarifario = codigoTarifario;
        this.servicioDeLicencia = servicioDeLicencia;
        this.afinidadNeutra = afinidadNeutra;
    }

    @Override
    @Permiso("GRUPO_CREAR")
    public ResponseEntity<SalidaGrupo> crearGrupo(UUID idempotencyKey, EntradaGrupo cuerpo) {
        Traza.marcarCasoDeUso("CU-20", cuerpo.getNombre());

        var salida = cu20.ejecutar(
                MapeoDeAltaDeGrupo.entrada(
                        cuerpo,
                        afuera,
                        codigoTarifario,
                        servicioDeLicencia,
                        sesion.actual().usuarioId(),
                        idempotencyKey,
                        () -> cu20.yaCreado(idempotencyKey, sesion.actual())),
                sesion.actual());

        var respuesta = new SalidaGrupo();
        respuesta.setGrupoId(salida.grupoId());
        respuesta.setFondoPorPeriodo(salida.fondoPorPeriodo());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(respuesta);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaPlazoHabil> calcularPlazoHabil(
            LocalDate desde, Integer dias, String alcance, UUID referenciaId) {
        Traza.marcarCasoDeUso("CU-59", alcance);

        var salida = cu59.ejecutar(
                new CU59CalcularPlazo.EntradaPlazo(desde, dias, alcance, Optional.ofNullable(referenciaId)),
                sesion.actual());

        return ResponseEntity.ok(MapeoDeGrupos.plazo(salida));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaVencimientoLocal> calcularVencimientoLocal(
            OffsetDateTime instante, String alcance, UUID referenciaId, String zona) {
        Traza.marcarCasoDeUso("CU-59", alcance);

        var salida = cu59.vencimientoLocal(
                new CU59CalcularPlazo.EntradaVencimiento(
                        instante.toInstant(), alcance, Optional.ofNullable(referenciaId), Optional.ofNullable(zona)),
                sesion.actual());

        return ResponseEntity.ok(MapeoDeGrupos.vencimiento(salida));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaRetiro> solicitarRetiro(UUID grupoId, UUID idempotencyKey, EntradaRetiro cuerpo) {
        var ctx = sesion.actual();
        Traza.marcarCasoDeUso("CU-65", grupoId.toString());

        var previo = cu65.yaPedido(grupoId, idempotencyKey, ctx);
        if (previo.isPresent()) {
            return MapeoDeGrupos.retirado(
                    previo.get().solicitudId(), previo.get().posicion());
        }
        // Se retira quien llama, del grupo de la ruta (F1.L3.M04). El cuerpo no aporta identidad: el
        // `participanteId` deprecado solo se acepta si es el mismo, para no romper a los clientes viejos.
        UUID participanteId = consultas
                .participanteDe(grupoId, ctx.usuarioId(), ctx)
                .orElseThrow(() -> new AccessDeniedException("No participa del grupo"));
        if (MapeoDeGrupos.otroTitularEnElCuerpo(cuerpo, participanteId)) {
            throw new AccessDeniedException("El retiro solo lo pide su titular");
        }

        var aportesLeidosEn = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC);
        var pagos = pagosParaIrse(participanteId);
        var pedido = MapeoDeGrupos.pedidoDeRetiro(participanteId, cuerpo, idempotencyKey, pagos, aportesLeidosEn);
        var salida = cu65.solicitar(pedido, ctx);

        return MapeoDeGrupos.retirado(
                salida.solicitudId(), salida.posicion().tipo().name());
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaTraspaso> traspasarCupo(
            UUID grupoId, UUID cupoId, UUID idempotencyKey, EntradaTraspaso cuerpo) {
        var ctx = sesion.actual();
        Traza.marcarCasoDeUso("CU-64", cupoId.toString());

        var politica = consultas
                .politicaDelGrupo(grupoId, ctx)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(64, 1), "Ese grupo no existe."));
        // Traspasa el titular del cupo (lo comprueba CU-64) y la deuda que se mira es la suya.
        UUID titular =
                consultas.participanteDe(grupoId, ctx.usuarioId(), ctx).orElseThrow(CU64TraspasarCupo::noEsTitular);

        // La clave foranea del traspaso apunta a `participante`, no a `usuario` (B21): el entrante tiene
        // que ser participante del grupo. Si no lo es, se dice, en vez de responder 500.
        UUID entranteParticipante = consultas
                .participanteDeOtro(grupoId, cuerpo.getUsuarioEntranteId(), ctx)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(64, 1), "Quien entra no participa de ese grupo."));
        // La etapa del entrante se mira DESPUES de saber que quien llama integra el grupo y que el entrante tambien:
        // antes, cualquiera la usaba como oraculo de la reputacion de cualquier persona (regla 90.2.8). Y no en el
        // reintento del mismo traspaso, que devuelve el original (regla 96.3.3).
        // La etapa del entrante es de OTRA persona: se lee con la identidad de servicio de grupos, nunca su puntaje
        // exacto (regla 90.2.8). El reintento no pregunta nada: CU-64 devuelve el traspaso original antes de mirarla.
        boolean reintento =
                cu64.yaTraspasado(cupoId, Optional.ofNullable(cuerpo.getAcuerdoId()), entranteParticipante, ctx);
        if (!reintento) cu64.exigirHabilitado();
        var entrante = reintento
                ? EtapaDelIngreso.SIN_CONSULTAR
                : EtapaDelIngreso.alTraspasar(
                        afuera, consultas.condicionesDeIngreso(grupoId, ctx), cuerpo.getUsuarioEntranteId());
        // F1.L3.M05: el KYC del entrante lo dice `identidad`, no el minimo del grupo. D26: si identidad no contesta, el
        // traspaso falla cerrado con 503 reintentable (no se confunde con un KYC no aprobado, que es 422). El reintento
        // devuelve el original antes de mirarlo.
        String kycDelEntrante = reintento
                ? "NINGUNO"
                : afuera.nivelDeKycSiResponde(cuerpo.getUsuarioEntranteId())
                        .orElseThrow(() -> new ServicioNoDisponible(
                                CodigoError.de(64, 7),
                                "No pudimos verificar tu identidad ahora, probá en unos minutos.",
                                60));
        var saliente = afuera.estadoDePagos(titular);

        UUID traspasoId = cu64.ejecutar(
                new CU64TraspasarCupo.EntradaTraspaso(
                        cupoId,
                        entranteParticipante,
                        cuerpo.getMotivo(),
                        saliente.alDia() && saliente.vencido().signum() == 0,
                        kycDelEntrante,
                        politica.kycMinimo(),
                        entrante.puntaje().intValue(),
                        politica.reputacionMinima(),
                        false, // R-GRP-10: el traspaso SIEMPRE se vota (decision 2026-10-30).
                        true,
                        Optional.ofNullable(cuerpo.getAcuerdoId()),
                        Optional.of(grupoId),
                        Optional.of(titular)),
                ctx);

        var respuesta = new SalidaTraspaso();
        respuesta.setTraspasoId(traspasoId);
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    /**
     * CU-134 (D-6, D-10): aportes la pregunta con la sesion de quien paga; sin esta apertura una cuenta suspendida no podia
     * pagar su cuota y caia en mora. Solo dice si el participante es de quien pregunta y si el periodo admite pago.
     */
    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<AdmisibilidadDePago> consultarAdmisibilidadDePago(UUID participanteId, UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        var a = consultas.admisibilidadDePago(participanteId, periodoId, sesion.actual());
        var salida = new AdmisibilidadDePago();
        salida.setEsDelUsuario(a.esDelUsuario());
        salida.setPeriodoAbierto(a.periodoAbierto());
        a.participaDesde().ifPresent(salida::setParticipaDesde);
        a.rotulo().ifPresent(r -> salida.grupoNombre(r.grupoNombre()).periodoNumero(r.periodoNumero()));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaPostulacion> postularAlGrupo(
            UUID grupoId, UUID idempotencyKey, EntradaPostulacion cuerpo) {
        var ctx = sesion.actual();
        Traza.marcarCasoDeUso("CU-68", grupoId.toString());
        if (soloPorInvitacion) {
            // H3.S4.M1: sin invitacion valida no se entra. El motivo dice como entrar, no solo que no se puede.
            throw new ErrorDeNegocio(
                    CodigoError.de(68, 16),
                    "Al grupo se entra con el enlace de invitacion de un miembro. Pedile uno a alguien del grupo.");
        }

        var entrada = MapeoDePostulacion.entrada(grupoId, cuerpo, consultas, afuera, afinidadNeutra, ctx);
        // Postular no tiene reintento que devuelva lo anterior (una segunda postulacion es AP-CU68-06): la etapa se
        // exige siempre.
        MapeoDePostulacion.exigirEtapa(grupoId, consultas, afuera, ctx);
        var salida = cu68.postular(entrada, ctx);

        var respuesta = new SalidaPostulacion();
        respuesta.setSolicitudId(salida.solicitudId());
        respuesta.setPuntaje(salida.puntaje().toPlainString());
        respuesta.setMotivos(salida.motivos());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }
}
