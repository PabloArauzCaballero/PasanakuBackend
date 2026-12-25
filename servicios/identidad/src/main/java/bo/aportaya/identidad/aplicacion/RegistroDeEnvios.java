package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-197 · Deja escrito que el proveedor acepto el correo. Transaccion propia: corre despues del commit que emitio el
 * enlace, cuando esa ya termino. Si el proveedor falla no se llama y la invitacion queda «sin confirmar».
 */
@Component
public class RegistroDeEnvios {

    private final Datos datos;
    private final TokensDeCuentaRepositorio tokens;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public RegistroDeEnvios(
            Datos datos, TokensDeCuentaRepositorio tokens, Reloj reloj, PlatformTransactionManager gestor) {
        this.datos = datos;
        this.tokens = tokens;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(gestor);
        this.transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void enviado(UUID tokenId) {
        var ctx = ContextoSesion.deSistema(
                InvitacionesDeCuenta.PROCESO, new Traza(UUID.randomUUID().toString()));
        transaccion.executeWithoutResult(estado -> datos.conContexto(ctx, dsl -> {
            tokens.marcarEnviado(dsl, tokenId, reloj.ahora().atOffset(ZoneOffset.UTC));
            return null;
        }));
    }
}
