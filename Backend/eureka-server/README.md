# eureka-server

Annuaire de services (service discovery) du projet SplitPay. Port **8761**.

C'est le premier composant à démarrer : sans lui, aucun service ne peut publier
son adresse et la gateway ne peut résoudre aucune route `lb://`.

## Démarrage

```powershell
# depuis Backend/eureka-server
.\mvnw.cmd spring-boot:run
```

Console Eureka : **http://localhost:8761**

| URL | Contenu |
|---|---|
| `http://localhost:8761` | tableau de bord (instances `UP`) |
| `http://localhost:8761/eureka/apps` | registre complet en XML |
| `http://localhost:8761/eureka/apps/USER-SERVICE` | une application précise |
| `http://localhost:8761/actuator/health` | santé du serveur |

## Pourquoi le serveur ne s'enregistre **pas** auprès de lui-même ?

`eureka.client.register-with-eureka=false` et
`eureka.client.fetch-registry=false` sont volontaires :

1. **Le serveur *est* l'annuaire.** S'enregistrer reviendrait à s'inscrire dans
   son propre registre : le tableau de bord afficherait une instance
   `EUREKA-SERVER` qui n'a aucun sens métier et qui pollue la vue des services
   réellement déployés.
2. **Aucun cœur de battement à envoyer.** Un client envoie un *heartbeat* toutes
   les 30 s et se réenregistre en cas d'échec. Un serveur qui se prend pour son
   propre client génère du trafic et des journaux inutiles.
3. **Pas de « pair » à chercher.** Avec `fetch-registry=true`, le client tente de
   récupérer le registre de ses pairs (`defaultZone`). Sur un serveur seul, il
   n'y en a pas : la console se remplit d'avertissements de connexion.
4. **En mode haute disponibilité**, la réplication entre nœuds Eureka passe par
   `eureka.client.service-url.defaultZone` (les pairs sont listés
   explicitement) — pas par l'auto-enregistrement.

## Configuration

`src/main/resources/application.properties`

```properties
spring.application.name=eureka-server
server.port=8761
eureka.client.register-with-eureka=false
eureka.client.fetch-registry=false
```

## Notes

- Spring Cloud **2025.1.4** (train *Oakwood*) — c'est le train qui supporte
  Spring Boot 4.1.x. Le train 2023.0.x vise Spring Boot 3.2.x et ne résout pas ici.
- `@EnableEurekaServer` est obligatoire sur le serveur (contrairement aux
  clients, où la découverte est auto-configurée depuis Spring Cloud 2021).
