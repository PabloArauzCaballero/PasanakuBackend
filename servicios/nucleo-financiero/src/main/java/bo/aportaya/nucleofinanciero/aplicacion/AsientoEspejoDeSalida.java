package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-24 · el asiento de una operacion en la que sale saldo de una persona: su retiro (CU-11), su pago a un negocio por QR y su
 * transferencia (CU-12). Es a la salida lo que {@link AsientoEspejoDeRecarga} es a la entrada, y sigue su misma regla.
 *
 * <p>Replica las patas del libro de billetera, una linea por pata: la persona va a {@code SALDO_USUARIOS} (baja el pasivo) y
 * cada cuenta de sistema o de negocio, a la cuenta del plan que ella declara. Debe = haber porque las patas ya cuadran, y
 * CU-24 y la base lo vuelven a exigir. Se escribe en la MISMA transaccion que el movimiento, que nace enlazado al asiento:
 * por ese enlace CU-14 escribe despues el contra-asiento.
 *
 * <p>Cada linea lleva la billetera de la que es ({@code auxiliar}): entre personas las dos patas caen en la misma cuenta del
 * plan y solo el auxiliar dice de quien a quien (ADR-095, provisorio hasta que Contabilidad confirme).
 *
 * <p>Sin cuenta del plan no se asienta ni se mueve la plata ({@code AP-CU24-02}); no se inventa un codigo (97.5.4).
 */
@Component
public class AsientoEspejoDeSalida {

    static final String SALDO_USUARIOS = ConsumoDeAportes.SALDO_USUARIOS;

    private final CU24RegistrarAsiento cu24;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;

    public AsientoEspejoDeSalida(
            CU24RegistrarAsiento cu24,
            CuentaBilleteraRepositorio cuentas,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas) {
        this.cu24 = cu24;
        this.cuentas = cuentas;
        this.plan = plan;
        this.logicas = logicas;
    }

    /**
     * Que la operacion se vaya a poder asentar, preguntado ANTES de aceptarla: un retiro que el proveedor ya pago no se
     * puede rechazar porque a contabilidad le falta una cuenta.
     */
    void exigirMapeo(DSLContext dsl, UUID deLaPersona, Moneda moneda, List<UUID> otrasCuentas) {
        codigo(dsl, Set.of(deLaPersona), deLaPersona, moneda);
        otrasCuentas.forEach(cuenta -> codigo(dsl, Set.of(deLaPersona), cuenta, moneda));
    }

    /** @param transaccionId la transaccion de billetera que va a existir: es el {@code origen_id} del asiento */
    UUID asentar(
            DSLContext dsl, UUID transaccionId, UUID deLaPersona, List<Pata> patas, String glosa, ContextoSesion ctx) {
        return asentar(dsl, transaccionId, Set.of(deLaPersona), patas, glosa, ctx);
    }

    /** @param dePersonas las billeteras de personas entre esas patas: van a {@code SALDO_USUARIOS}, no a su cuenta declarada */
    UUID asentar(
            DSLContext dsl,
            UUID transaccionId,
            Set<UUID> dePersonas,
            List<Pata> patas,
            String glosa,
            ContextoSesion ctx) {
        List<Partida> partidas = patas.stream()
                .map(p -> {
                    Moneda moneda = p.monto().moneda();
                    boolean debito = "DEBITO".equals(p.sentido());
                    return new Partida(
                            codigo(dsl, dePersonas, p.cuentaId(), moneda),
                            debito ? p.monto().monto() : BigDecimal.ZERO,
                            debito ? BigDecimal.ZERO : p.monto().monto(),
                            moneda,
                            Optional.of(p.cuentaId()));
                })
                .toList();
        return cu24.ejecutar(
                        dsl,
                        new EntradaAsiento(OrigenAsiento.BILLETERA, transaccionId, partidas, glosa, Optional.empty()),
                        ctx)
                .asientoId();
    }

    private String codigo(DSLContext dsl, Set<UUID> dePersonas, UUID cuentaId, Moneda moneda) {
        Optional<String> codigo = dePersonas.contains(cuentaId)
                ? logicas.codigoDe(SALDO_USUARIOS, moneda)
                : cuentas.cuentaContableDe(dsl, cuentaId).flatMap(id -> plan.codigoDe(dsl, id));
        return codigo.orElseThrow(() -> new ErrorDeNegocio(
                CodigoError.de(24, 2),
                "Una de las cuentas de la operacion no tiene cuenta del plan en " + moneda
                        + ": no se mueve plata sin su asiento (DECISION_REQUIRED de contabilidad).",
                Map.of("moneda", moneda.name())));
    }
}
