package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S7.M3 · {@code grupos.ciclo_cerrado}: el ULTIMO periodo del grupo se cerro, asi que el ciclo termino. El grupo pasa
 * a {@code FINALIZADO} y, en la misma transaccion, el evento sale por el outbox (regla 98.3.3) con el numero de ciclo,
 * que es lo que {@code transparencia} necesita para otorgar «Grupo perfecto» una vez por ciclo y {@code garantia} para
 * devolver el fondo antes. Pacto: {@code contratos/pactos/grupos-transparencia-ciclo-cerrado.json}.
 *
 * <p><b>Supuesto C1 (a confirmar con Pablo):</b> el modelo no tiene un numero de ciclo: un grupo corre UN ciclo (sus
 * {@code num_periodos} periodos) y despues queda {@code FINALIZADO}; no se reinicia. Por eso {@link #NUMERO_DEL_CICLO} es
 * 1. Si el producto admite que un grupo repita ciclo, el numero tendra que salir de una columna del modelo, no de aca.
 *
 * <p>Idempotente: la precondicion del {@code UPDATE} (estado en curso) deja pasar a cada grupo una
 * sola vez; una segunda vuelta no emite nada.
 */
@Service
public class CierreDelCicloDelGrupo {

    public static final String TIPO = "grupos.ciclo_cerrado";

    /** Supuesto C1: un grupo, un ciclo. */
    static final int NUMERO_DEL_CICLO = 1;

    /** El proceso que cierra los ciclos: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private static final String MOTIVO = "Ultimo periodo cerrado: el ciclo del grupo termino (cierre automatico).";

    private final Datos datos;
    private final CalendarioDelGrupoRepositorio calendario;
    private final TurnoRepositorio turnos;
    private final Reloj reloj;
    private final Outbox outbox;

    public CierreDelCicloDelGrupo(
            Datos datos,
            CalendarioDelGrupoRepositorio calendario,
            TurnoRepositorio turnos,
            Reloj reloj,
            Outbox outbox) {
        this.datos = datos;
        this.calendario = calendario;
        this.turnos = turnos;
        this.reloj = reloj;
        this.outbox = outbox;
    }

    /** Cierra el ciclo de todo grupo cuyo ultimo periodo ya se cerro. Devuelve los grupos cerrados en esta vuelta. */
    @Transactional(timeoutString = "${aportaya.grupos.trabajos.cierre-de-ciclo.timeout-segundos:120}")
    public List<UUID> cerrarLosTerminados(Traza traza) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, traza);
        UUID correlacion = UUID.fromString(traza.id());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            // Primero los periodos que nadie va a cobrar (su dueno se retiro): sin esto el grupo no terminaria.
            turnos.cerrarLosQueNoTienenDueno(dsl, reloj.hoy());
            var cerrados = calendario.cerrarLosCiclosTerminados(dsl);
            for (var cerrado : cerrados) {
                UUID grupo = cerrado.grupoId();
                calendario.registrarCierreDelCiclo(dsl, cerrado, MOTIVO, ahora);
                // Solo identificadores: a quienes avisar que termino. El texto es de notificaciones.
                List<String> avisar = calendario.usuariosVinculados(dsl, grupo).stream()
                        .map(UUID::toString)
                        .toList();
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                TIPO,
                                "grupo",
                                grupo,
                                Map.of(
                                        "grupoId", grupo.toString(),
                                        "ciclo", String.valueOf(NUMERO_DEL_CICLO),
                                        "cerradoEn", ahora.toString(),
                                        "usuarioIds", avisar),
                                correlacion));
            }
            return cerrados.stream().map(c -> c.grupoId()).toList();
        });
    }
}
