package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.RecaudoDelPeriodo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Cuanto del pozo del periodo es caja confirmada, al momento de preguntar.
 *
 * <p>No es un caso de uso de la boveda: es la respuesta que {@code entregas} necesita para
 * calcular el faltante del corte sin leer este esquema (invariante 11) y sin que el cliente
 * le afirme cuanto se recaudo. Hasta ahora el monto «recaudado» de una liquidacion lo
 * mandaba quien la pedia; con esto lo afirma el dueño del dato.
 *
 * <p><b>El mayor manda (H3.S1.M5, regla 91.1.5).</b> {@code monto_pagado} es el techo de lo que el periodo pudo cobrar, pero
 * «confirmado» solo es lo que el MAYOR ya asento: se le pregunta a {@code nucleo-financiero} el saldo del pozo del grupo
 * ({@link SaldoDelPozoDelMayor}) y se compara. Dos fuentes para el mismo numero terminan discrepando, y cuando discrepan no
 * se informa un recaudo: falla cerrado con 503 reintentable, porque con la discrepancia {@code entregas} podria pedirle al
 * respaldo un faltante que en realidad esta en vuelo. Dos casos, ambos {@link ServicioNoDisponible}:
 *
 * <ul>
 *   <li>{@code AP-CU132-02}: el mayor no respondio (red, circuito, credencial, cuerpo fuera del pacto);
 *   <li>{@code AP-CU132-03}: el mayor respondio un saldo MENOR que lo confirmado por los pagos (consistencia eventual,
 *       regla 98.4: el evento {@code aporte_cobrado} todavia no se asento). Un saldo MAYOR es normal (excedente de otros
 *       periodos o aportes adelantados) y no cambia el calculo.
 * </ul>
 *
 * <p>El corte es el instante de la respuesta ({@code corteEn}): el historico a una fecha
 * anterior no esta soportado y no se finge. La llamada al mayor ocurre FUERA de la transaccion de lectura.
 */
@Service
public class ConsultarRecaudoDelPeriodo {

    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final LecturaDelRecaudoDelPeriodo lectura;
    private final SaldoDelPozoDelMayor mayor;
    private final Reloj reloj;

    public ConsultarRecaudoDelPeriodo(LecturaDelRecaudoDelPeriodo lectura, SaldoDelPozoDelMayor mayor, Reloj reloj) {
        this.lectura = lectura;
        this.mayor = mayor;
        this.reloj = reloj;
    }

    public record Salida(UUID periodoId, UUID grupoId, OffsetDateTime corteEn, RecaudoDelPeriodo.Resultado recaudo) {}

    public Salida ejecutar(UUID periodoId, ContextoSesion ctx) {
        var fila = lectura.obligaciones(periodoId, ctx);
        var recaudo = RecaudoDelPeriodo.calcular(fila.moneda(), fila.obligaciones());
        var enElMayor = mayor.de(fila.grupoId(), fila.moneda())
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(132, 2),
                        "No pudimos confirmar el saldo del pozo en el mayor. Reintenta en unos segundos.",
                        REINTENTAR_EN_SEGUNDOS));
        if (recaudo.confirmado().esMayorQue(enElMayor)) {
            throw new ServicioNoDisponible(
                    CodigoError.de(132, 3),
                    "El mayor todavia no asento todos los pagos del periodo. Reintenta en unos segundos.",
                    REINTENTAR_EN_SEGUNDOS);
        }
        return new Salida(periodoId, fila.grupoId(), reloj.ahora().atOffset(ZoneOffset.UTC), recaudo);
    }
}
