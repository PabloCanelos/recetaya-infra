# EFT — Evidencia de API Gateway y JWT

Registro del 7 de diciembre de 2026. Cuenta individual AWS Academy terminada
en 0043, región us-east-1. HTTP API existente 9vxkq35u2e.

## Evidencia confirmada

- Código del proxy y matriz de CI publicados en el commit
  c7512af3dfeff48b955652e8f33d12dfb6653e58 del fork personal.
- Maven Wrapper con Java 21.0.8 y clean verify del proxy. 14 pruebas, cero fallos,
  errores u omisiones. Verifican siete destinos permitidos, rechazo de rutas
  internas y desconocidas, consulta, encabezados, errores de transporte y payload.
- [Ejecución CI 47939018716](https://github.com/PabloCanelos/recetaya-infra/actions/runs/47939018716)
  exitosa para http-proxy, reserva-stock y jwt-authorizer.
- [Artefacto del proxy](https://github.com/PabloCanelos/recetaya-infra/actions/runs/47939018716/artifacts/16111149434),
  SHA-256 3FCF274AA9CA2FABA07594E1B7C8F46C228E9F5D0B0AAF81600CC5E2FB09E652.
- [Artefacto original del autorizador](https://github.com/Receta-ya/recetaya-infra/actions/runs/46200493776/artifacts/15284713425),
  SHA-256 24BDF446355FB3D1C29565C528DBD432CC23595E477306838751CB46B44C2726.
- La lectura inicial mostró las siete rutas existentes sin integración. SQS–Lambda
  se observó en Enabled con lote de 1. La ejecución se detuvo en una comprobación
  previa, antes de crear funciones o grupos y antes de actualizar rutas.

## Impedimento y pruebas pendientes

AWS Academy devolvió AccessDeniedException para apigateway:GET sobre la HTTP API
y sus rutas. El primer intento registró una denegación explícita de política de
organización y la repetición registró la política de identidad voc-cancel-cred.
La reanudación requiere una sesión activa que permita administrar la HTTP API
existente. Si persiste la denegación de organización, requiere revisión del
administrador de Academy.

Una vez recuperado el acceso, comprobar el estado previo de las rutas, configurar
el grupo privado y desplegar los JAR. Verificar la conectividad desde el proxy a
los cuatro microservicios, el login real, la compatibilidad del JWT, los permisos
de los dos roles y la denegación de tokens inválidos y rutas excluidas. Conservar
los códigos HTTP y los identificadores de solicitud sin datos sensibles.

La ejecución CI y los artefactos respaldan el empaquetado (IE9) y la etapa de
integración continua. Las pruebas reales del Gateway para IE4 e IE5, el despliegue
y la evidencia del pipeline en la nube (IE13–IE15) siguen pendientes. La
integración de reservas del IE18 quedó fuera de las modificaciones.

## Reanudación y despliegue

La sesión renovada volvió a permitir la lectura y actualización de API Gateway.
SSM d1b3239f-2f38-407d-9cf8-ba6f0e8a640a confirmó manager y worker Ready/Active,
cinco servicios Swarm 1/1 y respuestas privadas de los cuatro microservicios.
La asociación SQS de reserva-stock siguió Enabled con lote de 1 antes y
después del despliegue.

En us-east-1 se desplegaron recetaya-eft-http-proxy y
recetaya-eft-jwt-authorizer con Java 21 y los JAR verificados de CI. El grupo
sg-0a1ed810d125254b2 limita la salida del proxy a Swarm en TCP 18080, 18081,
18082 y 18084. Swarm admite esos puertos desde el grupo del proxy. Se mantuvo
la integración de reservas existente.

[HTTP API 9vxkq35u2e](https://9vxkq35u2e.execute-api.us-east-1.amazonaws.com).
Las siete rutas existentes usan la integración rir5kig con payload 2.0.
El autorizador z8ue56 usa REQUEST, respuestas simples y TTL 0. Firma HS512
con el secreto de Auth configurado de forma cifrada en Lambda. La única ruta
pública es POST /api/v1/auth/login. Las otras seis tienen CUSTOM. En Lambda
proxy se comprobaron Auth (login vacío 400, usuarios sin JWT 403), Recetas
200, Inventario 200 y Dispensación 200.

### Pruebas reales de HTTP API

SSM ece11cf3-c773-4e1b-864b-86d97c468efb registró **14/14** resultados
esperados. Se usaron JWT sintéticos de corta duración, sin registrar su
contenido. Los POST de negocio solo se probaron con un rol no autorizado.

| Caso | HTTP | ID de solicitud |
| --- | --- | --- |
| Login público con cuerpo vacío | 400 | ICfiFizCoAMESlA= |
| Sin token | 401 | ICfiVjTNoAMEa3w= |
| Token inválido | 403 | ICfiWi3nIAMEaJg= |
| Firma alterada | 403 | ICfihgz_IAMESVg= |
| Token expirado | 403 | ICfimi97oAMESXw= |
| Recetas con filtro y MEDICO | 200 | ICfingNkoAMEaHA= |
| Inventario con FARMACEUTICO | 200 | ICfiohYYIAMEaYw= |
| Dispensación con FARMACEUTICO | 200 | ICfipgP3IAMESgw= |
| Dispensación con MEDICO | 403 | ICfiqjxLoAMESJA= |
| POST Recetas con FARMACEUTICO | 403 | ICfirjBZoAMESNw= |
| POST Medicamentos con MEDICO | 403 | ICfirgyFoAMEaaQ= |
| Rol desconocido | 403 | ICfirj9YoAMEajg= |
| Ruta interna excluida | 404 | ICfishSBoAMESyQ= |
| POST Dispensación excluido | 404 | ICfisiYuoAMESTA= |

La evidencia cubre el Gateway y su política para IE4 e IE5. El registro de
CI conserva la evidencia de IE9. Para IE13–IE15, distinguir la ejecución del
pipeline de CI de la configuración manual del despliegue AWS. Para cerrar la
validación con usuarios reales queda pendiente obtener un JWT en un login
exitoso con una cuenta de prueba de Auth y usarlo en Usuarios y las rutas
de su rol. El login vacío acredita conectividad y acceso público. Los JWT
sintéticos acreditan la firma y la política en Gateway.

## Validación con usuario de Auth

En la cuenta individual terminada en 0043 se comprobó que ambas EC2 están
en ejecución, ambos nodos Swarm están Ready/Active y los cinco servicios
están 1/1. La asociación SQS–Lambda siguió Enabled, con lote de 1.

SSM 923c4023-7be7-4395-8102-567faf9969ad registró las comprobaciones privadas
de los backends con estos resultados esperados:

| Comprobación privada | HTTP |
| --- | --- |
| Auth, usuarios sin JWT | 403 |
| Recetas, listar | 200 |
| Inventario, listar medicamentos | 200 |
| Dispensación, listar | 200 |

Una transacción SQL de solo lectura en db_usuarios, respaldada por SSM
44605629-2d17-4c0d-a9a8-72ba04b6bfb5, devolvió 0 usuarios y 0 activos.
La comprobación se detuvo antes de crear datos. Pendiente de autorización
para una cuenta sintética y de ejecutar login vía Gateway, comprobación del
JWT emitido por Auth y casos de acceso por rol. En esta etapa todavía no se
generaron identificadores HTTP de login o autorización con un usuario real.

### Cierre de la validación con JWT emitido por Auth

La ruta interna de alta exige un usuario autenticado. El esquema individual
tenía vacíos los catálogos de usuarios y roles. El alta inicial autorizada
insertó en una transacción el rol base MEDICO y una única cuenta sintética
activa, con BCrypt de costo 10 compatible con Auth. Se preservó la cuenta
para la demostración. La contraseña quedó cifrada localmente por Windows
fuera del fork. No se habilitó una ruta pública de registro ni se cargó el
resto de la semilla. Evidencia de alta SSM
1c4c6585-7e96-4978-b78d-c6084a977865.

Se obtuvo un JWT mediante el login real por HTTPS. Auth emitió HS512,
rol MEDICO y vigencia de 3600 segundos. Se comprobó la coherencia de sujeto,
ID, rol, emisión y expiración sin registrar los valores sensibles. El mismo
JWT fue admitido por el autorizer y el backend Auth devolvió la cuenta
sintética activa al consultar Usuarios.

| Caso | HTTP | ID de solicitud |
| --- | --- | --- |
| POST login real de Auth | 200 | ICh-BjxOIAMEbTg= |
| GET Usuarios autenticado | 200 | ICh-li9WIAMEbTQ= |
| GET Recetas con filtro STOCK_RESERVADO | 200 | ICh_Cjc_IAMEbUw= |
| GET Medicamentos | 200 | ICh_NgeBIAMEb6w= |
| POST Recetas permitido, JSON malformado | 400 | ICh_VgwzoAMEVzw= |
| POST Medicamentos restringido para MEDICO | 403 | ICh_cjh3oAMEVnA= |
| GET Dispensaciones restringido para MEDICO | 403 | ICh_hgwKoAMEVgw= |

Resultado 7/7. El POST autorizado se comprobó con JSON deliberadamente
malformado para que llegara al backend y se rechazara antes de persistir.
No se generó una receta ni se publicó un mensaje de reserva.

El control posterior SSM 76446061-e028-4381-8002-50c8ad9ba2e7 devolvió
ambos nodos Ready/Active, los cinco servicios 1/1 y los códigos esperados
de los cuatro backends privados. La asociación existente SQS–Lambda
continuó Enabled con lote 1.

Los resultados completan la evidencia de login, JWT y control de acceso
para IE4 e IE5 en el entorno individual. Las restricciones de FARMACEUTICO
siguen respaldadas por las pruebas previas con JWT sintéticos.
