package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.CuadreContable;
import bo.aportaya.erp.dominio.DocumentoDeEstadoFinanciero;
import bo.aportaya.erp.dominio.DocumentoDeEstadoFinanciero.Situacion;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PresupuestoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-106 · Generar el estado financiero del periodo.
 *
 * <p>**Sale de los saldos, no de un total guardado.** Un balance que arrastra un numero
 * de otra tabla puede quedar desactualizado sin que nadie lo note, y el dia que alguien
 * lo compare contra el mayor la diferencia no se explica.
 *
 * <p>**Un solo definitivo por periodo y tipo** (R-CTB-08), y recien con el mes cerrado. Antes
 * del cierre hay a lo sumo uno provisorio, que no ocupa su lugar. El documento sellado dice cual es.
 *
 * <p>Y **la ecuacion tiene que cerrar**: activo = pasivo + patrimonio. Publicar un
 * balance que no cierra es publicar un numero que nadie puede usar.
 */
@Service
public class CU106GenerarEstadoFinanciero {

    private final Datos datos;
    private final PresupuestoRepositorio presupuestos;
    private final PeriodoRepositorio periodos;
    private final LibroContable libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public CU106GenerarEstadoFinanciero(
            Datos datos,
            PresupuestoRepositorio presupuestos,
            PeriodoRepositorio periodos,
            LibroContable libro,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.presupuestos = presupuestos;
        this.periodos = periodos;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /**
     * Los saldos son del libro de {@code nucleo-financiero} y se le preguntan por contrato ANTES y FUERA de la
     * transaccion (H4.S5.M1, regla 98.1.1, invariante 6). Sin respuesta no se genera (AP-CU106-05); con mas de una
     * moneda tampoco, porque un balance no suma BOB con USD (AP-CU106-06, regla 91.1.2).
     */
    public SalidaEstado generar(UUID periodoId, String tipo, ContextoSesion ctx) {
        // Se mira ANTES de leer el libro: si el mes cierra en el medio, esos saldos pueden no ser los del cierre.
        boolean cerrado = transaccion
                .execute(e -> datos.conContexto(ctx, dsl -> periodos.periodoPorId(dsl, periodoId)))
                .map(p -> "CERRADO".equals(p.estado()))
                .orElseThrow(CU106GenerarEstadoFinanciero::noExiste);
        var delLibro = libro.saldosDelPeriodo(periodoId)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(106, 5),
                        "No se pudo leer el libro del periodo en el nucleo financiero: el estado no se genera hasta"
                                + " poder leerlo entero."));
        if (delLibro.monedas() > 1) {
            throw new ErrorDeNegocio(
                    CodigoError.de(106, 6),
                    "El periodo tiene saldos en mas de una moneda: un estado financiero no suma monedas distintas.");
        }

        return guardar(periodoId, tipo, cerrado, delLibro, ctx).orElseGet(() -> generar(periodoId, tipo, ctx));
    }

    /** Vacio si el mes cerro despues de leer el libro: hay que volver a leerlo. Un mes cerrado no se reabre. */
    private Optional<SalidaEstado> guardar(
            UUID periodoId, String tipo, boolean cerrado, LibroContable.SaldosDelPeriodo delLibro, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var situacion = Situacion.segun(cerrado);
        return transaccion.execute(estadoDeLaTransaccion -> datos.conContexto(ctx, dsl -> {
            if (periodos.tomarYVerSiCerro(dsl, periodoId).orElseThrow(CU106GenerarEstadoFinanciero::noExiste)
                    != cerrado) {
                return Optional.<SalidaEstado>empty();
            }
            var periodo = periodos.periodoPorId(dsl, periodoId).orElseThrow(CU106GenerarEstadoFinanciero::noExiste);

            var yaGenerado = presupuestos.estadoDe(dsl, periodoId, tipo, situacion);
            if (yaGenerado.isPresent()) {
                // R-CTB-08: uno por periodo, tipo y situacion. Se devuelve el que hay en vez de
                // generar un segundo que lo contradiga.
                throw new ErrorDeNegocio(
                        CodigoError.de(106, 1),
                        "Ya existe un " + tipo + " " + situacion.name().toLowerCase(Locale.ROOT) + " del periodo "
                                + periodo.mes() + ".",
                        Map.of("estadoId", yaGenerado.get().toString()));
            }

            var saldos = delLibro.saldos().stream()
                    .map(s -> new CuadreContable.SaldoDeCuenta(s.codigo(), s.tipo(), s.saldo()))
                    .toList();

            var estado =
                    "BALANCE_GENERAL".equals(tipo) ? CuadreContable.balance(saldos) : CuadreContable.resultados(saldos);

            // AP-CU106-03: un balance que no cierra no se publica. Guardarlo igual
            // dejaria un documento firmado con una inconsistencia adentro.
            if (!estado.ecuacionCierra()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(106, 2),
                        "La ecuacion contable no cierra: diferencia de "
                                + estado.diferencia().toPlainString() + ".");
            }

            String datosJson = serializar(estado, situacion);
            String hash = sha256(datosJson);
            UUID id = presupuestos.guardarEstado(dsl, periodoId, tipo, ctx.usuarioId(), datosJson, hash, ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.estado_financiero_generado",
                            "estado_financiero_generado",
                            id,
                            Map.of(
                                    "tipo",
                                    tipo,
                                    "situacion",
                                    situacion.name(),
                                    "mes",
                                    Integer.toString(periodo.mes()),
                                    "hashContenido",
                                    hash,
                                    "cuentasConsideradas",
                                    Integer.toString(saldos.size())),
                            UUID.fromString(ctx.traza().id())));

            return Optional.of(new SalidaEstado(id, tipo, situacion == Situacion.PROVISORIO, estado, hash, ahora));
        }));
    }

    private static ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(106, 2), "Ese periodo no existe.");
    }

    /**
     * Comprueba que una plantilla de asiento sea aplicable.
     *
     * <p>**Ninguna linea puede apuntar a una cuenta sumarizadora** (R-CTB-02): una
     * sumarizadora es un total, no un destino, y {@code fn_ctb_cuenta_de_movimiento} lo
     * rechazaria recien al escribir el movimiento — con la transaccion entera ya armada.
     * Decirlo al validar la plantilla evita descubrirlo en el peor momento.
     *
     * <p>Y las lineas tienen que estar **balanceadas**: al menos un debe y al menos un
     * haber. Una plantilla con dos debes no puede producir un asiento cuadrado.
     */
    public Plantilla validarPlantilla(UUID plantillaId, ContextoSesion ctx) {
        // Las lineas son de este esquema; si cada cuenta es de movimiento lo dice el libro, por contrato y fuera de la
        // transaccion (H4.S5.M1). Una linea cuya cuenta el libro no conoce se descarta, como lo hacia el JOIN.
        var propias = transaccion.execute(estadoDeLaTransaccion ->
                datos.conContexto(ctx, dsl -> presupuestos.lineasDePlantilla(dsl, plantillaId)));
        var marcas = libro.cuentasDeMovimiento(propias.stream()
                        .map(PresupuestoRepositorio.LineaDePlantilla::cuentaId)
                        .toList())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(106, 5),
                        "No se pudo confirmar con el nucleo financiero que las cuentas de la plantilla sean de"
                                + " movimiento: no se valida a ciegas."));
        var lineas = propias.stream()
                .filter(l -> marcas.containsKey(l.cuentaId()))
                .map(l -> new LineaPlantilla(l.orden(), l.cuentaId(), l.tipoMovimiento(), marcas.get(l.cuentaId())))
                .toList();
        if (lineas.isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.de(106, 2), "Esa plantilla no tiene lineas.");
        }
        var sumarizadoras = lineas.stream()
                .filter(l -> !l.esCuentaDeMovimiento())
                .map(l -> "orden " + l.orden())
                .toList();
        if (!sumarizadoras.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(106, 2),
                    "La plantilla apunta a cuentas sumarizadoras en " + String.join(", ", sumarizadoras)
                            + " (R-CTB-02).");
        }
        long debes =
                lineas.stream().filter(l -> "DEBE".equals(l.tipoMovimiento())).count();
        long haberes = lineas.size() - debes;
        if (debes == 0 || haberes == 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(106, 2),
                    "La plantilla no esta balanceada: %d debe y %d haber.".formatted(debes, haberes));
        }
        return new Plantilla(plantillaId, lineas.size(), (int) debes, (int) haberes);
    }

    /**
     * @param esCuentaDeMovimiento si es falso, la plantilla apunta a una sumarizadora y el asiento se rechazaria:
     *     mejor decirlo al aplicarla que al escribirla
     */
    public record LineaPlantilla(int orden, UUID cuentaId, String tipoMovimiento, boolean esCuentaDeMovimiento) {}

    public record Plantilla(UUID plantillaId, int lineas, int debes, int haberes) {}

    /** El texto canonico vive en {@link DocumentoDeEstadoFinanciero}: la descarga lo reconstruye igual. */
    private String serializar(CuadreContable.Estado estado, Situacion situacion) {
        return DocumentoDeEstadoFinanciero.canonico(
                estado.tipo(),
                Optional.of(situacion.name()),
                estado.renglones().stream()
                        .map(r -> new DocumentoDeEstadoFinanciero.Renglon(r.concepto(), r.monto()))
                        .toList());
    }

    private String sha256(String contenido) {
        return DocumentoDeEstadoFinanciero.sha256(contenido);
    }

    public record SalidaEstado(
            UUID estadoId,
            String tipo,
            boolean provisorio,
            CuadreContable.Estado estado,
            String hashContenido,
            OffsetDateTime generadoEn) {}
}
