package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.dominio.tiempo_real.Boleto;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.BoletoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-153 · paso 2: el primer marco {@code autenticar} canjea el boleto por la identidad de la conexion.
 *
 * <p>Boleto inexistente, ya usado, vencido o de una sesion revocada → vacio, y el socket cierra con 4401
 * ({@code AP-CU153-01}). Las cuatro causas responden igual: el socket no le cuenta a nadie cual fue.
 *
 * <p>Corre como el proceso del sistema: todavia no hay JWT en este punto, la identidad sale del boleto mismo.
 */
@Service
public class CU153AutenticarSocket {

    /** El proceso del sistema que consume boletos (CU-153). */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000001531");

    private final Datos datos;
    private final BoletoRepositorio boletos;
    private final Reloj reloj;
    private final ObjectProvider<ListaDeRevocaciones> revocaciones;

    public CU153AutenticarSocket(
            Datos datos, BoletoRepositorio boletos, Reloj reloj, ObjectProvider<ListaDeRevocaciones> revocaciones) {
        this.datos = datos;
        this.boletos = boletos;
        this.reloj = reloj;
        this.revocaciones = revocaciones;
    }

    @Transactional
    public Optional<Identidad> autenticar(String boleto, String correlacion) {
        if (!Boleto.tieneForma(boleto)) {
            return Optional.empty();
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, new Traza(correlacion));
        return datos.conContexto(sistema, dsl -> boletos.consumir(dsl, Boleto.hashDe(boleto), ahora))
                .filter(t -> sesionVigente(t.sesionId()))
                .map(t -> new Identidad(t.usuarioId(), t.sesionId(), t.ambito()));
    }

    /** Revalidacion (cada {@code revalidar-sesion-cada} y antes de cada {@code enviar}): sesion revocada → 4401. */
    public boolean sesionVigente(UUID sesionId) {
        ListaDeRevocaciones lista = revocaciones.getIfAvailable();
        return lista == null || !lista.estaRevocada(sesionId, reloj.ahora());
    }

    public record Identidad(UUID usuarioId, UUID sesionId, AmbitoDeBoleto ambito) {}
}
