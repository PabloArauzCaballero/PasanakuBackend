package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.EvidenciasDelDescargo;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-25 · Declarar el incumplimiento con descargo y evidencia.
 *
 * <p>Declarar que alguien incumplio tiene consecuencias reales: le bloquea grupos, lo
 * pone en una lista, le genera una deuda. Por eso el expediente **nace notificado y con
 * su plazo de descargo guardado** (R-GAR-01): enterarse despues de que el plazo empezo
 * a correr es no tener plazo.
 *
 * <p>La evidencia es **inmutable** ({@code tg_evidencia_inmutable}, R-GAR-02): si se pudiera
 * editar despues de presentada, el descargo seria contra un blanco movil.
 */
@Service
public class CU25DeclararIncumplimiento {

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int diasDeDescargo;
    private final int diasDeApelacion;
    private final ResueltoAFavor aFavor;
    private final AperturaDelExpediente apertura;
    private final ConstanciasDeAviso constancias = new ConstanciasDeAviso();

    public CU25DeclararIncumplimiento(
            Datos datos,
            ExpedienteRepositorio expedientes,
            Outbox outbox,
            Reloj reloj,
            CalendarioHabil calendario,
            @Value("${aportaya.incumplimiento.dias-habiles-de-descargo}") int diasDeDescargo,
            @Value("${aportaya.incumplimiento.dias-habiles-de-apelacion}") int diasDeApelacion) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.outbox = outbox;
        this.reloj = reloj;
        this.diasDeDescargo = diasDeDescargo;
        this.diasDeApelacion = diasDeApelacion;
        this.aFavor = new ResueltoAFavor(outbox);
        this.apertura = new AperturaDelExpediente(expedientes, calendario, diasDeDescargo);
    }

    @Transactional
    public SalidaDeclaracion declarar(EntradaDeclaracion entrada, ContextoSesion ctx) {
        var salida = abrir(entrada, ctx);
        if (salida.esNuevo()) {
            avisar(salida.expedienteId(), ctx);
        }
        return salida;
    }

    @Transactional
    public void avisar(UUID expedienteId, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var expediente = expedientes.ver(dsl, expedienteId).orElseThrow();
            outbox.emitir(dsl, EventosDelExpediente.declarado(expediente, diasDeDescargo, ctx));
            return null;
        });
    }

    /** Sin avisar todavia: la deteccion automatica confirma primero que la cuota se sigue debiendo. */
    @Transactional
    SalidaDeclaracion abrir(EntradaDeclaracion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> apertura.abrir(dsl, entrada, ctx, ahora));
    }

    /** El descargo del participante, dentro de su plazo. */
    @Transactional
    public SalidaDescargo presentarDescargo(EntradaDescargo entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // REV1-R2-04: con candado del expediente. Sin el, dos presentaciones simultaneas pasaban las dos por
            // descargoDe vacio y dejaban dos descargos del mismo expediente (reproducido con 4 hilos: 2 descargos).
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(25, 2), "Ese expediente no existe."));

            // AP-CU25-03: lo presenta el afectado, no un tercero.
            if (!expediente.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(25, 3), "El descargo lo presenta quien recibio la imputacion.");
            }
            var previo = expedientes.descargoDe(dsl, expediente.id());
            if (previo.isPresent()) {
                return new SalidaDescargo(previo.get(), "PRESENTADO", false);
            }
            if (EstadoDelExpediente.esTerminal(expedientes.estadoCorriente(dsl, expediente.id()))) {
                throw new ErrorDeNegocio(CodigoError.de(25, 6), "Ese expediente ya esta cerrado.");
            }
            // AP-CU25-02 · R-GAR-21: sin constancia del aviso el plazo todavia no corre: puede responder igual. La hora
            // se lee con el candado tomado: CU-27 usa el mismo.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var limite = constancias.limite(dsl, expediente.id(), Tipo.DESCARGO_HABILITADO);
            if (limite.filter(ahora::isAfter).isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 2), "El plazo para presentar descargo vencio el " + limite.get() + ".");
            }
            UUID descargoId = expedientes.presentarDescargo(
                    dsl,
                    expediente.id(),
                    expediente.participanteId(),
                    entrada.argumento(),
                    EvidenciasDelDescargo.legibles(entrada.evidenciasJson()),
                    ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.descargo_presentado",
                            "descargo_participante",
                            descargoId,
                            Map.of("expedienteId", expediente.id().toString()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaDescargo(descargoId, "PRESENTADO", true);
        });
    }

    /** Resuelve el descargo. Aceptarlo cierra el expediente como SUBSANADO. */
    @Transactional
    public SalidaResolucion resolverDescargo(EntradaResolucion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(25, 2), "Ese expediente no existe."));
            var descargoId = expedientes
                    .descargoDe(dsl, expediente.id())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(25, 2), "Ese expediente no tiene descargo que resolver."));

            // AP-CU25-05: quien resuelve no es el imputado.
            if (expediente.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(25, 5), "Quien resuelve el descargo no puede ser el imputado.");
            }
            if (!expedientes.resolverDescargo(
                    dsl,
                    descargoId,
                    entrada.aceptado() ? "ACEPTADO" : "RECHAZADO",
                    ctx.usuarioId(),
                    entrada.resolucion(),
                    ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(25, 2), "Ese descargo ya fue resuelto.");
            }

            String actual = expedientes.estadoCorriente(dsl, expediente.id());
            // Anulado: ya se resolvio a favor y no queda nada que responder (la excepcion deshace lo de arriba).
            if (EstadoDelExpediente.ANULADO_POR_ERROR.equals(actual)) {
                throw new ErrorDeNegocio(CodigoError.de(25, 6), "Ese expediente ya esta cerrado.");
            }
            // Uno que se cerro mientras tanto (pago, anulacion) no se reabre porque se rechace el descargo.
            boolean cerrado = EstadoDelExpediente.esTerminal(actual);
            String siguiente = cerrado
                    ? actual
                    : entrada.aceptado() ? EstadoDelExpediente.SUBSANADO : EstadoDelExpediente.EN_GESTION_COBRANZA;
            if (!cerrado) {
                expedientes.registrarTransicion(
                        dsl,
                        expediente.id(),
                        actual,
                        siguiente,
                        entrada.resolucion(),
                        expediente.montoInvolucrado(),
                        ctx.usuarioId(),
                        false,
                        ahora);
            }
            if (entrada.aceptado()) {
                aFavor.aplicar(dsl, expediente, ResueltoAFavor.Origen.DESCARGO, ctx, ahora);
            }

            outbox.emitir(
                    dsl,
                    EventosDelExpediente.descargoResuelto(
                            descargoId, expediente, entrada.aceptado(), siguiente, diasDeApelacion, ctx));

            return new SalidaResolucion(descargoId, entrada.aceptado() ? "ACEPTADO" : "RECHAZADO", siguiente);
        });
    }

    public record EntradaDeclaracion(
            String codigoExpediente,
            UUID usuarioId,
            UUID participanteId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID obligacionId,
            String tipo,
            String severidad,
            String origenDeteccion,
            Dinero montoInvolucrado,
            int diasMora,
            boolean afectoALaEntrega,
            String tipoDeEvidencia,
            String descripcionDeLaEvidencia,
            String urlDeLaEvidencia,
            String hashDeLaEvidencia) {}

    public record SalidaDeclaracion(
            UUID expedienteId,
            String codigoExpediente,
            String estado,
            OffsetDateTime puedeDescargarHasta,
            boolean esNuevo) {}

    public record EntradaDescargo(UUID expedienteId, String argumento, String evidenciasJson) {}

    public record SalidaDescargo(UUID descargoId, String estado, boolean esNuevo) {}

    public record EntradaResolucion(UUID expedienteId, boolean aceptado, String resolucion) {}

    public record SalidaResolucion(UUID descargoId, String estadoDelDescargo, String estadoDelExpediente) {}
}
