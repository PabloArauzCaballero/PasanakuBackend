package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio.Retirado;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio.Terminado;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio.TurnoCobrado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-215 · cuando un grupo termina, {@code grupos.reparto_del_cierre} le dice a {@code nucleo-financiero} quien cobro con que
 * entrega, cuanto era la bolsa completa y quien se retiro. No dice cuanto salio ni cuanto aporto cada uno: eso lo lee el dueño
 * del libro (regla 91.1.5).
 *
 * <p>Sale una vez por grupo, por el outbox; y otra si despues el banco devuelve una entrega que no se hace de nuevo. Que sea una
 * sola depende del candado: el del trabajo ({@code grupos-reparto-del-cierre}) y la fila del grupo tomada hasta confirmar. Ninguna
 * restriccion de la base lo impide. Si igual saliera repetido no se mueve plata: quien lo recibe suma solo lo que no sabia.
 */
@Service
public class AvisarRepartoDelCierre {

    static final String TIPO = "grupos.reparto_del_cierre";

    /** El proceso que avisa: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000c4");

    private final Datos datos;
    private final RepartoDelGrupoRepositorio repartos;
    private final Outbox outbox;

    public AvisarRepartoDelCierre(Datos datos, RepartoDelGrupoRepositorio repartos, Outbox outbox) {
        this.datos = datos;
        this.repartos = repartos;
        this.outbox = outbox;
    }

    /** Sin nada que volver a mandar. */
    public static final OffsetDateTime NADA = OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    /**
     * {@code reemitirDesde}: vuelve a mandar los avisos con {@code sinNuevaEntrega} anteriores a ese momento, una sola vez mientras
     * valga ese mismo candado, para cuando los recibio un {@code nucleo-financiero} que no leia ese campo. Uno futuro espera a que
     * llegue: si no, los mandaria en cada vuelta.
     *
     * @return cuantos grupos se avisaron en esta vuelta.
     */
    @Transactional
    public int avisar(int limite, OffsetDateTime reemitirDesde, Traza traza) {
        OffsetDateTime desde = reemitirDesde.isAfter(OffsetDateTime.now()) ? NADA : reemitirDesde;
        UUID correlacion = UUID.fromString(traza.id());
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), dsl -> {
            List<Terminado> terminados = repartos.sinAvisar(dsl, TIPO, desde, limite);
            for (Terminado g : terminados) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                TIPO,
                                "grupo",
                                g.grupoId(),
                                Map.of(
                                        "grupoId", g.grupoId().toString(),
                                        "moneda", g.moneda(),
                                        "bolsa", importe(g.bolsa()),
                                        "turnos",
                                                repartos.cobrados(dsl, g.grupoId()).stream()
                                                        .map(AvisarRepartoDelCierre::turno)
                                                        .toList(),
                                        "retirados",
                                                repartos.retirados(dsl, g.grupoId()).stream()
                                                        .map(AvisarRepartoDelCierre::retirado)
                                                        .toList(),
                                        "sinNuevaEntrega",
                                                repartos.sinNuevaEntrega(dsl, g.grupoId()).stream()
                                                        .map(UUID::toString)
                                                        .toList()),
                                correlacion));
            }
            return terminados.size();
        });
    }

    /** Cuantos grupos terminados no se pueden repartir solos porque falta de que entrega fue algun turno. */
    @Transactional(readOnly = true)
    public int sinDatoDeEntrega(Traza traza) {
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), repartos::sinDatoDeEntrega);
    }

    /** Cuantos grupos esperan que una persona diga si quien se retiro ya habia cobrado. */
    @Transactional(readOnly = true)
    public int sinSaberDeQuien(Traza traza) {
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), repartos::sinSaberDeQuien);
    }

    private static Map<String, Object> turno(TurnoCobrado t) {
        return Map.of(
                "turnoId", t.turnoId().toString(),
                "numero", t.numero(),
                "entregaId", t.entregaId().toString(),
                "participanteId", t.participanteId().toString(),
                "usuarioId", t.usuarioId().toString());
    }

    /** Sin {@code deuda} (retiros de antes), nucleo-financiero usa {@code maximo} como tope. */
    private static Map<String, Object> retirado(Retirado r) {
        var campos = new java.util.LinkedHashMap<String, Object>();
        campos.put("solicitudId", r.solicitudId().toString());
        campos.put("participanteId", r.participanteId().toString());
        campos.put("usuarioId", r.usuarioId().toString());
        campos.put("maximo", importe(r.maximo()));
        r.deuda().ifPresent(d -> campos.put("deuda", importe(d)));
        return campos;
    }

    private static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
