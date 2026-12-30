package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.LoQueSeConserva;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.auditoria.dominio.TipoDeSolicitud;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.PoliticaRetencionRepositorio;
import bo.aportaya.auditoria.infraestructura.SolicitudDatosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.PlazoHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-07 · Ejercer derechos sobre datos personales: abrir el pedido y seguirlo. Lo contesta {@link AtenderDerechosDeDatos}.
 *
 * <p>Pedir no resuelve nada: toda solicitud queda abierta hasta que la atiende una persona. Borrar tampoco se promete aca, porque
 * hay informacion que la ley obliga a conservar; lo que se conserva y por que se le dice a la persona antes de pedir.
 *
 * <p>El plazo se calcula al abrir y **se guarda** (invariante 8): recalcularlo al consultar lo haria moverse solo. Es un
 * compromiso de AportaYa; no cita una norma hasta que Legal la confirme.
 */
@Service
public class CU07EjercerDerechos {

    static final CodigoError YA_HAY_UNA_ABIERTA = CodigoError.de(7, 4);
    private static final int ULTIMAS = 50;

    private final Datos datos;
    private final SolicitudDatosRepositorio solicitudes;
    private final PoliticaRetencionRepositorio politicas;
    private final BitacoraRepositorio bitacora;
    private final Outbox outbox;
    private final Reloj reloj;
    private final CalendarioHabil calendario;
    private final int diasDePlazo;

    public CU07EjercerDerechos(
            Datos datos,
            SolicitudDatosRepositorio solicitudes,
            PoliticaRetencionRepositorio politicas,
            BitacoraRepositorio bitacora,
            Outbox outbox,
            Reloj reloj,
            CalendarioHabil calendario,
            @Value("${auditoria.derechos.dias-habiles-de-respuesta:15}") int diasDePlazo) {
        this.datos = datos;
        this.solicitudes = solicitudes;
        this.politicas = politicas;
        this.bitacora = bitacora;
        this.outbox = outbox;
        this.reloj = reloj;
        this.calendario = calendario;
        this.diasDePlazo = diasDePlazo;
    }

    /** Pide para {@code entrada.usuarioId()}: la propia persona, o quien atiende si el pedido llego por otro canal. */
    @Transactional
    public SolicitudDeDatos ejecutar(EntradaDerechos entrada, UUID clave, ContextoSesion ctx) {
        TipoDeSolicitud tipo = TipoDeSolicitud.de(entrada.tipo());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        LocalDate hoy = ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate();
        OffsetDateTime limite = PlazoHabil.sumar(hoy, diasDePlazo, calendario)
                .atTime(LocalTime.of(23, 59, 59))
                .atZone(Reloj.ZONA)
                .toOffsetDateTime();
        var nueva = new SolicitudDeDatos(
                UUID.randomUUID(),
                entrada.usuarioId(),
                tipo.name(),
                entrada.descripcion().strip(),
                SolicitudDeDatos.RECIBIDA,
                limite,
                ahora,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                entrada.ultimaActividad(),
                Optional.empty());
        // La persona lee sus pedidos, pero no los escribe: el alta corre como sistema, con el titular ya resuelto del
        // token.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var repetida = solicitudes.porClave(dsl, clave);
                    if (repetida.isPresent()) {
                        return laMisma(repetida.get(), nueva);
                    }
                    if (!solicitudes.abrir(dsl, nueva, clave)) {
                        return solicitudes
                                .porClave(dsl, clave)
                                .map(otra -> laMisma(otra, nueva))
                                .orElseThrow(() -> new ErrorDeNegocio(
                                        YA_HAY_UNA_ABIERTA,
                                        "Ya hay un pedido abierto de ese derecho: se atiende ese."));
                    }
                    if (!ctx.usuarioId().equals(nueva.titularId())) {
                        RastroDeDerechos.cargaAjena(bitacora, dsl, nueva, ctx, ahora);
                    }
                    outbox.emitir(
                            dsl,
                            new EventoDominio(
                                    "auditoria.derecho_solicitado",
                                    "solicitud_datos_personales",
                                    nueva.id(),
                                    Map.of("usuarioId", nueva.titularId().toString(), "derecho", tipo.name()),
                                    UUID.fromString(ctx.traza().id())));
                    return nueva;
                }));
    }

    /** Los pedidos de quien tiene la sesion, y lo que la ley obliga a conservar aunque pida borrar. */
    @Transactional(readOnly = true)
    public MisDerechos mios(ContextoSesion ctx) {
        LocalDate hoy = reloj.ahora().atZone(Reloj.ZONA).toLocalDate();
        return datos.conContexto(
                ctx,
                dsl -> new MisDerechos(
                        diasDePlazo,
                        solicitudes.delTitular(dsl, ctx.usuarioId(), ULTIMAS),
                        LoQueSeConserva.de(politicas.vigentes(dsl, hoy))));
    }

    private static SolicitudDeDatos laMisma(SolicitudDeDatos previa, SolicitudDeDatos nueva) {
        if (!previa.titularId().equals(nueva.titularId())
                || !previa.tipo().equals(nueva.tipo())
                || !previa.descripcion().equals(nueva.descripcion())) {
            throw new ErrorDeNegocio(YA_HAY_UNA_ABIERTA, "Esa clave ya identifica otro pedido.");
        }
        return previa;
    }

    /** @param ultimaActividad desde cuando corre la conservacion; la completa quien atiende, si ya la sabe */
    public record EntradaDerechos(
            UUID usuarioId, String tipo, String descripcion, Optional<LocalDate> ultimaActividad) {}

    public record MisDerechos(int diasDePlazo, List<SolicitudDeDatos> pedidos, List<LoQueSeConserva> seConserva) {}
}
