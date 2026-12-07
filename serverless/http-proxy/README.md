# Proxy HTTP de RecetaYa

Lambda Java 21 para API Gateway HTTP API con payload 2.0. Handler
`cl.duoc.recetaya.httpproxy.HttpProxy::handleRequest`. El pipeline CI serverless
publica `http-proxy-jar` mediante Maven Wrapper y `clean verify`.

Configurar `SWARM_PRIVATE_HOST` con el nombre o IP privados del nodo Swarm.
La función se conecta a la VPC y utiliza un grupo de seguridad dedicado con
salida hacia el grupo de Swarm en los puertos 18080, 18081, 18082 y 18084.
La Lambda de JWT se despliega por separado y la HTTP API la asocia a las seis
rutas protegidas. El login es la única ruta con autorización NONE.

La lista de destinos se define por método y ruta. El proxy conserva la consulta
original, el cuerpo, los encabezados admitidos y el estado HTTP. Aplica un
timeout de conexión de 2 segundos y un límite de 8 segundos por solicitud.
Los mensajes de error son genéricos. No registra tokens ni cuerpos.

Para la EFT, guardar el enlace de CI y el identificador del commit, los códigos
HTTP y los identificadores de solicitud de pruebas con ambos roles, más la
verificación de conectividad privada y del estado de la asociación SQS.
Las pruebas locales no acreditan el despliegue ni los flujos reales.
