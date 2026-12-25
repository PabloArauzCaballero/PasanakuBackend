package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.ConsultarMisRetirosDeGrupos;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.VerAntesDeRetirarse;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.DetalleDelGrupo;
import bo.aportaya.grupos.web.generado.modelo.EntradaFirmaDeReglamento;
import bo.aportaya.grupos.web.generado.modelo.SalidaFirmaDeReglamento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/** CU-69 · El grupo por dentro (2026-10-20): su detalle para los integrantes y la firma del reglamento. */
abstract class RutasDelGrupo extends RutasDeEnlaceDeGrupo {
    private final SesionDeLaPeticion sesion;
    private IntegrantesDelGrupo integrantes;
    private GruposDeBackoffice deBackoffice;
    private org.springframework.beans.factory.ObjectProvider<ConsultarMisRetirosDeGrupos> misRetiros;
    private org.springframework.beans.factory.ObjectProvider<VerAntesDeRetirarse> previas;
    private final Consultas consultas;
    private final HechosDeOtrosServicios afuera;

    @SuppressWarnings("checkstyle:ParameterNumber")
    protected RutasDelGrupo(
            AdmisionDelGrupo admision,
            SesionDeLaPeticion sesion,
            CU68AceptarIngreso cu68Decision,
            InvitacionesWeb enlaces,
            CU69Invitar invitaciones,
            CanjearInvitacion canjes,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            BigDecimal afinidad,
            CU69EnlaceDeGrupo enlacesDeGrupo) {
        super(
                admision,
                sesion,
                cu68Decision,
                enlaces,
                invitaciones,
                canjes,
                consultas,
                afuera,
                afinidad,
                enlacesDeGrupo);
        this.sesion = sesion;
        this.consultas = consultas;
        this.afuera = afuera;
    }

    /**
     * Por setter y no por constructor: GruposController ya esta al limite de largo del archivo (testBarrido, 300
     * lineas) y sumarle un parametro lo pasaba. Spring lo inyecta antes de atender cualquier peticion.
     */
    @org.springframework.beans.factory.annotation.Autowired
    void conIntegrantes(IntegrantesDelGrupo integrantes) {
        this.integrantes = integrantes;
    }

    /** Por setter, por la misma razon que {@link #conIntegrantes}. */
    @org.springframework.beans.factory.annotation.Autowired
    void conGruposDeBackoffice(GruposDeBackoffice deBackoffice) {
        this.deBackoffice = deBackoffice;
    }

    /** Por setter, por la misma razon que {@link #conIntegrantes}. */
    @org.springframework.beans.factory.annotation.Autowired
    void conMisRetiros(
            org.springframework.beans.factory.ObjectProvider<ConsultarMisRetirosDeGrupos> misRetiros,
            org.springframework.beans.factory.ObjectProvider<VerAntesDeRetirarse> previas) {
        this.misRetiros = misRetiros;
        this.previas = previas;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.PaginaDeMisRetirosDeGrupos> listarMisRetirosDeGrupos(
            Integer limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-65", "propios");
        var pagina = misRetiros
                .getObject()
                .listar(java.util.Optional.ofNullable(despuesDe), limite == null ? 20 : limite, sesion.actual());
        return ResponseEntity.ok(MapeoDeMisRetiros.pagina(pagina));
    }

    /** Lo que pasaria si se retira ahora. El participante sale del token y el grupo de la ruta, como al pedirlo. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.PreviaDeRetiro> consultarPreviaDeRetiro(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-65", grupoId.toString());
        var ctx = sesion.actual();
        UUID participanteId = consultas
                .participanteDe(grupoId, ctx.usuarioId(), ctx)
                .orElseThrow(
                        () -> new org.springframework.security.access.AccessDeniedException("No participa del grupo"));
        var aportesLeidosEn = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC);
        var entrada = MapeoDeGrupos.entradaDeRetiro(
                participanteId, "", java.util.Optional.empty(), pagosParaIrse(participanteId), aportesLeidosEn);
        return ResponseEntity.ok(MapeoDeMisRetiros.previa(previas.getObject().calcular(entrada, ctx)));
    }

    /** Si aportes no contesta no se sabe que debe: dejarlo salir como si no debiera nada perderia su cuota y su plata. */
    protected HechosDeOtrosServicios.EstadoDePagos pagosParaIrse(UUID participanteId) {
        return afuera.estadoDePagosSiResponde(participanteId)
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(65, 7), "No pudimos revisar tus cuotas ahora, probá en unos minutos.", 60));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.MisLimites> consultarMisLimites() {
        Traza.marcarCasoDeUso("CU-69", sesion.actual().usuarioId().toString());
        return ResponseEntity.ok(integrantes.misLimites(sesion.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<DetalleDelGrupo> consultarDetalleDelGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-69", grupoId.toString());
        return ResponseEntity.ok(integrantes.detalle(grupoId, sesion.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.PertenenciaCompartida> consultarSiCompartenGrupo(
            UUID grupoId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-69", grupoId.toString());
        return ResponseEntity.ok(integrantes.comparten(grupoId, usuarioId, sesion.actual()));
    }

    /**
     * CU-69 · iniciar al 75 % (2026-10-30). {@code GRUPO_ADMINISTRAR} es la guardia por funcion (403 sin ese
     * permiso); que quien llama organice ESTE grupo lo decide el caso de uso sobre el recurso (AP-CU69-07).
     */
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    @PermisoAlternativo({"PARTICIPANTE"})
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.GrupoIniciado> iniciarGrupo(
            UUID grupoId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-69", grupoId.toString());
        return ResponseEntity.ok(integrantes.iniciar(grupoId, idempotencyKey, sesion.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaFirmaDeReglamento> firmarReglamentoDelGrupo(
            UUID grupoId, EntradaFirmaDeReglamento cuerpo) {
        Traza.marcarCasoDeUso("CU-69", grupoId.toString());
        return ResponseEntity.ok(integrantes.firmar(grupoId, cuerpo, sesion.actual()));
    }

    /**
     * El backoffice consulta los grupos: quien opera la plataforma o quien la audita. Solo lectura; un participante,
     * un organizador o quien no tiene ninguno de los dos codigos recibe la negativa de la guardia.
     */
    @Override
    @Permiso("ADMIN_PLATAFORMA")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<java.util.List<bo.aportaya.grupos.web.generado.modelo.GrupoDeBackoffice>>
            listarGruposDeBackoffice(String estado, Integer limite) {
        Traza.marcarCasoDeUso("BACKOFFICE-GRUPOS", "listado");
        return ResponseEntity.ok(deBackoffice.listar(estado, limite, sesion.actual()));
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.DetalleDeGrupoDeBackoffice> consultarGrupoDeBackoffice(
            UUID grupoId) {
        Traza.marcarCasoDeUso("BACKOFFICE-GRUPOS", grupoId.toString());
        return ResponseEntity.ok(deBackoffice.detalle(grupoId, sesion.actual()));
    }
}
