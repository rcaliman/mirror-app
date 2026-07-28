# mirror

Aplicação Spring Boot que aceita **qualquer requisição HTTP** (qualquer método
e qualquer caminho) e:

- Loga no stdout, de forma organizada, o método, path, query, headers
  (contagem e tamanho total em bytes) e o body (tamanho em bytes e conteúdo).
- Devolve a mesma informação como eco em JSON na resposta.

Uso típico: quando você precisa descobrir exatamente o que uma outra
aplicação está enviando em uma request, aponte-a (via variável de ambiente
gerenciada por ConfigMap, por exemplo) para o Service do mirror no OpenShift.

## Rodando localmente

```bash
./mvnw spring-boot:run
```

```bash
curl -i -X POST http://localhost:8080/qualquer/caminho?a=1 \
  -H "X-Custom-Header: valor" \
  -H "Content-Type: application/json" \
  -d '{"foo":"bar"}'
```

Isso vai:
1. Imprimir no console (log) algo como:

```
================================================================================
[MIRROR] Requisicao recebida em 2026-07-28T18:32:10.123Z
--------------------------------------------------------------------------------
Metodo        : POST
Path          : /qualquer/caminho
Query         : a=1
Remote Addr   : 127.0.0.1
Protocolo     : HTTP/1.1
--------------------------------------------------------------------------------
Headers (5, 187 bytes):
  Host                          : localhost:8080
  X-Custom-Header                : valor
  Content-Type                  : application/json
  Content-Length                : 13
  User-Agent                    : curl/8.5.0
--------------------------------------------------------------------------------
Body (13 bytes):
{"foo":"bar"}
================================================================================
```

2. Responder com um JSON contendo os mesmos dados (`headersSizeBytes`,
   `bodySizeBytes`, `headers`, `body`, etc.), útil para inspecionar via
   ferramentas como `curl -v` ou Postman sem precisar olhar os logs do pod.

> Corpos que não são UTF-8 válido (binário) são logados/devolvidos em
> Base64, com `bodyEncoding: "base64"` na resposta.

## Build e deploy no OpenShift

Os manifests estão em [`openshift/`](openshift/). Ordem de aplicação:

```bash
oc new-project meu-namespace   # ou use um namespace existente

oc apply -f openshift/imagestream.yaml
oc apply -f openshift/buildconfig.yaml
oc apply -f openshift/configmap-mirror.yaml
oc apply -f openshift/deployment.yaml
oc apply -f openshift/service.yaml
oc apply -f openshift/route.yaml

# build da imagem a partir do codigo fonte local (nao precisa de git remoto nem registry externo)
oc start-build mirror --from-dir=. --follow
```

Antes de aplicar o `deployment.yaml`, ajuste `CHANGE_ME_NAMESPACE` no campo
`image:` para o namespace onde você criou os recursos (o valor inicial não
importa muito, pois a anotação `image.openshift.io/triggers` já atualiza a
imagem automaticamente após o primeiro build).

Depois do deploy, pegue a URL da rota:

```bash
oc get route mirror -o jsonpath='{.spec.host}'
```

## Apontando outra aplicação para o mirror

O mirror fica acessível **dentro do cluster** em:

```
http://mirror.<namespace-do-mirror>.svc.cluster.local:8080/<qualquer-caminho>
```

Na ConfigMap da aplicação que você quer inspecionar, aponte a variável de
ambiente de destino (ex.: `DOWNSTREAM_URL`, `TARGET_URL`, etc., conforme o
que aquela aplicação já usa) para essa URL. Veja um exemplo em
[`openshift/configmap-example-outra-app.yaml`](openshift/configmap-example-outra-app.yaml).
Depois, reinicie/redeploy a outra aplicação para que ela recarregue a
ConfigMap e comece a enviar as requisições para o mirror. Acompanhe com:

```bash
oc logs -f deployment/mirror
```

## Notas e limitações

- `spring.servlet.multipart.enabled=false` (em `application.properties`)
  desliga o parser de multipart do Spring, para que requisições
  `multipart/form-data` também sejam capturadas como corpo bruto, iguais a
  qualquer outro `Content-Type`.
- `server.max-http-request-header-size=1MB` evita que headers grandes (ex.:
  tokens JWT longos) sejam truncados/rejeitados.
- Os endpoints de health check do Actuator (`/actuator/health/*`, usados
  pelas probes do Deployment) têm prioridade sobre o mapeamento coringa
  `/**` do controller — ou seja, eles não aparecem nos logs de "requisição
  espelhada".
- O tamanho dos headers é calculado como a soma de `"Nome: valor\r\n"` para
  cada header (contando entradas repetidas separadamente), aproximando como
  os headers apareceriam "on the wire".
# mirror-app
