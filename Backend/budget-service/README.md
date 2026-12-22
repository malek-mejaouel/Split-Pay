# budget-service

| | |
|---|---|
| **Responsable** | à compléter |
| **Port** | 8089 |
| **Base de données** | PostgreSQL `budget_db` (dédiée à ce service, port hôte 5449) |
| **Nom Eureka** | `BUDGET-SERVICE` |
| **Route Gateway** | `/api/budgets/**` → `lb://BUDGET-SERVICE` |

## Responsabilités
Permettre aux membres d'un groupe de définir un budget global sur une période et de le répartir en catégories avec un plafond. Le service suit le cumul dépensé par catégorie et alerte quand un seuil est atteint. Il ne gère ni les dépenses (expense-service), ni les groupes (user-service), ni l'argent (wallet-service).

## Modèle de données (relation 1–N)
- **Budget** : `id`, `groupId` (réf. externe), `createdBy` (réf. externe, JWT), `name`, `totalAmount`, `startDate`, `endDate`, `status` (`ACTIVE`/`CLOSED`/`CANCELLED`), `alertThresholdPercent`.
- **BudgetCategory** : `id`, `budgetId` (FK), `categoryName`, `allocatedAmount`, `description`, plus `spentAmount` (cumul alimenté par événements) et `thresholdNotified` (anti-doublon d'alerte).
- Table technique `processed_events` (idempotence des consommateurs), comme les autres services.

Règles : somme des plafonds ≤ total ; nom de catégorie unique par budget ; pas deux budgets `ACTIVE` qui se chevauchent pour un même groupe ; un budget non `ACTIVE` n'est plus modifiable.

## API (via la Gateway : `http://localhost:8080/api/budgets/...`)
| Méthode | Chemin | Rôle |
|---|---|---|
| POST | `/api/budgets` | Créer un budget (catégories initiales optionnelles) |
| GET | `/api/budgets?groupId=&status=` | Lister les budgets d'un groupe |
| GET | `/api/budgets/{id}` | Budget + catégories, cumuls, écarts |
| PUT | `/api/budgets/{id}` | Modifier nom, total, période, seuil |
| PATCH | `/api/budgets/{id}/status` | Passer en `ACTIVE` / `CLOSED` / `CANCELLED` |
| DELETE | `/api/budgets/{id}` | Supprimer |
| GET | `/api/budgets/{id}/categories` | Dépenses par catégorie vs plafonds |
| POST | `/api/budgets/{id}/categories` | Ajouter une catégorie |
| PUT | `/api/budgets/{id}/categories/{categoryId}` | Modifier plafond, nom, description |
| DELETE | `/api/budgets/{id}/categories/{categoryId}` | Supprimer une catégorie |
| GET | `/api/budgets/availability?groupId=&category=&date=&amount=` | **Appelé par expense-service** : montant disponible |

`availability` répond `budgetDefined=false` (et non une erreur) si le groupe n'a pas de budget actif ou si la catégorie n'existe pas : l'appelant décide s'il accepte la dépense.

## Interactions
- **Appel synchrone sortant (OpenFeign)** : `GET user-service /api/groups/{id}/members` pour vérifier l'appartenance de l'appelant au groupe. Resilience4j (circuit breaker + retry + fallback) : `403` pas membre, `404` groupe inconnu, `503` si user-service est en panne (jamais confondu avec un refus).
- **Appel synchrone entrant** : `GET /api/budgets/availability` (expense-service → budget-service).
- **Événement consommé (RabbitMQ)** : `expense.created` (+1 au cumul) et `expense.cancelled` (−1), file `budget.queue`, idempotent.
- **Événement publié (RabbitMQ)** : `budget.threshold-reached` → notification-service. Émis une seule fois quand une catégorie atteint son seuil ; ré-armé si elle repasse en dessous.

### Contrat d'événements
`expense.created` / `expense.cancelled` doivent porter dans `data` (à convenir avec expense-service) :
```json
{ "expenseId": "uuid", "groupId": "uuid", "amount": 45.50, "category": "Courses alimentaires", "expenseDate": "2026-12-16" }
```
`expenseDate` est facultatif (à défaut : date de l'événement). Un événement sans `groupId`/`amount`/`category`, ou dont la catégorie n'existe pas dans le budget actif, est ignoré.

`budget.threshold-reached` :
```json
{ "budgetId": "uuid", "groupId": "uuid", "userId": "uuid (créateur)", "budgetName": "Budget décembre",
  "categoryName": "Courses alimentaires", "allocatedAmount": 600.00, "spentAmount": 480.00,
  "usagePercent": 80.00, "thresholdPercent": 80 }
```

## Lancer en local
```powershell
docker compose -f docker-compose.infra.yml up -d budget-db rabbitmq
cd Backend/budget-service
# Autonome (Swagger, sans Keycloak/Eureka/user-service) :
$env:SPRING_PROFILES_ACTIVE="dev"
.\mvnw.cmd spring-boot:run
# Flux complet (Keycloak + Eureka + vérification d'appartenance réelle) :
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run
```
Swagger : http://localhost:8089/swagger-ui.html. En profil `dev`, l'identité vient de l'en-tête `X-Dev-User` (`dev-alice`, `dev-bob`…). Le schéma est créé au démarrage par `db/init.sql` (idempotent).

## Règles à respecter
- Montants en `BigDecimal` (jamais `double`) ; `userId` toujours lu dans le JWT.
- Consommateurs d'événements **idempotents** (table `processed_events`).
