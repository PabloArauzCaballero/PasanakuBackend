package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Map;

/** CU-65 · si puede irse y como queda. La misma cuenta para mostrarlo antes y para hacerlo: no pueden decir cosas distintas. */
final class EvaluacionDeRetiro {

    private EvaluacionDeRetiro() {}

    static PosicionAlRetirarse de(RetiroRepositorio.Ciclo ciclo, EntradaRetiro entrada, OffsetDateTime ahora) {
        // Mientras su turno se esta entregando no se sabe si es acreedor o deudor: la plata puede estar saliendo
        // ahora.
        if (ciclo.suTurnoEstaEnCurso()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(65, 4), "Tu turno esta en curso: espera a que se entregue para pedir tu retiro.");
        }
        // Un periodo recien abierto cuyas cuotas aportes todavia no tenia: no figuran en ningun lado y se iria sin
        // deberlas.
        if (ciclo.cuotasSinConfirmar()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(65, 5),
                    "Acaba de abrir un periodo y todavia se estan registrando las cuotas: proba de nuevo mas tarde.");
        }
        // Cambio el dia entre que aportes contesto y ahora: puede haber vencido una cuota que no figura.
        if (!entrada.aportesLeidosEn()
                .atZoneSameInstant(Reloj.ZONA)
                .toLocalDate()
                .equals(ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate())) {
            throw new ErrorDeNegocio(CodigoError.de(65, 5), "Tus cuotas se estan actualizando: proba de nuevo.");
        }
        // Mando a pagar una cuota y falta el debito: todavia no figura en lo que aporto.
        if (entrada.pagoEnProceso()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(65, 5), "Un pago tuyo se esta acreditando: proba de nuevo en unos minutos.");
        }
        // Quien ya cobro tiene su propia respuesta mas abajo, con todo lo que le falta aportar.
        if (!ciclo.yaCobro()
                && entrada.vencido().esMayorQue(Dinero.cero(entrada.vencido().moneda()))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(65, 6),
                    "Tenes una cuota vencida en este grupo: pagala para poder salir.",
                    Map.of(
                            "monto", entrada.vencido().monto().toPlainString(),
                            "moneda", entrada.vencido().moneda().name()));
        }
        PosicionAlRetirarse posicion = PosicionAlRetirarse.calcular(
                ciclo.yaCobro(),
                ciclo.arranco(),
                entrada.totalAportado(),
                entrada.deudaVigente(),
                entrada.aportesRestantesDelCiclo().mas(porAbrir(ciclo, entrada)));

        if (posicion.exigePlanDePago()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(65, 2),
                    "Todavia tenes un saldo pendiente: salda lo que debes o traspasa tu cupo antes de retirarte.",
                    Map.of(
                            "monto", posicion.monto().monto().toPlainString(),
                            "moneda", posicion.monto().moneda().name()));
        }
        return posicion;
    }

    /** Las cuotas de los periodos que no abrieron: quien ya cobro las debe igual. En otra moneda no se suman (91.1.2). */
    private static Dinero porAbrir(RetiroRepositorio.Ciclo ciclo, EntradaRetiro entrada) {
        var moneda =
                bo.aportaya.plataforma.dominio.Moneda.valueOf(ciclo.moneda().trim());
        if (ciclo.porAbrir().signum() > 0
                && moneda != entrada.aportesRestantesDelCiclo().moneda()) {
            throw new IllegalStateException("Los aportes y el grupo tienen monedas distintas: no se calcula el retiro");
        }
        return ciclo.porAbrir().signum() == 0
                ? Dinero.cero(entrada.aportesRestantesDelCiclo().moneda())
                : Dinero.de(
                        ciclo.porAbrir()
                                .setScale(2, java.math.RoundingMode.UNNECESSARY)
                                .toPlainString(),
                        moneda);
    }
}
