package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Un token que el proveedor declaro invalido deja de ser un canal: {@code canal_vinculado} pasa a {@code NO_ALCANZABLE}
 * (la puerta de CU-80 solo despacha por canales {@code ACTIVO}), asi el proximo aviso no lo vuelve a intentar. El envio
 * en curso agota sus intentos y va a cola muerta: no hay reintento sin fin.
 *
 * <p>Corre en su propia transaccion corta, como el proceso del sistema, porque CU-83 llama al proveedor fuera de toda
 * transaccion (ADR-018). La precondicion va en la escritura ({@code estado = 'ACTIVO'}): marcar dos veces es inocuo.
 */
public class CanalesDePush {

    /** El proceso del sistema que marca tokens invalidos (Ola 3, L2). */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a12");

    private final Datos datos;
    private final TransactionTemplate transaccion;

    public CanalesDePush(Datos datos, PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** Cuantas filas quedaron marcadas (0 si ya lo estaba o no existe). */
    public int marcarNoAlcanzable(String token) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        Integer marcadas = transaccion.execute(estado -> datos.conContexto(sistema, dsl -> dsl.update(
                        DSL.table(DSL.name("notificaciones", "canal_vinculado")))
                .set(DSL.field("estado", String.class), "NO_ALCANZABLE")
                .set(DSL.field("rebotes_consecutivos", Short.class), DSL.field("rebotes_consecutivos + 1", Short.class))
                .where(DSL.field("tipo", String.class).eq("PUSH"))
                .and(DSL.field("identificador", String.class).eq(token))
                .and(DSL.field("estado", String.class).eq("ACTIVO"))
                .execute()));
        return marcadas == null ? 0 : marcadas;
    }
}
