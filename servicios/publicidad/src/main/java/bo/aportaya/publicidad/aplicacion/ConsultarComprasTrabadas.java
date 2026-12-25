package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.CompraTrabada;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-139 · cuales son las compras que cuenta la alarma, para que Tesoreria y Soporte sepan donde mirar. Solo lectura. Dice que
 * negocio espera, desde cuando, en que paso y con que codigo fallo; de quien compro, nada.
 */
@Service
public class ConsultarComprasTrabadas {

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final EsperaDeReintentos espera;
    private final Reloj reloj;
    private final ComprasAMediasRepositorio compras = new ComprasAMediasRepositorio();

    public ConsultarComprasTrabadas(
            Datos datos, PlatformTransactionManager tx, EsperaDeReintentos espera, Reloj reloj) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(tx);
        this.lectura.setReadOnly(true);
        this.espera = espera;
        this.reloj = reloj;
    }

    public record Pagina(List<CompraTrabada> items, Optional<String> proximoCursor) {}

    public Pagina listar(Integer limite, String cursor, ContextoSesion ctx) {
        int n = Cursor.limite(limite, 20, 50);
        var despuesDe = Cursor.leer(cursor).map(c -> new CompraTrabada.Desde(c.marca(), c.id()));
        var hasta = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC).minus(espera.avisarTras());
        List<CompraTrabada> filas = lectura.execute(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(
                        dsl, () -> compras.cuales(dsl, espera.avisarDesde(), hasta, despuesDe, n + 1))));
        if (filas.size() <= n) {
            return new Pagina(filas, Optional.empty());
        }
        var pagina = List.copyOf(filas.subList(0, n));
        var ultima = pagina.getLast();
        return new Pagina(pagina, Optional.of(new Cursor(ultima.desde(), ultima.compraId()).codificar()));
    }
}
