package bo.aportaya.kyc;

import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.transaction.support.TransactionTemplate;

/** Un repositorio suelto con la sesion del portal de riesgo: sin sesion la politica de fila no deja ver nada. */
record LecturaDeOperador(DSLContext dsl, TransactionTemplate transaccion) {

    String foto(UUID verificacion, String lado) {
        return leer(d -> new RevisionRepositorio().claveDeFoto(d, verificacion, lado));
    }

    Optional<String> hashDelDocumento(UUID usuario) {
        return leer(d -> new RegistroRepositorio().hashDelDocumento(d, usuario));
    }

    private <T> T leer(Function<DSLContext, T> consulta) {
        var operador = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(operador, consulta));
    }
}
