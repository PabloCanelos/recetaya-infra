# EFT — RF04 y RNF03: outbox transaccional en Recetas

## Implementación y límites

Recetas guarda en la misma transacción MySQL la receta pendiente y
el JSON de reserva en `reserva_outbox`. El controlador devuelve HTTP
201 sin esperar una llamada a SQS. Se conserva el JSON actual y la
reserva de un solo medicamento. El publicador se activa por
`RECETAYA_OUTBOX_ENABLED` y reutiliza la cola y el perfil renovable
existentes.

La clave primaria es el ID de receta. Cada publicador reclama por
actualización condicional con token y plazo de 45 segundos, antes de
llamar a SQS. Los fallos se reintentan con demora progresiva acotada.
La llamada SDK está limitada a ocho segundos. Un acuse tardío no
puede actualizar una fila que otra réplica haya reclamado.
La telemetría informa conteo y antigüedad sin incluir el JSON.

El envío a SQS y el acuse en MySQL no son atómicos entre sí. Si se
pierde el acuse, puede publicarse otra copia del mismo mensaje. La
Lambda existente recupera reservas compatibles y el índice único de
Inventario limita el efecto a una reserva por receta. La deduplicación
se aplica al mismo ID de receta. Un nuevo POST de alta puede generar
otra receta con otro ID.

Mientras el publicador esté pausado, se conservan las filas nuevas de
la cola configurada. Antes de revertir a una versión anterior hay que
comprobar las pendientes y acordar su drenaje. El esquema aditivo y
las filas se preservan. La cola conserva los mensajes aceptados durante
su periodo de retención. No se reprodujo una indisponibilidad real
de SQS en AWS.

## Respaldo, migración y despliegue

- SSM `ad841eec-72f1-4928-86e3-be8a6f122636` respaldó los cuatro esquemas
  con mysqldump en el volumen existente. Archivo privado con modo 600,
  compresión verificada y SHA-256
  `a2596c489dc67664c9cb532347d97041ef5b802a880a7c7478a3e7915664d64b`.
  La comprobación valida el archivo comprimido. No se restauró
  sobre la base operativa.
- [Revisión desplegada de Recetas](https://github.com/PabloCanelos/recetaya-recetas-eft/tree/52d155f617c58eda83c863e7aeaf0e951977e721).
  La imagen se construyó desde esa revisión en ambos nodos mediante
  SSM `3cf68531-4512-42e0-91da-d4f3d86d3156`.
- SSM `f963c686-5e4d-46c4-a2e9-c5f980419bbf` comprobó nuevamente el
  respaldo, observó cero recetas pendientes históricas, añadió el
  outbox InnoDB, verificó su clave y actualizó solo Recetas.
- [CI del binario desplegado](https://github.com/PabloCanelos/recetaya-recetas-eft/actions/runs/48185613276).
  Seis pruebas, cero fallos, errores u omisiones. CI compiló con
  Java 21, usó MySQL efímero y generó JAR e imagen Docker. La
  publicación en GHCR se omitió para esta rama.
- [Validación IE14](https://github.com/PabloCanelos/recetaya-infra/actions/runs/48186642122).
  Lint y ocho comprobaciones AWS exitosos. La HTTP API conservó
  ocho rutas y la asociación SQS–Lambda siguió Enabled, lote 1.

## Prueba real en AWS

| Evidencia | Resultado |
| --- | --- |
| Login MEDICO por Gateway, IFu-Kg1FIAMEawg= | HTTP 200 |
| Alta con publicador pausado, IFvAviv3oAMESXg= | HTTP 201, receta sintética 4 en PENDIENTE_RESERVA |
| Persistencia SQL, SSM 2f5dcbe9-10d2-4fcb-9013-2e8fc30ca07d | Una fila de outbox, cero intentos, sin acuse SQS |
| Recuperación, SSM bf665360-8843-41da-95f8-013421345207 | Publicador habilitado tras actualizar Recetas, cinco servicios 1/1 y GET privado 200 |
| Persistencia final, SSM 47ffc91e-bbbe-4220-8d08-e2b6320fce49 | Una fila con acuse SQS, una reserva ACTIVA y receta STOCK_RESERVADO. Disponible 2 → 1 y reservado 0 → 1 |
| Login de farmacia, IFvKYioPIAMESYg= | HTTP 200 |
| Regresión de consultas de farmacia, IFvKeg9kIAMESDg= e IFvKogt6IAMEakw= | HTTP 200 en recetas reservadas y dispensaciones |

La comparación de las respuestas de los registros protegidos del IE18
y RF08–RF09 devolvió una huella idéntica antes y después del lote.
La prueba real de recuperación usó un publicador pausado. Los fallos
de envío y de acuse y la competencia entre réplicas se probaron en CI
con MySQL y un productor simulado.

La consulta final SSM `9dee4d80-04d7-47a1-9470-4200af62e643` confirmó
la receta 4 publicada en un intento, con acuse, y cero filas pendientes.

[CI final de Recetas](https://github.com/PabloCanelos/recetaya-recetas-eft/actions/runs/48186879747)
aprobó siete pruebas con cero fallos, errores u omisiones. El commit
`233641a` solo modifica la prueba de integración y agrega un caso
de fallo de escritura del outbox que revierte la receta. El código de
producción coincide con la revisión desplegada.

## Repetición y reversión

Antes de usar la configuración de Swarm en otro despliegue individual,
respaldar MySQL y aplicar `src/main/resources/db/reserva-outbox.sql`
del SHA seleccionado. Comprobar la clave primaria y revisar recetas
pendientes históricas. No generar eventos para ellas automáticamente.
Preparar la imagen en los nodos, conservar la URL SQS y activar el
publicador solo cuando exista la tabla.

Para revertir, pausar el publicador y conservar el respaldo y la tabla.
Si hay pendientes, reconciliar su envío antes de abandonar la versión
que las procesa. En caso de duda, mantener las filas para que una
versión compatible las retome. No purgar la cola ni restaurar el
respaldo sobre datos posteriores como parte de una reversión de código.
