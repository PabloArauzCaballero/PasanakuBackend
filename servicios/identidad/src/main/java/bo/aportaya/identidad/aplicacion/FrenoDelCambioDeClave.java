package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.EsperaCreciente;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.IntentosDeIngresoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §1 · la clave actual que se pide para cambiarla tiene el mismo tope y la misma espera creciente que el ingreso
 * (CU-04 §2a). Se cuenta por persona, venga de la sesion que venga.
 *
 * <p>Es una cuenta aparte: agotarla frena el cambio, nunca el ingreso ni la recuperacion. Cambiar o recuperar la clave la pone en
 * cero. Quien llama ya tiene {@link AccesoRepositorio#serializarPorUsuario}: varios pedidos a la vez se cuentan de a uno.
 */
@Component
public class FrenoDelCambioDeClave {

    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final IntentosDeIngresoRepositorio intentos;
    private final EsperaCreciente espera;
    private final Duration ventana;
    private final TransactionTemplate aparte;

    public FrenoDelCambioDeClave(
            Datos datos,
            AccesoRepositorio accesos,
            IntentosDeIngresoRepositorio intentos,
            PlatformTransactionManager gestor,
            @Value("${aportaya.acceso.intentos-maximos:5}") int fallosSinEspera,
            @Value("${aportaya.acceso.ingreso.primera-espera:PT1M}") Duration primera,
            @Value("${aportaya.acceso.ingreso.espera-maxima:PT1H}") Duration maxima,
            @Value("${aportaya.acceso.ingreso.ventana:PT24H}") Duration ventana) {
        this.datos = datos;
        this.accesos = accesos;
        this.intentos = intentos;
        this.espera = new EsperaCreciente(fallosSinEspera, primera, maxima);
        this.ventana = ventana;
        this.aparte = new TransactionTemplate(gestor);
        this.aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Durante la espera no se mira la clave: la correcta recibe la misma respuesta que la equivocada. */
    void exigirSinEspera(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        var fallos = Datos.comoSistema(dsl, () -> intentos.fallosAlCambiarLaClave(dsl, usuario, ahora.minus(ventana)));
        Duration plazo = espera.tras(fallos.cuantos());
        Optional<OffsetDateTime> desde = fallos.ultimo().map(u -> u.plus(plazo));
        if (!plazo.isZero() && desde.filter(ahora::isBefore).isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(4, 5),
                    "Demasiados intentos. Volve a probar mas tarde.",
                    Map.of(
                            "desde",
                            desde.get().withOffsetSameInstant(ZoneOffset.UTC).toString()));
        }
    }

    /** En su propia transaccion: el rechazo que sigue deshace la del cambio, y el fallo tiene que quedar. */
    void anotarFallo(ContextoSesion ctx, InvitacionesDeCuenta.Origen origen, OffsetDateTime ahora) {
        aparte.executeWithoutResult(t -> datos.conContexto(ctx.comoSistema(), dsl -> {
            String agente = origen.agente();
            UUID intento = accesos.registrarIntento(
                    dsl,
                    Optional.of(ctx.usuarioId()),
                    "CAMBIO_DE_CLAVE",
                    origen.ip(),
                    agente.length() > 255 ? agente.substring(0, 255) : agente, // VARCHAR(255) del registro
                    ctx.dispositivoUsado().orElse(null),
                    ahora);
            accesos.cerrarIntento(dsl, intento, false, AccesoRepositorio.CLAVE_ACTUAL_INVALIDA);
            return null;
        }));
    }
}
