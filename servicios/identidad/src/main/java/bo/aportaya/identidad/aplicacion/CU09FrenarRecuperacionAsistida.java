package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-09 §4b · la duena frena una recuperacion que no pidio, y las que nadie siguio vencen. */
@Service
public class CU09FrenarRecuperacionAsistida {

    private final Datos datos;
    private final CierreDeRecuperacionesRepositorio pedidos;
    private final AccesoRepositorio accesos;
    private final RetencionPorRecuperacionRepositorio retencion;
    private final RastroDeRecuperacionAsistida rastro;
    private final Reloj reloj;
    private final Duration memoria;
    private final Duration vigencia;

    public CU09FrenarRecuperacionAsistida(
            Datos datos,
            CierreDeRecuperacionesRepositorio pedidos,
            AccesoRepositorio accesos,
            RetencionPorRecuperacionRepositorio retencion,
            RastroDeRecuperacionAsistida rastro,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.memoria-del-freno:P90D}") Duration memoria,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigencia) {
        this.datos = datos;
        this.pedidos = pedidos;
        this.accesos = accesos;
        this.retencion = retencion;
        this.rastro = rastro;
        this.reloj = reloj;
        this.memoria = memoria;
        this.vigencia = vigencia;
    }

    // Como sistema: la fila no es legible para la persona (dice quien la reviso); de aca sale solo la fecha.
    @Transactional
    public Optional<OffsetDateTime> enEspera(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> pedidos.enEspera(dsl, ctx.usuarioId())));
    }

    /** Que paso al frenar: cuantos pedidos se alcanzaron, y si quedaron en manos del equipo en vez de cancelarse. */
    public record Freno(int frenadas, boolean pasoAlEquipo, OffsetDateTime resuelvenAntesDe) {}

    /**
     * Quien tiene una sesion de la cuenta puede cancelar una vez. No se sabe si es la duena o quien se llevo su telefono, asi
     * que la segunda no cancela: la resuelven dos personas que comprueban la identidad en vivo, y desde ahi esta sesion ya
     * no puede tocar el pedido.
     */
    @Transactional
    public Freno frenar(ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    // Primero la persona, como quien pide y confirma el codigo: asi no se traban entre si.
                    accesos.serializarPorUsuario(dsl, ctx.usuarioId());
                    boolean otraVez = pedidos.yaSeUsoElFreno(dsl, ctx.usuarioId(), ahora.minus(memoria));
                    List<UUID> alcanzadas = otraVez
                            ? pedidos.pasarARevisionEnVivo(dsl, ctx.usuarioId(), ahora)
                            : pedidos.frenar(dsl, ctx.usuarioId(), ahora);
                    retencion.cerrarTerminadas(dsl, ahora);
                    alcanzadas.forEach(id -> rastro.registrar(
                            dsl,
                            otraVez
                                    ? RastroDeRecuperacionAsistida.Paso.EN_VIVO
                                    : RastroDeRecuperacionAsistida.Paso.FRENADA,
                            id,
                            ctx.usuarioId(),
                            otraVez
                                    ? "Segundo freno desde una sesion de la cuenta: pasa a comprobacion en vivo"
                                    : "La frenaron desde una sesion abierta de la cuenta",
                            ctx,
                            ahora));
                    boolean alEquipo = otraVez && !alcanzadas.isEmpty();
                    return new Freno(alcanzadas.size(), alEquipo, alEquipo ? ahora.plus(vigencia) : null);
                }));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
