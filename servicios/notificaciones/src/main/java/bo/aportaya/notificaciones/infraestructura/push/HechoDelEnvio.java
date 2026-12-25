package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Que hecho del catalogo origino un envio. CU-83 le pasa al adaptador solo destinatario, envio y clave; el push lo
 * necesita para decir que paso ({@code AvisoEnPantallaBloqueada}). Misma forma que {@code ContenidoDelEnvio}: su propia
 * transaccion corta de lectura, como proceso del sistema, porque CU-83 llama al proveedor fuera de toda transaccion.
 */
public class HechoDelEnvio {

    /** El proceso del sistema que lee el hecho de un envio. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a18");

    private final Datos datos;
    private final TransactionTemplate transaccion;

    public HechoDelEnvio(Datos datos, PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setReadOnly(true);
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
