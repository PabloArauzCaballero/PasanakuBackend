package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.enlaces.dominio.CodigoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.DestinoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.infraestructura.CambiosDeEnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-185 · Crear y administrar un enlace corto con su QR.
 *
 * <p>El QR lleva un codigo, no el destino: por eso el destino se puede corregir sin reimprimir. Ese poder es tambien el
 * riesgo —un QR nuestro ya repartido que pasa a llevar a un sitio falso— y por eso un dominio que no esta en la lista
 * permitida no se publica hasta que lo mire OTRA persona. Mientras tanto sigue vigente el destino anterior.
 *
 * <p>Todo cambio bloquea primero la fila del enlace, comprueba la version que vio quien lo hace y deja su fila de
 * historial en la misma transaccion.
 */
@Service
public class CU185AdministrarEnlaces {

    private static final int CU = 185;

    private final TransaccionDeSocios transaccion;
    private final EnlaceRepositorio enlaces;
    private final CambiosDeEnlaceRepositorio cambios;
    private final ConfiguracionDeEnlaces configuracion;
    private final Reloj reloj;

    public CU185AdministrarEnlaces(
            TransaccionDeSocios transaccion,
            EnlaceRepositorio enlaces,
            CambiosDeEnlaceRepositorio cambios,
            ConfiguracionDeEnlaces configuracion,
            Reloj reloj) {
        this.transaccion = transaccion;
        this.enlaces = enlaces;
        this.cambios = cambios;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    public Enlace crear(String nombre, String destino, OffsetDateTime venceEn, String motivo, ContextoSesion ctx) {
        return crear(nombre, destino, venceEn, motivo, Enlace.WEB, ctx);
    }

    public Enlace crear(
            String nombre,
            String destino,
            OffsetDateTime venceEn,
            String motivo,
            String sinApp,
            ContextoSesion ctx) {
        DestinoDeEnlace valido = destinoValido(destino);
        OffsetDateTime ahora = ahora();
        exigirFuturo(venceEn, ahora);
        UUID id = UUID.randomUUID();
        return transaccion.en(ctx, dsl -> {
            enlaces.crear(dsl, id, CodigoDeEnlace.nuevo(), nombre.strip(), venceEn, ctx.usuarioId(), ahora);
            enlaces.sinApp(dsl, id, sinApp);
            cambios.anotar(
                    dsl, id, "CREADO", Optional.empty(), Optional.of(nombre.strip()), null, ctx.usuarioId(), ahora);
            // Un microsegundo despues, para que el historial se lea siempre en el orden en que paso.
            proponer(dsl, enlaces.uno(dsl, id).orElseThrow(), valido, limpio(motivo), ctx, ahora.plusNanos(1_000));
            return releer(dsl, id);
        });
    }

    public Enlace editar(UUID id, String nombre, OffsetDateTime venceEn, int version, ContextoSesion ctx) {
        return editar(id, nombre, venceEn, null, version, ctx);
    }

    /** {@code sinApp} nulo = no cambia. */
    public Enlace editar(
            UUID id, String nombre, OffsetDateTime venceEn, String sinApp, int version, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            Enlace enlace = bloqueado(dsl, id, version);
            // Un vencimiento que no cambia no se revisa: si no, no se podria renombrar un enlace ya vencido.
            if (!mismoInstante(venceEn, enlace.venceEn())) {
                exigirFuturo(venceEn, ahora);
            }
            enlaces.editar(dsl, id, nombre.strip(), venceEn, ahora);
            if (sinApp != null) {
                enlaces.sinApp(dsl, id, sinApp);
            }
            cambios.anotar(
                    dsl,
                    id,
                    "DATOS_EDITADOS",
                    Optional.of(describir(enlace.nombre(), enlace.venceEn(), enlace.sinApp())),
                    Optional.of(describir(nombre.strip(), venceEn, sinApp == null ? enlace.sinApp() : sinApp)),
                    null,
                    ctx.usuarioId(),
                    ahora);
            return releer(dsl, id);
        });
    }

    public Enlace proponerDestino(UUID id, String destino, String motivo, int version, ContextoSesion ctx) {
        DestinoDeEnlace valido = destinoValido(destino);
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            proponer(dsl, bloqueado(dsl, id, version), valido, limpio(motivo), ctx, ahora);
            return releer(dsl, id);
        });
    }

    public Enlace decidir(UUID id, UUID propuestaId, boolean aprueba, String motivo, ContextoSesion ctx) {
        String porQue = limpio(motivo);
        if (!aprueba && porQue == null) {
            throw new ErrorDeNegocio(CodigoError.de(CU, 5), "Contá por qué lo rechazás.");
        }
        OffsetDateTime ahora = ahora();
        return transaccion.en(ctx, dsl -> {
            Enlace enlace = enlaces.bloqueado(dsl, id).orElseThrow(EnlaceNoEncontrado::new);
            Enlace.Propuesta propuesta = enlace.pendiente()
                    .filter(p -> p.id().equals(propuestaId))
                    .orElseThrow(() -> cambios.existe(dsl, id, propuestaId) ? yaDecidida() : new EnlaceNoEncontrado());
            // R-ENL-03, tambien en la base (ck_propuesta_destino_enlace_cuatro_ojos).
            if (propuesta.propuestaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(CU, 3), "Este destino lo tiene que decidir otra persona.");
            }
            if (!cambios.decidir(dsl, propuestaId, aprueba, porQue, ctx.usuarioId(), ahora)) {
                throw yaDecidida();
            }
            if (aprueba) {
                enlaces.publicarDestino(dsl, id, propuesta.destino(), ahora);
            } else {
                enlaces.marcarCambio(dsl, id, ahora);
            }
            cambios.anotar(
                    dsl,
                    id,
                    aprueba ? "DESTINO_PUBLICADO" : "DESTINO_RECHAZADO",
                    Optional.ofNullable(enlace.destinoVigente()),
                    Optional.of(propuesta.destino()),
                    porQue,
                    ctx.usuarioId(),
                    ahora);
            return releer(dsl, id);
        });
    }

    public Enlace cambiarEstado(UUID id, boolean pausar, String motivo, int version, ContextoSesion ctx) {
        String porQue = limpio(motivo);
        if (pausar && porQue == null) {
            throw new ErrorDeNegocio(CodigoError.de(CU, 5), "Contá por qué lo pausás.");
        }
        OffsetDateTime ahora = ahora();
        String nuevo = pausar ? Enlace.PAUSADO : Enlace.ACTIVO;
        return transaccion.en(ctx, dsl -> {
            Enlace enlace = bloqueado(dsl, id, version);
            if (enlace.destinoVigente() == null) {
                throw new ConflictoDeEstado(CodigoError.de(CU, 6), "Todavía no tiene un destino aprobado.");
            }
            if (nuevo.equals(enlace.estado())) {
                return enlace;
            }
            enlaces.cambiarEstado(dsl, id, nuevo, ahora);
            cambios.anotar(
                    dsl,
                    id,
                    pausar ? "PAUSADO" : "REANUDADO",
                    Optional.of(enlace.estado()),
                    Optional.of(nuevo),
                    porQue,
                    ctx.usuarioId(),
                    ahora);
            return releer(dsl, id);
        });
    }

    private void proponer(
            DSLContext dsl,
            Enlace enlace,
            DestinoDeEnlace destino,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        UUID autor = ctx.usuarioId();
        cambios.reemplazarPendiente(dsl, enlace.id());
        boolean permitido = configuracion.permitido(destino);
        if (permitido) {
            cambios.proponerPermitida(dsl, enlace.id(), destino, motivo, autor, ahora);
            enlaces.publicarDestino(dsl, enlace.id(), destino.url(), ahora);
        } else {
            cambios.proponerAOtraPersona(dsl, enlace.id(), destino, motivo, autor, ahora);
            enlaces.marcarCambio(dsl, enlace.id(), ahora);
        }
        cambios.anotar(
                dsl,
                enlace.id(),
                permitido ? "DESTINO_PUBLICADO" : "DESTINO_PROPUESTO",
                Optional.ofNullable(enlace.destinoVigente()),
                Optional.of(destino.url()),
                motivo,
                autor,
                ahora);
    }

    private DestinoDeEnlace destinoValido(String texto) {
        DestinoDeEnlace destino;
        try {
            destino = DestinoDeEnlace.de(texto == null ? null : texto.strip());
        } catch (DestinoDeEnlace.NoAdmitido rechazado) {
            throw noAdmitido(rechazado.razon().name());
        }
        if (configuracion.esUnEnlaceCorto(destino)) {
            throw noAdmitido("ES_OTRO_ENLACE_CORTO");
        }
        return destino;
    }

    private static ErrorDeNegocio noAdmitido(String razon) {
        return new ErrorDeNegocio(
                CodigoError.de(CU, 1),
                "Ese destino no se puede usar. Tiene que ser una dirección https de un sitio público.",
                Map.of("campo", "destino", "razon", razon));
    }

    private Enlace bloqueado(DSLContext dsl, UUID id, int version) {
        Enlace enlace = enlaces.bloqueado(dsl, id).orElseThrow(EnlaceNoEncontrado::new);
        if (enlace.version() != version) {
            throw new ConflictoDeEstado(
                    CodigoError.de(CU, 2),
                    "Otra persona cambió este enlace. Volvé a abrirlo y revisá antes de guardar.");
        }
        return enlace;
    }

    private Enlace releer(DSLContext dsl, UUID id) {
        return enlaces.uno(dsl, id).orElseThrow(EnlaceNoEncontrado::new);
    }

    private static ErrorDeNegocio yaDecidida() {
        return new ConflictoDeEstado(CodigoError.de(CU, 4), "Ese destino ya se decidió o se cambió por otro.");
    }

    private static void exigirFuturo(OffsetDateTime venceEn, OffsetDateTime ahora) {
        if (venceEn != null && !venceEn.isAfter(ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(CU, 7),
                    "El vencimiento tiene que ser una fecha futura.",
                    Map.of("campo", "venceEn"));
        }
    }

    private static boolean mismoInstante(OffsetDateTime a, OffsetDateTime b) {
        return a == null || b == null ? a == b : a.isEqual(b);
    }

    private static String describir(String nombre, OffsetDateTime venceEn, String sinApp) {
        return nombre + (venceEn == null ? " · sin vencimiento" : " · vence " + venceEn.toInstant())
                + (Enlace.TIENDA.equals(sinApp) ? " · sin la app, a la tienda" : "");
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    /** Con la precision de la base: lo que se guarda y lo que se compara son el mismo instante. */
    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }
}
