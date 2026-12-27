package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.dominio.FirmaDelAvisoDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso.AvisoDelProveedor;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso.AvisoIlegible;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso.Tipo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * F3.S2.M2 · recibe el aviso FIRMADO del proveedor de desembolso: la unica via a {@code ACREDITADA} (F1.L2.M05). Ninguna
 * persona anota la respuesta del proveedor.
 *
 * <p>Tres pasos, EN ORDEN, y ninguno se salta (mismo esquema que CU-100 en {@code aportes}, regla 91.3.2):
 *
 * <ol>
 *   <li>Firma (HMAC-SHA256 sobre {@code timestamp.cuerpoCrudo}) y ventana de +-5 minutos. Si falla cualquiera: se
 *       responde igual y no se escribe nada, ni para auditar.
 *   <li>Interpretacion del cuerpo con el puerto {@link ProveedorDeDesembolso}.
 *   <li>La regla de negocio la aplica {@link CU28EmitirDesembolso#anotarRespuesta}: orden inexistente, monto o moneda
 *       distintos (la orden queda RETENIDA con incidencia, no se acredita «lo que vino») y el mismo aviso repetido (un
 *       solo efecto: la orden ya ACREDITADA no se vuelve a acreditar). Si lo que avisa es que la plata VOLVIO, {@link
 *       DevolucionDelBanco#anotar}.
 * </ol>
 *
 * <p>Deduplicacion: se apoya en la maquina de estados de la orden bajo bloqueo, no en una tabla de eventos; declarado.
 * Apagado por omision ({@code aportaya.proveedor-desembolso.habilitado}).
 */
@Service
@ConditionalOnProperty(name = "aportaya.proveedor-desembolso.habilitado", havingValue = "true")
public class CU28RecibirAvisoDelProveedor {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU28RecibirAvisoDelProveedor.class);
    private static final UUID PROCESO =
            UUID.nameUUIDFromBytes("aviso-proveedor-desembolso".getBytes(StandardCharsets.UTF_8));

    public enum Resultado {
        PROCESADO,
        FIRMA_INVALIDA,
        ILEGIBLE,
        ORDEN_INEXISTENTE
    }

    /** {@code estadoDeLaOrden} solo viene con {@link Resultado#PROCESADO}. */
    public record Salida(Resultado resultado, String estadoDeLaOrden) {}

    public record Entrada(String timestamp, String cuerpoCrudo, String firma) {}

    private final ProveedorDeDesembolso proveedor;
    private final CU28EmitirDesembolso desembolso;
    private final DevolucionDelBanco devolucion;
    private final Reloj reloj;

    public CU28RecibirAvisoDelProveedor(
            ProveedorDeDesembolso proveedor,
            CU28EmitirDesembolso desembolso,
            DevolucionDelBanco devolucion,
            Reloj reloj) {
        this.proveedor = proveedor;
        this.desembolso = desembolso;
        this.devolucion = devolucion;
        this.reloj = reloj;
    }

    public Salida recibir(Entrada entrada) {
        var secreto = proveedor.secretoDeFirma();
        if (secreto.isEmpty()
                || !FirmaDelAvisoDeDesembolso.firmaValida(
                        entrada.timestamp(), entrada.cuerpoCrudo(), entrada.firma(), secreto.get())) {
            BITACORA.warn("aviso de desembolso rechazado: firma invalida");
            return new Salida(Resultado.FIRMA_INVALIDA, null);
        }
        long firmado;
        try {
            firmado = Long.parseLong(entrada.timestamp().trim());
        } catch (NumberFormatException e) {
            BITACORA.warn("aviso de desembolso rechazado: el timestamp no es un entero");
            return new Salida(Resultado.FIRMA_INVALIDA, null);
        }
        if (!FirmaDelAvisoDeDesembolso.dentroDeVentana(firmado, reloj.ahora())) {
            BITACORA.warn("aviso de desembolso rechazado: fuera de la ventana de +-5 minutos");
            return new Salida(Resultado.FIRMA_INVALIDA, null);
        }

        AvisoDelProveedor aviso;
        try {
            aviso = proveedor.interpretar(entrada.cuerpoCrudo());
        } catch (AvisoIlegible e) {
            BITACORA.warn("aviso de desembolso ilegible: {}", e.getMessage());
            return new Salida(Resultado.ILEGIBLE, null);
        }

        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            if (aviso.tipo() == Tipo.DEVOLUCION) {
                var devuelta = devolucion.anotar(
                        new DevolucionDelBanco.Entrada(
                                aviso.ordenId(), aviso.referencia(), aviso.codigoError(), aviso.monto()),
                        ctx);
                BITACORA.info(
                        "aviso de devolucion: orden={} resultado={} estado={}",
                        aviso.ordenId(),
                        devuelta.resultado(),
                        devuelta.estadoDeLaOrden());
                return new Salida(Resultado.PROCESADO, devuelta.estadoDeLaOrden());
            }
            var intento = desembolso.anotarRespuesta(
                    new EntradaRespuesta(
                            aviso.ordenId(),
                            ahora,
                            aviso.exitoso(),
                            aviso.referencia(),
                            aviso.codigoError(),
                            aviso.mensaje(),
                            aviso.monto(),
                            aviso.eventoId()),
                    ctx);
            // Si aclaro lo ultimo que faltaba de un pago que el banco ya habia devuelto, esa devolucion se aplica
            // ahora. Va aparte y
            // en cada aviso: si se corta en el medio, el aviso que el proveedor repite lo completa.
            String estado = devolucion
                    .recalcular(aviso.ordenId(), ctx)
                    .map(DevolucionDelBanco.Salida::estadoDeLaOrden)
                    .orElse(intento.estado());
            BITACORA.info("aviso de desembolso aplicado: orden={} estado={}", aviso.ordenId(), estado);
            return new Salida(Resultado.PROCESADO, estado);
        } catch (ErrorDeNegocio e) {
            if (CodigoError.de(28, 5).equals(e.codigo())) {
                BITACORA.warn("aviso de desembolso sobre una orden inexistente");
                return new Salida(Resultado.ORDEN_INEXISTENTE, null);
            }
            throw e;
        }
    }
}
