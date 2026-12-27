package bo.aportaya.plataforma.pruebas.arquitectura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.function.Supplier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Un servicio en miniatura: cada metodo de {@link Ruta} es una forma, bien o mal hecha, de llegar a los datos. */
final class CaminosDeEjemplo {

    private CaminosDeEjemplo() {}

    record Repositorio(Datos datos) implements Puerto {
        String leer(ContextoSesion ctx) {
            return datos.conContexto(ctx, dsl -> "leido");
        }

        @Override
        public String porElPuerto(ContextoSesion ctx) {
            return leer(ctx);
        }

        String queNadieLlama(ContextoSesion ctx) {
            return leer(ctx);
        }
    }

    interface Puerto {
        String porElPuerto(ContextoSesion ctx);
    }

    static class Envoltorio {
        private final TransactionTemplate transaccion;

        Envoltorio(TransactionTemplate transaccion) {
            this.transaccion = transaccion;
        }

        <T> T adentro(Supplier<T> trabajo) {
            return transaccion.execute(t -> trabajo.get());
        }

        <T> T afuera(Supplier<T> trabajo) {
            transaccion.execute(t -> "reservado");
            return trabajo.get();
        }
    }

    static class Caso {
        private final Repositorio repositorio;
        private final Puerto puerto;
        private final TransactionTemplate transaccion;
        private final Envoltorio envoltorio;

        Caso(Repositorio repositorio, Puerto puerto, TransactionTemplate transaccion, Envoltorio envoltorio) {
            this.repositorio = repositorio;
            this.puerto = puerto;
            this.transaccion = transaccion;
            this.envoltorio = envoltorio;
        }

        String sinAbrir(ContextoSesion ctx) {
            return repositorio.leer(ctx);
        }

        String porElPuertoSinAbrir(ContextoSesion ctx) {
            return puerto.porElPuerto(ctx);
        }

        @Transactional
        public String anotado(ContextoSesion ctx) {
            return repositorio.leer(ctx);
        }

        String anotadoLlamadoDesdeAdentro(ContextoSesion ctx) {
            return anotado(ctx);
        }

        String conPlantilla(ContextoSesion ctx) {
            return transaccion.execute(t -> repositorio.leer(ctx));
        }

        String conEnvoltorio(ContextoSesion ctx) {
            return envoltorio.adentro(() -> repositorio.leer(ctx));
        }

        String conEnvoltorioQueCorreAfuera(ContextoSesion ctx) {
            return envoltorio.afuera(() -> repositorio.leer(ctx));
        }
    }

    /** Hace de controlador: cada metodo es una ruta. */
    record Ruta(Caso caso) {
        @Scheduled(fixedDelay = 1)
        String sinAbrir(ContextoSesion ctx) {
            return caso.sinAbrir(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String porElPuertoSinAbrir(ContextoSesion ctx) {
            return caso.porElPuertoSinAbrir(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String anotado(ContextoSesion ctx) {
            return caso.anotado(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String anotadoLlamadoDesdeAdentro(ContextoSesion ctx) {
            return caso.anotadoLlamadoDesdeAdentro(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String conPlantilla(ContextoSesion ctx) {
            return caso.conPlantilla(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String conEnvoltorio(ContextoSesion ctx) {
            return caso.conEnvoltorio(ctx);
        }

        @Scheduled(fixedDelay = 1)
        String conEnvoltorioQueCorreAfuera(ContextoSesion ctx) {
            return caso.conEnvoltorioQueCorreAfuera(ctx);
        }
    }
}
