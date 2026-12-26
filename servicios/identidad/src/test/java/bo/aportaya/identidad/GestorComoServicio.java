package bo.aportaya.identidad;

import org.jooq.DSLContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

/** Cada transaccion que abre empieza con el rol REAL del servicio, tambien las que son aparte. */
record GestorComoServicio(PlatformTransactionManager real, DSLContext dsl) implements PlatformTransactionManager {

    @Override
    public TransactionStatus getTransaction(TransactionDefinition definicion) {
        TransactionStatus estado = real.getTransaction(definicion);
        dsl.execute("SET LOCAL ROLE svc_identidad");
        return estado;
    }

    @Override
    public void commit(TransactionStatus estado) {
        real.commit(estado);
    }

    @Override
    public void rollback(TransactionStatus estado) {
        real.rollback(estado);
    }
}
