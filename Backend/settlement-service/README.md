# settlement-service (MS4)

| | |
|---|---|
| **Responsable** | Membre 4 |
| **Port** | 8084 |
| **Base de données** | MariaDB `settlement_db` (dédiée à ce service) |
| **Nom Eureka** | `SETTLEMENT-SERVICE` |
| **Route Gateway** | `/api/settlements/**` |

## Responsabilités
Dettes entre membres d'un groupe et leurs remboursements. Le service ne détient et ne déplace jamais
d'argent : il demande le virement à wallet-service et réagit au résultat.

- **Debt** (dette) et **Repayment** (remboursement), relation 1-N ; montants en `BigDecimal` / `DECIMAL(12,3)`.
- Statuts d'une dette : `PENDING`, `PARTIALLY_PAID`, `SETTLED`, `OVERDUE`, `CANCELLED` (`SETTLED` et `CANCELLED` sont finaux).
- Remboursement par **portefeuille** (asynchrone : confirmé par l'événement de Wallet) ou en **espèces**
  (déclaré par le débiteur, confirmé ou refusé par le créancier).
- Montant payable = restant − remboursements en attente ; verrou optimiste (`@Version`) et clé d'idempotence.
- Tâche quotidienne qui passe les dettes échues en `OVERDUE`.
- Évolutions déclenchées par l'utilisateur : compensation de deux dettes opposées, simplification
  (suggestions de virements, lecture seule) et score de fiabilité (lecture seule).

## API (via la Gateway)

| Méthode | Chemin | Qui |
|---|---|---|
| POST | `/api/settlements/debts` | Créancier (dette manuelle) |
| GET | `/api/settlements/debts?groupId=&status=&role=DEBTOR\|CREDITOR` | Utilisateur |
| GET / PATCH | `/api/settlements/debts/{id}` | Débiteur ou créancier / créancier |
| POST | `/api/settlements/debts/{id}/cancel` | Créancier |
| POST / GET | `/api/settlements/debts/{id}/repayments` | Débiteur / débiteur ou créancier |
| GET / PATCH | `/api/settlements/repayments/{id}` | Débiteur ou créancier / débiteur (espèces en attente) |
| POST | `/api/settlements/repayments/{id}/cancel` | Débiteur |
| POST | `/api/settlements/repayments/{id}/confirm`, `/reject` | Créancier |
| GET | `/api/settlements/groups/{groupId}/balance` | Utilisateur |
| POST | `/api/settlements/groups/{groupId}/compensations` | L'un des deux membres concernés |
| GET | `/api/settlements/groups/{groupId}/simplification`, `/reliability` | Membre ayant des dettes dans le groupe |

Endpoint interne (non routé par la Gateway) : `GET /internal/debts/{id}/payable`, appelé par wallet-service
avant un virement. Swagger : http://localhost:8084/swagger-ui.html

## Interactions
- **Appels synchrones (OpenFeign + Resilience4j)** : wallet-service `POST /api/wallets/transfers`,
  expense-service `GET /api/expenses/{id}`, user-service `GET /api/users/me` (JWT → identifiant SplitPay),
  fraud-service (optionnel).
- **Événements consommés (RabbitMQ)** : `expense.split.confirmed` (`splitpay.events`, publié par expense-service),
  `WalletTransferCompleted` / `WalletTransferFailed` (`wallet.exchange`) ; files avec dead-letter.
- **Événements publiés (après commit)** : `DebtPartiallyPaid`, `DebtSettled`, `DebtOverdue` (`settlement.exchange`).

## Sécurité et identité
Mêmes profils que les autres services : JWT Keycloak par défaut (`keycloak`), en-tête `X-Dev-User`
en `dev` (`dev-alice`, `dev-bob`, `dev-chloe` ou l'UUID SplitPay). Les identifiants utilisateur et
groupe sont des UUID ; l'identité n'est jamais lue dans le corps ou l'URL.

## Démarrage

```powershell
# MariaDB : installation locale (3306) ou conteneur du service (3307, voir docker-compose.yml ci-dessous)
# RabbitMQ : celui de docker-compose.infra.yml
cd Backend/settlement-service
$env:SPRING_PROFILES_ACTIVE="dev,stubs"   # "stubs" simule le portefeuille ; sans lui, le vrai (budget-service) est utilisé
$env:EUREKA_ENABLED="true"                # pour être joignable via la Gateway
.\mvnw.cmd spring-boot:run
```

| Profil | Rôle |
|---|---|
| *(aucun)* / `keycloak` | JWT Keycloak, Eureka activé |
| `dev` | Identité via `X-Dev-User` (un JWT Keycloak présent dans la requête reste prioritaire), Eureka désactivé sauf `EUREKA_ENABLED=true` |
| `stubs` | Wallet simulé : répond 202 puis publie `WalletTransferCompleted` (refus 422 au-delà de 1000) |
| `local` | Base H2 fichier au lieu de MariaDB (sans installation) |

La base MariaDB est fournie par le service lui-même, sans modifier `docker-compose.infra.yml` :
`docker compose -f Backend/settlement-service/docker-compose.yml up -d` (port 3307, puis `$env:DB_PORT="3307"`).

Variables : `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` (défaut `localhost:3306/settlement_db`,
`settlement` / `settlement`), `RABBITMQ_*`, `EUREKA_DEFAULT_ZONE`, `KEYCLOAK_JWK_SET_URI`.

Le schéma de référence est dans [`db/schema.sql`](db/schema.sql) ; des requêtes prêtes à l'emploi
(IntelliJ HTTP Client) sont dans [`http/settlement.http`](http/settlement.http). Tests : `.\mvnw.cmd test`.

## Documentation détaillée
Contrat d'API, modèle de données et diagrammes : [`Documentation/Dossier_Technique.md`](../../Documentation/Dossier_Technique.md).
