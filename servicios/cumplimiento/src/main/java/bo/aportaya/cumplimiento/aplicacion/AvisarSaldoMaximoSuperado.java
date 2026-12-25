package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 92 · una carga ya pagada dejo una billetera por encima de su saldo maximo. La plata es de la persona y se acredito;
 * a Cumplimiento le queda una alerta en su bandeja. No lleva importes: quien la atiende los mira con su permiso.
 *
 * <p>La regla vive en {@code regla_monitoreo_lft}: si Cumplimiento la apaga, el aviso se da por recibido y no levanta nada. A la
 * persona no se le avisa de la alerta.
 */
@Service
public class AvisarSaldoMaximoSuperado {

    static final String CONSUMIDOR = "cumplimiento.saldo-maximo-superado";
    static final String TIPO_DE_REGLA = "saldo_maximo_superado";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000092");

    public enum Resultado {
        DUPLICADO,
        REGLA_APAGADA,
        YA_ESTABA,
        ALERTA_LEVANTADA
    }

    public record Aviso(UUID eventoId, UUID correlationId, UUID usuarioId, UUID cuentaId, UUID transaccionId) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final MonitoreoLftRepositorio monitoreo;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("cumplimiento");

    public AvisarSaldoMaximoSuperado(
            Datos datos, TransactionTemplate transaccion, MonitoreoLftRepositorio monitoreo, Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.monitoreo = monitoreo;
        this.reloj = reloj;
    }

    public Resultado recibir(Aviso aviso) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlationId().toString()));
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var reglas = monitoreo.reglasActivasDeTipo(dsl, TIPO_DE_REGLA);
            if (reglas.isEmpty()) {
                return Resultado.REGLA_APAGADA;
            }
            var regla = reglas.getFirst();
            if (monitoreo.existeAlerta(dsl, regla.id(), aviso.transaccionId())) {
                return Resultado.YA_ESTABA;
            }
            monitoreo.levantarAlerta(
                    dsl,
                    regla.id(),
                    aviso.usuarioId(),
                    null,
                    BigDecimal.ZERO,
                    "{\"patron\":\"saldo_maximo_superado\",\"regla\":\"" + regla.codigo() + "\",\"operacionId\":\""
                            + aviso.transaccionId() + "\",\"cuentaBilleteraId\":\"" + aviso.cuentaId() + "\"}",
                    regla.severidad(),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return Resultado.ALERTA_LEVANTADA;
        }));
    }
}
