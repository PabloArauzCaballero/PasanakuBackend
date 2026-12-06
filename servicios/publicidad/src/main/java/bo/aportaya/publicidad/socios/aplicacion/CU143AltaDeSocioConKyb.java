package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.NuevoSocio;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-143 · Dar de alta un socio comercial con su expediente KYB. Organismo: abre, designa al representante (identidad),
 * pide el cribado (cumplimiento) y resuelve con cuatro ojos y faltantes (nucleo informa la cuenta). Cada paso es una
 * transaccion local; las llamadas a otros servicios van FUERA de toda transaccion y fallan cerrado (503 AP-CU143-08,
 * nada cambia). La lectura de la ficha y los documentos esta en {@link ExpedientesDeSocio} y
 * {@link DocumentosDelExpediente}.
 */
@Service
public class CU143AltaDeSocioConKyb {

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final ExpedientesDeSocio lectura;
    private final KycDeIdentidad kyc;
    private final CribadoDeCumplimiento cribado;
    private final CuentaDelNegocio cuentas;
    private final ConfiguracionDeSocios config;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU143AltaDeSocioConKyb(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            ExpedientesDeSocio lectura,
            KycDeIdentidad kyc,
            CribadoDeCumplimiento cribado,
            CuentaDelNegocio cuentas,
            ConfiguracionDeSocios config,
            Outbox outbox,
            Reloj reloj) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.lectura = lectura;
        this.kyc = kyc;
        this.cribado = cribado;
        this.cuentas = cuentas;
        this.config = config;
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

    // ------------------------------------------------------------------ representante (paso 3)

    public ExpedientesDeSocio.Vista designarRepresentante(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        tx.en(ctx, dsl -> abierto(expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado)));
        var nivel = kyc.nivelDe(usuarioId);
        switch (nivel.desenlace()) {
            case NO_DISPONIBLE -> throw dependenciaCaida();
            case INEXISTENTE -> throw ErrorDeSocio.noEncontrado(); // el contrato: «el usuario no existe» → 404
            default -> {
                if (!config.kycAlcanza(nivel.nivel())) {
                    throw sinKyc();
                }
            }
        }
        tx.en(ctx, dsl -> {
            abierto(expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            expedientes.designarRepresentante(dsl, socioId, usuarioId, true, ahora());
            return null;
        });
        return lectura.ver(socioId, ctx);
    }

    // ------------------------------------------------------------------ cribado (paso 5)

    public ExpedientesDeSocio.Vista solicitarCribado(UUID socioId, String clave, ContextoSesion ctx) {
        Ficha f = tx.en(ctx, dsl -> abierto(expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado)));
        if (f.representanteLegalId() == null) {
            throw new ErrorDeSocio(
                    409,
                    "AP-CU143-05",
                    "Antes del cribado hay que designar al representante legal.",
                    Map.of("faltantes", List.of("REPRESENTANTE_LEGAL")));
        }
        var resultado = cribado.cribar(
                        new CribadoDeCumplimiento.Pedido(socioId, f.razonSocial(), f.nit(), f.representanteLegalId()),
                        clave)
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida);
        int guardado = tx.en(
                ctx,
                dsl -> expedientes.guardarCribado(
                        dsl, socioId, f.representanteLegalId(), resultado.cribadoId(), resultado.resultado(), ahora()));
        if (guardado == 0) {
            Ficha ahoraFicha =
                    tx.en(ctx, dsl -> expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            if (yaResuelto(ahoraFicha)) {
                return lectura.ver(socioId, ctx); // resuelto mientras cumplimiento respondia: nada que guardar
            }
            // R1-641 #1: el representante cambio durante la llamada remota; ese cribado era de otra persona
            throw new ErrorDeSocio(
                    409,
                    "AP-CU143-05",
                    "El representante legal cambio mientras se cribaba: hay que pedir el cribado de nuevo con una Idempotency-Key nueva.",
                    Map.of("faltantes", List.of("CRIBADO")));
        }
        return lectura.ver(socioId, ctx);
    }

    // ------------------------------------------------------------------ resolver (paso 6)

    public ExpedientesDeSocio.Vista resolver(UUID socioId, String decision, String motivo, ContextoSesion ctx) {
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
        Cuenta cuenta = "APROBADO".equals(destino) ? cuentas.deSocio(socioId) : Cuenta.sinCuenta();
        if (cuenta.desenlace() == CuentaDelNegocio.Desenlace.NO_DISPONIBLE) {
            throw dependenciaCaida();
        }
        tx.en(ctx, dsl -> {
            Ficha actual = expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("APROBADO".equals(destino)) {
                List<String> faltan = lectura.faltantes(dsl, actual, cuenta.estadoVerificacion());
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

    private static Ficha abierto(Ficha f) {
        if (yaResuelto(f)) {
            throw ErrorDeSocio.conflicto("AP-CU143-07", "El expediente ya esta resuelto.");
        }
        return f;
    }

    private static boolean yaResuelto(Ficha f) {
        return "APROBADO".equals(f.estado()) || "RECHAZADO".equals(f.estado());
    }

    static ErrorDeSocio dependenciaCaida() {
        return ErrorDeSocio.noDisponible(
                "AP-CU143-08", "Un servicio que necesitamos para verificar al socio no respondio. Proba de nuevo.");
    }

    private static ErrorDeSocio sinKyc() {
        return ErrorDeSocio.conflicto("AP-CU143-04", "Esa persona no tiene la verificacion de identidad aprobada.");
    }

    private OffsetDateTime ahora() {
        return Objects.requireNonNull(reloj.ahora()).atOffset(ZoneOffset.UTC);
    }
}
