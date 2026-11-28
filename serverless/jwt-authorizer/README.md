# Lambda Authorizer JWT

Ejecutar `./mvnw.cmd clean verify` en Windows o `sh ./mvnw clean verify` en Linux con Java 21. El artefacto para Lambda es `target/jwt-authorizer-0.0.1-SNAPSHOT-aws.jar`.

## Configuración

- Runtime `java21`, handler `cl.duoc.recetaya.jwtauthorizer.JwtAuthorizer`.
- `JWT_ALLOWED_ALG` debe coincidir con el `alg` de un JWT emitido por Auth en el entorno destino. Se admite exactamente uno de `HS256`, `HS384` o `HS512`.
- La fuente predeterminada es Secrets Manager. Configurar `JWT_SECRET_ARN` y conceder `secretsmanager:GetSecretValue` únicamente sobre ese recurso. Con una clave KMS administrada por el cliente también se requiere permiso de descifrado sobre esa clave. `SecretString` contiene el texto exacto que utiliza Auth, incluidos los espacios que formen parte de la clave.
- Si Secrets Manager no está disponible, configurar explícitamente `JWT_SECRET_SOURCE=environment` e inyectar `JWT_SECRET` mediante el mecanismo de secretos del despliegue. Limitar quién puede leer la configuración de Lambda y mantener el valor fuera de repositorios, plantillas, argumentos de consola y logs.
- El verificador se inicializa una vez por entorno de ejecución. Una rotación requiere coordinar Auth y renovar los entornos de Lambda con la nueva configuración. Los tokens firmados con la clave anterior deben renovarse.

`http-api-routes.yml` define el authorizer, su permiso de invocación y las siete rutas sobre una HTTP API con integraciones existentes. El login usa `NONE`. Las otras seis rutas usan `CUSTOM`, payload `2.0`, respuesta simple y TTL cero. Antes de aplicar la plantilla, revisar si las rutas ya existen y si la API tiene rutas comodín o integraciones públicas que permitan llegar a endpoints internos. Mantener el origen HTTP restringido y reenviar el Bearer a Auth.

El authorizer evalúa el rol firmado. El filtro de Auth sigue comprobando el estado del usuario y el rol vigente en sus rutas. Las demás rutas pueden aceptar un token emitido antes de una baja o cambio de rol hasta su expiración.
