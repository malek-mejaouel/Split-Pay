# api-gateway

Point d'entrée **unique** du backend SplitPay. Port **8080**. Basé sur
**Spring Cloud Gateway Server WebFlux** (pile réactive Netty — *pas* la variante
MVC servlet).

Le front-end Angular ne connaît que cette adresse (`http://localhost:8080`,
voir `Frontend/src/environments/environment.ts`).

## Démarrage

C'est le **dernier** composant backend à démarrer.

```powershell
# depuis Backend/api-gateway
.\mvnw.cmd spring-boot:run
```

## Les deux styles de routage

### 1. Auto-discovery (activé)

Chaque service inscrit dans Eureka obtient automatiquement une route :

```
http://localhost:8080/<service-id>/<chemin>   ->   lb://<SERVICE-ID>
```

Exemple avec `account-service` (dont `spring.application.name=user-service`) :

```powershell
curl http://localhost:8080/user-service/api/users/me `
     -H "X-Dev-User: dev-alice"
```

La gateway retire le segment `/<service-id>` (filtre `RewritePath` par défaut)
avant de transmettre la requête au service.

Configuration :

```properties
spring.cloud.gateway.server.webflux.discovery.locator.enabled=true
spring.cloud.gateway.server.webflux.discovery.locator.lower-case-service-id=true
```

> ⚠️ Sur Spring Cloud **2025.1.x** (train *Oakwood*, Spring Boot 4), l'espace de
> noms a été renommé : `spring.cloud.gateway.*` → `spring.cloud.gateway.server.webflux.*`.
> Le *starter* l'est aussi : `spring-cloud-starter-gateway` →
> `spring-cloud-starter-gateway-server-webflux`.

### 2. Routes explicites (URLs propres `/api/...`)

Style à utiliser quand on veut des chemins publics stables, indépendants du
`service-id` :

```properties
spring.cloud.gateway.server.webflux.routes[0].id=account-service
spring.cloud.gateway.server.webflux.routes[0].uri=lb://USER-SERVICE
spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/users/**,/api/groups/**,/api/kyc/**
```

Équivalent YAML :

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: account-service
              uri: lb://USER-SERVICE
              predicates:
                - Path=/api/users/**,/api/groups/**,/api/kyc/**
            # - id: wallet-service
            #   uri: lb://WALLET-SERVICE
            #   predicates:
            #     - Path=/api/wallets/**
```

Table de routage cible (cf. `Documentation/Dossier_Technique.md` §6) : les
services pas encore implémentés s'ajoutent sur le même modèle.

| Chemin public | Cible |
|---|---|
| `/api/users/**`, `/api/groups/**`, `/api/kyc/**` | `lb://USER-SERVICE` |
| `/api/wallets/**` | `lb://WALLET-SERVICE` |
| `/api/expenses/**` | `lb://EXPENSE-SERVICE` |
| `/api/debts/**` | `lb://SETTLEMENT-SERVICE` |
| `/api/recurring/**` | `lb://RECURRING-SERVICE` |
| `/api/savings/**` | `lb://SAVINGS-SERVICE` |
| `/api/fraud/**` | `lb://FRAUD-SERVICE` |
| `/api/notifications/**` | `lb://NOTIFICATION-SERVICE` |

> `lb://` = « *load-balanced* » : la gateway demande à Eureka l'adresse des
> instances de `<SERVICE-ID>` puis choisit une instance via Spring Cloud
> LoadBalancer. Aucun hôte n'est codé en dur.

## CORS

La politique CORS est déclarée **ici** (voir
`src/main/java/tn/esprit/splitpay/gateway/config/CorsConfig.java`) plutôt que
dans chaque microservice : le navigateur ne parle qu'à la gateway, donc c'est le
seul endroit où les en-têtes `Access-Control-*` sont nécessaires.

Origine autorisée par défaut : `http://localhost:4200` (front Angular).
Pour servir le front depuis le réseau local, ajouter l'origine dans
`CorsConfig` (ex. `http://192.168.x.x:4200`).

Variante « tout en configuration » (équivalent) :

```properties
spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allowed-origins[0]=http://localhost:4200
spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allowed-methods[0]=*
spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allowed-headers[0]=*
spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allow-credentials=true
```

## Vérifications

```powershell
# la gateway est-elle vue par Eureka ?
curl http://localhost:8761/eureka/apps/API-GATEWAY

# les routes réellement chargées (actuator, exposé dans application.properties)
curl http://localhost:8080/actuator/gateway/routes
```

## Notes

- Ne **jamais** ajouter `spring-boot-starter-web`/`-webmvc` ici : la gateway
  réactive s'exécute sur Netty et démarre en mode servlet si une API servlet
  est détectée sur le classpath.
- `spring-cloud-starter-loadbalancer` est obligatoire pour que `lb://` résolve.
