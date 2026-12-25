package bo.aportaya.identidad;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.datos.Datos;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Doble de {@link Datos} para las pruebas que no tocan la base: corre la consulta con un {@code dsl} que no hace nada y con la
 * transaccion marcada como abierta, que es lo que {@link Datos#comoSistema} exige. No prueba politicas de fila: eso lo hacen
 * las pruebas con {@code svc_identidad}.
 */
public final class ContextoSinBase {

    private ContextoSinBase() {}

    @SuppressWarnings("unchecked")
    public static Datos datos() {
        var rol = mock(Record.class);
        when(rol.get(eq(0), eq(String.class))).thenReturn("PARTICIPANTE");
        var dsl = mock(DSLContext.class);
        when(dsl.fetchOne(anyString())).thenReturn(rol);
        var datos = mock(Datos.class);
        when(datos.conContexto(any(), any())).thenAnswer(i -> {
            boolean antes = TransactionSynchronizationManager.isActualTransactionActive();
            TransactionSynchronizationManager.setActualTransactionActive(true);
            try {
                return ((Function<Object, Object>) i.getArgument(1)).apply(dsl);
            } finally {
                TransactionSynchronizationManager.setActualTransactionActive(antes);
            }
        });
        return datos;
    }
}
