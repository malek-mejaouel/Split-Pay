# SplitPay - Expense Service

Microservice **Expense** : creation de depenses communes dans un groupe et repartition du montant entre les membres.

- Spring Boot 3.2.5, Java 17+ (teste cible : JDK 21), Spring Cloud 2023.0.4
- 2 entites : **Expense** et **ExpenseShare** (relation 1-N)
- Patron **Strategy** : `EqualSplitStrategy`, `PercentageSplitStrategy`, `CustomSplitStrategy` (calculs, validations et arrondis ecrits a la main)
- Synchrone : **OpenFeign** vers Group Service ; endpoints appeles par Settlement et Recurring
- Asynchrone : **RabbitMQ** (2 evenements publies, 1 consomme)
- Eureka, Swagger, base MySQL / PostgreSQL / H2

## 1. Lancer

Prerequis : JDK 17 ou 21, Maven, Eureka sur `localhost:8761`, RabbitMQ sur `localhost:5672` (guest/guest).

Base de donnees, au choix :

| Option | Preparation | Commande |
|---|---|---|
| MySQL (Docker, par defaut) | `docker compose -f docker-compose.infra.yml up -d expense-db` a la racine (port hote **3309**) | `mvn clean spring-boot:run` |
| MySQL (XAMPP) | demarrer MySQL ; la base `expense_db` est creee automatiquement | `mvn clean spring-boot:run "-Dspring-boot.run.arguments=--DB_PORT=3306 --DB_USER=root --DB_PASSWORD="` |
| PostgreSQL | `CREATE DATABASE expense_db;` puis adapter user/mot de passe dans `application-postgres.properties` | `mvn clean spring-boot:run "-Dspring-boot.run.profiles=postgres"` |
| H2 (rien a installer) | aucune | `mvn clean spring-boot:run "-Dspring-boot.run.profiles=h2"` |

Les tables sont creees par Hibernate (`ddl-auto=update`) : pas de script SQL.

Verifier : http://localhost:8083/swagger-ui.html et la presence de **EXPENSE-SERVICE** dans http://localhost:8761.

Les tests unitaires des strategies : `mvn test`.

## 2. Flux d'une depense

```
POST /api/expenses            -> DRAFT              (publie ExpenseCreated)
POST /api/expenses/{id}/split -> SPLIT_GENERATED    (action explicite : calcule les parts)
POST /api/expenses/{id}/confirm -> CONFIRMED        (validation, publie ExpenseSplitConfirmed)
```

- Une depense **CONFIRMED** n'est plus modifiable ni supprimable (409).
- Modifier le montant ou la methode de repartition **supprime les parts** et remet la depense en DRAFT : il faut regenerer.
- Les parts peuvent aussi etre ajoutees/modifiees a la main (`/shares`) ; la coherence de la somme est controlee a la confirmation.

### Regles de repartition

| splitType | Entree par participant | Regle | Arrondi |
|---|---|---|---|
| `EQUAL` | `memberId` | parts egales | arrondi vers le bas, les centimes restants vont aux premiers participants (100 / 3 = 33.34 + 33.33 + 33.33) |
| `PERCENTAGE` | `memberId` + `percentage` | somme = 100 exactement | plus fort reste : le centime manquant va a la part dont la decimale perdue est la plus grande |
| `EXACT` | `memberId` + `amount` | somme = montant de la depense | aucun : refus si plus de 2 decimales ou somme differente |

Toutes les sommes sont en `BigDecimal` a 2 decimales. Erreur de repartition = HTTP **422** avec un message precis (ecart, somme actuelle...).

## 3. Endpoints (port 8083, ou 8080 via la gateway)

| Methode | URL | Role |
|---|---|---|
| POST | `/api/expenses` | creer une depense (**appelable par Recurring**) |
| GET | `/api/expenses?groupId=` | historique d'un groupe (+ `category`, `status`, `from`, `to`) |
| GET | `/api/expenses/{id}` | depense avec ses parts (**appele par Settlement**) |
| PUT | `/api/expenses/{id}` | modifier |
| DELETE | `/api/expenses/{id}` | supprimer |
| PUT | `/api/expenses/{id}/split-type` | changer la methode de repartition |
| POST | `/api/expenses/{id}/split` | generer les parts |
| POST | `/api/expenses/{id}/confirm` | valider la repartition |
| GET | `/api/expenses/{id}/shares` | lister les parts |
| POST | `/api/expenses/{id}/shares` | ajouter un membre et sa part |
| PUT | `/api/expenses/{id}/shares/{shareId}` | modifier une part |
| DELETE | `/api/expenses/{id}/shares/{shareId}` | retirer un membre |
| GET | `/api/expenses/stats/summary?groupId=` | total, nombre, moyenne |
| GET | `/api/expenses/stats/by-category?groupId=` | par categorie (JPQL `GROUP BY`) |
| GET | `/api/expenses/stats/monthly?groupId=` | par mois |

Exemples prets a l'emploi : `requests.http` (client HTTP d'IntelliJ).

## 4. Communication synchrone (OpenFeign)

**Sortant : Expense -> Account Service** (`GroupClient`, `GroupMembershipService`), nom Eureka `user-service`

```
GET /api/groups/{groupId}/members  ->  200 [{ "userId": "<uuid>", "firstName": "...", ... }]
```
L'identite de l'utilisateur (`Authorization`, ou `X-Dev-User` en dev) est relayee par `UserIdentityRelayInterceptor`.

Gestion des erreurs : groupe inconnu -> 404 ; utilisateur connecte non membre -> 403 ; participant hors groupe -> 422 ;
user-service absent, en erreur ou trop lent (timeouts 2 s / 3 s) -> **503** avec un message clair.

Verification active par defaut. Pour tester ce service seul : variable d'environnement `VERIFY_MEMBERS=false`.

**Budget** : a la creation, `GET budget-service /api/budgets/availability` remplit `budgetCheck` dans la reponse.
Informatif : un depassement ou une panne de budget-service ne bloque jamais la depense.

**Entrants** : Settlement appelle `GET /api/expenses/{id}` ; Recurring appelle `POST /api/expenses`.

## 5. Communication asynchrone (RabbitMQ)

Exchange commun de l'equipe `splitpay.events` (**topic**, durable), messages en **JSON** dans l'enveloppe commune
`{eventId, type, occurredAt, producer, data}` ou `type` = routing key (Dossier technique, 5.3).

| Sens | Exchange | Routing key | Evenement |
|---|---|---|---|
| publie | `splitpay.events` | `expense.created` | `ExpenseCreatedEvent` (pour Recurring : `recurringId`, `occurrenceId`) |
| publie | `splitpay.events` | `expense.updated` | `ExpenseUpdatedEvent` : montant, categorie ou date modifies (pour Budget) |
| publie | `splitpay.events` | `expense.cancelled` | `ExpenseCancelledEvent` : depense supprimee (pour Budget) |
| publie | `splitpay.events` | `expense.split.confirmed` | `ExpenseSplitConfirmedEvent` (pour Settlement) |
| consomme | `group.exchange` | `group.archived` | `GroupArchived` (queue `expense.group-archived.queue`) |

Les evenements sont publies **apres le commit** de la base. Si RabbitMQ est eteint, la depense est quand meme enregistree et l'erreur est journalisee.

`expense.split.confirmed` :
```json
{
  "eventId": "…", "type": "expense.split.confirmed", "occurredAt": "2026-12-10T14:30:00Z", "producer": "expense-service",
  "data": {
    "expenseId": 12, "groupId": "aaaaaaaa-…", "payerId": "11111111-…", "title": "Courses", "totalAmount": 60.00,
    "category": "Alimentation", "expenseDate": "2026-12-10",
    "shares": [ { "memberId": "11111111-…", "amountDue": 30.00 }, { "memberId": "22222222-…", "amountDue": 30.00 } ]
  }
}
```
Settlement lit les parts dans l'evenement et cree une dette par membre : debiteur = `memberId`, creancier = `payerId`.

`GroupArchived` attendu (seul `groupId` est lu, les autres champs sont ignores) : `{ "groupId": "<uuid>" }`.
Apres reception, `POST /api/expenses` pour ce groupe renvoie **409**. Ce service garde les groupes archives dans une table technique `archived_group` (ce n'est pas une entite metier).

### Tester sans les autres services
1. Dans http://localhost:15672 -> **Queues** -> *Add a new queue* `test.expense.events`.
2. Dans **Exchanges** -> `splitpay.events` -> *Bindings* : lier `test.expense.events` avec la cle `expense.#`.
3. Creer puis confirmer une depense : les messages apparaissent dans **Queues** -> `test.expense.events` -> *Get messages*.
4. Pour `GroupArchived` : **Exchanges** -> `group.exchange` -> *Publish message*, routing key `group.archived`, payload `{"groupId": "<uuid>"}`. La console affiche `GroupArchived recu`.

## 6. Gateway et frontend

La gateway de l'equipe (`Backend/api-gateway`, port 8080) route deja `/api/expenses/**` vers `lb://EXPENSE-SERVICE`.
Cote Angular : `core/api/expense-api.service.ts`, `features/expenses/expense-modal` et `features/expenses/group-expenses`
(pages `/expenses` et `/households/:id`).

Les identifiants `groupId`, `payerId` et `memberId` sont des **UUID**, comme dans account-service.
Une base `expense_db` creee avec l'ancienne version (colonnes numeriques) doit etre supprimee une fois :
`DROP DATABASE expense_db;` (elle est recreee au demarrage avec MySQL).

## 7. Structure

```
com.splitpay.expense
├── domain       Expense, ExpenseShare, ExpenseStatus, ArchivedGroup
├── strategy     SplitStrategy + Equal / Percentage / Custom, SplitStrategyFactory, Money
├── service      ExpenseService, ExpenseStatsService
├── controller   ExpenseController, ExpenseStatsController
├── client       GroupClient (Feign), GroupMembershipService
├── messaging    evenements, ExpenseEventPublisher, GroupArchivedConsumer
├── config       RabbitConfig, OpenApiConfig
├── exception    erreurs metier + GlobalExceptionHandler
└── dto, mapper, repository
```

## 8. Consignes du projet

| Exigence | Ou |
|---|---|
| 2 entites 1-N | `Expense` / `ExpenseShare` |
| Strategy + 3 strategies | package `strategy` |
| Generation des parts par action explicite puis validation | `/split` puis `/confirm` |
| CRUD depenses et parts, historique, statistiques | `ExpenseController`, `ExpenseStatsController` |
| Appel REST sortant + OpenFeign + gestion des indisponibilites | `GroupClient`, `GroupMembershipService` |
| Endpoint entrant appele par un autre service | `GET/POST /api/expenses` |
| Evenement publie / consomme (RabbitMQ) | `ExpenseEventPublisher`, `GroupArchivedConsumer` |
| Base independante, references externes par identifiants | `expense_db`, `groupId` / `payerId` / `memberId` |
