package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisosConsultados;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** D-16: {@link AvisosConsultados} y {@link RecordatoriosDeAportes} contra los DOBLES de los dueños, con base real. */
abstract class BaseDeAvisosConsultados extends BaseDeAvisosDelCiclo {

    protected DoblesDeLosDuenos.Grupos grupos;
    protected DoblesDeLosDuenos.Entregas entregas;
    protected DoblesDeLosDuenos.Mayor mayor;
    protected DoblesDeLosDuenos.Aportes aportes;
    protected AvisosConsultados avisos;
    protected RecordatoriosDeAportes recordatorios;

    @BeforeEach
    void armarConsultados() {
        grupos = new DoblesDeLosDuenos.Grupos();
        entregas = new DoblesDeLosDuenos.Entregas();
        mayor = new DoblesDeLosDuenos.Mayor();
        aportes = new DoblesDeLosDuenos.Aportes();
        var notificaciones = new NotificacionRepositorio();
        avisos = new AvisosConsultados(
                new Datos(dsl),
                notificaciones,
                despachoCU,
                grupos,
                entregas,
                mayor,
                transaccion.getTransactionManager(),
                "notificaciones");
        recordatorios = new RecordatoriosDeAportes(
                new Datos(dsl),
                notificaciones,
                new ProgramacionRepositorio(),
                despachoCU,
                aportes,
                grupos,
                transaccion.getTransactionManager());
    }

    /** Todo el caso de uso con el rol de producción (sus transacciones internas se unen a esta). */
    protected static <T> T comoRolReal(Supplier<T> trabajo) {
        return comoServicio(trabajo);
    }

    /** El contenido renderizado del envío IN_APP de la clave dada; {@code null} si no hay. */
    protected String inApp(String clave) {
        var fila = dslFixtura.fetchOne(
                "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?", clave);
        return fila == null ? null : String.valueOf(fila.get(0));
    }

    protected int enviosConPrefijo(String prefijo) {
        return contar(
                "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE clave_idempotencia LIKE ?",
                prefijo + "%");
    }
}
