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
 * <p>La clave de idempotencia se registra en la misma transaccion que el pedido: repetirla no manda otro correo. El tope por
 * dia es propio, asi una alarma que va y viene no agota el correo de todos.
 */
@Service
public class AvisarASuperusuarios {

    /** Quienes pueden hacer algo con una alarma del sistema. */
    static final List<String> ROLES = List.of("SUPER_ADMIN", "ADMIN_PLATAFORMA", "SYSTEMS_ADMIN");

    public static final String TIPO_DEL_EVENTO = "identidad.aviso_a_superusuarios_solicitado";
    static final String OPERACION_DEL_TOPE = "AVISO_SUPERUSUARIOS";
    private static final String CONSUMIDOR = "identidad.aviso_a_superusuarios";

    public record Alarma(String codigo, String situacion) {}

    private final Datos datos;
    private final GobiernoDeAccesosRepositorio gobierno;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int topePorDia;
    private final Consumidos consumidos = new Consumidos("identidad");

    public AvisarASuperusuarios(
            Datos datos,
            GobiernoDeAccesosRepositorio gobierno,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.identidad.aviso-superusuarios.tope-por-dia:48}") int topePorDia) {
        if (topePorDia < 1) {
            throw new IllegalStateException("aportaya.identidad.aviso-superusuarios.tope-por-dia tiene que ser >= 1");
        }
        this.datos = datos;
        this.gobierno = gobierno;
        this.outbox = outbox;
        this.reloj = reloj;
        this.topePorDia = topePorDia;
    }

    /** @return a cuantas personas se les manda */
    @Transactional
    public int avisar(UUID pedidoId, List<Alarma> alarmas, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // La cuenta del evaluador no ve los roles de nadie: a quien se avisa lo resuelve el sistema.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    Set<UUID> personas = new LinkedHashSet<>();
                    ROLES.forEach(rol -> personas.addAll(gobierno.titularesVigentesDelRol(dsl, rol, ahora)));
                    if (personas.isEmpty()) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(8, 19), "No hay ningun superusuario activo a quien mandarle el aviso.");
                    }
                    if (!consumidos.registrar(dsl, pedidoId, CONSUMIDOR)) {
                        return personas.size();
                    }
                    contar(dsl, ctx.usuarioId(), ahora);
                    UUID correlacion = UUID.fromString(ctx.traza().id());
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
                                            personas.stream()
                                                    .map(UUID::toString)
                                                    .toList(),
                                            "alarmas",
                                            comoLista(alarmas)),
                                    correlacion));
                    return personas.size();
                }));
    }

    private static List<Map<String, String>> comoLista(List<Alarma> alarmas) {
        List<Map<String, String>> lista = new ArrayList<>();
        alarmas.stream().distinct().forEach(a -> lista.add(Map.of("codigo", a.codigo(), "situacion", a.situacion())));
        return lista;
    }

    /** El tope va en la escritura: dos pedidos a la vez no lo pasan. */
    private void contar(DSLContext dsl, UUID quien, OffsetDateTime ahora) {
        var contada = dsl.fetchOne(
                """
                INSERT INTO identidad.tope_de_consulta (usuario_id, operacion, ventana_desde, cantidad)
                VALUES (?, ?, date_trunc('day', ?::timestamptz), 1)
                ON CONFLICT (usuario_id, operacion, ventana_desde)
                DO UPDATE SET cantidad = identidad.tope_de_consulta.cantidad + 1
                WHERE identidad.tope_de_consulta.cantidad < ?
                RETURNING cantidad
                """,
                quien,
                OPERACION_DEL_TOPE,
                ahora,
                topePorDia);
        if (contada == null) {
            throw new LimiteDeUsoExcedido(
                    Duration.between(ahora, ahora.truncatedTo(ChronoUnit.DAYS).plusDays(1)));
        }
    }
}
