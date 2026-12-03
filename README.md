# RecetaYa · Entorno local de EP3

Ejecuta estos pasos desde `recetaya-infra` con Java 21, Docker Desktop y Docker Compose. Los cuatro repositorios de servicio deben estar al mismo nivel que `recetaya-infra`, con los nombres de la organización `Receta-ya`. Para probar `/api/v1` y construir sus imágenes, usa las ramas que contengan los cambios de API y Docker.

## Preparación

1. Copia `.env.example` a `.env`. Completa los valores con claves locales y usa una `JWT_SECRET` aleatoria de al menos 32 caracteres. Conserva `.env` en el equipo.
2. Genera los JAR de los cuatro repositorios. La compilación de imágenes usa esos artefactos. Las pruebas de contexto necesitan MySQL y se ejecutan por separado.

```powershell
foreach ($service in 'recetas','auth-usuarios','inventario','dispensacion') {
    Push-Location "../recetaya-$service"
    try {
        .\mvnw.cmd -B -DskipTests package
        if ($LASTEXITCODE) { throw 'No se pudo generar el JAR' }
    } finally {
        Pop-Location
    }
}
docker compose -p recetaya-ep3 config --quiet
docker compose -p recetaya-ep3 up --build -d
docker compose -p recetaya-ep3 ps
```

## Rutas para probar

| Servicio | Método y ruta | Puerto |
|---|---|---:|
| Recetas | `GET /api/v1/recetas` | 8080 |
| Auth/Usuarios | `POST /api/v1/auth/login` | 8081 |
| Inventario | `GET /api/v1/stock` | 8082 |
| Dispensación | `GET /api/v1/dispensaciones` | 8084 |

Todos los puertos publicados están enlazados a `127.0.0.1`. El login con `Content-Type: application/json` requiere un usuario válido en el esquema `db_usuarios`. El repositorio de Auth/Usuarios incluye `inicializacion-demo.sql` para preparar un usuario de prueba.

MySQL conserva sus datos en un volumen. Su primera inicialización crea cuatro esquemas para los microservicios. La reserva asíncrona de la EP3 sigue el flujo Recetas → Amazon SQS → AWS Lambda → Inventario y se verifica en AWS.

Para detener este entorno y conservar sus volúmenes, ejecuta `docker compose -p recetaya-ep3 down`.

## Pruebas con Bruno

Abre la carpeta `bruno` como colección y selecciona el entorno **Local**. Configura `demoEmail` y `demoPassword` en Bruno con el usuario de demostración del repositorio Auth/Usuarios. Ejecuta **Iniciar sesión** antes de **Usuarios con token**. La colección guarda el JWT de esa respuesta para la segunda solicitud.

La colección consulta Recetas, Inventario y Dispensación. En Auth/Usuarios comprueba que la consulta de usuarios devuelve `403` sin token y `200` con un JWT válido.

## Docker Swarm

La [guía de Swarm](swarm/README.md) explica cómo agregar un worker, crear los secretos, desplegar el stack y probar el escalado con las imágenes de GHCR.


## Infraestructura CloudFormation

La configuración de API Gateway está versionada en
`cloudformation/recetaya-api-routes.yaml`.

El workflow `.github/workflows/cloudformation.yml`
valida automáticamente la plantilla mediante cfn-lint.

La actualización del stack AWS requiere ejecución
manual autorizada para evitar cambios no controlados.

Consulta [la guía de CloudFormation](cloudformation/README.md)
para conocer los recursos y su configuración.