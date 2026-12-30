package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S7.M3 · el consumidor de {@code transparencia.grupo_perfecto_otorgado} (pacto
 * {@code transparencia-garantia-grupo-perfecto-otorgado}): un grupo que cerro su ciclo con todos puntuales recupera su
 * fondo ANTES. No calcula nada propio: reusa {@link CU29DevolverFondo} (el reparto desde el saldo del fondo, el redondeo
 * a la ultima devolucion, el movimiento unico y el asiento hacia el mayor, regla 91). Este caso de uso solo decide SI se
 * llama y con que precondiciones.
 *
 * <p><b>Precondiciones, sin fiarse del evento (regla 98.6):</b>
 * <ul>
 *   <li>el grupo cerro su ciclo: lo afirma el evento, que solo existe porque {@code grupos} emitio
 *       {@code ciclo_cerrado} y {@code transparencia} lo evaluo contra el mayor y los expedientes;
 *   <li>NO hay deudas vivas con el fondo: se cuentan aca, en la base de garantia (su dueno). Un «grupo perfecto» con una
 *       deuda viva es una contradiccion y el mensaje se rechaza (AP-CU29-02), no se reparte plata con dueno.
 * </ul>
 *
 * <p><b>Idempotente en tres capas:</b> la marca del mensaje ({@code evento_consumido}, por {@code event_id}); un fondo ya
 * en cero (cerrado por el flujo normal o devuelto antes) no escribe nada; y la base sostiene un solo movimiento de
 * devolucion por fondo y una devolucion por participante (UNIQUE). Un grupo sin fondo de garantia no tiene nada que
 * devolver ({@code SIN_FONDO}) y el mensaje se marca consumido.
 *
 * <p>La marca y la devolucion van en la MISMA transaccion: si {@code grupos} no responde por el titular de una parte
 * ({@code AP-CU29-07}) no queda ni marca ni devolucion y el mensaje se reintenta.
 */
@Service
public class DevolverElFondoDelGrupoPerfecto {

    static final String CONSUMIDOR = "garantia.devolucion-anticipada-por-grupo-perfecto";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f7");

    public enum Resultado {
        DEVUELTO,
        YA_DEVUELTO,
        SIN_FONDO,
        DUPLICADO,
        ESPERA_FIRMAS
    }

    /** Lo que {@code garantia} lee de {@code transparencia.grupo_perfecto_otorgado}. */
    public record GrupoPerfectoOtorgado(UUID eventoId, UUID correlationId, UUID grupoId, int ciclo) {}

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final DeudaRepositorio deudas;
    private final CU29DevolverFondo devolver;
    private final Consumidos consumidos = new Consumidos("garantia");

    public DevolverElFondoDelGrupoPerfecto(
            Datos datos, FondoRepositorio fondos, DeudaRepositorio deudas, CU29DevolverFondo devolver) {
        this.datos = datos;
        this.fondos = fondos;
        this.deudas = deudas;
        this.devolver = devolver;
    }

    @Transactional
    public Resultado ejecutar(GrupoPerfectoOtorgado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        var estado = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Estado.DUPLICADO;
            }
            if (fondos.delGrupo(dsl, e.grupoId()).isEmpty()) {
                return Estado.SIN_FONDO;
            }
            return new Estado(false, deudas.contarVivasDelGrupo(dsl, e.grupoId()));
        });
        if (estado.duplicado()) {
            return Resultado.DUPLICADO;
        }
        if (estado.sinFondo()) {
            return Resultado.SIN_FONDO;
        }
        var salida = devolver.devolver(
                new CU29DevolverFondo.EntradaDevolucion(e.grupoId(), true, estado.deudasVivas()), ctx);
        if (salida.enEsperaDeFirmas()) {
            return Resultado.ESPERA_FIRMAS;
        }
        return salida.devoluciones().isEmpty() ? Resultado.YA_DEVUELTO : Resultado.DEVUELTO;
    }

    private record Estado(boolean duplicado, int deudasVivas, boolean sinFondo) {
        static final Estado DUPLICADO = new Estado(true, 0, false);
        static final Estado SIN_FONDO = new Estado(false, 0, true);

        Estado(boolean duplicado, int deudasVivas) {
            this(duplicado, deudasVivas, false);
        }
    }
}
