# recurring-service (MS5)

| | |
|---|---|
| **Responsable** | Membre 5 |
| **Port** | 8085 |
| **Base de données** | MySQL `recurring_db` (`recurring-db` de `docker-compose.infra.yml`, port hôte 3308) |
| **Nom Eureka** | `RECURRING-SERVICE` |

## Responsabilités
Modèles de dépenses récurrentes et exécutions planifiées (`@Scheduled`).

## Interactions
- **Appel synchrone (OpenFeign)** : POST expense-service `/api/expenses` (retry ×3)
- **Appel synchrone (OpenFeign)** : GET user-service `/api/users/me` (JWT Keycloak → identifiant de profil SplitPay)
- **Événements publiés (RabbitMQ)** : `recurring.triggered`, `recurring.failed`
- **Événements consommés (RabbitMQ)** : `expense.created`

## Création du projet (Spring Initializr)
Java 21 · Maven · Spring Boot 3.x · Spring Web, Spring Data JPA, MySQL Driver, Validation, OpenFeign, Spring for RabbitMQ, Eureka Discovery Client, Config Client, Actuator, Resilience4j, OAuth2 Resource Server, springdoc-openapi, Lombok. 

## Démarrage

```powershell
docker compose -f docker-compose.infra.yml up -d      # à la racine du projet
cd Backend/recurring-service/recurring
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run
```

| Profil | Rôle |
|---|---|
| *(aucun)* / `dev,keycloak` | JWT Keycloak, Eureka activé |
| `dev` | Identité via `X-Dev-User` (`dev-alice`, `dev-bob`, `dev-chloe`, `dev-admin` ou un UUID), Eureka désactivé sauf `EUREKA_ENABLED=true` |

Avec Keycloak, l'account-service doit être démarré : sans lui, les appels répondent `503 USER_SERVICE_UNAVAILABLE`.

Variables : `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `RABBITMQ_*`, `EUREKA_DEFAULT_ZONE`,
`KEYCLOAK_JWK_SET_URI`, `USER_SERVICE_URL`. Ports MySQL/MariaDB : 3306 = XAMPP local, 3307 = settlement-service, **3308 = recurring-service**.

## Règles à respecter
- Montants en `BigDecimal` (jamais `double`) ; `userId` toujours lu dans le JWT.
- Consommateurs d'événements **idempotents** (table / index sur `eventId`).

## Documentation détaillée
Contrat d'API, modèle de données et diagrammes : [`Documentation/Dossier_Technique.md`](../../Documentation/Dossier_Technique.md).
