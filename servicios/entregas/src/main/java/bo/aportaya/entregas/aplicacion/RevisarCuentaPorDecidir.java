package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.dominio.RechazoPrevio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-18 · lo que un operador mira antes de decidir una cuenta destino ({@link CU18VerificarPorOperador}), y la comprobacion de que decide
 * sobre eso: el titular puede corregir una rechazada mientras el operador la tiene abierta. La lectura deja su rastro (regla 90.2.7).
 */
@Service
public class RevisarCuentaPorDecidir {

    private final Datos datos;
    private final VerificacionDeCuentaRepositorio verificaciones;
    private final LecturaDelBeneficiarioRepositorio lecturas;
    private final Reloj reloj;

    public RevisarCuentaPorDecidir(
            Datos datos,
            VerificacionDeCuentaRepositorio verificaciones,
            LecturaDelBeneficiarioRepositorio lecturas,
            Reloj reloj) {
        this.datos = datos;
        this.verificaciones = verificaciones;
        this.lecturas = lecturas;
        this.reloj = reloj;
    }

    @Transactional
    public Vista ver(UUID cuentaId, String ip, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(18, 11)); // antes de la base
        return datos.conContexto(ctx, dsl -> {
            var cuenta = verificaciones
                    .ver(dsl, cuentaId)
                    .orElseThrow(() -> new CU18VerificarPorOperador.CuentaNoEncontrada(cuentaId));
            var revisada = CuentaDecidible.exigir(verificaciones, dsl, cuenta, ctx.usuarioId());
            lecturas.registrarRevisionDeCuenta(
                    dsl, ctx.usuarioId(), cuenta.titularId(), ip, reloj.ahora().atOffset(ZoneOffset.UTC));
            return new Vista(cuenta, revisada.map(d -> verificaciones.rechazo(dsl, d)));
        });
    }

    /** La cuenta y, si es una revision, el rechazo que se revisa. */
    public record Vista(CuentaPorDecidir cuenta, Optional<RechazoPrevio> rechazo) {}

    /** AP-CU18-13: sin decir que se miro no hay decision. */
    static void exigirRevisada(String huella) {
        if (huella == null || huella.isBlank()) {
            throw new ErrorDeNegocio(CodigoError.de(18, 13), "Mira los datos de la cuenta antes de decidir.");
        }
    }

    /** AP-CU18-20, con la fila bloqueada: despues de comparar ya nadie la cambia hasta que se decide. */
    static void exigirLaMisma(CuentaPorDecidir bloqueada, String huella) {
        if (!MessageDigest.isEqual(
                bloqueada.huella().getBytes(StandardCharsets.UTF_8), huella.getBytes(StandardCharsets.UTF_8))) {
            throw new CuentaCambiada();
        }
    }

    /** 409 · AP-CU18-20: los datos de la cuenta no son los que el operador miro. */
    public static class CuentaCambiada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public CuentaCambiada() {
            super(
                    CodigoError.de(18, 20),
                    "La cuenta cambio desde que la miraste. No se decidio nada: volve a mirarla antes de decidir.");
        }
    }
}
