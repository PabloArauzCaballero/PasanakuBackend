package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.aplicacion.AsignarRolAVinculo;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU146PerfilDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CambiarAccesoDelUsuario;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.web.MapeoDePerfil;
import bo.aportaya.publicidad.socios.web.MapeoDeUsuarios;
import bo.aportaya.publicidad.web.generado.modelo.EntradaInvitacionAlPortal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPerfilDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRolDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeMisSocios;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeUsuariosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PerfilDelPortal;
import bo.aportaya.publicidad.web.generado.modelo.PermisosDeDinero;
import bo.aportaya.publicidad.web.generado.modelo.Representacion;
import bo.aportaya.publicidad.web.generado.modelo.UsuarioDelSocio;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 (CU-145 a CU-148 y CU-150): el portal del socio (perfil, usuarios, productos, ventas, analitica, resenas y
 * sugerencias) y la consulta interna de representacion, con su permiso ya declarado y 501 hasta que el lote L1 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente. Prefijo propio {@code /socios}
 * en {@code modelo.PREFIJOS}: la Ola 2 no comparte archivos con la Ola 1 (regla 70.4.9).
 */
@RestController
public class SociosController extends RutasDelExpedienteDeSocio {

    private ObjectProvider<CU145UsuariosDelSocio> cu145;
    private ObjectProvider<CU146PerfilDelSocio> cu146;
    private ObjectProvider<CambiarAccesoDelUsuario> accesos;
    private ObjectProvider<AsignarRolAVinculo> asignarRol;

    /** Por setter y {@link ObjectProvider}: los cortes web que no ejercitan estas rutas no declaran sus dobles. */
    @Autowired
    void conUsuarios(
            ObjectProvider<CU145UsuariosDelSocio> cu145,
            ObjectProvider<CU146PerfilDelSocio> cu146,
            ObjectProvider<CambiarAccesoDelUsuario> accesos,
            ObjectProvider<AsignarRolAVinculo> asignarRol) {
        this.asignarRol = asignarRol;
        this.accesos = accesos;
        this.cu145 = cu145;
        this.cu146 = cu146;
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> cambiarRolDeUsuarioDelSocio(
            UUID socioId, UUID representanteId, UUID idempotencyKey, EntradaRolDelSocio entradaRolDelSocio) {
        Traza.marcarCasoDeUso("CU-145", "rol");
        return ResponseEntity.ok(MapeoDeUsuarios.usuario(accesos.getObject()
                .editar(
                        socioId,
                        representanteId,
                        MapeoDeUsuarios.asignacion(
                                entradaRolDelSocio.getRol(),
                                entradaRolDelSocio.getPermisos(),
                                entradaRolDelSocio.getTodasLasSucursales(),
                                entradaRolDelSocio.getSucursales()),
                        entradaRolDelSocio.getVersion(),
                        sesion.actual(),
                        operador())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> reenviarInvitacionDelSocio(
            UUID socioId, UUID representanteId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-145", "reenviar");
        return ResponseEntity.ok(MapeoDeUsuarios.usuario(cu145.getObject()
                .reenviar(socioId, representanteId, idempotencyKey.toString(), sesion.actual(), operador())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> asignarRolAPersonaVinculada(
            UUID socioId, UUID representanteId, UUID idempotencyKey, EntradaRolDelSocio entradaRolDelSocio) {
        Traza.marcarCasoDeUso("CU-145", "asignar-rol");
        return ResponseEntity.ok(MapeoDeUsuarios.usuario(asignarRol
                .getObject()
                .asignar(
                        socioId,
                        representanteId,
                        MapeoDeUsuarios.asignacion(
                                entradaRolDelSocio.getRol(),
                                entradaRolDelSocio.getPermisos(),
                                entradaRolDelSocio.getTodasLasSucursales(),
                                entradaRolDelSocio.getSucursales()),
                        entradaRolDelSocio.getVersion(),
                        idempotencyKey.toString(),
                        sesion.actual(),
                        operador())));
    }

    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<PermisosDeDinero> consultarPermisosDeDinero(UUID socioId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-145", "permisos-de-dinero");
        return ResponseEntity.ok(MapeoDeUsuarios.permisosDeDinero(
                cu145.getObject().representacion(socioId, usuarioId, sesion.actual())));
    }

    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<Representacion> consultarRepresentacion(UUID socioId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-145", "representacion");
        return ResponseEntity.ok(
                MapeoDeUsuarios.representacion(cu145.getObject().representacion(socioId, usuarioId, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PerfilDelPortal> editarPerfilDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaPerfilDelSocio entradaPerfilDelSocio) {
        Traza.marcarCasoDeUso("CU-146", "editar");
        return ResponseEntity.ok(MapeoDePerfil.perfil(
                cu146.getObject().editar(socioId, MapeoDePerfil.cambios(entradaPerfilDelSocio), sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> invitarUsuarioDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaInvitacionAlPortal entradaInvitacionAlPortal) {
        Traza.marcarCasoDeUso("CU-145", "invitar");
        var u = cu145.getObject()
                .invitar(
                        socioId,
                        new Invitado(
                                entradaInvitacionAlPortal.getCorreo(),
                                entradaInvitacionAlPortal.getNombre(),
                                entradaInvitacionAlPortal.getTelefono(),
                                entradaInvitacionAlPortal.getFechaNacimiento()),
                        MapeoDeUsuarios.asignacion(
                                entradaInvitacionAlPortal.getRol(),
                                entradaInvitacionAlPortal.getPermisos(),
                                entradaInvitacionAlPortal.getTodasLasSucursales(),
                                entradaInvitacionAlPortal.getSucursales()),
                        idempotencyKey.toString(),
                        sesion.actual(),
                        operador());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeUsuarios.usuario(u));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ListaDeMisSocios> listarMisSocios() {
        Traza.marcarCasoDeUso("CU-145", "mios");
        return ResponseEntity.ok(MapeoDeUsuarios.misSocios(cu145.getObject().misSocios(sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDeUsuariosDelSocio> listarUsuariosDelSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-145", "listar");
        return ResponseEntity.ok(MapeoDeUsuarios.lista(cu145.getObject()
                .listar(socioId, sesion.actual(), operador(), RutasDelExpedienteDeSocio.ipDeOrigen())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> revocarUsuarioDelSocio(
            UUID socioId, UUID representanteId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-145", "revocar");
        return ResponseEntity.ok(MapeoDeUsuarios.usuario(accesos.getObject()
                .revocar(socioId, representanteId, idempotencyKey.toString(), sesion.actual(), operador())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PerfilDelPortal> verPerfilDelPortal(UUID socioId) {
        Traza.marcarCasoDeUso("CU-146", "ver");
        return ResponseEntity.ok(MapeoDePerfil.perfil(cu146.getObject().ver(socioId, sesion.actual())));
    }
}
