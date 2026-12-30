package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-41 · Detectar umbral y registrar el formulario PCC-01.
 *
 * <p>Detecta cuando una operacion —o una acumulacion— obliga a pedir la declaracion de
 * origen y destino de fondos, **de forma reproducible**: se guarda el tipo de cambio
 * aplicado y el umbral vigente al momento (R-UIF-04, R-UIF-01). Revisar el registro dos
 * años despues tiene que dar el mismo resultado que se reporto.
 *
 * <p>**La ventana reinicia tras superar el umbral** (R-UIF-03). Sin reinicio, un usuario
 * que cruza el umbral una vez quedaria cruzandolo todos los dias por arrastre, y el
 * formulario perderia su sentido: dejaria de señalar el hecho y pasaria a señalar a la
 * persona.
 *
 * <p>Una operacion exenta **queda registrada igual**, con su motivo. No registrarla
 * seria no poder demostrar despues por que no se reporto.
 *
 * <p>No publica ningun evento ni avisa a la persona: que exista un formulario lo sabe solo cumplimiento, y lo lee de su
 * tabla.
 */
@Service
public class CU41RegistrarPcc01 {

    /** Motivo de un registro que todavia no tiene origen y destino. La pantalla de pendientes lo busca por este texto. */
    public static final String DECLARACION_PENDIENTE = "Declaracion de origen y destino pendiente (art. 52 par. II)";

    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("yyyy-MM");

    private final Datos datos;
    private final OperacionRelevanteRepositorio operaciones;
    private final Reloj reloj;

    public CU41RegistrarPcc01(Datos datos, OperacionRelevanteRepositorio operaciones, Reloj reloj) {
        this.datos = datos;
        this.operaciones = operaciones;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaUmbral registrar(EntradaUmbral entrada, ContextoSesion ctx) {
        // AP-CU41-02 · operativa propia: sin titular identificado la operacion es de la
        // entidad consigo misma y queda exenta del formulario.
        if (entrada.usuarioId() == null) {
            throw new ErrorDeNegocio(
                    CodigoError.de(41, 2), "La operacion no tiene titular: es operativa propia y queda exenta.");
        }
        // AP-CU41-01 · R-UIF-04. Sin cotizacion no se convierte, y un umbral que no se
        // puede reproducir no se puede defender.
        if (!"USD".equals(entrada.moneda()) && entrada.enDolares() == null) {
            throw new ErrorDeNegocio(
                    CodigoError.de(41, 1),
                    "No hay tipo de cambio " + entrada.moneda() + " -> USD al " + entrada.fecha() + ".");
        }

        // Llega medido: aca no se convierte de nuevo, asi el registro dice lo mismo que la medicion.
        EnDolares enDolares = entrada.medida();
        BigDecimal montoUsd = enDolares.monto();

        return datos.conContexto(ctx, dsl -> {
            var umbrales = operaciones.umbralesVigentes(dsl, entrada.concepto(), entrada.fecha());
            var registros = new ArrayList<Registro>();
            boolean requiereDeclaracion = false;

            for (var umbral : umbrales) {
                if (!formularioDeEsteCasoDeUso(umbral.formulario())) {
                    continue;
                }
                BigDecimal medido =
                        umbral.esAcumulado() ? entrada.acumuladoEnVentana().add(montoUsd) : montoUsd;
                if (medido.compareTo(umbral.umbralUsd()) < 0) {
                    continue;
                }
                // R-UIF-13 · invariante 7: la clave se valida antes de escribir.
                var yaEsta = operaciones.registroDe(dsl, entrada.transaccionId(), umbral.id());
                if (yaEsta.isPresent()) {
                    registros.add(new Registro(yaEsta.get(), umbral.formulario(), umbral.esAcumulado(), medido, false));
                    continue;
                }

                LocalDate desde = umbral.esAcumulado() ? entrada.fecha().minusDays(umbral.ventanaDias() - 1L) : null;
                // El registro nace siempre en el momento de la deteccion. Si todavia no hay declaracion, nace con el
                // motivo que lo dice (art. 52 par. II y flujo 5a): asi cuenta en su periodo, cierra su ventana y se ve
                // como pendiente. La declaracion que llegue despues queda en su propia tabla, porque este registro no
                // se edita (R-AUD-01).
                boolean sinDeclarar =
                        umbral.exigeDeclaracion() && !entrada.exento() && entrada.origenDeclarado() == null;
                requiereDeclaracion = requiereDeclaracion || sinDeclarar;

                UUID id = operaciones.registrar(
                        dsl,
                        new OperacionRelevanteRepositorio.Registro(
                                entrada.usuarioId(),
                                entrada.transaccionId(),
                                umbral.id(),
                                umbral.esAcumulado() ? entrada.inicioDeVentanaId() : null,
                                umbral.formulario(),
                                umbral.concepto(),
                                umbral.esAcumulado(),
                                entrada.ventanaDesde() != null ? entrada.ventanaDesde() : desde,
                                umbral.esAcumulado() ? entrada.fecha() : null,
                                entrada.monto(),
                                entrada.moneda(),
                                medido,
                                enDolares.tasa(),
                                enDolares.cotizacionId(),
                                montoUsd,
                                umbral.umbralUsd(),
                                entrada.exento(),
                                sinDeclarar
                                        ? DECLARACION_PENDIENTE
                                        : entrada.exento() ? entrada.motivoDeExencion() : null,
                                entrada.origenDeclarado(),
                                entrada.destinoDeclarado(),
                                entrada.fecha().format(PERIODO),
                                entrada.ocurridaEn()));

                registros.add(new Registro(id, umbral.formulario(), umbral.esAcumulado(), medido, true));
            }

            return new SalidaUmbral(
                    List.copyOf(registros), requiereDeclaracion, entrada.fecha().format(PERIODO));
        });
    }

    /** CU-41 se ocupa del PCC-01; los ROG son de CU-42, con su propia clasificacion. */
    private boolean formularioDeEsteCasoDeUso(String formulario) {
        return "PCC-01".equals(formulario);
    }

    /**
     * Guarda la declaracion de origen de una operacion y deja su registro. Si el registro ya existia, pendiente, no se
     * edita: la declaracion queda asociada por la transaccion y con eso deja de estar pendiente.
     */
    @Transactional
    public SalidaUmbral declarar(EntradaDeclaracion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        EntradaUmbral u = entrada.umbral();
        datos.conContexto(
                ctx,
                dsl -> operaciones.declararOrigen(
                        dsl,
                        u.usuarioId(),
                        u.transaccionId(),
                        u.monto(),
                        u.moneda(),
                        entrada.origen(),
                        entrada.destino(),
                        entrada.descripcion(),
                        ahora));
        return registrar(
                new EntradaUmbral(
                        u.usuarioId(),
                        u.transaccionId(),
                        u.concepto(),
                        u.monto(),
                        u.moneda(),
                        u.enDolares(),
                        u.acumuladoEnVentana(),
                        u.inicioDeVentanaId(),
                        u.ventanaDesde(),
                        u.fecha(),
                        u.ocurridaEn(),
                        false,
                        null,
                        entrada.origen(),
                        entrada.destino()),
                ctx);
    }

    public record EntradaDeclaracion(EntradaUmbral umbral, String origen, String destino, String descripcion) {}

    /**
     * @param enDolares lo medido, con su cotizacion; nulo solo si la operacion es en dolares
     * @param acumuladoEnVentana lo que ya suma la ventana SIN esta operacion. Lo calcula
     *     quien posee las transacciones (invariante 11) y llega resuelto
     * @param inicioDeVentanaId el registro que cerro la ventana anterior: la nueva empieza en la operacion que le sigue
     */
    public record EntradaUmbral(
            UUID usuarioId,
            UUID transaccionId,
            String concepto,
            BigDecimal monto,
            String moneda,
            EnDolares enDolares,
            BigDecimal acumuladoEnVentana,
            UUID inicioDeVentanaId,
            LocalDate ventanaDesde,
            LocalDate fecha,
            OffsetDateTime ocurridaEn,
            boolean exento,
            String motivoDeExencion,
            String origenDeclarado,
            String destinoDeclarado) {

        /** Una operacion en dolares no necesita cotizacion. */
        EnDolares medida() {
            return enDolares == null ? EnDolares.sinConvertir(monto) : enDolares;
        }
    }

    public record Registro(
            UUID registroId, String formulario, boolean esAcumulada, BigDecimal montoAcumuladoUsd, boolean esNuevo) {}

    public record SalidaUmbral(List<Registro> registros, boolean requiereDeclaracion, String periodoRemision) {}
}
