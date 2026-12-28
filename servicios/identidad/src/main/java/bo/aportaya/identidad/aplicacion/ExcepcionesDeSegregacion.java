package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.ExcepcionDeSegregacion;
import bo.aportaya.identidad.dominio.PermisosEfectivos;
import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import bo.aportaya.identidad.dominio.SegregacionDeFunciones;
import bo.aportaya.identidad.dominio.SegregacionDeFunciones.Par;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.ExcepcionesRepositorio;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La excepcion temporal de segregacion (ADR-095, H1.S2.M4): una persona la pide, otra que no la pidio ni la recibe la
 * aprueba, y aprobarla es dar el segundo rol con su vencimiento. Los pares que no la admiten no se juntan nunca; la base
 * (R-SEG-21) lo vuelve a exigir.
 */
@Service
public class ExcepcionesDeSegregacion {

    private final Datos datos;
    private final AccesosRepositorio accesos;
    private final ExcepcionesRepositorio excepciones;
    private final GobiernoDeAccesosRepositorio gobierno = new GobiernoDeAccesosRepositorio();
    private final CU08AsignarRol asignar;
    private final ReglasDeGobierno reglas;
    private final EventosDeRoles eventos;
    private final Reloj reloj;

    public ExcepcionesDeSegregacion(
            Datos datos,
            AccesosRepositorio accesos,
            ExcepcionesRepositorio excepciones,
            CU08AsignarRol asignar,
            ReglasDeGobierno reglas,
            AvisoDeAcceso aviso,
            Reloj reloj) {
        this.datos = datos;
        this.accesos = accesos;
        this.excepciones = excepciones;
        this.asignar = asignar;
        this.reglas = reglas;
        this.eventos = new EventosDeRoles(aviso, reloj);
        this.reloj = reloj;
    }

    public record Pedido(UUID usuarioId, UUID rolId, OffsetDateTime venceEn, String motivo, String evidenciaMfa) {}

    /** Lo que pasaria al sumar ese rol: que pares completa y si una excepcion puede cubrirlos. */
    public record Conflicto(List<Par> pares, boolean admiteExcepcion) {}

    @Transactional(readOnly = true)
    public Conflicto conflictoDe(UUID usuarioId, UUID rolId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> conflicto(dsl, usuarioId, rolId, ahora()));
    }

    @Transactional(readOnly = true)
    public List<ExcepcionDeSegregacion> abiertas(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> excepciones.abiertas(dsl, ahora()));
    }

    @Transactional
    public ExcepcionDeSegregacion pedir(Pedido pedido, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, pedido.evidenciaMfa(), ActoDeGobierno.ASIGNAR_ROL, pedido.usuarioId());
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            ReglasDeGobierno.noSobreSiMismo(ctx, pedido.usuarioId());
            exigirDestinatarioYRol(dsl, pedido.usuarioId(), pedido.rolId());
            if (!ExcepcionDeSegregacion.plazoValido(pedido.venceEn(), ahora)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(8, 23),
                        "Una excepcion vence en el futuro y dura como mucho "
                                + ExcepcionDeSegregacion.PLAZO_MAXIMO.toHours() + " horas.");
            }
            if (!conflicto(dsl, pedido.usuarioId(), pedido.rolId(), ahora).admiteExcepcion()) {
                throw noAdmitida();
            }
            var vieja = excepciones.pendiente(dsl, pedido.usuarioId(), pedido.rolId());
            if (vieja.isPresent() && vieja.get().venceEn().isAfter(ahora)) {
                return vieja.get();
            }
            vieja.ifPresent(v -> excepciones.vencer(dsl, v.id(), ahora));
            UUID id = excepciones.insertar(
                    dsl, pedido.usuarioId(), pedido.rolId(), pedido.motivo(), ctx.usuarioId(), ahora, pedido.venceEn());
            ExcepcionDeSegregacion creada = excepciones.una(dsl, id).orElseThrow();
            avisar(dsl, "identidad.rol_solicitado", creada, pedido.motivo(), ctx);
            return creada;
        });
    }

    @Transactional
    public ExcepcionDeSegregacion aprobar(UUID id, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.APROBAR_SOLICITUD_DE_ROL, id);
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            ExcepcionDeSegregacion e = resoluble(dsl, id, ctx, ahora);
            exigirDestinatarioYRol(dsl, e.usuarioId(), e.rolId());
            if (!conflicto(dsl, e.usuarioId(), e.rolId(), ahora).admiteExcepcion()) {
                throw noAdmitida();
            }
            if (!excepciones.resolver(dsl, id, "APROBADA", ctx.usuarioId(), motivo, ahora)) {
                throw noVigente();
            }
            asignar.ejecutar(
                    new EntradaAsignacion(
                            e.usuarioId(),
                            e.rolId(),
                            accesos.ambitoDelRol(dsl, e.rolId()).orElseThrow(),
                            java.util.Optional.empty(),
                            java.util.Optional.of(e.venceEn()),
                            "Excepcion temporal: " + e.motivo()),
                    ctx);
            return excepciones.una(dsl, id).orElseThrow();
        });
    }

    @Transactional
    public ExcepcionDeSegregacion rechazar(UUID id, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.RECHAZAR_SOLICITUD_DE_ROL, id);
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            ExcepcionDeSegregacion e = resoluble(dsl, id, ctx, ahora);
            if (!excepciones.resolver(dsl, id, "RECHAZADA", ctx.usuarioId(), motivo, ahora)) {
                throw noVigente();
            }
            avisar(dsl, "identidad.rol_solicitud_rechazada", e, motivo, ctx);
            return excepciones.una(dsl, id).orElseThrow();
        });
    }

    /** Existe, sigue pendiente y sin vencer, y quien resuelve no la pidio ni la recibe. */
    private ExcepcionDeSegregacion resoluble(DSLContext dsl, UUID id, ContextoSesion ctx, OffsetDateTime ahora) {
        ExcepcionDeSegregacion e = excepciones.una(dsl, id).orElseThrow(ExcepcionesDeSegregacion::noVigente);
        if (!e.sePuedeResolver(ahora)) {
            throw noVigente();
        }
        ReglasDeGobierno.noSobreSiMismo(ctx, e.usuarioId());
        if (e.pedidaPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 4), "Quien pidio la excepcion no la resuelve: lo tiene que hacer otra persona.");
        }
        return e;
    }

    private void exigirDestinatarioYRol(DSLContext dsl, UUID usuarioId, UUID rolId) {
        if (!"ACTIVO".equals(gobierno.estadoDelOperador(dsl, usuarioId).orElse(""))) {
            throw GobiernoDeAccesos.noHabilitado();
        }
        String ambito = accesos.ambitoDelRol(dsl, rolId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(8, 1), "Ese rol no existe."));
        String codigo = gobierno.codigoDelRol(dsl, rolId).orElse("");
        if (!RolesParaPersonalInterno.admite(codigo, ambito) || "GRUPO".equals(ambito)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "El rol " + codigo + " no esta en la lista de roles que se otorgan a personal interno");
        }
        asignar.exigirRolQueSeSigueDando(dsl, rolId, ambito);
    }

    private Conflicto conflicto(DSLContext dsl, UUID usuarioId, UUID rolId, OffsetDateTime ahora) {
        Set<String> delRol = accesos.permisosDelRol(dsl, rolId);
        Set<String> resultantes = new TreeSet<>(PermisosEfectivos.de(accesos.asignacionesDe(dsl, usuarioId), ahora));
        resultantes.addAll(delRol);
        List<Par> pares = SegregacionDeFunciones.conflictos(resultantes, accesos.paresIncompatibles(dsl));
        return new Conflicto(pares, SegregacionDeFunciones.admitenExcepcion(pares, delRol));
    }

    private void avisar(DSLContext dsl, String tipo, ExcepcionDeSegregacion e, String motivo, ContextoSesion ctx) {
        eventos.emitir(
                dsl,
                tipo,
                e.rolId(),
                ctx,
                motivo,
                Map.of(
                        "tipo", "EXCEPCION",
                        "rolCodigo", e.rolCodigo(),
                        "solicitudId", e.id().toString(),
                        "afectadoId", e.usuarioId().toString()));
    }

    private static ErrorDeNegocio noAdmitida() {
        return new ErrorDeNegocio(
                CodigoError.de(8, 21),
                "No hay una excepcion posible: o no hay conflicto, o esas funciones no se juntan nunca.");
    }

    private static ErrorDeNegocio noVigente() {
        return new ErrorDeNegocio(CodigoError.de(8, 22), "Esa excepcion ya no esta pendiente o vencio.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
