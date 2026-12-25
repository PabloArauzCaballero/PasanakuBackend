package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PerfilDeAcceso;
import bo.aportaya.identidad.dominio.PermisosEfectivos;
import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El token de acceso de una sesion recien abierta.
 *
 * <p>Los permisos se calculan **al emitir** y viajan dentro del token (ADR-024):
 * preguntarselos a identidad en cada peticion acoplaria la disponibilidad de los catorce
 * servicios a la de uno, y hacerlo contra su esquema violaria el invariante 11. El
 * precio es la ventana entre revocar un permiso y que el token venza, y por eso el token
 * dura quince minutos.
 *
 * <p>Se calculan los <b>efectivos</b> y no los del rol: una asignacion vencida o revocada
 * sigue en la tabla y deja de contar sola. Un token que se emite con permisos de una
 * asignacion vencida es un permiso que nadie recuerda haber dado.
 */
@Service
public class EmitirAcceso {

    private final Datos datos;
    private final AccesosRepositorio accesos;
    private final EmisorDeAcceso emisor;
    private final Reloj reloj;
    private final UsuarioRepositorio usuarios;
    private final ElevacionASuperAdmin elevacion;

    public EmitirAcceso(
            Datos datos, AccesosRepositorio accesos, EmisorDeAcceso emisor, Reloj reloj, UsuarioRepositorio usuarios) {
        this.datos = datos;
        this.usuarios = usuarios;
        this.elevacion = new ElevacionASuperAdmin(usuarios);
        this.accesos = accesos;
        this.emisor = emisor;
        this.reloj = reloj;
    }

    /**
     * Las claves publicas con las que se verifica lo que este servicio firmo.
     *
     * <p>Pasa por aca y no directo desde la pagina porque la pagina no habla con
     * infraestructura: la direccion de dependencia se verifica, no se pide.
     */
    public java.util.Map<String, Object> clavesPublicas() {
        return emisor.jwks();
    }

    @Transactional(readOnly = true)
    public Acceso ejecutar(UUID usuarioId, String rol, String nivelDiligencia, String dispositivo, UUID sesionId) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        // El contexto es el del propio titular: leer sus asignaciones bajo su politica de
        // fila es lo que impide que emitir un token para otro sea posible por descuido.
        var ctx = ContextoSesion.de(usuarioId, rol, new Traza(UUID.randomUUID().toString()));

        // H1 (triple factor): a session opened before the SUPER_ADMIN grant never proved the three factors; no token.
        if (sesionId != null && datos.conContexto(ctx, dsl -> elevacion.sinTripleFactor(dsl, usuarioId, sesionId))) {
            throw new SinContextoDeSesion("la sesion es anterior al rol SUPER_ADMIN y no acredito el triple factor");
        }

        // F1.L4.M09: «operador» (BACKOFFICE) solo si algun rol vigente justifica ver datos de otras personas; un
        // operador de
        // publicidad abre sesion con rol OPERADOR, que las politicas de fila NO tratan como privilegiado.
        String rolDeSesion = "BACKOFFICE".equals(rol)
                ? datos.conContexto(
                                ctx, dsl -> usuarios.perfilDe(dsl, usuarioId).tieneAccesoADatosAjenos())
                        ? rol
                        : PerfilDeAcceso.ROL_DE_OPERADOR_SIN_DATOS
                : rol;

        List<String> permisos = datos.conContexto(ctx, dsl -> {
            // Los permisos del catalogo y, ademas, el codigo de cada rol vigente: hay endpoints
            // que exigen el rol por nombre.
            Set<String> todos = new TreeSet<>(PermisosEfectivos.de(accesos.asignacionesDe(dsl, usuarioId), ahora));
            todos.addAll(accesos.codigosDeRolesVigentes(dsl, usuarioId, ahora));
            return List.copyOf(todos);
        });

        // CU-134 (D-6): el alcance sale del estado de la cuenta al emitir, no de quien pide el token.
        boolean restringida = datos.conContexto(
                ctx,
                dsl -> PuedeAutenticarse.conAlcanceRestringido(
                        usuarios.estadoDe(dsl, usuarioId),
                        usuarios.perfilDe(dsl, usuarioId).esOperador()));
        var emitido =
                emisor.emitir(usuarioId, rolDeSesion, permisos, nivelDiligencia, dispositivo, sesionId, restringida);
        return new Acceso(emitido.token(), emitido.expiraEn(), permisos);
    }

    /**
     * El token y hasta cuando vale.
     *
     * <p>Es de esta capa y no de infraestructura porque lo consume la pagina, y la pagina
     * no depende de infraestructura. El detalle de como se firmo se queda del otro lado.
     */
    public record Acceso(String token, java.time.Instant expiraEn, List<String> permisos) {
        /** Sin permisos a la vista: para quien solo necesita el token. */
        public Acceso(String token, java.time.Instant expiraEn) {
            this(token, expiraEn, List.of());
        }
    }
}
