package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-65 · lo que pasaria si la persona se retira ahora. No escribe nada; si no puede irse, el mismo rechazo que al pedirlo. */
@Service
public class VerAntesDeRetirarse {

    private final Datos datos;
    private final RetiroRepositorio retiros;
    private final Reloj reloj;

    public VerAntesDeRetirarse(Datos datos, RetiroRepositorio retiros, Reloj reloj) {
        this.datos = datos;
        this.retiros = retiros;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Previa calcular(EntradaRetiro entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!retiros.esSuParticipante(dsl, entrada.participanteId(), ctx.usuarioId())
                    || !retiros.estadoDelParticipante(dsl, entrada.participanteId())
                            .filter("ACTIVO"::equals)
                            .isPresent()) {
                throw new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante ya no esta activo en el grupo.");
            }
            var ciclo = retiros.cicloDe(dsl, entrada.participanteId(), entrada.aportesLeidosEn());
            var posicion = EvaluacionDeRetiro.de(ciclo, entrada, reloj.ahora().atOffset(ZoneOffset.UTC));
            return new Previa(
                    posicion,
                    posicion.momentoDeLiquidacion() == Momento.AL_CIERRE_DEL_CICLO
                            ? retiros.ultimaEntregaPrevista(dsl, entrada.participanteId())
                            : Optional.empty());
        });
    }

    /** {@code desde}: la ultima entrega prevista del grupo. Es una prevision: si alguien se atrasa, se corre. */
    public record Previa(PosicionAlRetirarse posicion, Optional<LocalDate> desde) {}
}
