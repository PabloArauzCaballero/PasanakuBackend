package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.FraccionamientoDeOperaciones;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio.ReglaActiva;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S5.M3 · La deteccion UIF, disparada por las operaciones reales (L4 FLUJO-FALTANTE-117/118/123): hasta aca las alertas
 * solo las creaban las pruebas y los reportes salian en cero. Por cada operacion observada evalua las reglas ACTIVAS de
 * tipo {@code acumulado} (fraccionamiento) y levanta una alerta ABIERTA por regla; desde ahi sigue el camino que ya
 * existe: CU-44 abre el caso y, si se decide REPORTAR, se enlaza el ROS.
 *
 * <p>Rige el deber de reserva: no se emite ningun aviso hacia afuera ni hacia el titular. Los umbrales de las reglas
 * viven en {@code regla_monitoreo_lft} (dato, con fuente normativa y aprobacion): aca no hay ninguno (regla 97.5.4).
 * Idempotente por evento y por (regla, operacion). Si el historial no se pudo leer NO se marca el evento como consumido:
 * se reintenta, nunca se asume que no hay patron.
 */
@Service
public class DetectarOperacionInusual {

    static final String CONSUMIDOR = "cumplimiento.deteccion-de-operacion-inusual";
    static final String TIPO_ACUMULADO = "acumulado";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000c5");
    private static final ObjectMapper JSON = new ObjectMapper();

    public enum Resultado {
        SIN_ALERTA,
        ALERTAS_LEVANTADAS,
        SIN_HISTORIAL,
        DUPLICADO
    }

    /** Una operacion ya clasificada por su dueno: identificadores, monto en USD con su tipo de cambio aplicado y cuando. */
    public record OperacionObservada(
            UUID eventoId,
            UUID correlationId,
            UUID usuarioId,
            UUID operacionId,
            BigDecimal montoUsd,
            OffsetDateTime ocurridaEn) {}

    public record Salida(Resultado resultado, List<UUID> alertas) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final MonitoreoLftRepositorio monitoreo;
    private final org.springframework.beans.factory.ObjectProvider<HistorialDeOperaciones> historial;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("cumplimiento");

    public DetectarOperacionInusual(
            Datos datos,
            TransactionTemplate transaccion,
            MonitoreoLftRepositorio monitoreo,
            org.springframework.beans.factory.ObjectProvider<HistorialDeOperaciones> historial,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.monitoreo = monitoreo;
        this.historial = historial;
        this.reloj = reloj;
    }

    public Salida procesar(OperacionObservada op) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(op.correlationId().toString()));
        List<ReglaActiva> reglas = transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> monitoreo.reglasActivasDeTipo(dsl, TIPO_ACUMULADO)));

        // El historial se pregunta FUERA de la transaccion (llamada remota): una regla a la vez, segun su ventana.
        record Hallado(ReglaActiva regla, FraccionamientoDeOperaciones.Hallazgo hallazgo, int dias) {}
        List<Hallado> hallados = new ArrayList<>();
        for (ReglaActiva regla : reglas) {
            Optional<Integer> dias = FraccionamientoDeOperaciones.diasDeLaVentana(regla.ventana());
            JsonNode expresion = leer(regla.expresionJson());
            if (dias.isEmpty() || expresion == null) {
                continue; // una regla que no se entiende no se evalua: no se inventa su lectura
            }
            // Sin adaptador del dueno (todavia no existe) o sin respuesta: no se decide, se reintenta.
            var fuente = historial.getIfAvailable();
            Optional<List<BigDecimal>> previos;
            try {
                previos = fuente == null
                        ? Optional.empty()
                        : fuente.montosUsd(
                                op.usuarioId(),
                                FraccionamientoDeOperaciones.inicioDeLaVentana(op.ocurridaEn(), dias.get()),
                                op.ocurridaEn(),
                                op.operacionId());
            } catch (RuntimeException caido) {
                previos = Optional.empty();
            }
            if (previos.isEmpty()) {
                return new Salida(Resultado.SIN_HISTORIAL, List.of());
            }
            List<BigDecimal> montos = new ArrayList<>(previos.get());
            montos.add(op.montoUsd());
            int minimo = expresion.hasNonNull("minimo_operaciones")
                    ? expresion.get("minimo_operaciones").asInt()
                    : regla.umbralCantidad() == null ? 0 : regla.umbralCantidad();
            BigDecimal porcentaje = expresion.hasNonNull("porcentaje_del_umbral")
                    ? expresion.get("porcentaje_del_umbral").decimalValue()
                    : BigDecimal.ZERO;
            FraccionamientoDeOperaciones.evaluar(montos, regla.umbralMonto(), minimo, porcentaje)
                    .ifPresent(h -> hallados.add(new Hallado(regla, h, dias.get())));
        }

        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, op.eventoId(), CONSUMIDOR)) {
                return new Salida(Resultado.DUPLICADO, List.of());
            }
            List<UUID> alertas = new ArrayList<>();
            for (Hallado h : hallados) {
                if (monitoreo.existeAlerta(dsl, h.regla().id(), op.operacionId())) {
                    continue;
                }
                String detalle = "{\"patron\":\"fraccionamiento\",\"regla\":\""
                        + h.regla().codigo()
                        + "\",\"operacionId\":\"" + op.operacionId() + "\",\"operaciones\":"
                        + h.hallazgo().operaciones() + ",\"ventanaDias\":" + h.dias() + "}";
                alertas.add(monitoreo.levantarAlerta(
                        dsl,
                        h.regla().id(),
                        op.usuarioId(),
                        null,
                        h.hallazgo().suma(),
                        detalle,
                        h.regla().severidad(),
                        ahora));
            }
            return new Salida(
                    alertas.isEmpty() ? Resultado.SIN_ALERTA : Resultado.ALERTAS_LEVANTADAS, List.copyOf(alertas));
        }));
    }

    private static JsonNode leer(String json) {
        try {
            return JSON.readTree(json);
        } catch (Exception ilegible) {
            return null;
        }
    }
}
