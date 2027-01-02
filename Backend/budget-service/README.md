# budget-service

| | |
|---|---|
| **Responsable** | à compléter |
| **Port** | 8089 |
| **Base de données** | PostgreSQL `budget_db` (dédiée à ce service, port hôte 5449) |
| **Nom Eureka** | `BUDGET-SERVICE` |
| **Routes Gateway** | `/api/budgets/**`, `/api/wallets/me`, `/api/wallets/me/**` → `lb://BUDGET-SERVICE` |

## Responsabilités
Permettre aux membres d'un groupe de définir un budget global sur une période et de le répartir en catégories avec un plafond. Le service suit le cumul dépensé par catégorie et alerte quand un seuil est atteint. Il ne gère ni les dépenses (expense-service), ni les groupes (user-service).

Il héberge aussi le **portefeuille** des utilisateurs (package `com.splitpay.budget.wallet`, voir plus bas).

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
- **Événement consommé (RabbitMQ)** : `expense.created` (ajoute au cumul), `expense.updated` (remplace l'ancien montant) et `expense.cancelled` (retire), file `budget.queue`, idempotent.
- **Événement publié (RabbitMQ)** : `budget.threshold-reached` → notification-service. Émis une seule fois quand une catégorie atteint son seuil ; ré-armé si elle repasse en dessous.

### Contrat d'événements
`expense.created` / `expense.cancelled` portent dans `data` :
```json
{ "expenseId": 12, "groupId": "uuid", "amount": 45.50, "category": "groceries", "expenseDate": "2026-12-16" }
```
`expense.updated` porte en plus `previousAmount`, `previousCategory` et `previousExpenseDate`. Les catégories
sont celles d'expense-service (`food`, `groceries`, `home`, `utilities`, `transport`, `recurring`, `other`), casse ignorée.

`expenseDate` est facultatif (à défaut : date de l'événement). Un événement sans `groupId`/`amount`/`category`, ou dont la catégorie n'existe pas dans le budget actif, est ignoré.

`budget.threshold-reached` :
```json
{ "budgetId": "uuid", "groupId": "uuid", "userId": "uuid (créateur)", "budgetName": "Budget décembre",
  "categoryName": "Courses alimentaires", "allocatedAmount": 600.00, "spentAmount": 480.00,
  "usagePercent": 80.00, "thresholdPercent": 80 }
```

## Portefeuille
Un portefeuille par utilisateur, en TND, créé à l'inscription (`user.registered`) ou à la première utilisation.
Le solde ne change que dans `WalletService` : verrou sur la ligne, une ligne immuable dans `wallet_transactions`,
solde jamais négatif. Tables : `wallets`, `wallet_transactions`, `wallet_processed_events` (distincte de
`processed_events` : budgets et portefeuille lisent tous deux les événements `expense.*`).

| Méthode | Chemin | Appelé par |
|---|---|---|
| GET | `/api/wallets/me` | Front : solde et totaux du mois |
| GET | `/api/wallets/me/transactions?direction=&type=&page=&size=` | Front : activité |
| POST | `/api/wallets/me/topups` | Front : recharge **simulée** (200 TND max, 1000 si le KYC est validé) |
| POST | `/api/wallets/me/transfers` | Front : envoi à un autre membre |
| GET | `/api/wallets/by-user/{userId}` | Interne : account-service |
| POST | `/api/wallets/transfers` | Interne : settlement-service (remboursement d'une dette) |
| POST | `/api/wallets/savings-debits` | Interne : savings-service (contribution payée) |

Les chemins internes ne sont pas routés par la Gateway. Les écritures sont idempotentes (`Idempotency-Key`,
id de la contribution, ou `eventId`).

| Événement | Sens | Effet |
|---|---|---|
| `expense.created` / `updated` / `cancelled` | consommé | Si `paidFromWallet` : débit, ajustement ou remboursement du payeur (récurrentes comprises) |
| `goal.cancelled` / `contribution.cancelled` | consommé | Rend les contributions réellement prélevées |
| `wallet.created` | publié | account-service |
| `wallet.credited` / `wallet.debited` | publié | notification-service : argent ajouté / retiré |
| `wallet.payment-failed` | publié | notification-service : solde insuffisant, rien n'est prélevé |
| `wallet.transfer.completed` / `failed` (`wallet.exchange`) | publié | settlement-service clôt le remboursement |

Non réalisés : gel du portefeuille (fraude), paiement d'un commerçant, arrondis, moyens de paiement.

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
