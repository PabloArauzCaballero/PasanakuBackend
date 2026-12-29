package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.entregas.infraestructura.PagosAPersonaRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;

/**
 * CU-28 · Las precondiciones de emitir una orden de desembolso, separadas de la escritura (EJEC10): entrega
 * AUTORIZADA, quien autorizo no emite (R1), step-up de quien emite (B-20), cuenta DEL BENEFICIARIO (R10-01), verificada y
 * fuera de enfriamiento,
 * sin medida vigente, saldo retenido segun el servidor (R2) y ninguna otra orden viva (R-DES-01). Corre dentro de la
 * transaccion de {@link CU28EmitirDesembolso#emitir} y con su contexto: no abre otra.
 */
final class CondicionesDeEmision {

    private final EntregaRepositorio entregas;
    private final CuentaDestinoRepositorio cuentas;
    private final FondeoRepositorio fondeos;
    private final DesembolsoRepositorio desembolsos;
    private final ExigenciaDeStepUp stepUp;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();

    CondicionesDeEmision(
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            FondeoRepositorio fondeos,
            DesembolsoRepositorio desembolsos,
            ExigenciaDeStepUp stepUp) {
        this.entregas = entregas;
        this.cuentas = cuentas;
        this.fondeos = fondeos;
        this.desembolsos = desembolsos;
        this.stepUp = stepUp;
    }

    record Listas(EntregaRepositorio.Entrega entrega, CuentaDestinoRepositorio.Cuenta cuenta) {}

    Listas comprobar(
            org.jooq.DSLContext dsl,
            CU28EmitirDesembolso.EntradaOrden entrada,
            RecaudoAntesDeEmitir.Afirmado afirmado,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        // Con candado: dos emisiones de la misma entrega se ponen en fila (la segunda ve la orden viva).
        var entrega = entregas.bloquear(dsl, entrada.entregaId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 1), "Esa entrega no existe."));
        // AP-CU28-01: no se desembolsa una entrega sin autorizar. La autorizacion
        // es la firma de que alguien reviso que corresponde pagarle a esa persona.
        if (!"AUTORIZADA".equals(entrega.estado())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 1), "La entrega esta " + entrega.estado() + ": todavia no se desembolsa.");
        }
        // AP-CU22-04 · R-SEG-04 (R1, EJEC10): quien autorizo no emite. La pantalla no es barrera (regla 95.6.1):
        // se decide aca, y la base lo respalda con ck_entrega_segregacion al anotar ejecutada_por.
        // H3.S2.M1: el actor SISTEMA no es una persona (no hay cuatro ojos que cruzar ni segundo factor que pedir); las
        // precondiciones DE DINERO de abajo (recaudo, cuenta, medida, orden viva) valen igual para el.
        boolean sistema = ctx.esSistema();
        if (!sistema && ctx.usuarioId().equals(entrega.autorizadaPor())) {
            throw segregacionIncumplida();
        }

        // AP-CU28-22 · R10-43: una orden anterior de esta entrega (CANCELADA o RECHAZADA) tiene un pago informado por
        // el
        // proveedor que nadie concilio: emitir otra puede ser pagar dos veces. Antes del step-up: no gasta la
        // evidencia.
        if (desembolsos.pagoSinConciliar(dsl, entrega.id())) {
            throw new PagoSinConciliar();
        }

        if (!sistema) {
            stepUp.exigir(
                    dsl,
                    ctx,
                    entrada.entregaId(),
                    entrega.neto(),
                    entrada.evidenciaMfa(),
                    ExigenciaDeStepUp.Acto.EMITIR_DESEMBOLSO,
                    ahora);
        }

        var cuenta = cuentas.ver(dsl, entrada.cuentaDestinoId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 2), "Esa cuenta de destino no existe."));
        // AP-CU28-02 · R-DES-02: la BASE tambien lo impide
        // (tg_orden_desembolso_cuenta_verificada); se comprueba aca para que sea
        // una regla de negocio con su mensaje y no un error 500.
        if (!cuenta.estaVerificada()) {
            throw new ErrorDeNegocio(CodigoError.de(28, 2), "No se ordena un desembolso a una cuenta sin verificar.");
        }
        // AP-CU28-12/13 · R-DES-02 (R10-01, EJEC10): el pozo va a una cuenta DEL BENEFICIARIO de esta entrega, nunca a
        // la que elija quien emite. El usuario beneficiario lo resuelve la MISMA funcion que usa la base
        // (fn_ent_usuario_beneficiario: titulo cedido o titular del turno publicado por grupos); sin el, no se paga.
        var beneficiario = entregas.usuarioBeneficiario(dsl, entrega.id());
        if (beneficiario.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 13),
                    "Todavia no se puede confirmar quien es el titular del cobro de esta entrega: no se ordena el pago.");
        }
        if (!beneficiario.get().equals(cuenta.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 12),
                    "Esa cuenta no es del beneficiario de la entrega: el pago va solo a la suya.");
        }
        // La ventana de enfriamiento sigue corriendo: verificada no es utilizable.
        if (cuenta.bloqueadaHasta() != null && ahora.isBefore(cuenta.bloqueadaHasta())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 2),
                    "Esa cuenta esta en su ventana de enfriamiento hasta " + cuenta.bloqueadaHasta() + ".");
        }
        // AP-CU28-29: el banco ya devolvio esta plata porque esa cuenta no la puede recibir. Volveria a rebotar: el
        // beneficiario tiene que registrar otra.
        if (devoluciones.devueltaDeEsaCuenta(
                dsl,
                entrega.id(),
                cuenta.id(),
                bo.aportaya.entregas.dominio.MotivoDeDevolucion.impidenLaMismaCuenta())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 29),
                    "El banco devolvio esta entrega porque esa cuenta no la puede recibir: hace falta otra cuenta del"
                            + " beneficiario.");
        }
        // AP-CU28-08 · CU-134 (D-11): con medida vigente la entrega sigue AUTORIZADA y retenida hasta que se
        // levante. La consulta a identidad la hizo quien orquesta, fuera de esta transaccion. Condicion 125: lo mismo,
        // con
        // el mismo codigo y texto, si la persona no tiene salidas; desde aca no se distingue cual es.
        if (entrada.retenidaPorMedida() || !PagosAPersonaRepositorio.habilitados(dsl, beneficiario.get())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 8),
                    "La entrega queda retenida: hay una medida vigente sobre la cuenta del beneficiario,"
                            + " o no se pudo confirmar que no la haya.");
        }
        // AP-CU28-04 (R2, EJEC10): sin el saldo retenido, desembolsar seria pagar con plata que todavia puede
        // gastarse en otra cosa. Lo decide el SERVIDOR desde su fuente (el fondeo del pozo de ESTA entrega,
        // afirmado por aportes), nunca un booleano del pedido (regla 90.1.7, 91.1.5).
        if (!saldoRetenido(dsl, entrega)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 4),
                    "El saldo de la entrega no esta retenido: su pozo no esta fondeado y completo, no se ordena el"
                            + " pago.");
        }
        // AP-CU28-23/24 · R20-01 (EJEC-20b, reglas 98.4.2 y 91.3): el fondeo es una foto del recaudo; entre el fondeo y
        // este instante una reversa (CU-14), un reembolso (CU-19) o la compensacion de nucleo (CU-21) pueden haber
        // devuelto cuotas a pendiente. La cifra con la que sale la plata se lee de su dueño, recien preguntada.
        exigirRecaudoVigente(dsl, entrega, afirmado.recaudo());
        exigirTitularVigente(afirmado);
        // AP-CU28-09 · R-DES-01: una orden VIVA por entrega. El indice unico es la barrera; esto da el codigo y el
        // mensaje del contrato antes de chocar contra el.
        var viva = desembolsos.vivaDe(dsl, entrada.entregaId());
        if (viva.isPresent()) {
            throw new OrdenVivaExistente(viva.get().id());
        }
        return new Listas(entrega, cuenta);
    }

    /**
     * El pozo de ESTA entrega esta cobrado y reservado para ella: su fondeo esta FONDEADO, sin pendiente, en la moneda
     * de la entrega y cubre su neto (confirmado + fondo mutual + empresa). Una entrega sin fondeo (liquidada por el
     * camino retirado en F1.L2.M09) no tiene nada que lo afirme. La retencion en el mayor de nucleo-financiero no tiene
     * consulta publicada: queda registrada como pendiente de contrato (A1 del plan de EJEC10).
     */
    private boolean saldoRetenido(org.jooq.DSLContext dsl, EntregaRepositorio.Entrega entrega) {
        return fondeos.deLaEntrega(dsl, entrega.id())
                .filter(f -> "FONDEADO".equals(f.estado()))
                .map(FondeoRepositorio.Fondeo::cifras)
                .filter(c -> c.pendiente().esCero())
                .filter(c -> c.pozo().moneda() == entrega.neto().moneda())
                .map(c -> !c.confirmado().mas(c.cubiertoMutual()).esMenorQue(entrega.neto()))
                .orElse(false);
    }

    /**
     * El periodo de la entrega sigue recaudado segun {@code aportes}: el faltante que informa HOY no supera el pendiente
     * que el fondeo dejo registrado (cero en un pozo FONDEADO). Sin respuesta del dueño no se paga (denegar por omision,
     * mismo fallback que el fondeo: el usuario ve «procesando» y reintenta con la misma clave).
     */
    private void exigirRecaudoVigente(
            org.jooq.DSLContext dsl,
            EntregaRepositorio.Entrega entrega,
            java.util.Optional<RecaudoDelPozo.Recaudo> recaudoVigente) {
        var recaudo = recaudoVigente
                .filter(r -> r.periodoId().equals(entrega.periodoId()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(28, 24),
                        "No se pudo confirmar con aportes que el periodo siga recaudado: no se ordena el pago."
                                + " Reintenta en unos minutos con la misma clave."));
        var pendienteDelFondeo = fondeos.deLaEntrega(dsl, entrega.id())
                .map(f -> f.cifras().pendiente())
                .orElse(Dinero.cero(entrega.neto().moneda()));
        var faltante = recaudo.faltante();
        if (faltante.moneda() != pendienteDelFondeo.moneda() || faltante.esMayorQue(pendienteDelFondeo)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 23),
                    "El periodo de esta entrega ya no esta recaudado: segun aportes faltan " + faltante + " "
                            + faltante.moneda()
                            + " (una reversa o un reembolso devolvio cuotas a pendiente). No se ordena el pago.",
                    java.util.Map.of(
                            "faltante",
                            faltante.monto().toPlainString(),
                            "moneda",
                            faltante.moneda().name()));
        }
    }

    /**
     * AP-CU28-26: quien se retiro del grupo no cobra la bolsa, aunque la entrega ya estuviera autorizada a su nombre: lo suyo
     * vuelve como devolucion de lo que aporto. Sin respuesta, o si grupos nombra a otra persona que la copia todavia no
     * conoce (un traspaso en camino), no se paga y se reintenta.
     */
    private static void exigirTitularVigente(RecaudoAntesDeEmitir.Afirmado afirmado) {
        var titular = afirmado.titular().map(t -> t.participanteId());
        if (titular.isPresent() && titular.get().isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 26),
                    "Ese turno ya no tiene dueño: no se ordena el pago y la plata queda en el grupo.");
        }
        boolean esElMismo = titular.isPresent()
                && (afirmado.titularEsperado().isEmpty()
                        || afirmado.titularEsperado().equals(titular.get()));
        if (!esElMismo) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 27),
                    "No se pudo confirmar con grupos quien es el dueño del turno: no se ordena el pago."
                            + " Reintenta en unos minutos con la misma clave.");
        }
    }

    static ErrorDeNegocio segregacionIncumplida() {
        return new ErrorDeNegocio(
                CodigoError.de(22, 4),
                "Quien autorizo la entrega no emite su orden de desembolso: la tiene que emitir otra persona.");
    }

    /** Lo que rechaza la base, con el codigo del contrato; lo demas sigue su camino (409 o 500 del manejador comun). */
    static RuntimeException traducir(org.jooq.exception.DataAccessException rechazo) {
        String mensaje = String.valueOf(rechazo.getMessage());
        if (mensaje.contains("uq_orden_desembolso_viva_de_entrega")) {
            return new OrdenVivaExistente(null);
        }
        if (mensaje.contains("ck_entrega_segregacion")) {
            return segregacionIncumplida();
        }
        return rechazo;
    }
}
