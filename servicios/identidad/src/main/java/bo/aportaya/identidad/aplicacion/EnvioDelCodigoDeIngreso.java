package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-04 §2a · pasado el techo, el codigo sale solo si la clave estaba bien, y FUERA del pedido: esperar al correo haria que esa
 * respuesta tarde mas y diria que la clave es buena. Si la cola esta llena o el correo falla, la persona pide otro.
 */
@Component
public class EnvioDelCodigoDeIngreso {

    private static final int HILOS = 2;
    private static final int COLA = 200;

    private final Datos datos;
    private final DesafioDeFactor desafio;
    private final TransactionTemplate transaccion;
    private final TurnosDeCalculo turnos;
    private final Executor ejecutor;

    @Autowired
    public EnvioDelCodigoDeIngreso(
            Datos datos, DesafioDeFactor desafio, PlatformTransactionManager transacciones, TurnosDeCalculo turnos) {
        this(
                datos,
                desafio,
                transacciones,
                turnos,
                new ThreadPoolExecutor(HILOS, HILOS, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(COLA), tarea -> {
                    Thread hilo = new Thread(tarea, "ingreso-codigo");
                    hilo.setDaemon(true);
                    return hilo;
                }));
    }

    EnvioDelCodigoDeIngreso(
            Datos datos,
            DesafioDeFactor desafio,
            PlatformTransactionManager transacciones,
            TurnosDeCalculo turnos,
            Executor ejecutor) {
        this.turnos = turnos;
        this.datos = datos;
        this.desafio = desafio;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ejecutor = ejecutor;
    }

    void enviar(UUID usuario, String tipoDeFactor, String destino, String ip, String traza) {
        DespuesDelCommit.ejecutar(
                "codigo del ingreso",
                () -> ejecutor.execute(() -> turnos.con(
                        TurnosDeCalculo.Quien.PERSONA,
                        1,
                        () -> transaccion.execute(t -> datos.conContexto(
                                ContextoSesion.deSistema(EntradaAutenticacion.PROCESO_INGRESO, new Traza(traza)),
                                dsl -> {
                                    // Este correo sale despues del pedido, que ya solto el candado: se vuelve a tomar.
                                    CandadoDePersona.tomar(dsl, usuario);
                                    return desafio.emitir(usuario, tipoDeFactor, destino, ip);
                                })))));
    }
}
