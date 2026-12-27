package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU12AcreditarRescate;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino;
import bo.aportaya.nucleofinanciero.aplicacion.CU16CerrarBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ResolverDestino;
import bo.aportaya.nucleofinanciero.aplicacion.TransferenciaConfirmada;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoPorConfirmar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaAcreditacionRescate;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaCierre;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDebitoInversion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDestinoDeTransferencia;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaAcreditacionRescate;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCierreBilletera;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaEjecucionDeRetencion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaTransferencia;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Las dos operaciones que dependen de hechos de otros servicios.
 *
 * <p>Transferir a un alias y cerrar una billetera tienen la misma forma: **antes** de
 * abrir la transaccion hay que preguntarle algo a {@code grupos} o a {@code aportes},
 * porque una llamada de red adentro deja el dinero bloqueado esperando a un tercero
 * (invariante 6).
 *
 * <p>Viven aparte del controlador porque el generador agrupa las once operaciones de
 * {@code /billetera} en una sola interfaz: dos {@code @RestController} registrarian dos
 * veces cada mapeo. Lo que si se puede separar es a donde delega.
 */
@Component
class MovimientosDeLaBilletera {

    private final TransferenciaConfirmada transferencias;
    private final CU12AcreditarRescate rescates;
    private final CU13EjecutarConDestino ejecuciones;
    private final CU16CerrarBilletera cu16;
    private final ResolverDestino destinos;
    private final HechosDeOtrosServicios afuera;

    MovimientosDeLaBilletera(
            TransferenciaConfirmada transferencias,
            CU12AcreditarRescate rescates,
            CU13EjecutarConDestino ejecuciones,
            CU16CerrarBilletera cu16,
            ResolverDestino destinos,
            HechosDeOtrosServicios afuera) {
        this.transferencias = transferencias;
        this.rescates = rescates;
        this.ejecuciones = ejecuciones;
        this.cu16 = cu16;
        this.destinos = destinos;
        this.afuera = afuera;
    }

    /** La retencion de una inversion se convierte en el debito hacia la custodia (lo pide {@code inversiones}). */
    ResponseEntity<SalidaEjecucionDeRetencion> debitarInversion(
            UUID claveIdempotencia, EntradaDebitoInversion cuerpo, ContextoSesion ctx) {
        var salida = ejecuciones.debitarInversion(
                new CU13EjecutarConDestino.EntradaDebito(
                        claveIdempotencia.toString(),
                        cuerpo.getRetencionId(),
                        MapeoDeBilletera.dinero(cuerpo.getMonto()),
                        Optional.ofNullable(cuerpo.getTitularId())),
                ctx);
        return ResponseEntity.ok(MapeoDeBilletera.ejecucion(salida));
    }

    /** El rescate vuelve de la custodia a la billetera del titular. */
    ResponseEntity<SalidaAcreditacionRescate> acreditarRescate(
            UUID claveIdempotencia, EntradaAcreditacionRescate cuerpo, ContextoSesion ctx) {
        var salida = rescates.ejecutar(
                new CU12AcreditarRescate.EntradaRescate(
                        claveIdempotencia.toString(),
                        cuerpo.getCuentaBilleteraId(),
                        MapeoDeBilletera.dinero(cuerpo.getMonto()),
                        cuerpo.getReferenciaId(),
                        Optional.ofNullable(cuerpo.getOrdenInversionId())),
                ctx);
        var respuesta = new SalidaAcreditacionRescate();
        respuesta.setTransaccionId(salida.transaccionId());
        respuesta.setSaldoDespues(MapeoDeBilletera.dinero(salida.saldoDespues()));
        return ResponseEntity.ok(respuesta);
    }

    /**
     * La transferencia.
     *
     * <p>El destino llega como lo escribio una persona —un alias, un grupo— y el caso
     * de uso trabaja con la cuenta. Traducirlo es lo primero **y pasa afuera**: el
     * alias lo resuelve {@code grupos}.
     *
     * <p>Un destino que no se pudo resolver se rechaza. Mandar la plata a una cuenta
     * adivinada no tiene vuelta atras.
     */
    ResponseEntity<SalidaTransferencia> transferir(
            UUID claveIdempotencia, EntradaTransferencia cuerpo, ContextoSesion ctx) {
        var destino = cuerpo.getDestino();
        String clave = claveIdempotencia.toString();
        // Con la clave ya usada la plata ya salio: se devuelve su comprobante sin volver a resolver el nombre, que hoy
        // puede ser
        // de otra persona, de dos, o no saberse.
        UUID cuentaDestino = transferencias
                .destinoDeLaHecha(clave, ctx)
                .orElseGet(() -> elDeUnaNueva(clave, destino.getTipo().getValue(), destino.getValor(), ctx));

        var salida = transferencias.ejecutar(
                new CU12TransferirSaldo.EntradaTransferencia(
                        clave,
                        cuerpo.getCuentaOrigenId(),
                        cuentaDestino,
                        MapeoDeBilletera.dinero(cuerpo.getMonto()),
                        cuerpo.getConcepto(),
                        Optional.empty(),
                        Optional.ofNullable(cuerpo.getObligacionId())),
                Optional.ofNullable(cuerpo.getEvidenciaMfa()),
                Boolean.TRUE.equals(cuerpo.getEsOtro()),
                ctx);

        var respuesta = new SalidaTransferencia();
        respuesta.setTransaccionId(salida.transaccionId());
        respuesta.setSaldoDespues(MapeoDeBilletera.dinero(salida.saldoDespues()));
        respuesta.setDestinatarioId(salida.destinatarioId());
        respuesta.setObligacionSaldada(salida.obligacionSaldada());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    /** A quien va, antes de confirmarla. Se resuelve igual que al transferir: si el alias cambia de duenio, no coincide. */
    ResponseEntity<DestinoPorConfirmar> destinoDeTransferencia(
            EntradaDestinoDeTransferencia cuerpo, ContextoSesion ctx) {
        var resuelto = resolver(cuerpo.getTipo().getValue(), cuerpo.getValor(), ctx);
        var destino = transferencias.destino(resuelto.cuenta(), ctx);
        var respuesta = new DestinoPorConfirmar();
        respuesta.setDestinoDeConfirmacion(destino.destinoDeConfirmacion());
        respuesta.setDestinatario(destino.destinatario());
        respuesta.setNombreEnElGrupo(resuelto.nombreEnElGrupo().orElse(null));
        respuesta.setGrupoNombre(resuelto.grupo().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    /** Un «no hay destino» es final para la app: antes se espera a la que se este haciendo ahora con la misma clave. */
    private UUID elDeUnaNueva(String clave, String tipo, String valor, ContextoSesion ctx) {
        try {
            return resolver(tipo, valor, ctx).cuenta();
        } catch (ErrorDeNegocio sinDestino) {
            return transferencias.destinoDeLaQueTermina(clave, ctx).orElseThrow(() -> sinDestino);
        }
    }

    private ResolverDestino.Resuelto resolver(String tipo, String valor, ContextoSesion ctx) {
        return destinos.resolver(tipo, valor, ctx)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 2),
                        "ALIAS".equals(tipo)
                                ? "No encontramos a una sola persona con ese nombre en tus grupos. No se mando nada: revisalo o"
                                        + " pedile su QR."
                                : "Ese destino no existe."));
    }

    /**
     * El cierre de la billetera.
     *
     * <p>Dos de las cuatro puertas no son de este servicio: los aportes pendientes los
     * lleva {@code aportes} y los pasanakus vivos los lleva {@code grupos}.
     *
     * <p>Si alguno de los dos no contesta, la respuesta que se asume es **que si hay
     * pendientes**. Cerrar por falta de respuesta le pasaria la deuda a los otros del
     * grupo, y la puerta existe para protegerlos a ellos (invariante 9).
     */
    ResponseEntity<SalidaCierreBilletera> cerrar(EntradaCierre cuerpo, ContextoSesion ctx) {
        UUID titular = ctx.usuarioId();

        var salida = cu16.solicitar(
                new CU16CerrarBilletera.EntradaCierre(
                        cuerpo.getCuentaBilleteraId(),
                        cuerpo.getMotivo(),
                        cuerpo.getDestinoSaldo().getValue(),
                        afuera.tieneObligacionesAbiertas(titular),
                        afuera.participaEnGrupoActivo(titular)),
                ctx);

        var respuesta = new SalidaCierreBilletera();
        respuesta.setSolicitudId(salida.solicitudId());
        respuesta.setEstado(SalidaCierreBilletera.EstadoEnum.fromValue(salida.estado()));
        respuesta.setSaldoAlSolicitar(MapeoDeBilletera.dinero(salida.saldoAlSolicitar()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }
}
