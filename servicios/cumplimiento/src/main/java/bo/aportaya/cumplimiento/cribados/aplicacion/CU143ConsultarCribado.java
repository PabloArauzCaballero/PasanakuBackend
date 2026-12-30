package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 · un cribado con su resultado, para publicidad o para el oficial de cumplimiento. Sin el motivo.
 *
 * <p>Toda lectura de un cribado existente deja su rastro {@code ACCESO_DATOS} en {@code comun.bitacora_evento} (R0-H14,
 * regla 90.2.7: las lecturas de datos de cumplimiento tambien se auditan). Por eso la transaccion no es de solo lectura.
 */
@Service
public class CU143ConsultarCribado {

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final BitacoraDeCribados bitacora;
    private final Reloj reloj;

    public CU143ConsultarCribado(Datos datos, CribadosRepositorio cribados, BitacoraDeCribados bitacora, Reloj reloj) {
        this.datos = datos;
        this.cribados = cribados;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /**
     * {@code soloNegocios}: quien no es de Cumplimiento ve los de socios y nada mas. Quien esta en el cribado no lo ve: para esa
     * persona no existe, porque decirle que no puede ya le avisa.
     */
    @Transactional
    public Optional<FichaDeCribado> ejecutar(UUID cribadoId, boolean soloNegocios, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            Optional<FichaDeCribado> ficha =
                    cribados.porId(dsl, cribadoId).filter(f -> !soloNegocios || "PERSONA_JURIDICA".equals(f.tipo()));
            ficha.ifPresent(
                    f -> bitacora.lectura(dsl, cribadoId, ctx, reloj.ahora().atOffset(ZoneOffset.UTC)));
            return ficha;
        });
    }

    /**
     * Si una contraparte esta frenada ahora, sin decir por que ni por cual. Lo pregunta otro servicio antes de mover plata: se lee
     * siempre de la base y no se guarda la respuesta.
     */
    @Transactional(readOnly = true)
    public boolean frenada(UUID referenciaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> cribados.frenada(dsl, referenciaId));
    }
}
