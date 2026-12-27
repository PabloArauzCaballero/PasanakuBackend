package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio.Pendiente;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-11 · mueve cada retiro que todavia no termino: envia los AUTORIZADA y pregunta por los EN_PROCESO (cierra H8-01: hasta
 * aca nadie instruia el pago y el saldo quedaba retenido).
 *
 * <p>Las dos cosas son {@link RetirosConProveedor#despachar}: consulta por la referencia de la orden ANTES de enviar, asi
 * que correrlo de nuevo, o en dos replicas a la vez, no paga dos veces. Cada orden va en sus propias transacciones y una que
 * falla no frena a las demas. La red, siempre afuera.
 */
@Service
public class DespacharRetiros {

    private static final Logger BITACORA = LoggerFactory.getLogger(DespacharRetiros.class);
    private static final int TANDA = 100;

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final ColaDeRetirosRepositorio cola;
    private final RetirosConProveedor retiros;
    private final ProveedorDeRetiros proveedor;
    private final BanderaDeRetirosDeSocio negocios;

    public DespacharRetiros(
            Datos datos,
            PlatformTransactionManager transacciones,
            ColaDeRetirosRepositorio cola,
            RetirosConProveedor retiros,
            ProveedorDeRetiros proveedor,
            BanderaDeRetirosDeSocio negocios) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.cola = cola;
        this.retiros = retiros;
        this.proveedor = proveedor;
        this.negocios = negocios;
    }

    public Corrida correr(ContextoSesion sistema) {
        if (!proveedor.habilitado()) {
            // Sin proveedor no se marca nada EN_PROCESO: la orden sigue AUTORIZADA hasta que haya quien pague.
            return new Corrida(0, 0, 0);
        }
        int resueltas = 0;
        int enProceso = 0;
        int fallidas = 0;
        Optional<Pendiente> ultima = Optional.empty();
        List<Pendiente> tanda;
        do {
            Optional<Pendiente> desde = ultima;
            tanda = lectura.execute(t -> datos.conContexto(
                    sistema, dsl -> cola.pendientes(dsl, desde, TANDA, negocios.habilitados(), negocios.salenDesde())));
            for (Pendiente p : tanda) {
                try {
                    var desenlace = mover(p, sistema).desenlace();
                    if (desenlace == RetirosConProveedor.Desenlace.EN_PROCESO) {
                        enProceso++;
                    } else {
                        resueltas++;
                    }
                } catch (RuntimeException fallo) {
                    // Solo el identificador y la clase del fallo: el mensaje puede traer un importe (regla 90.2.1).
                    fallidas++;
                    BITACORA.warn(
                            "CU-11 despacho · orden {} no se pudo mover: {}",
                            p.ordenId(),
                            fallo instanceof ErrorDeNegocio e
                                    ? e.codigo().valor()
                                    : fallo.getClass().getSimpleName());
                }
                ultima = Optional.of(p);
            }
        } while (tanda.size() == TANDA);
        return new Corrida(resueltas, enProceso, fallidas);
    }

    /** Con los retiros de negocio apagados, al que ya estaba en camino solo se le pregunta: aunque el banco no lo conozca, no se manda. */
    private RetirosConProveedor.ResultadoDeRetiro mover(Pendiente p, ContextoSesion sistema) {
        return p.deNegocio() && !negocios.habilitados()
                ? retiros.resolver(p.ordenId(), sistema)
                : retiros.despachar(p.ordenId(), sistema);
    }

    /** Lo que habia sin mandar al arrancar; vacio con los retiros de negocio apagados. */
    public Optional<ColaDeRetirosRepositorio.Acumulados> acumulados(ContextoSesion sistema) {
        return negocios.habilitados()
                ? Optional.ofNullable(lectura.execute(
                        t -> datos.conContexto(sistema, dsl -> cola.deNegocios(dsl, negocios.salenDesde()))))
                : Optional.empty();
    }

    public record Corrida(int resueltas, int enProceso, int fallidas) {}
}
