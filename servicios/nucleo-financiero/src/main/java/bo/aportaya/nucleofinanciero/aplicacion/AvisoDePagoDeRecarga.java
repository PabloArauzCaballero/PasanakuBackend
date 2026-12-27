package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.LectorDeAvisoDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-10 · la pasarela avisa que se pago una recarga. El aviso <b>no acredita</b>: hace que se le pregunte al banco por esa orden
 * ahora y no en la proxima vuelta. Falso, repetido o fuera de orden, lo peor que puede hacer es una pregunta de mas.
 */
@Service
public class AvisoDePagoDeRecarga {

    /** {@code REINTENTAR}: el banco todavia no la confirma; si la pasarela no insiste, una orden vieja quedaria sin preguntar. */
    public enum Resultado {
        NO_AUTENTICO,
        RECIBIDO,
        REINTENTAR
    }

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisoDePagoDeRecarga.class);
    private static final int LARGO_MINIMO_DEL_SECRETO = 32;
    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000017");

    private final RecargasConProveedor recargas;
    private final RecargasPorPreguntarRepositorio porPreguntar;
    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final Optional<LectorDeAvisoDeRecarga> lector;
    private final Reloj reloj;
    private final String proveedor;
    private final String secreto;

    public AvisoDePagoDeRecarga(
            RecargasConProveedor recargas,
            RecargasPorPreguntarRepositorio porPreguntar,
            Datos datos,
            PlatformTransactionManager manager,
            ObjectProvider<LectorDeAvisoDeRecarga> lector,
            Reloj reloj,
            @Value("${aportaya.recarga.avisos.proveedor}") String proveedor,
            @Value("${aportaya.recarga.avisos.secreto:${RECARGA_AVISOS_SECRETO:}}") String secreto) {
        if (!secreto.isBlank() && secreto.length() < LARGO_MINIMO_DEL_SECRETO) {
            throw new IllegalStateException("RECARGA_AVISOS_SECRETO tiene menos de " + LARGO_MINIMO_DEL_SECRETO
                    + " caracteres: no es un secreto, es una clave adivinable.");
        }
        this.recargas = recargas;
        this.porPreguntar = porPreguntar;
        this.datos = datos;
        this.transaccion = new TransactionTemplate(manager);
        this.lector = Optional.ofNullable(lector.getIfAvailable());
        this.reloj = reloj;
        this.proveedor = proveedor;
        this.secreto = secreto;
    }

    public Resultado recibir(String proveedorCodigo, String cuerpoCrudo, String firma, String timestamp) {
        if (!autentico(proveedorCodigo, cuerpoCrudo, firma, timestamp)) {
            BITACORA.warn("CU-10 · aviso de recarga rechazado: no es autentico");
            return Resultado.NO_AUTENTICO;
        }
        // Recien aca se lee el cuerpo.
        var orden = lector.orElseThrow().ordenDe(cuerpoCrudo);
        if (orden.isEmpty()) {
            BITACORA.error("CU-10 · aviso de recarga con firma valida y sin una orden legible");
            return Resultado.RECIBIDO;
        }
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            recargas.confirmar(orden.get(), sistema);
            return Resultado.RECIBIDO;
        } catch (ErrorDeNegocio sinAcreditar) {
            // El banco no la confirma todavia, o la orden no se puede acreditar: lo que correspondia ya quedo escrito.
            boolean espera = Boolean.TRUE.equals(transaccion.execute(
                    e -> datos.conContexto(sistema, dsl -> porPreguntar.sigueEsperando(dsl, orden.get()))));
            BITACORA.info("CU-10 · aviso de recarga sin acreditar: orden={}, sigueEsperando={}", orden.get(), espera);
            return espera ? Resultado.REINTENTAR : Resultado.RECIBIDO;
        }
    }

    private boolean autentico(String proveedorCodigo, String cuerpoCrudo, String firma, String timestamp) {
        if (secreto.isBlank()
                || lector.isEmpty()
                || !proveedor.equals(proveedorCodigo)
                || !VerificadorDeFirmaWebhook.firmaValida(timestamp, cuerpoCrudo, firma, secreto)) {
            return false;
        }
        try {
            return VerificadorDeFirmaWebhook.dentroDeVentana(Long.parseLong(timestamp.trim()), reloj.ahora());
        } catch (NumberFormatException noEsUnaHora) {
            return false;
        }
    }
}
