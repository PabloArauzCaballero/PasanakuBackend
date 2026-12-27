package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-34 · R-TAR-08: los dias de preaviso se cuentan desde que consta que todos tienen el aviso, no desde que se publico. Si el
 * envio falla o queda a medias, el preaviso no empieza y el precio nuevo no puede entrar.
 */
@Service
public class AvisoDeTarifario {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000034a1");

    private final Datos datos;
    private final CambioTarifarioRepositorio tarifarios;
    private final Reloj reloj;

    public AvisoDeTarifario(Datos datos, CambioTarifarioRepositorio tarifarios, Reloj reloj) {
        this.datos = datos;
        this.tarifarios = tarifarios;
        this.reloj = reloj;
    }

    public enum Resultado {
        ANOTADO,
        YA_ANOTADO,
        SIN_PREAVISO
    }

    /** Lo que avisa notificaciones cuando termino con la ultima persona. Cantidades, nunca personas. */
    public record AvisoGuardado(
            UUID tarifarioId, OffsetDateTime guardadoEn, int destinatarios, int guardados, UUID correlacionId) {

        public AvisoGuardado {
            // «0 de 0» es una lista mal armada: el precio subiria sin que nadie se entere. Si de verdad no hay a quien
            // avisar, lo mira una persona.
            if (destinatarios <= 0 || guardados != destinatarios) {
                throw new IllegalArgumentException("El aviso no llego a nadie, o no a todos los que tenia que llegar");
            }
        }
    }

    @Transactional
    public Resultado anotar(AvisoGuardado aviso) {
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlacionId().toString()));
        return datos.conContexto(ctx, dsl -> {
            var cambio = tarifarios
                    .cambioDe(dsl, aviso.tarifarioId())
                    .orElseThrow(() -> new IllegalArgumentException("El aviso es de un tarifario que no existe"));
            if (!cambio.requierePreaviso()) {
                return Resultado.SIN_PREAVISO;
            }
            if (cambio.fechaAviso() != null) {
                return Resultado.YA_ANOTADO;
            }
            // Una fecha anterior a la publicacion acortaria el preaviso; una futura, lo haria empezar antes de tiempo.
            if (cambio.publicadoEn() == null
                    || aviso.guardadoEn().isBefore(cambio.publicadoEn())
                    || aviso.guardadoEn().toInstant().isAfter(reloj.ahora())) {
                throw new IllegalArgumentException("La fecha del aviso no es posible para ese tarifario");
            }
            if (!tarifarios.anotarAvisoGuardado(dsl, cambio.id(), aviso.guardados(), aviso.guardadoEn())) {
                return Resultado.YA_ANOTADO;
            }
            // La base anota SU hora al registrar el aviso (nunca una anterior a la real): la vigencia sale de esa.
            var anotada =
                    tarifarios.cambioDe(dsl, aviso.tarifarioId()).orElseThrow().fechaAviso();
            tarifarios.correrVigencia(dsl, aviso.tarifarioId(), anotada.plusDays(cambio.diasPreaviso()));
            return Resultado.ANOTADO;
        });
    }
}
