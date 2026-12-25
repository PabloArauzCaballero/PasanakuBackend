import { existsSync, readdirSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import ts from 'typescript'
import { llamadasEn, recorrer, type Contrato, type Llamada } from './llamadas-en-el-codigo.pruebas'

type Declaracion = { readonly nodo: ts.Node; readonly archivo: Archivo }
type Archivo = { readonly camino: string; readonly fuente: ts.SourceFile; readonly propias: Map<string, ts.Node>; readonly importadas: Map<string, { archivo: string; nombre: string }>; readonly reexporta: string[] }

/**
 * Qué le pide al servidor cada pantalla, leído del código y siguiendo **símbolo por símbolo**: de la clase de la pantalla
 * a los componentes, funciones y constantes que usa, y de ahí a cada `http.get|post|…`. Ir por archivo diría de más: un
 * `cu45-….ts` tiene las llamadas de varias pantallas. No sigue llamadas a través de un token inyectado sin `useClass`.
 */
export class LlamadasPorPantalla {
  private readonly archivos = new Map<string, Archivo>()
  private readonly clases = new Map<string, string>()

  /** `TOKEN` → quién lo provee, por su declaración: `{ provide: TOKEN, useFactory: puertoX }`. */
  private readonly proveedores = new Map<string, [string, string][]>()

  constructor(
    raiz: string,
    private readonly contrato: Contrato,
  ) {
    for (const f of fuentes(raiz)) this.leer(f)
    for (const a of this.archivos.values()) this.anotarProveedores(a)
  }

  de(clase: string): Llamada[] {
    const camino = this.clases.get(clase)
    if (!camino) throw new Error(`Ningún archivo declara la pantalla ${clase}`)
    const vistos = new Set<string>()
    const llamadas = new Set<Llamada>()
    const pendientes: [string, string][] = [[camino, clase]]
    while (pendientes.length) {
      const [f, nombre] = pendientes.pop()!
      if (vistos.has(`${f}#${nombre}`)) continue
      vistos.add(`${f}#${nombre}`)
      const d = this.declaracion(f, nombre)
      if (!d) continue
      pendientes.push(...(this.proveedores.get(this.clave(d, nombre)) ?? []))
      for (const l of llamadasEn(d.nodo, this.contrato)) llamadas.add(l)
      for (const id of identificadores(d.nodo)) {
        if (d.archivo.propias.has(id)) pendientes.push([d.archivo.camino, id])
        const importada = d.archivo.importadas.get(id)
        if (importada) pendientes.push([importada.archivo, importada.nombre])
      }
      for (const [otro, simbolo] of perezosos(d.nodo, d.archivo.camino)) pendientes.push([otro, simbolo])
    }
    return [...llamadas].sort()
  }

  private declaracion(camino: string, nombre: string): Declaracion | undefined {
    const archivo = this.archivos.get(camino)
    const nodo = archivo?.propias.get(nombre)
    if (archivo && nodo) return { nodo, archivo }
    const importada = archivo?.importadas.get(nombre)
    if (importada) return this.declaracion(importada.archivo, importada.nombre)
    for (const otro of archivo?.reexporta ?? []) {
      const d = this.declaracion(otro, nombre)
      if (d) return d
    }
    return undefined
  }

  private clave(d: Declaracion, nombre: string): string {
    const real = ts.isVariableDeclaration(d.nodo) || ts.isClassDeclaration(d.nodo) || ts.isFunctionDeclaration(d.nodo) ? (d.nodo.name as ts.Identifier).text : nombre
    return `${d.archivo.camino}#${real}`
  }

  private anotarProveedores(a: Archivo): void {
    recorrer(a.fuente, (n) => {
      if (!ts.isObjectLiteralExpression(n)) return
      const propiedad = (nombre: string) => n.properties.find((x): x is ts.PropertyAssignment => ts.isPropertyAssignment(x) && x.name.getText() === nombre)?.initializer
      const token = propiedad('provide')
      const quien = propiedad('useFactory') ?? propiedad('useClass') ?? propiedad('useExisting') ?? propiedad('useValue')
      const d = token && ts.isIdentifier(token) ? this.declaracion(a.camino, token.text) : undefined
      if (!d || !quien) return
      const clave = this.clave(d, (token as ts.Identifier).text)
      this.proveedores.set(clave, [...(this.proveedores.get(clave) ?? []), ...[...identificadores(quien)].map((id): [string, string] => [a.camino, id])])
    })
  }

  private leer(camino: string): void {
    const fuente = ts.createSourceFile(camino, readFileSync(camino, 'utf8'), ts.ScriptTarget.Latest, true)
    const archivo: Archivo = { camino, fuente, propias: new Map(), importadas: new Map(), reexporta: [] }
    for (const s of fuente.statements) {
      if (ts.isImportDeclaration(s) || ts.isExportDeclaration(s)) {
        const destino = s.moduleSpecifier && resolver(camino, (s.moduleSpecifier as ts.StringLiteral).text)
        if (!destino) continue
        const nombres = ts.isImportDeclaration(s) ? s.importClause?.namedBindings : s.exportClause
        if (nombres && (ts.isNamedImports(nombres) || ts.isNamedExports(nombres))) {
          for (const e of nombres.elements) archivo.importadas.set(e.name.text, { archivo: destino, nombre: (e.propertyName ?? e.name).text })
        } else if (ts.isExportDeclaration(s)) archivo.reexporta.push(destino)
      } else if (ts.isVariableStatement(s)) {
        for (const v of s.declarationList.declarations) if (ts.isIdentifier(v.name)) archivo.propias.set(v.name.text, v)
      } else if ((ts.isFunctionDeclaration(s) || ts.isClassDeclaration(s)) && s.name) {
        archivo.propias.set(s.name.text, s)
        if (ts.isClassDeclaration(s)) this.clases.set(s.name.text, camino)
      }
    }
    this.archivos.set(camino, archivo)
  }
}

function fuentes(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((e) =>
    e.isDirectory() ? fuentes(join(dir, e.name)) : /\.ts$/.test(e.name) && !/\.(spec|pruebas|apoyo)\.ts$/.test(e.name) ? [join(dir, e.name)] : [],
  )
}

function resolver(desde: string, modulo: string): string | undefined {
  if (!modulo.startsWith('.')) return undefined
  const base = join(dirname(desde), modulo)
  return [`${base}.ts`, join(base, 'index.ts')].find(existsSync)
}

/** Los nombres que la declaración usa como valor; los de tipos no llevan a ninguna llamada. */
function identificadores(nodo: ts.Node): Set<string> {
  const salida = new Set<string>()
  const ver = (n: ts.Node): void => {
    if (ts.isTypeNode(n) && !ts.isExpressionWithTypeArguments(n)) return
    if (ts.isIdentifier(n)) salida.add(n.text)
    ts.forEachChild(n, ver)
  }
  ver(nodo)
  return salida
}

/** `import('./x').then((m) => m.Y)` dentro de una pantalla. */
function perezosos(nodo: ts.Node, camino: string): [string, string][] {
  return [...nodo.getText().matchAll(/import\('([^']+)'\)\s*\.then\(\(?(\w+)\)?\s*=>\s*\2\.(\w+)/g)].flatMap((m) => {
    const f = resolver(camino, m[1]!)
    return f ? [[f, m[3]!] as [string, string]] : []
  })
}

