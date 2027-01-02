package bo.aportaya.notificaciones.infraestructura.clientes;

import static bo.aportaya.notificaciones.infraestructura.clientes.LecturaDelPacto.requerido;

import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * D-16 · {@code GET /aportes/obligaciones/abiertas-por-vencimiento?desde=&hasta=&limite=[&despuesDe=&despuesDeId=]}
 * (pacto {@code contratos/pactos/aportes-notificaciones-obligaciones-consulta.json}). Verificado contra un
 * doble ({@code AportesParaAvisosPorHttpTest}). La paginación por cursor (vencimiento, id) es la
 * misma de {@code listarMisObligacionesAbiertas}. Las fechas y el cursor van en la consulta: no son datos de personas.
 */
public final class AportesParaAvisosPorHttp implements AportesParaAvisos {

    private static final Logger BITACORA = LoggerFactory.getLogger(AportesParaAvisosPorHttp.class);
    static final String RUTA = "/aportes/obligaciones/abiertas-por-vencimiento";
    private static final String DESTINO = "aportes";

    private final ClienteDelDueno aportes;

    public AportesParaAvisosPorHttp(ClienteDelDueno aportes) {
        this.aportes = aportes;
    }

    @Override
    public Pagina abiertas(LocalDate desde, LocalDate hasta, Cursor despuesDe, int limite, UUID correlacion) {
        var respuesta = despuesDe == null
                ? aportes.consultar(
                        RUTA + "?desde={desde}&hasta={hasta}&limite={limite}",
                        Respuesta.class,
                        correlacion,
                        desde,
                        hasta,
                        limite)
                : aportes.consultar(
                        RUTA + "?desde={desde}&hasta={hasta}&limite={limite}&despuesDe={f}&despuesDeId={id}",
                        Respuesta.class,
                        correlacion,
                        desde,
                        hasta,
                        limite,
                        despuesDe.vencimiento(),
                        despuesDe.id());
        // 404 sobre una lista no tiene sentido en el pacto: se lee como «no se pudo» y no como «no hay nada».
        return respuesta
                .orElseThrow(() -> new RespuestaFueraDeContrato(DESTINO, "404 en una consulta de lista"))
                .aPagina(desde, hasta, limite);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ObligacionLeida(
            UUID obligacionId,
            UUID grupoId,
            UUID participanteId,
            LecturaDelPacto.Importe saldoPendiente,
            LocalDate fechaLimitePago) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(List<ObligacionLeida> obligaciones, LocalDate proximoDespuesDe, UUID proximoDespuesDeId) {

        Pagina aPagina(LocalDate desde, LocalDate hasta, int limite) {
            var leidas = requerido(obligaciones, DESTINO, "obligaciones");
            if (leidas.size() > limite) {
                throw new RespuestaFueraDeContrato(DESTINO, "mas obligaciones que el limite");
            }
            var lista = new ArrayList<Obligacion>();
            int ilegibles = 0;
            for (var o : leidas) {
                try {
                    lista.add(aObligacion(o, desde, hasta));
                } catch (RespuestaFueraDeContrato mala) {
                    // Solo el identificador y que campo no cumple: ni importes ni personas.
                    BITACORA.warn(
                            "recordatorios: cuota {} ilegible ({})",
                            o == null ? null : o.obligacionId(),
                            mala.getMessage());
                    ilegibles++;
                }
            }
            if ((proximoDespuesDe == null) != (proximoDespuesDeId == null)) {
                throw new RespuestaFueraDeContrato(DESTINO, "cursor incompleto");
            }
            return new Pagina(
                    lista,
                    proximoDespuesDe == null ? null : new Cursor(proximoDespuesDe, proximoDespuesDeId),
                    ilegibles);
        }

        private static Obligacion aObligacion(ObligacionLeida o, LocalDate desde, LocalDate hasta) {
            requerido(o, DESTINO, "obligaciones[]");
            var importe = LecturaDelPacto.importe(o.saldoPendiente(), DESTINO, "saldoPendiente");
            LocalDate vence = requerido(o.fechaLimitePago(), DESTINO, "fechaLimitePago");
            if (vence.isBefore(desde) || vence.isAfter(hasta)) {
                throw new RespuestaFueraDeContrato(DESTINO, "obligacion fuera del rango pedido");
            }
            return new Obligacion(
                    requerido(o.obligacionId(), DESTINO, "obligacionId"),
                    requerido(o.grupoId(), DESTINO, "grupoId"),
                    requerido(o.participanteId(), DESTINO, "participanteId"),
                    importe.monto(),
                    importe.moneda(),
                    vence);
        }
    }
}
