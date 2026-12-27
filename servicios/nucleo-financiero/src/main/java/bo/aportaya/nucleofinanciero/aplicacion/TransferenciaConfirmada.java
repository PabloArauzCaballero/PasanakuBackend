package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.SalidaTransferencia;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-12 · la transferencia que pide una persona: {@link CU12TransferirSaldo} con su segundo factor. La ruta HTTP entra por
 * aca; el caso de uso de adentro lo comparte el pago por QR, que trae su propia confirmacion.
 */
@Service
public class TransferenciaConfirmada {

    private static final String ORIGEN = "TRANSFERENCIA_P2P";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CU12TransferirSaldo transferencias;
    private final LibroDeBilletera libro;
    private final QrRepositorio cuentas;
    private final AutorizacionDePago autorizacion;
    private final AvisoDeTransferenciaIgual avisos;
    private final TransferenciaRepositorio hechas = new TransferenciaRepositorio();

    public TransferenciaConfirmada(
            Datos datos,
            PlatformTransactionManager transacciones,
            CU12TransferirSaldo transferencias,
            LibroDeBilletera libro,
            QrRepositorio cuentas,
            AutorizacionDePago autorizacion,
            AvisoDeTransferenciaIgual avisos) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transferencias = transferencias;
        this.libro = libro;
        this.cuentas = cuentas;
        this.autorizacion = autorizacion;
        this.avisos = avisos;
    }

    /** Lo que se muestra y se confirma antes de transferir. {@code cuentaDestino} ya viene resuelta. */
    public Destino destino(UUID cuentaDestino, ContextoSesion ctx) {
        String numero = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            rechazarGrupo(dsl, cuentaDestino);
            return cuentas.numeroDeCuenta(dsl, cuentaDestino)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(12, 2), "Ese destino no existe."));
        }));
        return new Destino(DestinoDeConfirmacion.deTransferencia(cuentaDestino), QrInterno.enmascarar(numero));
    }

    /** La cuenta que recibio la transferencia que esta persona hizo con esa clave. La de otra persona no se ve. */
    public Optional<UUID> destinoDeLaHecha(String clave, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> buscarHecha(dsl, clave, ctx)));
    }

    /** Lo mismo, esperando a la que se este haciendo ahora con esa clave: antes de contestar un rechazo que la app da por final. */
    public Optional<UUID> destinoDeLaQueTermina(String clave, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), ORIGEN, clave);
            return buscarHecha(dsl, clave, ctx);
        }));
    }

    private Optional<UUID> buscarHecha(DSLContext dsl, String clave, ContextoSesion ctx) {
        return libro.porClaveIdempotencia(dsl, ctx.usuarioId(), ORIGEN, clave)
                .flatMap(hecha -> hechas.porTransaccion(dsl, hecha))
                .map(TransferenciaRepositorio.Transferencia::destinoId);
    }

    /** {@code esOtra}: la persona vio el aviso de esta misma clave y confirma que es distinta. Sin aviso previo no cuenta. */
    public SalidaTransferencia ejecutar(
            EntradaTransferencia entrada, Optional<String> evidencia, boolean esOtra, ContextoSesion ctx) {
        if (entrada.monto().esCero()) {
            throw new ErrorDeNegocio(CodigoError.de(12, 22), "El importe tiene que ser mayor que cero.");
        }
        var acto = new LigaduraDeRetiro(
                Proposito.TRANSFERENCIA,
                entrada.cuentaOrigenId(),
                DestinoDeConfirmacion.deTransferencia(entrada.destinoId()),
                entrada.monto(),
                entrada.claveIdempotencia());
        boolean hecha = Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            boolean existe = yaExiste(dsl, entrada, ctx);
            if (!existe) {
                rechazarGrupo(dsl, entrada.destinoId());
            }
            return existe;
        })));
        // Ya hecha: el caso de uso compara y devuelve la original, o rechaza la clave que identifica otra. No mueve
        // nada.
        if (!hecha) {
            CU12TransferirSaldo.rechazarSiDicePagarUnaCuota(entrada);
        }
        var permiso = hecha ? null : autorizacion.exigir(acto, evidencia, ctx);
        var paso = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), ORIGEN, entrada.claveIdempotencia());
            if (!yaExiste(dsl, entrada, ctx)) {
                // Va antes de gastar la evidencia: confirmar que es otra no pide otro codigo.
                var aviso = avisos.antesDeHacer(dsl, entrada, esOtra, ctx);
                if (aviso.isPresent()) {
                    return new Paso(aviso, null);
                }
                autorizacion.gastar(dsl, permiso, acto, ctx);
            }
            return new Paso(Optional.empty(), transferencias.ejecutar(entrada, ctx));
        }));
        // Fuera de la transaccion: el aviso tiene que quedar guardado.
        paso.aviso().ifPresent(aviso -> {
            throw aviso.comoRechazo();
        });
        return paso.hecha();
    }

    /** Se aviso y no se movio nada, o se hizo. */
    private record Paso(Optional<AvisoDeTransferenciaIgual.Aviso> aviso, SalidaTransferencia hecha) {}

    private void rechazarGrupo(DSLContext dsl, UUID cuentaDestino) {
        if (cuentas.esDeGrupo(dsl, cuentaDestino)) {
            throw CU12TransferirSaldo.aUnGrupoNo();
        }
    }

    private boolean yaExiste(DSLContext dsl, EntradaTransferencia entrada, ContextoSesion ctx) {
        return libro.porClaveIdempotencia(dsl, ctx.usuarioId(), ORIGEN, entrada.claveIdempotencia())
                .isPresent();
    }

    public record Destino(UUID destinoDeConfirmacion, String destinatario) {}
}
