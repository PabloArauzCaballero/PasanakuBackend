import { execFileSync } from 'node:child_process';
import { expect, test } from '@playwright/test';
import { afirmarRed, INGRESO_REAL, vigilarRed } from '../e2e/apoyo/red';
import { capturar3x2, ingresar, ir, operador } from './apoyo';

/**
 * Tablero de sistemas (H6.S3.M4) contra el stack LOCAL REAL: servicios → OTLP → Collector real → Prometheus real →
 * `auditoria` → `GET /indicadores/operacion/endpoints` → la pantalla. El «cuadre» compara la respuesta de la API con la
 * consulta PromQL escrita acá directo a Prometheus. Datos sintéticos; solo conteos.
 */
const CAPTURAS = '../../docs/trabajo/2026-12-10-dec6-movil/evidencia/tablero-sistemas';

type Endpoint = { servicio: string; metodo: string; ruta: string; solicitudes: string; p95Ms?: string | null };
type Salida = { fuenteDisponible: boolean; endpoints: Endpoint[] };

function prometheus(consulta: string): Array<{ metric: Record<string, string>; value: [number, string] }> {
  const salida = execFileSync('curl', ['-s', '-G', 'http://127.0.0.1:9090/api/v1/query', '--data-urlencode', `query=${consulta}`], {
    encoding: 'utf8',
  });
  return JSON.parse(salida).data.result;
}

test('tablero de sistemas · pantalla = API = Prometheus real', async ({ page }) => {
  const red = vigilarRed(page);
  await ingresar(page, operador('OP_ADM'));
  const respuesta = page.waitForResponse((r) => r.url().includes('/indicadores/operacion/endpoints') && r.request().method() === 'GET', {
    timeout: 60_000,
  });
  await ir(page, '/tablero/sistemas');
  const r = await respuesta;
  expect(r.status(), 'GET /indicadores/operacion/endpoints').toBe(200);
  const salida = (await r.json()) as Salida;
  expect(salida.fuenteDisponible, 'la fuente (Prometheus real) responde').toBe(true);
  expect(salida.endpoints.length, 'hay endpoints reales').toBeGreaterThan(0);

  // La API coincide con Prometheus directo: mismo conjunto de rutas y p95 en milisegundos (sin escalar).
  const directo = prometheus(
    'histogram_quantile(0.95, sum by (service_name, method, uri, le) (increase(http_server_requests_milliseconds_bucket{uri!~"/actuator.*"}[24h])))',
  );
  for (const e of salida.endpoints.filter((x) => x.p95Ms)) {
    const par = directo.find((d) => d.metric.service_name === e.servicio && d.metric.method === e.metodo && d.metric.uri === e.ruta);
    expect(par, `${e.servicio} ${e.metodo} ${e.ruta}: existe en Prometheus`).toBeTruthy();
    expect(Number(e.p95Ms), `${e.ruta}: p95 API ≈ Prometheus (ms)`).toBeCloseTo(Number(par!.value[1]), -1);
  }

  await expect(page.getByRole('heading', { level: 1, name: 'Tablero de sistemas' })).toBeVisible();
  for (const e of salida.endpoints.slice(0, 3)) await expect(page.getByText(e.ruta, { exact: true }).first()).toBeVisible();
  await capturar3x2(page, CAPTURAS, 'sistemas');
  await afirmarRed(red, INGRESO_REAL);
});
