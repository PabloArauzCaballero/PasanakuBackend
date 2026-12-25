package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.dominio.tiempo_real.Boleto;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.BoletoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-153 · paso 1: el boleto de un uso con el que el dispositivo autentica el WebSocket (ADR-071 §3).
 *
 * <p>El JWT nunca viaja en la URL del socket ni en sus cabeceras (un navegador no puede ponerlas): se canjea aca, con
 * el JWT en {@code Authorization}, por un boleto que vale una vez y {@code boleto-vigencia} (60 s). La base guarda solo
 * su SHA-256 y la sesion del token, para cerrar el socket cuando esa sesion se revoque.
 *
 * <p>La politica de fila de {@code boleto_tiempo_real} solo deja escribir al sistema. No hay recurso ajeno que autorizar:
 * todo se escribe y se cuenta con el usuario del token ({@code ctx.usuarioId()}), nunca con uno que venga de afuera.
 */
@Service
public class CU153EmitirBoleto {

    private final Datos datos;
    private final BoletoRepositorio boletos;
    private final Reloj reloj;
    private final Duration vigencia;
    private final int maximoPorMinuto;

    public CU153EmitirBoleto(
            Datos datos,
            BoletoRepositorio boletos,
            Reloj reloj,
            @Value("${aportaya.conversaciones.tiempo-real.boleto-vigencia}") Duration vigencia,
            @Value("${aportaya.conversaciones.tiempo-real.max-boletos-por-minuto:20}") int maximoPorMinuto) {
        this.datos = datos;
        this.boletos = boletos;
        this.reloj = reloj;
        this.vigencia = vigencia;
        this.maximoPorMinuto = maximoPorMinuto;
    }

    @Transactional
    public BoletoEmitido emitir(ContextoSesion ctx, UUID sesionId) {
        return emitir(ctx, sesionId, AmbitoDeBoleto.CHAT);
    }

    /** El ambito dice que recibe la conexion; lo fija la ruta que lo emite, segun el permiso que exigio (ADR-075). */
    @Transactional
    public BoletoEmitido emitir(ContextoSesion ctx, UUID sesionId, AmbitoDeBoleto ambito) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        Boleto boleto = Boleto.nuevo();
        OffsetDateTime vence = ahora.plus(vigencia);
        // El RLS del boleto solo deja al sistema (R-SEG): nadie lee ni escribe boletos en nombre propio. El actor del
        // pedido sigue siendo la persona, y todo lo que se consulta y escribe lleva SU id.
        datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    // Una app que reconecta en bucle pide un boleto por intento: el tope corta el bucle, no al usuario.
                    boletos.bloquearEmision(dsl, ctx.usuarioId());
                    if (boletos.emitidosDesde(dsl, ctx.usuarioId(), ahora.minusMinutes(1)) >= maximoPorMinuto) {
                        throw new LimiteDeUsoExcedido(Duration.ofMinutes(1));
                    }
                    boletos.emitir(dsl, ctx.usuarioId(), sesionId, ambito, boleto.hash(), ahora, vence);
                    return null;
                }));
        return new BoletoEmitido(boleto.valor(), vence);
    }

    /** El valor va solo en la respuesta 201; nunca a un log (toString enmascarado). */
    public record BoletoEmitido(String boleto, OffsetDateTime venceEn) {
        @Override
        public String toString() {
            return "BoletoEmitido[venceEn=" + venceEn + "]";
        }
    }
}
