package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.auditoria.infraestructura.ErroresDeClienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-189 · Recibe un error de la app, el sitio o el backoffice y lo suma a su grupo.
 *
 * <p>Todo lo que puede crecer tiene tope: pedidos por minuto, grupos nuevos por hora y sesiones por grupo. Pasado un
 * tope se pierde detalle, nunca el total de un error ya conocido: ese solo cuenta en una fila que ya existe.
 */
@Service
public class CU189RegistrarErrorDeCliente {

    static final String RECIBIDOS = "aportaya.errores_cliente.recibidos";
    static final String DESCARTADOS = "aportaya.errores_cliente.descartados";

    private final Datos datos;
    private final ErroresDeClienteRepositorio errores;
    private final Reloj reloj;
    private final MeterRegistry metricas;
    private final TopeDeRecepcion tope;
    private final DescartesRecientes descartes = new DescartesRecientes();
    private final int gruposPorHora;
    private final int sesionesPorGrupo;

    public CU189RegistrarErrorDeCliente(
            Datos datos,
            ErroresDeClienteRepositorio errores,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${auditoria.errores-de-cliente.por-sesion-y-minuto}") int porSesion,
            @Value("${auditoria.errores-de-cliente.por-minuto}") int porMinuto,
            @Value("${auditoria.errores-de-cliente.grupos-nuevos-por-hora}") int gruposPorHora,
            @Value("${auditoria.errores-de-cliente.sesiones-por-grupo}") int sesionesPorGrupo) {
        this.datos = datos;
        this.errores = errores;
        this.reloj = reloj;
        this.metricas = metricas;
        this.tope = new TopeDeRecepcion(porSesion, porMinuto);
        this.gruposPorHora = gruposPorHora;
        this.sesionesPorGrupo = sesionesPorGrupo;
    }

    /** Devuelve el grupo al que se sumo; vacio si se descarto por el tope de grupos nuevos. */
    @Transactional
    public Optional<UUID> registrar(ErrorDeCliente e, ContextoSesion ctx) {
        var rechazo = tope.anotar(e.sesionId(), reloj.ahora());
        if (rechazo.isPresent()) {
            descartado(rechazo.get().motivo());
            throw new LimiteDeUsoExcedido(rechazo.get().espera());
        }
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        String huella = e.huella();
        Optional<UUID> grupo = datos.conContexto(ctx, dsl -> {
            Optional<UUID> suyo = errores.sumar(dsl, huella, e, ahora);
            if (suyo.isEmpty()) {
                if (errores.gruposNuevosDesde(dsl, ahora.minusHours(1), gruposPorHora) >= gruposPorHora) {
                    return Optional.empty();
                }
                suyo = errores.crear(dsl, huella, e, ahora).or(() -> errores.sumar(dsl, huella, e, ahora));
            }
            suyo.ifPresent(id -> errores.sumarSesion(dsl, id, e, ahora, sesionesPorGrupo));
            return suyo;
        });
        if (grupo.isEmpty()) {
            descartado("grupos_nuevos");
        } else {
            metricas.counter(RECIBIDOS, "superficie", e.superficie()).increment(e.veces());
        }
        return grupo;
    }

    /** Borra el detalle por sesion anterior a {@code limite}; el total del grupo queda. */
    @Transactional
    public int olvidar(OffsetDateTime limite, int lote, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> errores.olvidarSesiones(dsl, limite, lote));
    }

    /** Para la pantalla: si es mayor que cero, en la ultima hora puede faltar algun error. */
    public int descartadosEnLaUltimaHora() {
        return descartes.total(reloj.ahora());
    }

    private void descartado(String motivo) {
        descartes.anotar(reloj.ahora());
        metricas.counter(DESCARTADOS, "motivo", motivo).increment();
    }
}
