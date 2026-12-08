# EFT — IE17 Escalabilidad de Recetas

La rúbrica del IE17 exige ajustar el número de réplicas de servicios
Docker Swarm y mostrar su comportamiento en distintos escenarios de carga.
Se reutilizaron las dos EC2 de la cuenta individual terminada en 0043 y
la evidencia histórica de distribución entre nodos descrita en
[la guía Swarm](../swarm/README.md).

## Método

Desde el manager se usó Python y el mismo destino por la red privada,
puerto 18080, para enviar GET /api/v1/recetas?estado=STOCK_RESERVADO. Se
programaron 5, 15 y 30 solicitudes por segundo durante 20 segundos por
nivel y configuración, en el mismo orden, con hasta 16 solicitudes en
curso y timeout de 3 segundos. El calentamiento se excluyó de las medidas.
Las latencias son tiempos del cliente, con conexión HTTP nueva y lectura
completa de la respuesta. Mediana y p95 se calculan sobre los HTTP 200.

El primer intento, SSM 28c9e9b3-4630-4bdc-aa4e-13bae7625a33, obtuvo
100/100, 300/300 y 600/600 HTTP 200 con una réplica. Las medianas fueron
8,96, 7,15 y 5,35 ms y los p95 fueron 15,10, 11,69 y 7,49 ms.
Con dos réplicas una solicitud del calentamiento falló y el intento
se interrumpió antes de medir carga con esa configuración. Se solicitó
restaurar una réplica y los cinco controles finales respondieron. La
siguiente ejecución verificó la convergencia 1/1 antes de medir.

La comparación usa solo la ejecución SSM
3418fd28-ca9b-44fb-a429-3f84b79103f6. Para ambos escenarios se exigió
convergencia del número de tareas y diez HTTP 200 consecutivos de
calentamiento antes de comenzar la carga.

## Resultados comparables

| Réplicas | Carga nominal (sol/s) | Enviadas | HTTP 200 | Otros resultados | Omitidas | Mediana (ms) | p95 (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 5 | 100 | 100 | 0 | 0 | 5,02 | 12,25 |
| 2 | 5 | 100 | 100 | 0 | 0 | 8,47 | 12,70 |
| 1 | 15 | 300 | 300 | 0 | 0 | 4,61 | 6,24 |
| 2 | 15 | 300 | 300 | 0 | 0 | 7,28 | 10,35 |
| 1 | 30 | 600 | 600 | 0 | 0 | 4,16 | 5,80 |
| 2 | 30 | 600 | 600 | 0 | 0 | 6,28 | 12,94 |

En los intervalos medidos hubo 2.000 HTTP 200 sobre 2.000 solicitudes,
sin omisiones. Con dos réplicas se observó mayor latencia mediana y p95
en los tres niveles. La mayor diferencia de p95 fue a 30 sol/s,
de 5,80 a 12,94 ms. La serie acredita el escalado y su comportamiento
en estas condiciones. Se usó una muestra por nivel, con un cliente
en el manager. La capacidad máxima y la causa de la diferencia
de latencia quedan fuera de lo medido.

## Distribución, disponibilidad y restauración

Con una réplica, la tarea de Recetas corrió en el manager
172.31.11.204. Con dos, hubo una tarea Running en ese manager y otra
en el worker 172.31.0.25. Tras la restauración quedó una tarea en el
manager y los cinco servicios convergieron a 1/1.

| Controles | Una réplica | Dos réplicas | Restauración |
| --- | --- | --- | --- |
| Recetas | 24 HTTP 200 | 25 HTTP 200, 3 errores de comunicación | HTTP 200 |
| Auth sin JWT | 24 HTTP 403 esperados | 28 HTTP 403 esperados | HTTP 403 esperado |
| Inventario | 24 HTTP 200 | 28 HTTP 200 | HTTP 200 |
| Dispensación | 24 HTTP 200 | 28 HTTP 200 | HTTP 200 |
| MySQL | 24 healthy | 28 healthy | healthy |

El calentamiento con una réplica obtuvo diez HTTP 200. El de dos
registró 28 HTTP 200 y 17 errores de comunicación antes de alcanzar
diez éxitos consecutivos. Las consultas del monitor son independientes
de las del generador de carga. Los errores fuera de los intervalos
medidos impiden afirmar disponibilidad ininterrumpida de Recetas.

El último comando SSM terminó en Success. SQS–Lambda permaneció en
Enabled con lote de 1. Los ensayos utilizaron únicamente lecturas
HTTP. No se enviaron mensajes a SQS ni se modificaron los datos de IE18.
