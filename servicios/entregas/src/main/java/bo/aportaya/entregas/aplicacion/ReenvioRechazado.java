package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;

/** Por que no se vuelve a enviar (AP-CU28-30 a 34). La web le pone a cada uno su estado. */
public abstract class ReenvioRechazado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    ReenvioRechazado(int codigo, String mensaje, Map<String, Object> detalle) {
        super(CodigoError.de(28, codigo), mensaje, detalle);
    }

    /** 409 · el interruptor esta apagado. */
    public static final class Apagado extends ReenvioRechazado {
        private static final long serialVersionUID = 1L;

        Apagado() {
            super(30, "Volver a enviar está apagado en este entorno.", Map.of());
        }
    }

    /** 422. */
    public static final class ConstanciaInvalida extends ReenvioRechazado {
        private static final long serialVersionUID = 1L;

        ConstanciaInvalida() {
            super(
                    31,
                    "Falta la constancia del banco de alguna orden rechazada, o no es válida: una referencia de 4 a 60"
                            + " caracteres y una fecha entre la de la orden y hoy.",
                    Map.of());
        }
    }

    /** 409. */
    public static final class NoReenviable extends ReenvioRechazado {
        private static final long serialVersionUID = 1L;

        NoReenviable(Impedimento impedimento) {
            super(32, "Esta orden no se puede volver a enviar.", Map.of("impedimento", impedimento.name()));
        }
    }

    /** 403. */
    public static final class MismaPersona extends ReenvioRechazado {
        private static final long serialVersionUID = 1L;

        MismaPersona() {
            super(33, "La pediste vos: la tiene que aprobar otra persona.", Map.of());
        }
    }

    /** 409. */
    public static final class PedidoCambiado extends ReenvioRechazado {
        private static final long serialVersionUID = 1L;

        PedidoCambiado() {
            super(34, "El pedido cambió, no existe o ya lo aprobó otra persona: volvé a mirarlo.", Map.of());
        }
    }
}
