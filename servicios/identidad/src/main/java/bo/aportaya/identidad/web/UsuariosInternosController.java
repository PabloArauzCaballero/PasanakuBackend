package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU08DarDeBaja;
import bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos;
import bo.aportaya.identidad.aplicacion.CU08RevisarAccesos;
import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador;
import bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos;
import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos;
import bo.aportaya.identidad.aplicacion.SolicitudesDeFicha;
import bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaAsignarRolesUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaDesbloqueoUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaNombresDeUsuariosInternos;
import bo.aportaya.identidad.web.generado.modelo.EntradaReenvioDeInvitacion;
import bo.aportaya.identidad.web.generado.modelo.EstadoDeInvitacionDeOperador;
import bo.aportaya.identidad.web.generado.modelo.NombreDeUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoDetalle;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UsuariosInternosController extends RutasDeFichas {

    /** AP-CU08-16: el reemplazo deprecado de roles (PUT .../roles) fue retirado (R2-01). */
    static final CodigoError OPERACION_RETIRADA = CodigoError.de(8, 16);

    private final GestionarUsuariosInternos casoDeUso;
    private final ListarUsuariosInternos listado;
    private final ExportarUsuariosInternos exportacion;
    private final ResolverNombresDeUsuariosInternos nombres;
    private final SesionDeLaPeticion sesion;
    private final CU197InvitacionDeOperador invitacion;
    private final HttpServletRequest peticion;

    public UsuariosInternosController(
            GestionarUsuariosInternos casoDeUso,
            ListarUsuariosInternos listado,
            ExportarUsuariosInternos exportacion,
            ResolverNombresDeUsuariosInternos nombres,
            SesionDeLaPeticion sesion,
            GobiernoDeAccesos gobierno,
            CU08DarDeBaja baja,
            CU08InformeDeAccesos informe,
            CU08RevisarAccesos revisiones,
            SolicitudesDeFicha fichas,
            CU197InvitacionDeOperador invitacion,
            HttpServletRequest peticion) {
        super(gobierno, baja, informe, revisiones, fichas, sesion);
        this.casoDeUso = casoDeUso;
        this.listado = listado;
        this.exportacion = exportacion;
        this.nombres = nombres;
        this.sesion = sesion;
        this.invitacion = invitacion;
        this.peticion = peticion;
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_LEER")
    @PermisoAlternativo({"ACCESOS_ADMINISTRAR", "LECTURA_GENERAL"})
    public ResponseEntity<List<UsuarioInternoResumen>> listarUsuariosInternos(
            String estado, String rol, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        sinBusquedaEnLaUrl();
        ContextoSesion ctx = sesion.actual();
        return ResponseEntity.ok(listado.listar(estado, rol, limite, antesDe, antesDeId, ctx, OrigenDeLaPeticion.ip()));
    }

    /** Lo que se busca de una persona no va en la URL (90.2.2). Ignorarlo mostraria el padron entero como si fuera el resultado de esa busqueda. */
    private void sinBusquedaEnLaUrl() {
        if (peticion.getParameter("busqueda") != null) {
            throw new ConstraintViolationException("busqueda no va en la URL", Set.of());
        }
    }

    /** F1.L6.M09: la exportacion es del servidor, con su propio permiso (no basta poder leer) y rastro por persona. */
    @Override
    @Permiso("USUARIOS_INTERNOS_EXPORTAR")
    public ResponseEntity<String> exportarUsuariosInternos(String estado, String rol) {
        sinBusquedaEnLaUrl();
        ContextoSesion ctx = sesion.actual();
        String csv = exportacion.exportar(estado, rol, ctx, OrigenDeLaPeticion.ip());
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header("Content-Disposition", "attachment; filename=\"usuarios-internos.csv\"")
                .body(csv);
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_GESTIONAR")
    @PermisoAlternativo("ACCESOS_ADMINISTRAR")
    public ResponseEntity<UsuarioInternoDetalle> crearUsuarioInterno(
            UUID idempotencyKey, EntradaAltaUsuarioInterno entrada) {
        ContextoSesion ctx = sesion.actual();
        UsuarioInternoDetalle nuevo = casoDeUso.crear(entrada, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(nuevo);
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_LEER")
    @PermisoAlternativo({"ACCESOS_ADMINISTRAR", "LECTURA_GENERAL"})
    public ResponseEntity<UsuarioInternoDetalle> consultarUsuarioInterno(UUID id) {
        ContextoSesion ctx = sesion.actual();
        return casoDeUso.consultar(id, ctx).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound()
                .build());
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_GESTIONAR")
    @PermisoAlternativo("ACCESOS_ADMINISTRAR")
    public ResponseEntity<UsuarioInternoDetalle> actualizarUsuarioInterno(
            UUID id, EntradaActualizarUsuarioInterno entrada) {
        ContextoSesion ctx = sesion.actual();
        // F1.L4.M10: la ruta es del personal interno. El id de un participante responde 404, igual que uno inexistente.
        if (!casoDeUso.esInterno(id, ctx)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(casoDeUso.actualizar(id, entrada, ctx));
    }

    /** CU-197: el destino vuelve enmascarado; la ficha ya muestra el correo a quien puede leerlo. */
    @Override
    @Permiso("USUARIOS_INTERNOS_LEER")
    @PermisoAlternativo({"ACCESOS_ADMINISTRAR", "LECTURA_GENERAL"})
    public ResponseEntity<EstadoDeInvitacionDeOperador> consultarInvitacionDeOperador(UUID id) {
        return invitacion
                .consultar(id, sesion.actual())
                .map(InvitacionDeOperadorMapeo::aSalida)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_GESTIONAR")
    @PermisoAlternativo("ACCESOS_ADMINISTRAR")
    public ResponseEntity<EstadoDeInvitacionDeOperador> reenviarInvitacionDeOperador(
            UUID id, EntradaReenvioDeInvitacion entrada) {
        String agente = Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido");
        if (!invitacion.reenviar(id, entrada.getMotivo(), sesion.actual(), OrigenDeLaPeticion.ip(), agente)) {
            return ResponseEntity.notFound().build();
        }
        // Se lee DESPUES del commit: el correo sale recien ahi, y la respuesta dice si el proveedor lo acepto.
        return consultarInvitacionDeOperador(id);
    }

    /**
     * RETIRADA (EJEC2 R2-01, 2026-12-02): el reemplazo deprecado de GU-05 asignaba y quitaba roles de otro operador SIN
     * step-up, y ningun cliente lo llama (docs/trabajo/2026-12-01-ejec2-seguridad-rls/evidencia/b05-llamadores.txt).
     * Responde 410 AP-CU08-16 sin efecto (regla 98.1.3) hasta el retiro completo del contrato, que exige regenerar los
     * catalogos de operaciones. El permiso se sigue exigiendo para no contarle a un anonimo que existio. Las rutas
     * vigentes son asignarRolDeOperador y revocarAsignacionDeRol, con step-up.
     */
    @Deprecated
    @Override
    @Permiso("USUARIOS_INTERNOS_GESTIONAR")
    @PermisoAlternativo("ACCESOS_ADMINISTRAR")
    public ResponseEntity<UsuarioInternoDetalle> asignarRolesUsuarioInterno(
            UUID id, EntradaAsignarRolesUsuarioInterno entrada) {
        throw new OperacionRetirada(
                OPERACION_RETIRADA,
                "Esta operacion se retiro: asigna o revoca cada rol por separado, con tu segundo factor.");
    }

    @Override
    @Permiso("USUARIOS_INTERNOS_GESTIONAR")
    @PermisoAlternativo("ACCESOS_ADMINISTRAR")
    public ResponseEntity<UsuarioInternoDetalle> desbloquearUsuarioInterno(
            UUID id, EntradaDesbloqueoUsuarioInterno entrada) {
        ContextoSesion ctx = sesion.actual();
        if (!casoDeUso.esInterno(id, ctx)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(casoDeUso.desbloquear(id, entrada.getMotivo(), entrada.getEvidenciaMfa(), ctx));
    }

    // CU-132: la pantalla de parametros financieros muestra quien propuso y quien aprobo. La abre quien administra
    // el tarifario; las alternativas son quienes ya leen la ficha completa del personal interno, asi que no abren
    // nada que no vieran. Un participante (cliente) no tiene ninguno de los tres: 403.
    @Override
    @Permiso("TARIFARIO_ADMINISTRAR")
    @PermisoAlternativo({
        "TARIFARIO_PARAMETRO_DECIDIR",
        "TARIFARIO_CONSULTAR",
        "TARIFARIO_PUBLICAR",
        "USUARIOS_INTERNOS_LEER",
        "ACCESOS_ADMINISTRAR",
        "ENLACES_GESTIONAR",
        "ENLACES_APROBAR"
    })
    public ResponseEntity<List<NombreDeUsuarioInterno>> resolverNombresDeUsuariosInternos(
            EntradaNombresDeUsuariosInternos entrada) {
        ContextoSesion ctx = sesion.actual();
        return ResponseEntity.ok(nombres.ejecutar(entrada.getUsuarioIds(), ctx));
    }
}
