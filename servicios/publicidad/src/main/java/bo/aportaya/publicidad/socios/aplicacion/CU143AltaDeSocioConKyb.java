package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.NuevoSocio;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-143 · Dar de alta un socio comercial con su expediente KYB. Organismo: abre y resuelve con cuatro ojos y faltantes
 * (nucleo informa la cuenta). Lo que se carga en el medio esta en {@link CargarExpediente} y el cribado en
 * {@link CribarExpediente}. Cada paso es una
 * transaccion local; las llamadas a otros servicios van FUERA de toda transaccion y fallan cerrado (503 AP-CU143-08,
 * nada cambia). La lectura de la ficha y los documentos esta en {@link ExpedientesDeSocio} y
 * {@link DocumentosDelExpediente}.
 */
@Service
public class CU143AltaDeSocioConKyb {

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final ExpedientesDeSocio lectura;
    private final CargaDelExpedienteRepositorio carga;
    private final ControlesEnListasRepositorio controles;
    private final VinculosConElNegocio vinculos;
    private final CuentaDelNegocio cuentas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU143AltaDeSocioConKyb(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            ExpedientesDeSocio lectura,
            CargaDelExpedienteRepositorio carga,
            ControlesEnListasRepositorio controles,
            VinculosConElNegocio vinculos,
            CuentaDelNegocio cuentas,
            Outbox outbox,
            Reloj reloj) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.lectura = lectura;
        this.carga = carga;
        this.controles = controles;
        this.vinculos = vinculos;
        this.cuentas = cuentas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public record EntradaExpediente(
            String razonSocial,
            String nit,
            String matriculaSeprec,
            String domicilioLegal,
            String rubro,
            String emailContacto,
            String telefonoContacto) {}

    // ------------------------------------------------------------------ abrir (paso 1)

    public ExpedientesDeSocio.Vista abrir(EntradaExpediente e, String clave, ContextoSesion ctx) {
        UUID socioId;
        try {
            socioId = tx.en(ctx, dsl -> {
                var previo = expedientes.porClave(dsl, clave);
                if (previo.isPresent()) {
                    Ficha f = previo.get();
                    if (!f.nit().equals(e.nit()) || !f.abiertoPor().equals(ctx.usuarioId())) {
                        throw new ErrorDeNegocio(CodigoError.de(143, 2), "Esa clave ya identifica otra operacion.");
                    }
                    return f.socioId();
                }
                UUID id = UUID.randomUUID();
                expedientes.abrir(
                        dsl,
                        new NuevoSocio(
                                id,
                                UUID.randomUUID(),
                                e.razonSocial(),
                                e.nit(),
                                e.matriculaSeprec(),
                                e.domicilioLegal(),
                                e.rubro(),
                                e.emailContacto(),
                                e.telefonoContacto(),
                                ctx.usuarioId(),
                                clave),
                        ahora());
                carga.anotar(dsl, id, ctx.usuarioId(), Actuacion.DATOS, ahora());
                return id;
            });
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_socio_comercial_numero_documento")
                    || TransaccionDeSocios.violo(falla, "uq_socio_comercial_matricula_seprec")) {
                throw ErrorDeSocio.conflicto(
                        "AP-CU143-01", "El NIT o la matricula ya estan registrados en otro socio.");
            }
            throw falla;
        }
        return lectura.ver(socioId, ctx);
    }

    // ------------------------------------------------------------------ resolver (paso 6)

    /** {@code version}: la que se estaba mirando; si alguien cambio el expediente en el medio, no se decide a ciegas. */
    public ExpedientesDeSocio.Vista resolver(
            UUID socioId, String decision, String motivo, int version, ContextoSesion ctx) {
        Ficha f = tx.en(ctx, dsl -> expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
        String destino =
                switch (decision) {
                    case "APROBAR" -> "APROBADO";
                    case "OBSERVAR" -> "OBSERVADO";
                    case "RECHAZAR" -> "RECHAZADO";
                    default -> throw new ErrorDeSocio(400, "AP-VAL-01", "Decision desconocida.");
                };
        if (yaResuelto(f)) {
            if (destino.equals(f.estado())) {
                return lectura.ver(socioId, ctx); // la misma decision repetida: idempotente
            }
            throw ErrorDeSocio.conflicto("AP-CU143-07", "El expediente ya esta resuelto.");
        }
        if (f.abiertoPor().equals(ctx.usuarioId()) || ctx.usuarioId().equals(f.representanteLegalId())) {
            throw ErrorDeSocio.rolInsuficiente("AP-CU143-06"); // cuatro ojos: ni quien abrio ni el representante
        }
        if (!"APROBADO".equals(destino) && (motivo == null || motivo.isBlank())) {
            throw new ErrorDeSocio(
                    400, "AP-VAL-01", "El motivo es obligatorio para observar o rechazar.", Map.of("campo", "motivo"));
        }
        if (vinculos.esParte(socioId, ctx.usuarioId(), VinculosConElNegocio.MESES, ctx)) {
            throw ErrorDeSocio.rolInsuficiente("AP-CU143-06"); // R-PUB-35: ni un dueno, ni quien administra el negocio
        }
        Cuenta cuenta = "APROBADO".equals(destino) ? cuentas.deSocio(socioId) : Cuenta.sinCuenta();
        if (cuenta.desenlace() == CuentaDelNegocio.Desenlace.NO_DISPONIBLE) {
            throw dependenciaCaida();
        }
        // El nivel se comprobo al designar, quiza cuando se exigia menos: al aprobar se vuelve a preguntar.
        boolean alcanza = !"APROBADO".equals(destino)
                || f.representanteLegalId() == null
                || lectura.representanteAlcanza(f.representanteLegalId());
        tx.en(ctx, dsl -> {
            Ficha actual = expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (version != actual.version()
                    || !Objects.equals(f.representanteLegalId(), actual.representanteLegalId())) {
                throw ErrorDeSocio.versionVieja("AP-CU143-13");
            }
            if ("APROBADO".equals(destino)) {
                if (carga.cargo(dsl, socioId, ctx.usuarioId()) || controles.resolvio(dsl, socioId, ctx.usuarioId())) {
                    // R-PUB-30 y 35: tampoco quien cargo algo, ni quien resolvio o libero una coincidencia
                    throw ErrorDeSocio.rolInsuficiente("AP-CU143-06");
                }
                List<String> faltan =
                        new java.util.ArrayList<>(lectura.faltantes(dsl, actual, cuenta.estadoVerificacion()));
                if (!alcanza && !faltan.contains("KYC_REPRESENTANTE")) {
                    faltan.add("KYC_REPRESENTANTE");
                }
                if (!faltan.isEmpty()) {
                    throw new ErrorDeSocio(
                            409,
                            "AP-CU143-05",
                            "Al expediente le falta algo para aprobarlo.",
                            Map.of("faltantes", faltan));
                }
            }
            if (expedientes.resolver(dsl, socioId, destino, motivo, ctx.usuarioId(), ahora()) != 1) {
                throw yaResuelto(actual)
                        ? ErrorDeSocio.conflicto("AP-CU143-07", "El expediente ya esta resuelto.")
                        : ErrorDeSocio.rolInsuficiente("AP-CU143-06");
            }
            carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.DECISION, ahora());
            if ("APROBADO".equals(destino)) {
                expedientes.activar(dsl, socioId, ctx.usuarioId());
                expedientes.asegurarAnunciante(dsl, socioId, actual.razonSocial(), ahora());
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.socio_comercial_activado",
                                "socio_comercial",
                                socioId,
                                Map.of("socioId", socioId.toString()),
                                UUID.fromString(ctx.traza().id())));
            }
            return null;
        });
        return lectura.ver(socioId, ctx);
    }

    // ------------------------------------------------------------------ apoyo

    static boolean yaResuelto(Ficha f) {
        return "APROBADO".equals(f.estado()) || "RECHAZADO".equals(f.estado());
    }

    static ErrorDeSocio dependenciaCaida() {
        return ErrorDeSocio.noDisponible(
                "AP-CU143-08",
                "Un servicio que necesitamos no respondio y no se guardo nada. Proba de nuevo en un momento.");
    }

    /** El almacen no recibio la foto: no se guardo, y quien la sube tiene que saberlo. */
    static ErrorDeSocio fotoNoGuardada() {
        return ErrorDeSocio.noDisponible(
                "AP-CU147-09", "No pudimos guardar la foto. Lo demas sigue como estaba: proba de nuevo en un momento.");
    }

    private OffsetDateTime ahora() {
        return Objects.requireNonNull(reloj.ahora()).atOffset(ZoneOffset.UTC);
    }
}
