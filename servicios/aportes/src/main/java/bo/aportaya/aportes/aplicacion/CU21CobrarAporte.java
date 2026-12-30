package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.ClaveDePagoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-21 · Cobrar el aporte del periodo.
 *
 * <p>Este servicio **no mueve el saldo**: pide a nucleo-financiero que lo mueva y
 * registra el pago cuando le confirman. El invariante 12 dice que solo el nucleo
 * escribe el libro, y por eso aca no hay ni una linea que toque una billetera.
 *
 * <p>La obligacion se bloquea antes de acreditar. Dos pagos simultaneos sobre la misma
 * cuota sin bloqueo leen el mismo {@code monto_pagado} y los dos escriben el suyo: el
 * segundo pisa al primero, y la persona pago dos veces por una cuota registrada una.
 */
@Service
public class CU21CobrarAporte {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU21CobrarAporte.class);
    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final PagoRepositorio pagos;
    private final Outbox outbox;
    private final MoraDeCuotasVencidas mora;
    private final Reloj reloj;
    private final AvisoDePeriodoRecaudado periodoRecaudado;
    private final RecargoDeLasVencidas recargos;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();
    private final RegistroDelPago registro;
    private final ClaveDePagoRepositorio claves = new ClaveDePagoRepositorio();

    public CU21CobrarAporte(
            Datos datos,
            ObligacionRepositorio obligaciones,
            PagoRepositorio pagos,
            Outbox outbox,
            MoraDeCuotasVencidas mora,
            Reloj reloj) {
        this.mora = mora;
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.periodoRecaudado = new AvisoDePeriodoRecaudado(new RecaudoRepositorio(), outbox);
        this.recargos = new RecargoDeLasVencidas(obligaciones, outbox);
        this.registro = new RegistroDelPago(pagos, obligaciones, outbox);
    }

    @Transactional
    public SalidaCobro acreditar(EntradaCobro entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // La clave se valida ANTES de escribir (invariante 7): el webhook del
            // proveedor llega dos veces mas seguido de lo que uno cree.
            var repetido = repeticion(dsl, entrada);
            if (repetido.isPresent()) {
                return repetido.get();
            }

            var obligacion = obligaciones
                    .bloquear(dsl, entrada.obligacionId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe."));

            // Carril G (hallado con 8 envios simultaneos de la MISMA clave): el reintento que llega mientras el
            // original todavia no
            // confirmo pasa la comprobacion de arriba, espera el candado de la obligacion y, al obtenerlo, la ve PAGADA
            // y recibia
            // AP-CU21-01 en vez de la respuesta del original. Con el candado en la mano se vuelve a mirar: no hay doble
            // cobro
            // (ya no lo habia), pero ahora el reintento recibe lo mismo que el original.
            var repetidoTrasElCandado = repeticion(dsl, entrada);
            if (repetidoTrasElCandado.isPresent()) {
                return repetidoTrasElCandado.get();
            }
            // R-BIL-61 · quien pregunto por esta clave ya sabe que no se hizo: no se puede hacer ahora.
            if (claves.estaCerrada(dsl, obligacion.id(), entrada.claveIdempotencia())) {
                throw new ConflictoDeEstado(
                        CodigoError.de(0, 6), "Ese pago se cerro sin hacerse. Si todavia lo queres, pedilo de nuevo.");
            }

            // AP-CU21-01.
            if ("PAGADO".equals(obligacion.estado()) || "ANULADO".equals(obligacion.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion esta " + obligacion.estado() + ".");
            }
            // AP-CU21-04: el periodo lo resuelve grupos y llega ya decidido — este
            // servicio no lee el esquema de grupos (invariante 11).
            // La reposicion al fondo (ADR-056) es una deuda, no una cuota del periodo: se paga aunque ya haya cerrado.
            if (!entrada.periodoAbierto() && !"REPOSICION_COBERTURA".equals(obligacion.tipo())) {
                throw new ErrorDeNegocio(CodigoError.de(21, 4), "El periodo ya se cerro.");
            }
            // AP-CU21-18: con un pago esperando el debito, otro cobraria la misma cuota dos veces.
            if (enProceso.hayEn(dsl, obligacion.id())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 18),
                        "Ya hay un pago de esta cuota en proceso. Espera a que se confirme: no se te cobro de nuevo.");
            }
            // AP-CU21-02: pagar de mas no es un favor, es un descuadre. El excedente
            // se devuelve por su propio camino, no se mete en la cuota.
            if (entrada.monto().esMayorQue(obligacion.saldo().pendiente())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 2),
                        "El monto no coincide: falta " + obligacion.saldo().pendiente() + ".");
            }

            if (CU21PagarConSaldo.CANAL_SALDO.equals(entrada.canal())) {
                return registro.pedirElDebito(dsl, entrada, obligacion, ahora, ctx);
            }

            // EJEC-20 · candado del periodo y faltante ANTES del pago, para avisar solo en la transicion.
            boolean periodoYaCompleto = periodoRecaudado.antes(dsl, obligacion);

            UUID pagoId = registro.registrar(dsl, entrada, obligacion, PagoEnProcesoRepositorio.ACREDITADO, ahora, ctx);

            var saldoDespues = new SaldoDeLaObligacion.Estado(
                    obligacion.saldo().esperado(),
                    obligacion.saldo().pagado().mas(entrada.monto()),
                    obligacion.saldo().condonado(),
                    obligacion.saldo().cubiertoPorGarantia());
            String estadoSinMora = SaldoDeLaObligacion.estadoSinMora(saldoDespues);

            if (!obligaciones.acreditar(
                    dsl, obligacion.id(), entrada.monto(), estadoSinMora, obligacion.version(), ahora)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 1), "Otro pago modifico esa obligacion primero: reintenta.");
            }
            // R19-07 · un pago parcial sobre una cuota con la gracia vencida la deja EN_MORA por el unico punto que
            // avisa (una vez por cuota). El dia de la obligacion es el de La Paz, no el de UTC (lo resuelve el Reloj):
            // a las 21:00 de La Paz del ultimo dia de gracia, UTC ya marca el dia siguiente y la persona quedaria en
            // mora por pagar a tiempo.
            String estadoNuevo = mora.alMoverElSaldo(
                    dsl,
                    obligacion.id(),
                    estadoSinMora,
                    MoraDeCuotasVencidas.POR_COBRO_PARCIAL,
                    UUID.fromString(ctx.traza().id()));

            // El movimiento de dinero lo hace nucleo-financiero, no este servicio.
            registro.avisar(dsl, pagoId, obligacion, entrada, estadoNuevo, ctx);
            periodoRecaudado.siSeCompleto(
                    dsl,
                    periodoYaCompleto,
                    obligacion,
                    UUID.fromString(ctx.traza().id()),
                    ahora);

            // Regla 90.2.1: solo identificadores; el importe es atribuible a una persona.
            BITACORA.info(
                    "CU-21 · Aporte cobrado registrado: pago={}, obligacion={}, estado={}",
                    pagoId,
                    obligacion.id(),
                    estadoNuevo);
            return new SalidaCobro(
                    pagoId,
                    obligacion.id(),
                    estadoNuevo,
                    saldoDespues.pendiente(),
                    true,
                    PagoEnProcesoRepositorio.ACREDITADO);
        });
    }

    /**
     * El pago que ESTA persona ya hizo con esta clave, sin preguntarle nada a otro servicio: con grupos caido, quien repite
     * recibe el mismo pago y no un error. El de otra persona no se muestra: sigue el camino de siempre, donde decide grupos.
     */
    @Transactional(readOnly = true)
    public Optional<SalidaCobro> yaPagadoPor(String clave, UUID obligacionId, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> enProceso.loRegistro(dsl, obligacionId, clave, ctx.usuarioId())
                        ? repeticion(dsl, obligacionId, clave)
                        : Optional.empty());
    }

    private Optional<SalidaCobro> repeticion(DSLContext dsl, EntradaCobro entrada) {
        return repeticion(dsl, entrada.obligacionId(), entrada.claveIdempotencia());
    }

    /** El resultado del pago que ya uso esta clave sobre esta obligacion, si lo hay. */
    private Optional<SalidaCobro> repeticion(DSLContext dsl, UUID obligacionId, String clave) {
        return pagos.porClaveIdempotencia(dsl, obligacionId, clave).map(pagoId -> {
            BITACORA.info(
                    // Regla 90.2.1: la clave de idempotencia no se loguea; el pago ya la identifica.
                    "CU-21 · Cobro de aporte reintento idempotente: pago={}, obligacion={}", pagoId, obligacionId);
            var pago = pagos.ver(dsl, pagoId).orElseThrow();
            var obligacion = obligaciones.ver(dsl, pago.obligacionId()).orElseThrow();
            return new SalidaCobro(
                    pago.id(),
                    obligacion.id(),
                    obligacion.estado(),
                    obligacion.saldo().pendiente(),
                    false,
                    pago.estado());
        });
    }

    /**
     * Trabajo diario: genera el recargo de las vencidas.
     *
     * <p>**Uno por obligacion, no uno por corrida.** Si el trabajo corre dos veces el
     * mismo dia —o si se reintenta tras un fallo— la persona no puede terminar con dos
     * recargos por el mismo atraso.
     */
    @Transactional
    public SalidaRecargos generarRecargos(ContextoSesion ctx) {
        LocalDate hoy = reloj.hoy();

        return datos.conContexto(ctx, dsl -> {
            List<UUID> generados =
                    recargos.generar(dsl, hoy, UUID.fromString(ctx.traza().id()));
            return new SalidaRecargos(generados.size(), generados);
        });
    }

    /** De quien es la obligacion y de que periodo: lo que `grupos` necesita para decir si se puede pagar. */
    @Transactional(readOnly = true)
    public Optional<ContextoDeObligacion> contextoDe(UUID obligacionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> obligaciones
                .ver(dsl, obligacionId)
                .map(o -> new ContextoDeObligacion(o.participanteId(), o.periodoId())));
    }

    public record ContextoDeObligacion(UUID participanteId, UUID periodoId) {}

    public record EntradaCobro(
            String claveIdempotencia,
            UUID obligacionId,
            Dinero monto,
            Dinero comision,
            String canal,
            String referenciaProveedor,
            Optional<UUID> proveedorId,
            boolean periodoAbierto,
            Optional<HechosDeGrupos.Rotulo> rotulo) {

        /** Sin rotulo del periodo (B-58): el aviso del cobro sale sin {@code grupoNombre} ni {@code periodoNumero}. */
        public EntradaCobro(
                String claveIdempotencia,
                UUID obligacionId,
                Dinero monto,
                Dinero comision,
                String canal,
                String referenciaProveedor,
                Optional<UUID> proveedorId,
                boolean periodoAbierto) {
            this(
                    claveIdempotencia,
                    obligacionId,
                    monto,
                    comision,
                    canal,
                    referenciaProveedor,
                    proveedorId,
                    periodoAbierto,
                    Optional.empty());
        }
    }

    public record SalidaCobro(
            UUID pagoId,
            UUID obligacionId,
            String estadoObligacion,
            Dinero pendiente,
            boolean esNuevo,
            String estadoPago) {}

    public record SalidaRecargos(int generados, List<UUID> obligacionesDeRecargo) {}
}
