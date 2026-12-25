package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 173 · las alarmas criticas llegan por correo a los superusuarios de sistemas. Aca se decide a quien; el correo
 * lo manda {@code notificaciones}, que conoce la casilla comprobada de cada persona. Viajan identificadores, codigos y
 * situaciones: ningun importe, nombre ni correo.
 *
 * <p>La clave de idempotencia se registra en la misma transaccion que el pedido: repetirla no manda otro correo, y con otras
 * alarmas se rechaza. El tope por dia es propio y se cuenta en correos (personas por pedido), asi una alarma que va y viene
 * no agota el correo de todos.
 */
@Service
public class AvisarASuperusuarios {

    /** Quienes pueden hacer algo con una alarma del sistema. */
    static final List<String> ROLES = List.of("SUPER_ADMIN", "ADMIN_PLATAFORMA", "SYSTEMS_ADMIN");

    public static final String TIPO_DEL_EVENTO = "identidad.aviso_a_superusuarios_solicitado";
    static final String OPERACION_DEL_TOPE = "AVISO_SUPERUSUARIOS";
    private static final String CONSUMIDOR = "identidad.aviso_a_superusuarios";

    /** Lo que {@code notificaciones} admite en un evento; con mas personas se parte en varios. */
    static final int PERSONAS_POR_EVENTO = 50;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** @param prueba la pidio alguien para ver si llega: el correo lo dice */
    public record Alarma(String codigo, String situacion, boolean prueba) {}

    private final Datos datos;
    private final GobiernoDeAccesosRepositorio gobierno;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int correosPorDia;
    private final Consumidos consumidos = new Consumidos("identidad");

    public AvisarASuperusuarios(
            Datos datos,
            GobiernoDeAccesosRepositorio gobierno,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.identidad.aviso-superusuarios.correos-por-dia:40}") int correosPorDia) {
        if (correosPorDia < 1) {
            throw new IllegalStateException(
                    "aportaya.identidad.aviso-superusuarios.correos-por-dia tiene que ser >= 1");
        }
        this.datos = datos;
        this.gobierno = gobierno;
        this.outbox = outbox;
        this.reloj = reloj;
        this.correosPorDia = correosPorDia;
    }

    /** @return a cuantas personas se les manda */
    @Transactional
    public int avisar(UUID pedidoId, List<Alarma> alarmas, ContextoSesion ctx) {
        int personas = mandar(pedidoId, alarmas, ctx, true);
        if (personas == 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 19), "No hay ningun superusuario activo a quien mandarle el aviso.");
        }
        return personas;
    }

    /**
     * El mismo aviso, pedido por un evento y no por una cuenta: no hay a quien contestarle, asi que sin superusuarios devuelve
     * cero. No gasta el tope de los pedidos; el cupo de correos de {@code notificaciones} rige igual.
     */
    @Transactional
    public int avisarPorEvento(UUID eventoId, List<Alarma> alarmas, ContextoSesion sistema) {
        return mandar(eventoId, alarmas, sistema, false);
    }

    private int mandar(UUID pedidoId, List<Alarma> alarmas, ContextoSesion ctx, boolean conTope) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // La cuenta del evaluador no ve los roles de nadie: a quien se avisa lo resuelve el sistema.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    Set<UUID> personas = new LinkedHashSet<>();
                    ROLES.forEach(rol -> personas.addAll(gobierno.titularesVigentesDelRol(dsl, rol, ahora)));
                    if (personas.isEmpty()) {
                        return 0;
                    }
                    var lista = comoLista(alarmas);
                    if (!consumidos.registrar(dsl, pedidoId, CONSUMIDOR)) {
                        exigirLasMismas(dsl, pedidoId, lista);
                        return personas.size();
                    }
                    if (conTope) {
                        contar(dsl, ctx.usuarioId(), personas.size(), ahora);
                    }
                    emitir(
                            dsl,
                            pedidoId,
                            List.copyOf(personas),
                            lista,
                            UUID.fromString(ctx.traza().id()));
                    return personas.size();
                }));
    }

    private void emitir(
            DSLContext dsl, UUID pedidoId, List<UUID> personas, List<Map<String, Object>> alarmas, UUID correlacion) {
        for (int desde = 0; desde < personas.size(); desde += PERSONAS_POR_EVENTO) {
            var tanda = personas.subList(desde, Math.min(desde + PERSONAS_POR_EVENTO, personas.size()));
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            TIPO_DEL_EVENTO,
                            "alarma",
                            pedidoId,
                            Map.of(
                                    "version",
                                    "1",
                                    "destinatarios",
                                    tanda.stream().map(UUID::toString).toList(),
                                    "alarmas",
                                    alarmas),
                            correlacion));
        }
    }

    /** Contestar «aceptado» a otras alarmas con una clave ya usada seria decir que se avisaron. */
    private static void exigirLasMismas(DSLContext dsl, UUID pedidoId, List<Map<String, Object>> alarmas) {
        String esperadas = enJson(alarmas);
        boolean otras = !dsl.fetch(
                        """
                        SELECT 1 FROM identidad.evento_dominio
                         WHERE tipo = ? AND agregado_id = ? AND payload -> 'alarmas' <> ?::jsonb
                         LIMIT 1
                        """,
                        TIPO_DEL_EVENTO,
                        pedidoId,
                        esperadas)
                .isEmpty();
        if (otras) {
            throw new ErrorDeNegocio(CodigoError.de(8, 20), "Esa clave ya se uso para avisar de otras alarmas.");
        }
    }

    private static String enJson(List<Map<String, Object>> alarmas) {
        try {
            return JSON.writeValueAsString(alarmas);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    private static List<Map<String, Object>> comoLista(List<Alarma> alarmas) {
        List<Map<String, Object>> lista = new ArrayList<>();
        alarmas.stream()
                .distinct()
                .forEach(
                        a -> lista.add(Map.of("codigo", a.codigo(), "situacion", a.situacion(), "prueba", a.prueba())));
        return lista;
    }

    /**
     * El tope va en la escritura: dos pedidos a la vez no lo pasan. El primero del dia entra siempre, aunque haya mas
     * superusuarios que correos: nunca puede quedar un dia entero sin poder avisar.
     */
    private void contar(DSLContext dsl, UUID quien, int correos, OffsetDateTime ahora) {
        var contada = dsl.fetchOne(
                """
                INSERT INTO identidad.tope_de_consulta (usuario_id, operacion, ventana_desde, cantidad)
                VALUES (?, ?, date_trunc('day', ?::timestamptz, 'UTC'), ?)
                ON CONFLICT (usuario_id, operacion, ventana_desde)
                DO UPDATE SET cantidad = identidad.tope_de_consulta.cantidad + excluded.cantidad
                WHERE identidad.tope_de_consulta.cantidad + excluded.cantidad <= ?
                RETURNING cantidad
                """,
                quien,
                OPERACION_DEL_TOPE,
                ahora,
                correos,
                correosPorDia);
        if (contada == null) {
            throw new LimiteDeUsoExcedido(
                    Duration.between(ahora, ahora.truncatedTo(ChronoUnit.DAYS).plusDays(1)));
        }
    }
}
