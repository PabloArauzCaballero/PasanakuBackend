package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Entrada;
import bo.aportaya.entregas.dominio.FirmaDelAvisoDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * D35 · el ACH interbancario SIMULADO (regla 65): el doble del banco que ordena la transferencia, para dev y TEST.
 * <b>No es el banco</b>: el adaptador real no existe hasta firmar el contrato (Ley 393, arts. 371 y 373), y todo resultado
 * obtenido contra este doble cuenta como «verificado contra un doble», nunca como integracion real.
 *
 * <p>Hace lo que haria el banco: toma las ordenes de SU proveedor que esperan desenlace y contesta con un aviso FIRMADO
 * (el mismo canal y la misma firma que el proveedor real: {@link CU28RecibirAvisoDelProveedor}); no escribe en la orden.
 * Tres niveles, elegidos por el importe como en los demas dobles del proyecto ({@code ProveedorDeRetiroLocal}):
 *
 * <ul>
 *   <li><b>Acreditado</b>: cualquier otro importe; contesta tras {@code demora}.
 *   <li><b>Demora y duplicado</b>: {@code 111.11} contesta recien tras cuatro veces la demora (la orden espera, sigue
 *       viva y no se emite otra); {@code 222.22} contesta el MISMO aviso dos veces (mismo {@code eventoId}): el efecto
 *       ocurre una vez.
 *   <li><b>Rechazado</b>: {@code 666.66}, con {@code CUENTA_CERRADA} (definitivo: la orden queda RECHAZADA y la entrega
 *       vuelve a esperar una cuenta apta).
 * </ul>
 *
 * <p>{@code @Profile({"local","test"})}: en {@code production} el bean no existe, y {@link GuardiaDelDesembolsoSimulado}
 * hace que el proceso no levante si alguien lo pide.
 */
@Component
@Profile({"local", "test"})
// Contesta por CU-28, que solo existe con el proveedor encendido: sin el, el banco simulado tampoco existe.
@ConditionalOnProperty(
        name = {"aportaya.proveedor-desembolso.ach-simulado.habilitado", "aportaya.proveedor-desembolso.habilitado"},
        havingValue = "true")
public class AchInterbancariaSimulada {

    private static final Logger BITACORA = LoggerFactory.getLogger(AchInterbancariaSimulada.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID PROCESO =
            UUID.nameUUIDFromBytes("ach-interbancaria-simulada".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    private final Datos datos;
    private final TransactionOperations transaccion;
    private final DesembolsoRepositorio desembolsos;
    private final CU28RecibirAvisoDelProveedor aviso;
    private final ProveedorDeDesembolso proveedor;
    private final Reloj reloj;
    private final UUID proveedorId;
    private final Duration demora;
    private final BigDecimal importeQueRechaza;
    private final BigDecimal importeQueDemora;
    private final BigDecimal importeQueDuplica;

    public AchInterbancariaSimulada(
            Datos datos,
            TransactionOperations transaccion,
            DesembolsoRepositorio desembolsos,
            CU28RecibirAvisoDelProveedor aviso,
            ProveedorDeDesembolso proveedor,
            Reloj reloj,
            @Value("${aportaya.entrega-automatica.proveedor-desembolso-id}") UUID proveedorId,
            @Value("${aportaya.proveedor-desembolso.ach-simulado.demora}") Duration demora,
            @Value("${aportaya.proveedor-desembolso.ach-simulado.importe-rechazo}") BigDecimal importeQueRechaza,
            @Value("${aportaya.proveedor-desembolso.ach-simulado.importe-demora}") BigDecimal importeQueDemora,
            @Value("${aportaya.proveedor-desembolso.ach-simulado.importe-duplicado}") BigDecimal importeQueDuplica) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.desembolsos = desembolsos;
        this.aviso = aviso;
        this.proveedor = proveedor;
        this.reloj = reloj;
        this.proveedorId = proveedorId;
        this.demora = demora;
        this.importeQueRechaza = importeQueRechaza;
        this.importeQueDemora = importeQueDemora;
        this.importeQueDuplica = importeQueDuplica;
    }

    /** El barrido del banco simulado; cuantas ordenes contesto. Idempotente: una orden ya cerrada no vuelve a salir. */
    @Scheduled(fixedDelayString = "${aportaya.proveedor-desembolso.ach-simulado.intervalo}")
    public int contestar() {
        var ahora = reloj.ahora();
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        var ordenes = transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> desembolsos.esperandoAviso(
                        dsl,
                        proveedorId,
                        ahora.atOffset(java.time.ZoneOffset.UTC).minus(demora),
                        50)));
        int contestadas = 0;
        for (var esperando : ordenes) {
            var orden = esperando.orden();
            // La demora larga: el banco tarda cuatro veces lo normal. Antes de eso la orden simplemente sigue
            // esperando.
            if (orden.monto().monto().compareTo(importeQueDemora) == 0
                    && esperando
                            .creadaEn()
                            .toInstant()
                            .plus(demora.multipliedBy(4))
                            .isAfter(ahora)) {
                continue;
            }
            contestadas += contestarUna(orden, ahora) ? 1 : 0;
        }
        return contestadas;
    }

    private boolean contestarUna(DesembolsoRepositorio.Orden orden, java.time.Instant ahora) {
        var importe = orden.monto().monto();
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        // Determinista por orden: el mismo hecho tiene el mismo eventoId, asi el duplicado es de verdad un duplicado.
        cuerpo.put("eventoId", "ach-sim-" + orden.id());
        cuerpo.put("ordenId", orden.id().toString());
        if (importe.compareTo(importeQueRechaza) == 0) {
            cuerpo.put("exitoso", false);
            cuerpo.put("codigoError", "CUENTA_CERRADA");
            cuerpo.put("mensaje", "ACH simulado: la cuenta destino esta cerrada");
        } else {
            cuerpo.put("exitoso", true);
            cuerpo.put("referencia", "ACH-SIM-" + orden.id().toString().substring(0, 8));
            cuerpo.put("monto", orden.monto().monto().toPlainString());
            cuerpo.put("moneda", orden.monto().moneda().name());
        }
        String cuerpoCrudo;
        try {
            cuerpoCrudo = JSON.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo armar el aviso del ACH simulado", e);
        }
        String secreto = proveedor.secretoDeFirma().orElseThrow();
        String timestamp = Long.toString(ahora.getEpochSecond());
        String firma = FirmaDelAvisoDeDesembolso.firmar(timestamp, cuerpoCrudo, secreto);
        var entrada = new Entrada(timestamp, cuerpoCrudo, firma);
        var salida = aviso.recibir(entrada);
        if (importe.compareTo(importeQueDuplica) == 0) {
            // El banco reintenta el mismo aviso: la orden ya esta cerrada, el efecto no se repite.
            aviso.recibir(entrada);
        }
        BITACORA.info("ACH simulado: orden={} resultado={}", orden.id(), salida.resultado());
        return true;
    }
}
