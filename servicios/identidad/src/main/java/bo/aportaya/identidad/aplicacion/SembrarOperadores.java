package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.ListaDeSiembra;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.identidad.infraestructura.SiembraDeOperadoresRepositorio;
import bo.aportaya.identidad.infraestructura.SiembraDeOperadoresRepositorio.Rol;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-197 · Crea una persona por rol interno y le manda su invitacion. Nadie recibe ni se guarda una contrasena: cada una
 * define la suya al abrir el enlace.
 *
 * <p>Una transaccion por persona, bajo un candado comun: la segunda corrida, o la segunda replica, encuentra la cuenta y
 * no crea ni manda nada. La unica excepcion es la invitacion que nunca llego a salir (el proveedor no la acepto): se
 * vuelve a mandar, porque si no nadie podria entrar a reenviarla.
 */
@Service
public class SembrarOperadores {

    public enum Resultado {
        INVITADO,
        YA_EXISTIA,
        REINTENTADO,
        /** Se le emitio la invitacion, pero el proveedor no acepto el correo. */
        CORREO_NO_SALIO
    }

    private static final String MOTIVO = "Siembra de operadores desde la lista del entorno";
    private static final String AGENTE = "siembra-de-operadores";

    private final Datos datos;
    private final SiembraDeOperadoresRepositorio siembra;
    private final UsuariosInternosRepositorio usuarios;
    private final InvitacionesDeOperadorRepositorio invitaciones;
    private final EmisorDeInvitaciones emisor;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public SembrarOperadores(
            Datos datos,
            SiembraDeOperadoresRepositorio siembra,
            UsuariosInternosRepositorio usuarios,
            InvitacionesDeOperadorRepositorio invitaciones,
            EmisorDeInvitaciones emisor,
            Reloj reloj,
            PlatformTransactionManager gestor) {
        this.datos = datos;
        this.siembra = siembra;
        this.usuarios = usuarios;
        this.invitaciones = invitaciones;
        this.emisor = emisor;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(gestor);
    }

    /** Cuantas personas quedaron en cada situacion. La lista entera se valida antes de crear a nadie. */
    public Map<Resultado, Integer> ejecutar(String texto) {
        var ctx = ContextoSesion.deSistema(
                SiembraDeOperadoresRepositorio.OTORGANTE,
                new Traza(UUID.randomUUID().toString()));
        var roles = rolesInternos(ctx);
        var lista = ListaDeSiembra.leer(
                texto,
                roles.stream().map(Rol::codigo).toList(),
                roles.stream().filter(Rol::raiz).map(Rol::codigo).collect(Collectors.toSet()));
        Map<Resultado, Integer> cuentas = new EnumMap<>(Resultado.class);
        for (Rol rol : roles) {
            String correo = lista.get(rol.codigo());
            if (correo != null) {
                cuentas.merge(enSuTransaccion(rol, correo, ctx), 1, Integer::sum);
            }
        }
        return cuentas;
    }

    private List<Rol> rolesInternos(ContextoSesion ctx) {
        return transaccion.execute(e -> datos.conContexto(ctx, siembra::rolesInternos));
    }

    private Resultado enSuTransaccion(Rol rol, String correo, ContextoSesion ctx) {
        Resultado resultado = transaccion.execute(e -> datos.conContexto(ctx, dsl -> sembrar(dsl, rol, correo, ctx)));
        // El correo sale despues de ese commit: recien ahora se sabe si el proveedor lo acepto.
        boolean quedoSinSalir = resultado != Resultado.YA_EXISTIA
                && transaccion.execute(e -> datos.conContexto(ctx, dsl -> nuncaSalio(dsl, correo)));
        return quedoSinSalir ? Resultado.CORREO_NO_SALIO : resultado;
    }

    private boolean nuncaSalio(DSLContext dsl, String correo) {
        return siembra.porCorreo(dsl, correo)
                .filter(usuario -> nuncaSalio(dsl, usuario))
                .isPresent();
    }

    private boolean nuncaSalio(DSLContext dsl, UUID usuario) {
        return invitaciones
                .ultima(dsl, usuario)
                .filter(u -> u.enviadaEn() == null && "EMITIDO".equals(u.estado()))
                .isPresent();
    }

    private Resultado sembrar(DSLContext dsl, Rol rol, String correo, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        siembra.serializar(dsl);
        var existente = siembra.porCorreo(dsl, correo);
        if (existente.isPresent()) {
            return reintentarSiNuncaSalio(dsl, existente.get(), ctx, ahora);
        }
        siembra.asegurarOtorgante(dsl, ahora);
        var alta = new EntradaAltaUsuarioInterno();
        alta.setNombres("Operador");
        alta.setApellidos(rol.nombre());
        alta.setCorreo(correo);
        alta.setTelefono(siembra.telefonoSintetico(dsl));
        alta.setDepartamento(rol.departamento() == null ? "SISTEMAS" : rol.departamento());
        alta.setCargo(rol.nombre());
        alta.setRolCodigo(rol.codigo());
        // Sin fecha de nacimiento: queda «sin dato» (GU-17), que es la verdad; no se inventa una.
        UUID usuario = usuarios.crear(dsl, alta, SiembraDeOperadoresRepositorio.OTORGANTE, ahora)
                .getUsuarioId();
        invitar(dsl, usuario, BitacoraDeCuenta.Accion.INVITACION_EMITIDA, ctx);
        return Resultado.INVITADO;
    }

    private Resultado reintentarSiNuncaSalio(DSLContext dsl, UUID usuario, ContextoSesion ctx, OffsetDateTime ahora) {
        boolean esperaSuInvitacion = invitaciones
                .operador(dsl, usuario)
                .filter(o -> !o.conClave() && "ACTIVO".equals(o.estado()))
                .isPresent();
        if (!esperaSuInvitacion
                || !nuncaSalio(dsl, usuario)
                || invitaciones.esperaHasta(dsl, usuario, ahora).isPresent()) {
            return Resultado.YA_EXISTIA;
        }
        invitar(dsl, usuario, BitacoraDeCuenta.Accion.INVITACION_REENVIADA, ctx);
        return Resultado.REINTENTADO;
    }

    private void invitar(DSLContext dsl, UUID usuario, BitacoraDeCuenta.Accion accion, ContextoSesion ctx) {
        emisor.emitirYEnviar(
                dsl,
                usuario,
                AlcanceDeCuenta.ALTA,
                accion,
                new BitacoraDeCuenta.Actor(ctx.usuarioId(), ctx.rol(), BitacoraDeCuenta.ORIGEN_TAREA),
                MOTIVO,
                UUID.fromString(ctx.traza().id()),
                "0.0.0.0",
                AGENTE);
    }
}
