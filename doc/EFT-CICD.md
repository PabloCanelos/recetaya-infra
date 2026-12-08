# EFT — Evidencia de CI/CD y validación de AWS

## IE13 — Compilación, pruebas, imágenes y despliegue

Los cuatro servicios publicaron su JAR y una imagen GHCR etiquetada por
revisión tras compilar y ejecutar Maven Wrapper con Java 21 y MySQL 8.4
efímero en CI. La cobertura de aplicación en esos pipelines comprueba
el arranque del contexto. Las pruebas HTTP CRUD se registraron por separado.

| Microservicio | Revisión de la imagen | Ejecución exitosa |
| --- | --- | --- |
| Auth | `7c6e3ec` | [CI 46036697704](https://github.com/Receta-ya/recetaya-auth-usuarios/actions/runs/46036697704) |
| Recetas | `c04eef4` | [CI 46176503871](https://github.com/Receta-ya/recetaya-recetas/actions/runs/46176503871) |
| Inventario | `2c42fc8` | [CI 46036353489](https://github.com/Receta-ya/recetaya-inventario/actions/runs/46036353489) |
| Dispensación | `c900904` | [CI 46036001979](https://github.com/Receta-ya/recetaya-dispensacion/actions/runs/46036001979) |

El fork ejecutó [Swarm 47902155262](https://github.com/PabloCanelos/recetaya-infra/actions/runs/47902155262)
sobre `main`, revisión `96232a2`. Los jobs de validación y despliegue por
SSM terminaron correctamente. El comando SSM
`3edaabae-2816-4fde-80f3-982141cafdf3` figura como `Success`. El workflow
se inicia manualmente y ejecuta automáticamente el despliegue. Espera un
MySQL saludable y las respuestas HTTP esperadas de los cuatro servicios.
Swarm usa imágenes locales construidas desde las mismas revisiones fijadas
en `swarm/images.env`. La coincidencia identifica el código fuente usado.

El [CI serverless 47939018716](https://github.com/PabloCanelos/recetaya-infra/actions/runs/47939018716)
ejecutó `clean verify` de reserva-stock, JWT Authorizer y HTTP Proxy y
publicó los tres JAR. La [evidencia CRUD](EFT-CRUD.md) registra la validación
funcional del entorno desplegado.

## IE14 — Validación de servicios cloud activos

El workflow `.github/workflows/cloudformation.yml` conserva el lint de la
plantilla y ejecuta sus lecturas AWS al iniciarse manualmente en GitHub
Actions. Su revisión es `3db0fa9`. Usa credenciales temporales
de Academy y verifica primero la cuenta individual terminada en 0043
y la región us-east-1.

La etapa se limita a validación automatizada. No aprovisiona recursos,
no aplica CloudFormation, no ejecuta despliegues, no invoca funciones
ni escribe datos. La plantilla histórica sigue disponible para lint y
consulta. La ruta de actualización del stack histórico se retiró del
workflow del fork porque ese stack no existe en la cuenta individual.

### Ejecución comprobada

[Validación 47954666363](https://github.com/PabloCanelos/recetaya-infra/actions/runs/47954666363).

| Comprobación | Resultado |
| --- | --- |
| Lint de CloudFormation | Exitoso |
| Sesión STS, cuenta individual y región | Exitosa |
| EC2 y SSM | Bloqueada en DescribeInstances por denegación explícita de la política voc-cancel-cred de Academy |
| Gateway, autorizador, Lambda y asociación SQS–Lambda | Etapas pendientes de ejecución en Actions |

El job falló y se detuvo antes de otras lecturas de la cuenta. AWS identificó
una denegación de política. Queda pendiente renovar los tres secretos temporales
de GitHub Actions con la sesión activa de Academy y volver a ejecutar el
workflow. No se realizaron escrituras ni se cambiaron recursos AWS.
