package bo.aportaya.notificaciones.infraestructura.correo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * What an e-mail says: the subject of the template version and the text CU-80 already rendered into
 * {@code envio_notificacion.contenido_enviado}. CU-83 hands the adapter only recipient, envio id and key, so the real
 * e-mail adapter reads the rest by envio id.
 *
 * <p>Its own short read-only transaction, as the system process, because CU-83 calls the provider outside any
 * transaction (ADR-018) — same shape as {@code CanalesDePush}.
 */
public class ContenidoDelEnvio {

    /** The system process that reads the content of an outgoing e-mail (L4). */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a14");

    private final Datos datos;
    private final TransactionTemplate transaccion;

    public ContenidoDelEnvio(Datos datos, PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setReadOnly(true);
    }

    public Optional<Contenido> de(UUID envioId) {
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(estado -> datos.conContexto(sistema, dsl -> dsl.select(
                                DSL.field(DSL.name("v", "asunto"), String.class),
                                DSL.field(DSL.name("e", "contenido_enviado"), String.class))
                        .from(DSL.table(DSL.name("notificaciones", "envio_notificacion"))
                                .as("e"))
                        .join(DSL.table(DSL.name("notificaciones", "version_plantilla"))
                                .as("v"))
                        .on(DSL.field(DSL.name("v", "id"), UUID.class)
                                .eq(DSL.field(DSL.name("e", "version_plantilla_id"), UUID.class)))
                        .where(DSL.field(DSL.name("e", "id"), UUID.class).eq(envioId))
                        .fetchOptional(fila -> new Contenido(fila.value1(), fila.value2()))));
    }

    /** {@code asunto} may be null (a template version without subject). */
    public record Contenido(String asunto, String texto) {}
}
