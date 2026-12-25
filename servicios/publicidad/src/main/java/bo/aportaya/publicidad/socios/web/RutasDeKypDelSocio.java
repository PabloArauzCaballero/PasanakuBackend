package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.aplicacion.CU175PaquetesDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.CargarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.CribarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.PosiblesVinculos;
import bo.aportaya.publicidad.web.generado.modelo.CoincidenciaDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaBeneficiariosFinales;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDeVersion;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeExpediente;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDePaquete;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPaquete;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPaqueteDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRepresentanteLegal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaResolucionDeVinculo;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.FrenoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePaquetes;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCoincidencias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDePosiblesVinculos;
import bo.aportaya.publicidad.web.generado.modelo.Paquete;
import bo.aportaya.publicidad.web.generado.modelo.PaqueteDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ParticipacionEnExpediente;
import bo.aportaya.publicidad.web.generado.modelo.PosibleVinculo;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * E7 (CU-143, CU-175): lo que se carga en el expediente, el cribado y los paquetes. Delgada: traduce y delega. Base
 * abstracta para que ningun controlador pase el tope de 300 lineas del barrido (mismo patron que sus vecinas).
 */
public abstract class RutasDeKypDelSocio extends RutasDelPortalDelSocio {

    private ObjectProvider<CargarExpediente> cargar;
    private ObjectProvider<CribarExpediente> cribar;
    private ObjectProvider<CU175PaquetesDeSocio> paquetes;
    private ObjectProvider<CoincidenciasDeSocio> coincidencias;
    private ObjectProvider<PosiblesVinculos> vinculos;

    @Autowired
    public void conKyp(
            ObjectProvider<CargarExpediente> cargar,
            ObjectProvider<CribarExpediente> cribar,
            ObjectProvider<CU175PaquetesDeSocio> paquetes,
            ObjectProvider<CoincidenciasDeSocio> coincidencias,
            ObjectProvider<PosiblesVinculos> vinculos) {
        this.cargar = cargar;
        this.cribar = cribar;
        this.paquetes = paquetes;
        this.coincidencias = coincidencias;
        this.vinculos = vinculos;
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<PaginaDeCoincidencias> listarCoincidenciasDeSocios(
            Boolean frenan, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-143", "coincidencias");
        return ResponseEntity.ok(MapeoDeCoincidencias.pagina(
                coincidencias.getObject().listar(Boolean.TRUE.equals(frenan), limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<CoincidenciaDeSocio> verCoincidenciaDeSocio(UUID cribadoId) {
        Traza.marcarCasoDeUso("CU-143", "coincidencia");
        return ResponseEntity.ok(
                MapeoDeCoincidencias.coincidencia(coincidencias.getObject().ver(cribadoId, sesion.actual())));
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    @PermisoAlternativo("SUPERVISOR_CUMPLIMIENTO")
    public ResponseEntity<PaginaDePosiblesVinculos> listarPosiblesVinculos(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-143", "posibles-vinculos");
        return ResponseEntity.ok(
                MapeoDeCoincidencias.vinculos(vinculos.getObject().listar(limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    @PermisoAlternativo("SUPERVISOR_CUMPLIMIENTO")
    public ResponseEntity<PosibleVinculo> resolverPosibleVinculo(
            UUID vinculoId, UUID idempotencyKey, EntradaResolucionDeVinculo e) {
        Traza.marcarCasoDeUso("CU-143", "resolver-vinculo");
        return ResponseEntity.ok(MapeoDeCoincidencias.vinculo(vinculos.getObject()
                .resolver(
                        vinculoId,
                        bo.aportaya.publicidad.socios.dominio.PosibleVinculo.Estado.valueOf(
                                e.getDecision().getValue()),
                        e.getMotivo(),
                        sesion.actual())));
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<ParticipacionEnExpediente> consultarParticipacionEnExpediente(UUID socioId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-143", "participacion");
        return ResponseEntity.ok(new ParticipacionEnExpediente(
                socioId, usuarioId, coincidencias.getObject().intervino(socioId, usuarioId, sesion.actual())));
    }

    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<FrenoDelSocio> consultarFrenoDelSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-143", "freno");
        var f = coincidencias.getObject().freno(socioId, sesion.actual());
        return ResponseEntity.ok(new FrenoDelSocio(socioId, f.frenado(), f.version()));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> editarExpedienteDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaEdicionDeExpediente e) {
        Traza.marcarCasoDeUso("CU-143", "editar");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(
                cargar.getObject().editar(socioId, MapeoDeExpedientes.datos(e), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> declararBeneficiariosFinales(
            UUID socioId, UUID idempotencyKey, EntradaBeneficiariosFinales e) {
        Traza.marcarCasoDeUso("CU-143", "beneficiarios");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(cargar.getObject()
                .declararBeneficiarios(socioId, MapeoDeExpedientes.declarados(e), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> enviarExpedienteARevision(
            UUID socioId, UUID idempotencyKey, EntradaDeVersion e) {
        Traza.marcarCasoDeUso("CU-143", "revision");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(
                cargar.getObject().enviarARevision(socioId, e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> designarRepresentanteLegal(
            UUID socioId, UUID idempotencyKey, EntradaRepresentanteLegal e) {
        Traza.marcarCasoDeUso("CU-143", "representante");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(cargar.getObject()
                .designarRepresentante(socioId, e.getUsuarioId(), e.getCorreo(), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> solicitarCribadoDeSocio(UUID socioId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-143", "cribado");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(
                cribar.getObject().solicitar(socioId, idempotencyKey.toString(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDePaquetes> listarPaquetesDeSocio() {
        Traza.marcarCasoDeUso("CU-175", "listar");
        return ResponseEntity.ok(MapeoDePaquetes.lista(
                paquetes.getObject().listar(sesion.actual()),
                paquetes.getObject().categorias(sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<Paquete> crearPaqueteDeSocio(UUID idempotencyKey, EntradaPaquete e) {
        Traza.marcarCasoDeUso("CU-175", "crear");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MapeoDePaquetes.paquete(paquetes.getObject()
                        .crear(MapeoDePaquetes.nuevo(e), idempotencyKey.toString(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<Paquete> editarPaqueteDeSocio(
            UUID paqueteId, UUID idempotencyKey, EntradaEdicionDePaquete e) {
        Traza.marcarCasoDeUso("CU-175", "editar");
        return ResponseEntity.ok(MapeoDePaquetes.paquete(
                paquetes.getObject().editar(MapeoDePaquetes.editado(paqueteId, e), sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaqueteDelSocio> verPaqueteDelSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-175", "ver");
        return ResponseEntity.ok(
                MapeoDePaquetes.delSocio(paquetes.getObject().ver(socioId, sesion.actual(), operador())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaqueteDelSocio> habilitarPaqueteAlSocio(
            UUID socioId, UUID idempotencyKey, EntradaPaqueteDelSocio e) {
        Traza.marcarCasoDeUso("CU-175", "habilitar");
        return ResponseEntity.ok(MapeoDePaquetes.delSocio(paquetes.getObject()
                .habilitar(socioId, e.getPaqueteId(), e.getMotivo(), idempotencyKey.toString(), sesion.actual())));
    }
}
