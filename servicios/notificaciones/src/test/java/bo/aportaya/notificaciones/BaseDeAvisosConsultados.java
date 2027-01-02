package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** D-16: {@link AvisosDeMovimientos}, y {@link RecordatoriosDeAportes} contra los DOBLES de los dueños, con base real. */
abstract class BaseDeAvisosConsultados extends BaseDeAvisosDelCiclo {

    /** Un doble que si «llega» al telefono (no es el simulado). */
    protected static final ProveedorDePush PUSH_QUE_SI_SALE =
            (token, clave, aviso) -> ProveedorDePush.Entrega.entregado("PUSH-" + clave);

    protected DoblesDeLosDuenos.Grupos grupos;
    protected DoblesDeLosDuenos.Aportes aportes;
    protected AvisosDeMovimientos avisos;
    protected RecordatoriosDeAportes recordatorios;

    @BeforeEach
    void armarConsultados() {
        grupos = new DoblesDeLosDuenos.Grupos();
        aportes = new DoblesDeLosDuenos.Aportes();
        var notificaciones = new NotificacionRepositorio();
        Reloj reloj = Reloj.delSistema();
        avisos = new AvisosDeMovimientos(
                new Datos(dsl),
                notificaciones,
                despachoCU,
                new AvisosPreviosRepositorio(),
                reloj,
                "notificaciones",
                Duration.ofHours(24),
                40);
        recordatorios = new RecordatoriosDeAportes(
                new Datos(dsl),
                notificaciones,
                new ProgramacionRepositorio(),
                despachoCU,
                aportes,
                grupos,
                transaccion.getTransactionManager(),
                PUSH_QUE_SI_SALE,
                "0 15 8-19 * * *");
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
