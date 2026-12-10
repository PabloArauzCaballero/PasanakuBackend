package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * El evento {@code aportes.aporte_cobrado} de {@link CU21CobrarAporte}, armado en un solo lugar (pacto
 * {@code contratos/pactos/aportes-nucleo-financiero-aporte-cobrado.json}). Los campos se SUMAN con el tiempo y los
 * consumidores previos ignoran los que no conocen: ninguno se quita ni cambia de sentido (regla 98.1.3).
 */
final class AvisoDeAporteCobrado {

    static final String TIPO = "aportes.aporte_cobrado";

    private AvisoDeAporteCobrado() {}

    static EventoDominio de(
            UUID pagoId,
            Obligacion obligacion,
            CU21CobrarAporte.EntradaCobro entrada,
            String estadoNuevo,
            ContextoSesion ctx) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("pagoId", pagoId.toString());
        carga.put("grupoId", obligacion.grupoId().toString());
        // Sin el participante, cumplimiento no puede registrar a nombre de quien se supero el umbral (R-UIF-02): el
        // control queda apagado sin que se note.
        carga.put("participanteId", obligacion.participanteId().toString());
        carga.put("monto", entrada.monto().toString());
        carga.put("estado", estadoNuevo);
        // Carril I: lo que nucleo-financiero necesita para mover el dinero SIN adivinar. `monto` nunca viaja sin moneda
        // (regla 91.1.2). `usuarioId` es quien paga: el controlador ya comprobo que es el titular de la obligacion
        // (AP-CU21-06), y `participanteId` es el de `grupos`, no una billetera. Es tambien el destinatario del aviso
        // (D-5).
        carga.put("obligacionId", obligacion.id().toString());
        carga.put("moneda", entrada.monto().moneda().name());
        carga.put("canal", entrada.canal());
        carga.put("usuarioId", ctx.usuarioId().toString());
        // El tipo rotula el movimiento: un RECARGO_MORA historico (H2.S1.M9 retiro el recargo que nacia aca) se asienta
        // con su propio tipo de transaccion, para que el tablero de intereses por mora lo siga contando.
        carga.put("tipo", obligacion.tipo());
        // B-58 (pacto v2): lo que el aviso del cobro le muestra a la persona. Vienen de grupos (dueno del dato) en la
        // admisibilidad que se consulta antes de todo cobro; sin ellos (grupos anterior) el evento sale como en v1.
        entrada.rotulo().ifPresent(r -> {
            carga.put("grupoNombre", r.grupoNombre());
            carga.put("periodoNumero", r.periodoNumero());
        });
        return new EventoDominio(
                TIPO,
                "obligacion_aporte",
                obligacion.id(),
                Map.copyOf(carga),
                UUID.fromString(ctx.traza().id()));
    }
}
