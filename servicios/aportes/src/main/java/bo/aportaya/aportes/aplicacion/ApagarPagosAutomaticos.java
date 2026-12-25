package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quien encendio el pago automatico cree que su cuota se paga sola. Mientras no este conectado no se cobra ninguna, y esa
 * persona puede caer en mora sin enterarse: se le apaga y se le avisa.
 *
 * <p>Un aviso por persona: el {@code UPDATE} solo encuentra las encendidas, y el apagado, el rastro y el evento van en la misma
 * transaccion. Quedan en la bitacora ({@code docs/operacion/pago-automatico-apagado.md}). No toca cuotas ni importes.
 */
@Service
public class ApagarPagosAutomaticos {

    static final String TIPO = "aportes.pago_automatico_apagado";

    private static final String MOTIVO = "NO_DISPONIBLE";

    private final Datos datos;
    private final PagoAutomaticoRepositorio repositorio;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final Reloj reloj;

    public ApagarPagosAutomaticos(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            AuditoriaRepositorio auditoria,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** A cuantas personas se lo apago esta corrida. */
    @Transactional
    public int correr(ContextoSesion ctx) {
        UUID correlacion = UUID.fromString(ctx.traza().id());
        return datos.conContexto(ctx, dsl -> {
            var apagadas = repositorio.apagarTodas(dsl);
            for (var a : apagadas) {
                auditoria.registrar(
                        dsl,
                        "preferencia_pago_automatico",
                        a.participanteId(),
                        "CAMBIO_ESTADO",
                        null,
                        "SISTEMA",
                        correlacion,
                        "{\"activo\":true}",
                        "{\"activo\":false,\"motivo\":\"" + MOTIVO + "\"}",
                        "El pago automatico no esta conectado: no cobraba ninguna cuota",
                        reloj.ahora().atOffset(ZoneOffset.UTC));
                Map<String, Object> carga = new LinkedHashMap<>();
                carga.put("participanteId", a.participanteId().toString());
                if (a.grupoId() != null) {
                    carga.put("grupoId", a.grupoId().toString());
                }
                if (a.usuarioId() != null) {
                    carga.put("usuarioId", a.usuarioId().toString());
                }
                carga.put("motivo", MOTIVO);
                outbox.emitir(
                        dsl,
                        new EventoDominio(TIPO, "preferencia_pago_automatico", a.participanteId(), carga, correlacion));
            }
            return apagadas.size();
        });
    }
}
