package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.publicidad.web.generado.modelo.AnaliticaDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEstadoDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.EntradaInvitacionAlPortal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPerfilDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRespuestaResena;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRolDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeMisSocios;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeUsuariosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeProductosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeResenas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeVentasDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PerfilDelPortal;
import bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.Representacion;
import bo.aportaya.publicidad.web.generado.modelo.ResenaPublica;
import bo.aportaya.publicidad.web.generado.modelo.UsuarioDelSocio;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * MKT Ola 2 (CU-145 a CU-148 y CU-150): el portal del socio (perfil, usuarios, productos, ventas, analitica, resenas y
 * sugerencias) y la consulta interna de representacion, con su permiso ya declarado y 501 hasta que el lote L1 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente. Prefijo propio {@code /socios}
 * en {@code modelo.PREFIJOS}: la Ola 2 no comparte archivos con la Ola 1 (regla 70.4.9).
 */
@RestController
public class SociosController extends RutasDelExpedienteDeSocio {

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> cambiarEstadoDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaEstadoDeProducto entradaEstadoDeProducto) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> cambiarRolDeUsuarioDelSocio(
            UUID socioId, UUID representanteId, UUID idempotencyKey, EntradaRolDelSocio entradaRolDelSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<Representacion> consultarRepresentacion(UUID socioId, UUID usuarioId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> crearProductoDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaProductoDelSocio entradaProductoDelSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PerfilDelPortal> editarPerfilDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaPerfilDelSocio entradaPerfilDelSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> editarProductoDelSocio(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaEdicionDeProducto entradaEdicionDeProducto) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> invitarUsuarioDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaInvitacionAlPortal entradaInvitacionAlPortal) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ListaDeMisSocios> listarMisSocios() {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaginaDeProductosDelSocio> listarProductosDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeResenas> listarResenasDelPortal(
            UUID socioId, Boolean sinResponder, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeSugerencias> listarSugerenciasDelPortal(
            UUID socioId, String estado, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDeUsuariosDelSocio> listarUsuariosDelSocio(UUID socioId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeVentasDelSocio> listarVentasDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<Void> marcarSugerenciaLeida(UUID socioId, UUID sugerenciaId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ResenaPublica> responderResenaDesdeElPortal(
            UUID socioId, UUID resenaId, UUID idempotencyKey, EntradaRespuestaResena entradaRespuestaResena) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<UsuarioDelSocio> revocarUsuarioDelSocio(
            UUID socioId, UUID representanteId, UUID idempotencyKey) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> subirImagenDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, MultipartFile archivo) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<AnaliticaDelSocio> verAnaliticaDelSocio(UUID socioId, LocalDate desde, LocalDate hasta) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PerfilDelPortal> verPerfilDelPortal(UUID socioId) {
        return todaviaNo();
    }
}
