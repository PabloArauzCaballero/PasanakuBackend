package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Que hecho del catalogo origino un envio. CU-83 le pasa al adaptador solo destinatario, envio y clave; el push lo
 * necesita para decir que paso ({@code AvisoEnPantallaBloqueada}). Misma forma que {@code ContenidoDelEnvio}: su propia
 * transaccion corta de lectura, como proceso del sistema, porque CU-83 llama al proveedor fuera de toda transaccion.
 */
public class HechoDelEnvio {

    private static final Logger LOG = LoggerFactory.getLogger(HechoDelEnvio.class);

    /** El proceso del sistema que lee el hecho de un envio. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a18");

    private final Datos datos;
    private final TransactionTemplate transaccion;

    public HechoDelEnvio(Datos datos, PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setReadOnly(true);
    }

    /**
     * La pantalla que abre el push: la fija del hecho, salvo la recarga sin acreditar, que abre la orden que guardo la
     * bandeja. Si esa lectura falla, la fija: el push sale igual.
     */
    public String ruta(UUID envioId, AvisoEnPantallaBloqueada texto) {
        if (!AvisoEnPantallaBloqueada.SIN_ACREDITAR_TITULO.equals(texto.titulo())) {
            return texto.ruta();
        }
        try {
            return rutaDeLaBandeja(envioId)
                    .filter(AvisoEnPantallaBloqueada::esRecarga)
                    .orElse(texto.ruta());
        } catch (RuntimeException sinLectura) {
            LOG.warn(
                    "push {}: no se pudo leer la recarga ({}); abre la pantalla de siempre",
                    envioId,
                    sinLectura.getClass().getSimpleName());
            return texto.ruta();
        }
    }

    private Optional<String> rutaDeLaBandeja(UUID envioId) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(estado -> datos.conContexto(sistema, dsl -> dsl.fetchOptional(
                        """
                        SELECT b.url_accion
                          FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                          JOIN notificaciones.notificacion h
                            ON h.usuario_id = n.usuario_id
                           AND (h.id = n.id
                                OR (right(n.clave_deduplicacion, 4) = 'PUSH'
                                    AND starts_with(h.clave_deduplicacion, left(n.clave_deduplicacion, -4))))
                          JOIN notificaciones.bandeja_entrada b ON b.notificacion_id = h.id
                         WHERE e.id = ? AND b.url_accion IS NOT NULL
                         LIMIT 1
                        """,
                        envioId)
                .map(fila -> fila.get(0, String.class))));
    }

    /** El {@code evento_notificable.tipo} del envio, o vacio si el envio no existe. */
    public Optional<String> tipoDe(UUID envioId) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(estado -> datos.conContexto(sistema, dsl -> dsl.select(
                        DSL.field(DSL.name("ev", "tipo"), String.class))
                .from(DSL.table(DSL.name("notificaciones", "envio_notificacion"))
                        .as("e"))
                .join(DSL.table(DSL.name("notificaciones", "notificacion")).as("n"))
                .on(DSL.field(DSL.name("n", "id"), UUID.class)
                        .eq(DSL.field(DSL.name("e", "notificacion_id"), UUID.class)))
                .join(DSL.table(DSL.name("notificaciones", "evento_notificable"))
                        .as("ev"))
                .on(DSL.field(DSL.name("ev", "id"), UUID.class).eq(DSL.field(DSL.name("n", "evento_id"), UUID.class)))
                .where(DSL.field(DSL.name("e", "id"), UUID.class).eq(envioId))
                .fetchOptional(fila -> fila.value1())));
    }
}
