# notification-service (MS8 (commun))

| | |
|---|---|
| **Responsable** | Équipe (présenté par Membre 3) |
| **Framework** | **FastAPI (Python)** — volontairement hors stack Spring |
| **Port** | 8088 |
| **Base de données** | PostgreSQL `notification_db` (dédiée à ce service) |
| **Nom Eureka** | `NOTIFICATION-SERVICE` |

## Responsabilités
Boîte de réception in-app par utilisateur : chaque événement métier consommé
depuis RabbitMQ produit une notification appartenant au destinataire concerné.

## Interactions
- **Événements consommés (RabbitMQ)** : `user.registered`, `group.created`, `goal.created`, `goal.reached`, `budget.threshold-reached`,
  `wallet.credited`, `wallet.debited`, `wallet.payment-failed`, `recurring.occurrence.ready`
  (exchange topic `splitpay.events`, queue durable `notification.queue`).
- **Événements publiés (RabbitMQ)** : – (écriture en base uniquement).
- **Appel synchrone (HTTP)** : GET account-service `/api/users/me` pour résoudre
  l'identité appelante en UUID de profil SplitPay.

## API exposée (exposée via l'API Gateway sous `/api/notifications/**`)
| Méthode | Chemin | Description |
|---|---|---|
| GET | `/api/notifications?filter=` | Mes notifications (`all`, `wallet`, `expenses`, `debts`, `budgets`, `recurring`, `savings`, `households`, `account`) |
| GET | `/api/notifications/badge` | `{unread: n}` |
| PATCH | `/api/notifications/{id}/read` | Marquer une notification comme lue |
| POST | `/api/notifications/read-all` | Tout marquer comme lu |
| POST | `/api/notifications` | Créer une notification pour soi (tests/replay) |
| GET | `/health` | Sonde de santé |

## Stack technique
Python 3.13 · FastAPI · Uvicorn · SQLAlchemy 2 · PostgreSQL (psycopg2) ·
Pydantic v2 / pydantic-settings · aio-pika (RabbitMQ) · PyJWT (validation JWKS
Keycloak) · py-eureka-client · requests. Dépendances : [`requirements.txt`](requirements.txt).

## Structure
```
app/
├── config.py     # réglages (DB, RabbitMQ, Keycloak, Eureka, account-service)
├── database.py   # engine + session SQLAlchemy
├── models.py     # table notifications (dont user_id du destinataire)
├── schemas.py    # DTO aligné sur AppNotification du front Angular
├── events.py     # handlers par type d'événement -> notification
├── consumer.py   # consommateur RabbitMQ (aio-pika)
├── auth.py       # résolution de l'appelant (X-Dev-User ou JWT Keycloak)
└── main.py       # endpoints FastAPI + cycle de vie (DB, Eureka, consumer)
```

## Lancement
```bash
cd Backend/notification-service
pip install -r requirements.txt
uvicorn app.main:app --port 8088
```

## Règles à respecter
- Montants en `BigDecimal`/`Decimal` (jamais `float`) ; `userId` (UUID de profil SplitPay)
  toujours lu depuis l'identité authentifiée, jamais depuis le corps de la requête.
- Chaque notification appartient à un destinataire : toutes les requêtes sont
  filtrées sur `user_id`.
- Consommateurs d'événements **idempotents** (table / index sur `eventId`).

## Documentation détaillée
Contrat d'API, modèle de données et diagrammes : [`Documentation/Dossier_Technique.md`](../../Documentation/Dossier_Technique.md).
